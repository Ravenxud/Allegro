# Allegro 0.84 核心模块代码审核

- 审核方式：静态、只读源码审核；未修改任何 Kotlin 源码，未运行 App 或测试。
- 行号基准：当前工作区文件。
- 分级口径：P0 = 可导致进程崩溃或用户数据丢失；P1 = 明确的性能、泄漏、线程或隐私问题；P2 = 低风险缺陷与改进建议。
- 为确认调用线程和持久化语义，额外只读核对了 `TabDao`、`TabsRepository`、`OfflinePageStore`、`LogExporter`、`DesktopProxy`、`BlobDownloadModule` 等直接依赖；这些辅助文件不属于本次完整审核范围。

## P0

### P0-1 深链启动或恢复竞争会永久清掉未恢复标签

- **文件:行号**：`app/src/main/java/com/ravenxud/allegro/MainActivity.kt:100-105`；`app/src/main/java/com/ravenxud/allegro/browser/WebViewBrowserController.kt:396-417, 420-429`；辅助证据：`app/src/main/java/com/ravenxud/allegro/data/dao/TabDao.kt:22-30`。
- **问题描述**：冷启动带深链时只调用 `openTab(deepLink)`，完全不调用 `restoreTabs()`。普通恢复过程中，如果用户先开了标签，`restoreTabs()` 又因 `tabs.isNotEmpty()` 直接放弃已读出的存档。之后 `onPause` / `onDestroy` 的 `persistNow()` 会把当前内存中的少量标签交给 `saveTabs()`，而 DAO 的 `replaceAll()` 是先 `DELETE FROM tabs` 再插入。
- **为什么是问题**：这是可复现的持久化数据丢失，而不只是“本次不恢复”。例如原有 A/B 两标签，冷启动通过外部链接打开 C，退出时数据库就只剩 C；恢复竞争路径也有同样结果。
- **建议修法**：把恢复设为所有启动分支共有的前置流程，深链和用户新标签按 ID 合并而不是放弃恢复；在恢复完成前禁止整表覆盖，或让持久化保留本次未加载的实体。恢复、打开和保存应串行到同一个状态事务中。

### P0-2 “最多恢复 8 个”会在下一次保存时永久删除第 9 个及以后的标签

- **文件:行号**：`app/src/main/java/com/ravenxud/allegro/browser/WebViewBrowserController.kt:68, 396-417, 431-445`；辅助证据：`app/src/main/java/com/ravenxud/allegro/data/dao/TabDao.kt:22-30`。
- **问题描述**：数据库读出的全部实体先写入 `pendingStates`，但 UI 状态只采用 `saved.take(MAX_RESTORED_TABS)`。随后 `persistNow()` 只保存这最多 8 个内存标签，并执行整表替换。
- **为什么是问题**：WebView 常驻数量已有池上限控制；对标签元数据再截断不会等价为“只限制活页”。用户只要曾有 9 个以上标签，启动后正常退到后台就会永久丢失溢出标签。
- **建议修法**：保留并展示全部标签元数据，只限制活跃 WebView / 预览图数量。若产品必须限制恢复数，也不能把未恢复的实体当成已删除项写回数据库。

### P0-3 DiagLog 在多线程共享 SimpleDateFormat，格式化异常可直接带崩进程

- **文件:行号**：`app/src/main/java/com/ravenxud/allegro/util/DiagLog.kt:27, 45-50, 60-62, 99-100`；并发入口：`app/src/main/java/com/ravenxud/allegro/browser/TabWebView.kt:210-223`、`app/src/main/java/com/ravenxud/allegro/browser/WebViewBrowserController.kt:540-550`。
- **问题描述**：`SimpleDateFormat` 是非线程安全对象，但 `format()` 在进入 `synchronized(lock)` 之前执行，`logSync()` 同样在锁外格式化。主线程 WebView 回调、`shouldInterceptRequest` 的 WebView 工作线程及桌面代理日志会并发进入这里。
- **为什么是问题**：并发使用 `SimpleDateFormat` 可能产生错时间、错乱字段或运行时异常。普通 `DiagLog.log()` 没有对格式化阶段兜底，异常会从 UI 或 WebView 工作线程逃逸；诊断组件因此反而成为崩溃源。
- **建议修法**：使用线程安全的 `java.time.DateTimeFormatter`（当前 minSdk 33 可用）或 `ThreadLocal` 格式化器；同时保证日志门面自身不因格式化异常向业务线程抛错。仅在现有锁内格式化也能修复竞争，但会进一步放大 P1-2 的阻塞问题。

## P1

### P1-1 PreviewCache 的 8 张上限被 TabState 强引用绕过，淘汰后也不会按预期补抓

- **文件:行号**：`app/src/main/java/com/ravenxud/allegro/browser/PreviewCache.kt:25-35`；`app/src/main/java/com/ravenxud/allegro/browser/BrowserState.kt:31-32`；`app/src/main/java/com/ravenxud/allegro/browser/WebViewBrowserController.kt:1399-1409, 1431-1434`。
- **问题描述**：位图同时交给 LRU 和 `TabState.preview`。LRU 淘汰只移除缓存侧引用，没有清空状态侧引用；`refreshPreviews()` 又只为 `preview == null` 的标签补抓，且没有用 `previewCache.get()` 校正状态。
- **为什么是问题**：标签列表会长期持有全部预览位图，实际内存仍随标签数增长，8 张上限形同虚设。被淘汰标签还继续显示旧图，注释中“发现 preview == null 会重新抓”的路径不会发生。
- **建议修法**：确立唯一所有者。优先让 UI 状态只保存缓存键/版本，由缓存统一提供位图；若保留双结构，则用 `entryRemoved` 同步清除仍指向该位图的状态，并以缓存未命中而不是 `TabState.preview == null` 决定补抓。不要在 UI 仍可能绘制时盲目 `recycle()` 淘汰位图。

### P1-2 DiagLog 异步写仍会阻塞主线程，导出/清空路径还直接做同步 IO

- **文件:行号**：`app/src/main/java/com/ravenxud/allegro/util/DiagLog.kt:45-51, 73-95, 112-117, 126-135`；实际 UI 调用点：`app/src/main/java/com/ravenxud/allegro/ui/screens/SettingsScreen.kt:472-509, 584-591`。
- **问题描述**：worker 在持有 `lock` 时执行 append、轮转读取和重写；主线程 `log()` 入队前必须抢同一把锁，因此仍可能等整段磁盘 IO。`read()`、`flush()`、`currentFile()`、`clear()` 也在调用线程持锁读写文件，而设置页点击事件直接调用这些接口。
- **为什么是问题**：异步化只移除了正常路径的一部分 IO，没有消除锁等待造成的卡顿；文件轮转或慢存储时，所有日志调用线程都会被拖住。导出和清空仍是明确的主线程 IO 残留。
- **建议修法**：锁只保护队列和状态，不让业务线程与 worker 在磁盘 IO 上争锁；文件所有权固定给单 writer。导出、读取、清空切到 IO 协程，并通过按序 flush 请求/完成信号保证导出快照完整。

### P1-3 logSync 绕过锁并不能保证崩溃行落盘，可能与轮转互相覆盖

- **文件:行号**：`app/src/main/java/com/ravenxud/allegro/util/DiagLog.kt:60-69, 126-135`；`app/src/main/java/com/ravenxud/allegro/SimpleBrowserApp.kt:29-43`。
- **问题描述**：崩溃线程直接 `appendText`，worker 可同时 append 或执行 `readText()` 后的 `writeText(keep)`。如果崩溃行写入发生在 worker 读取之后、重写之前，轮转重写会把刚写入的崩溃行截掉；并发 append 也没有统一顺序。
- **为什么是问题**：该路径的唯一目标是为致命异常保留最后一条证据，但当前“绕过一切队列与锁”恰好绕过唯一写者约束，最关键场景仍可能丢日志或得到交错文件。
- **建议修法**：所有写入和轮转保持单一序列；崩溃路径可执行高优先级同步写并等待同 writer 完成，或使用独立、只做追加的 crash 文件，避免与普通轮转竞争。不要通过无锁写同一文件换取“尽力保证”。

### P1-4 WebView 预热缺少生命周期与现有视图检查

- **文件:行号**：`app/src/main/java/com/ravenxud/allegro/MainActivity.kt:100-115, 131-134`；`app/src/main/java/com/ravenxud/allegro/browser/WebViewBrowserController.kt:88-92, 450-456`；`app/src/main/java/com/ravenxud/allegro/browser/WebViewPool.kt:27-46, 87-93`。
- **问题描述**：300ms 延迟任务没有保存 Runnable 以便取消，控制器/池也没有 `released` 状态。若回调在销毁后出队，会在 `pool.clear()` 之后重新创建 `prewarmed`，且再无对应清理。另一个确定路径是深链先创建真实 WebView，300ms 后仍无条件多建一个用不上的预热实例。
- **为什么是问题**：前者会在 Activity 销毁后重新建立带 Activity Context 的 WebView 原生资源，后者直接突破“最多 4 个活 WebView”的内存预期。预热由优化变成了额外内存与生命周期风险。
- **建议修法**：在 `onDestroy` 移除延迟回调，控制器和池增加终止状态并让预热幂等；已有可用视图或已经完成首开时不预热，同时把预热槽纳入统一的活实例预算。

### P1-5 window.open 的临时 WebView 存在多条不销毁路径

- **文件:行号**：`app/src/main/java/com/ravenxud/allegro/browser/TabWebView.kt:300-321`。
- **问题描述**：`probe` 只在 `shouldOverrideUrlLoading()` 收到 HTTP(S) 目标时销毁。`about:blank`、非 HTTP(S)、某些加载取消/失败或没有对应回调的窗口都没有清理路径，也不在 `WebViewPool` 的管理范围内。
- **为什么是问题**：反复打开这类窗口可绕过池上限累积 WebView 和渲染资源；销毁所属标签或 Activity 时也没有句柄能统一释放这些 probe。
- **建议修法**：为临时窗口建立明确所有权和超时/结束清理，覆盖关闭、错误、取消、所属标签释放等路径；能不用临时 WebView 时优先直接解析新窗口请求。

### P1-6 后台标签渲染进程退出后，会把重建页直接盖到当前活动页上

- **文件:行号**：`app/src/main/java/com/ravenxud/allegro/browser/WebViewBrowserController.kt:574-585`。
- **问题描述**：`onRendererGone()` 不检查 `view.tabId` 是否等于 `activeTabId`，只要 URL 非空就 `ensureView()` 并无条件 `host?.addView(fresh)`，也没有走 `showTab()` 的宿主清理逻辑。
- **为什么是问题**：后台 WebView 同样可能收到渲染进程退出回调。此时当前活动页仍在宿主中，新建后台页会成为后添加的子 View，造成页面错乱；池淘汰时还可能销毁仍附着于宿主的当前页。
- **建议修法**：后台标签只销毁并标记为待重建，等真正选中时再恢复；仅活动标签立即重建，并统一通过 `showTab()` 完成 parent 移除、宿主替换和加载。

### P1-7 关闭标签没有集中清理附属状态，部分容器会随历史操作持续增长

- **文件:行号**：`app/src/main/java/com/ravenxud/allegro/browser/WebViewBrowserController.kt:146-147, 224-258, 286-293, 706-726, 1467-1476`。
- **问题描述**：`closeTab()` 只清理预览、`navTrail` 和池，未清理 `pendingStates`、`atTopMap`、`pullAllowedMap`、`scrollReported`；`closeOtherTabs()` 连预览和 `navTrail` 也未逐项清理。已安排的滚动超时协程还可能在标签关闭后重新写入滚动状态。
- **为什么是问题**：UUID 键和滚动状态可在整个进程生命周期内随“开标签—关标签”持续增长；未打开就关闭的恢复标签还会遗留可能较大的序列化 WebView 状态。旧任务回写也增加跨标签误用风险。
- **建议修法**：建立一个集中的标签清理入口，覆盖单关、批量关、渲染崩溃和释放；同时取消每个标签的延迟任务，或用标签代次令牌阻止旧任务回写。

### P1-8 离线页索引和删除操作仍在 UI 调用线程同步读写文件

- **文件:行号**：`app/src/main/java/com/ravenxud/allegro/browser/WebViewBrowserController.kt:936-981`；实现证据：`app/src/main/java/com/ravenxud/allegro/reader/OfflinePageStore.kt:64-89, 91-106`。
- **问题描述**：`offlineEntries()` 直接调用同步 `load()`；`openOfflinePage()` 在切到 IO 协程前同步读索引、查文件状态；`deleteOfflineEntry()` 整条路径同步执行索引读取、文件删除和索引重写。
- **为什么是问题**：这些控制器接口都是 UI 直接调用的非 suspend 接口，实际执行 `exists/readText/delete/writeText`。索引变大或存储繁忙时会直接卡住主线程。
- **建议修法**：把离线页仓库改为 suspend / Flow API，所有索引和文件操作统一切到 `Dispatchers.IO`；UI 只观察状态并接收操作结果。

### P1-9 离线保存使用游离协程，销毁后仍持有并回调 WebView

- **文件:行号**：`app/src/main/java/com/ravenxud/allegro/browser/WebViewBrowserController.kt:450-456, 763-814`。
- **问题描述**：MHTML 转换和 DOM 快照写入使用新建的 `CoroutineScope(Dispatchers.IO)`，不受控制器 `scope.cancel()` 管理。转换协程捕获 `view`，失败时还 `view.post { saveDomSnapshot(view, ...) }`；后者直接 `evaluateJavascript`，没有确认标签/视图仍存活。
- **为什么是问题**：用户关闭标签或 Activity 后，长转换仍保留 WebView 及其 Context；后续回调可能操作已经 `destroy()` 的实例，形成临时泄漏和额外的崩溃路径。
- **建议修法**：使用控制器统一管理、可取消的结构化协程；回调前校验标签代次和视图存活状态，释放时移除 View 上的延迟任务。需要跨页面保存的任务应只捕获不可变的应用级数据，不捕获 WebView。

### P1-10 隐身标签仍被写入“最近关闭”，违反状态模型的明确承诺

- **文件:行号**：`app/src/main/java/com/ravenxud/allegro/browser/BrowserState.kt:36-37`；`app/src/main/java/com/ravenxud/allegro/browser/WebViewBrowserController.kt:224-242`。
- **问题描述**：`TabState.incognito` 注释明确写着“不进最近关闭”，但 `closeTab()` 对所有标签都设置 `lastClosed` 并无条件 `persistClosedTab()`；只有历史记录路径检查了隐身标志。
- **为什么是问题**：隐身页 URL 和标题被持久化到最近关闭数据库，既造成功能契约回归，也留下用户明确不希望保留的记录。
- **建议修法**：关闭时若为隐身标签，跳过内存 `lastClosed` 和数据库最近关闭写入，并检查批量关闭等相关入口是否遵循同一规则。

## P2

### P2-1 大 blob 的“过大提示”桥方法缺少 @JavascriptInterface

- **文件:行号**：`app/src/main/java/com/ravenxud/allegro/browser/TabWebView.kt:195-205`；调用证据：`app/src/main/java/com/ravenxud/allegro/js/modules/BlobDownloadModule.kt:35-40`。
- **问题描述**：JS 明确调用 `SimpleBrowserBridge.onBlobTooLarge(...)`，但原生方法没有 `@JavascriptInterface`，同类的其他桥方法都有注解。
- **为什么是问题**：Android 4.2+ 只向注入 JavaScript 的对象暴露带该注解的方法，因此超过 8MB 时原生提示回调不会按设计可用，用户表现为点击后无反馈。
- **建议修法**：补齐桥方法暴露注解，并用真实 WebView 冒烟测试同时覆盖“小于阈值下载”和“大于阈值提示”两条路径。

### P2-2 updateRepository 仍在 Application 启动阶段被强制初始化，惰性改造目标未完全落地

- **文件:行号**：`app/src/main/java/com/ravenxud/allegro/di/ServiceLocator.kt:21-27, 83-99, 101-116`。
- **问题描述**：虽然 getter 使用 backing field + 双重检查，但 `init()` 第 115 行主动读取 `updateRepository`，所以首次启动仍同步构建它并读取 `settingsRepository.updateRepo()`。
- **为什么是问题**：这与类注释中“update 推迟到第一次访问才建”的目标不一致，使启动耗时基线和后续优化判断失真。当前双重检查和 `@Volatile` 本身未发现错误，问题是实际初始化时机。
- **建议修法**：移除启动期主动读取，只保留设置变更时的显式 rebind；用启动打点验证更新仓库首次构建确实发生在更新 UI 首次使用时。

### P2-3 首开页指标没有校验完成事件属于同一个页面

- **文件:行号**：`app/src/main/java/com/ravenxud/allegro/util/PerfTrace.kt:142-170`；事件来源：`app/src/main/java/com/ravenxud/allegro/browser/WebViewBrowserController.kt:460-463, 588-590`。
- **问题描述**：记录了 `firstPageUrl`，但 `onFirstPageFinished()` 只排除空 URL/about:blank，不要求完成 URL 与开始 URL 相同，也没有标签或 WebView 身份。
- **为什么是问题**：多个标签/重定向并发时，任意一个非占位页面先完成都能结束计时，得到并非首开页的 `firstPageMs`，从而影响本轮优化结论。
- **建议修法**：在性能事件中携带 tabId 或视图代次，只接受同一主文档导航的完成事件；重定向则明确采用最终 URL 链规则，而不是接受其他标签的完成回调。

### P2-4 PixelCopy 后的多趟位图模糊仍全部运行在主线程

- **文件:行号**：`app/src/main/java/com/ravenxud/allegro/browser/WebViewBrowserController.kt:1148-1157, 1209-1213, 1231-1256, 1327-1380`。
- **问题描述**：`PixelCopy` 结果固定回调到主 Handler，随后立即执行缩放、复制、两次数组分配和 3 轮横/竖全图 box blur；面板滚动时该路径还会被反复触发。
- **为什么是问题**：虽然已经降到 480 宽，这仍是主线程上的连续像素遍历和 GC 压力，容易与 WebView 滚动/Compose 绘制争用。它是 CPU/分配问题，不是磁盘 IO，但属于同一交互路径的卡顿残留。
- **建议修法**：将不可变截图的模糊计算放到有并发上限的后台执行器，只回主线程发布结果；按请求代次丢弃过期结果，并评估复用缓冲，注意位图所有权和回收时机。

## 已审核文件清单

- [x] `app/src/main/java/com/ravenxud/allegro/browser/WebViewBrowserController.kt`
- [x] `app/src/main/java/com/ravenxud/allegro/browser/WebViewPool.kt`
- [x] `app/src/main/java/com/ravenxud/allegro/browser/TabWebView.kt`
- [x] `app/src/main/java/com/ravenxud/allegro/browser/PreviewCache.kt`
- [x] `app/src/main/java/com/ravenxud/allegro/browser/BrowserState.kt`
- [x] `app/src/main/java/com/ravenxud/allegro/di/ServiceLocator.kt`
- [x] `app/src/main/java/com/ravenxud/allegro/util/DiagLog.kt`
- [x] `app/src/main/java/com/ravenxud/allegro/util/PerfTrace.kt`
- [x] `app/src/main/java/com/ravenxud/allegro/MainActivity.kt`
- [x] `app/src/main/java/com/ravenxud/allegro/SimpleBrowserApp.kt`

**总结：整体结构清晰且已有不少异常与内存治理意识，但当前健康度为“不宜直接发布”——存在 3 个 P0（两类标签永久丢失、一个日志并发崩溃源），且预览 LRU、预热和离线任务生命周期尚未达到既定治理目标。**
