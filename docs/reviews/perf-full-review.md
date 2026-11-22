# Allegro 全面性能与冗余审查

- 范围：`browser/`、`ui/`、`data/`、`di/`、`util/` 核心代码；为确认调用线程，额外只读核对了 `download/`、`reader/`、`js/`、`adblock/` 的直接依赖。
- 方式：静态只读审查，未改源码、未运行基准。行号以报告落盘时工作区为准；审查期间其他任务也在清理代码，已删除的旧抓帧接口不计为现存热点。
- 分级：P0 = 应立即消除的主线程长阻塞/ANR 风险；P1 = 明确的持续性能、内存或主线程 IO 问题；P2 = 次级优化与冗余简化。各级内部按预期收益排序。

## P0

### P0-1 活动切标签路径仍在主线程执行 WebView.draw

- **文件:行号**：`browser/WebViewBrowserController.kt:209, 223, 1422-1469`。
- **问题**：`openTab()`、`selectTab()` 都先调用 `capturePreview()`；后者创建软件 Bitmap 后同步 `view.draw(canvas)`。`refreshPreviews()` 也可连续安排最多三次同类调用。虽然新的整窗转场已改用 PixelCopy，这条活动路径仍能独自从主线程触发重页面软件绘制，甚至与退出转场重叠。
- **修法方向**：活动路径禁止 WebView.draw。切换时只使用已有预览，缺图先占位；用统一的异步窗口抓帧在动画结束后补图，按 tabId/URL 代次丢弃过期结果。`refreshPreviews()` 不要在转场前补抓。

### P0-2 下载入队用 CountDownLatch 在主线程硬等数据库

- **文件:行号**：`download/DownloadCenter.kt:60-86`；调用点：`browser/WebViewBrowserController.kt:396-398, 687-694`。
- **问题**：`enqueue()` 在 IO 协程写 Room 后释放 latch，调用线程执行 `latch.await()` 才返回。控制器菜单和 WebView 下载回调都会在主线程进入，存储繁忙时直接阻塞 UI；协程异常还可能导致 id/等待语义更难维护。
- **修法方向**：改成 `suspend fun enqueue`，在 UI 协程中调用并挂起，或立即返回本地任务 id、通过 StateFlow/回调发布数据库 id。任何调用线程都不应等待 latch。

### P0-3 每次页面注入都同步读取全部用户脚本，管理操作也反复全量读写

- **文件:行号**：`data/UserScriptStore.kt:27-76, 80-95, 124-135`；热调用点：`js/modules/UserScriptModule.kt:25-34`、`js/JsInjector.kt:8-19`、`browser/WebViewBrowserController.kt:628-647`；管理页：`ui/screens/UserScriptsScreen.kt:60-61, 90-99, 111-126`。
- **问题**：DOC_END 在主线程构建注入脚本，`forUrl()` 每次调用 `all()`，同步读取 JSON 索引和每一个脚本源码，再逐条创建匹配 Regex。即使管理页只展示名称，也会加载全部源码；`install/setEnabled/delete` 又通过 `all()` 重读所有源码才能改索引。脚本数量或体积增加后，这是每次页面加载的确定 IO+CPU 热点。
- **修法方向**：进程内维护元数据/编译后匹配规则/源码缓存，安装、开关、删除时统一失效；首次加载放 IO，注入只读内存快照。管理列表只读元数据，按 id 惰性取源码。管理页操作改 suspend/Flow，不在 `remember` 或点击回调中直接读写文件。

## P1

### P1-1 整窗 sheet 仍在主线程做六趟像素模糊，滚动时反复执行

- **文件:行号**：`browser/WebViewBrowserController.kt:1175-1192, 1320-1344, 1350-1403`。
- **问题**：`captureForSheet()` 的 PixelCopy 回调在主 Handler 上直接执行 `blurForSheet()`；全屏图降采样后仍有 Bitmap 复制、两个 IntArray 和三轮横/竖 box blur。面板滚动时每 200ms 可抓一次，停滚 220ms 又抓一次。新的 tab-switcher 已把同一函数放到 Default，证明这条旧路径只是尚未统一。
- **修法方向**：所有抓帧用途共用一个后台处理管线，主线程只发布结果；sheet 请求单 flight、按最新滚动位置合并，停滚只补最后一次。位图所有权和 recycle 规则统一，避免后台处理与 UI 共用时误回收。

### P1-2 粗粒度全局状态让 WebView 进度和广告计数驱动大根重组

- **文件:行号**：`browser/WebViewBrowserController.kt:642-670, 1493-1497`；`ui/BrowserScreen.kt:168-170, 351-365`；`adblock/AdBlockRepository.kt:271-292`；`ui/TabSwitcherOverlay.kt:556-580`。
- **问题**：每个 progress/title/favicon/URL 更新都通过 `updateTab()` 复制整个 tabs 列表并替换 BrowserState，BrowserScreen 最外层收集后大根失效；标签面板打开时网格也跟着重组。广告计数虽已聚合到 250ms，但它在 BrowserScreen 根部收集，网页场景下首页不可见也仍会触发根重组。
- **修法方向**：拆分“标签元数据”“活动页加载状态”“隐私计数”订阅，底栏仅收集 progress/loading，标签面板只接收稳定 tabs 快照；广告计数移到 HomeScreen/Settings 可见作用域。预览回填和计数继续批量发布。

### P1-3 persistNow 做无效 favicon 压缩，并在 onPause/onDestroy 重复整表保存

- **文件:行号**：`browser/WebViewBrowserController.kt:408-434, 454-461, 473-479, 1539-1542`；`MainActivity.kt:122-131`；`data/entity/TabEntity.kt:13-24`。
- **问题**：每次保存在主线程给所有标签压 PNG favicon、saveState 和 marshall；恢复 TabState 时却没有读取 `entity.favicon`，这部分 CPU 和数据库 Blob 写入没有消费者。`onPause()` 调一次，`release()` 再调一次，每次还新建 IO scope 执行整表 replace，形成重复快照和竞争中的数据库事务。
- **修法方向**：若恢复不使用 favicon，停止压缩和持久化该字段；若需要则恢复使用并把编解码移出主线程。保存加 dirty/版本去重，onPause 后无变化时 release 不重做；单一串行 writer 保证只保存最新快照。

### P1-4 书签/规则导入导出在主线程读写 URI 并做大文本处理

- **文件:行号**：`ui/BrowserScreen.kt:253-318, 476-495`；`data/model/BookmarksHtml.kt:25-88`；`data/repo/BookmarkRepository.kt:57-61`。
- **问题**：`rememberCoroutineScope` 默认在主线程启动；代码直接 `openInputStream/readText/openOutputStream/write`，并在主线程执行 HTML 生成、两轮 Regex 扫描和规则解析。规则分享还在点击回调直接 `writeText`。大书签文件会明显卡住 UI。
- **修法方向**：URI IO 放 `Dispatchers.IO`，HTML/JSON 解析放 `Dispatchers.Default`，主线程只发起动作和显示结果。数据库侧批量事务问题统一见 P2-6。

### P1-5 离线页同步 API 迫使列表、打开、删除都在主线程读写文件

- **文件:行号**：`browser/WebViewBrowserController.kt:970-1016`；`reader/OfflinePageStore.kt:64-107`；`ui/screens/OfflinePagesScreen.kt:45-53, 92-95`。
- **问题**：`remember(version) { load() }` 在组合中读取索引；打开前同步 load/exists，删除同步 load/delete/write。`@Synchronized` 只能防竞争，不能减少主线程等待，且可能与 IO 上的保存/转换互斥。
- **修法方向**：仓库改 suspend/Flow，IO 线程统一索引读写和文件操作；UI 观察列表并接收完成事件，不在 remember 中做 IO。

### P1-6 标签转场仍叠多层全屏图形层，菜单还存在双层 AnimatedVisibility

- **文件:行号**：`ui/TabSwitcherOverlay.kt:198-214, 239-274, 321-370, 751-768`；`ui/BrowserScreen.kt:1013-1028, 1056-1144`；`ui/components/MiuixSheet.kt:96-135`。
- **问题**：全屏 stub、网格父层、逐卡片 layer、飞行块内外两层同时变换；飞行外层还逐帧 `clip=true` 和创建动态圆角。矩形计算不是主要成本，GPU 层、填充率和动态裁剪才是。ContextMenu/AppMenu 外层有 AnimatedVisibility，MiuixSheet 内部又有一套，同样状态和全屏遮罩被嵌套执行。
- **修法方向**：飞行块合并为单层变换/裁剪，共享每帧几何结果，结束后移除；网格父层与逐卡入场只保留一处缩放。菜单只保留 MiuixSheet 自己的可见性动画，外层仅为退出期保留内容。

### P1-7 新单次抓帧仍有不可取消任务和整屏 Bitmap 复制

- **文件:行号**：`browser/WebViewBrowserController.kt:1199-1215, 1249-1280`；`ui/BrowserScreen.kt:893-908, 1188-1199`。
- **问题**：每次请求新建 `CoroutineScope(Dispatchers.Default)`，UI 的 shotSeq 只丢弃旧回调，不会停止旧 PixelCopy 后处理。为保留 full 又先 `bitmap.copy(ARGB_8888)`，加上原图、缩放图、模糊输出和两个像素数组，瞬时内存/GC 压力较大。
- **修法方向**：使用控制器统一 scope 和每用途 Job，新的请求取消旧工作，release 一并取消。让模糊函数不销毁调用方源图，直接把原图作为 full，消除整屏 copy；明确各层 Bitmap 所有权。

### P1-8 WebView 冻结状态在内存中无上限，削弱池化带来的内存收益

- **文件:行号**：`browser/WebViewPool.kt:19-20, 60-78`；`browser/WebViewBrowserController.kt:150-151, 443-447`。
- **问题**：池只限制活 WebView 数，逐出的每个 Bundle 都放入 `savedStates`，没有数量/字节上限；恢复时所有数据库 state 字节又先进入 `pendingStates`。标签多、页面历史复杂时仍可能积累大量 native/Parcel 数据。
- **修法方向**：按总字节数限制内存冻结态，超出只保留 URL/元数据并允许重载；大状态放磁盘索引，按需读取。关闭标签和批量关闭时同步清理两套状态。

### P1-9 DiagLog 的“异步”锁仍把 worker 磁盘时间转嫁给主线程

- **文件:行号**：`util/DiagLog.kt:45-51, 73-95, 109-136`；抓帧调用点：`browser/WebViewBrowserController.kt:1187-1190`。
- **问题**：worker 持锁 append、轮转 read/write；主线程 `log()` 入队前必须获得同一锁。`read/flush/clear` 也在调用线程持锁做 IO，抓帧完成后又立即打日志，慢存储时会放大长帧。
- **修法方向**：锁只保护队列，文件由单 writer 在锁外独占；导出通过按序 flush 请求，UI 导出/清空放 IO 协程。

### P1-10 多个临时 CoroutineScope 让任务失去取消、顺序和并发约束

- **文件:行号**：`browser/WebViewBrowserController.kt:431, 797-852, 990, 1209, 1523-1537`；`browser/PreviewCache.kt:35, 50-59, 77-84`。
- **问题**：保存、历史、最近关闭、离线转换、抓帧各自新建 scope；Activity 销毁不能统一取消，连续保存可乱序，多个位图/大 HTML 任务可同时占内存。PreviewCache 的独立 ioScope 也没有统一取消/清理边界。
- **修法方向**：控制器/Application 使用共享 SupervisorJob；按用途设 Job、Mutex 或有界调度，保存串行且只保留最新。PreviewCache 提供 close 取消，写入与 trim 的合并见 P2-4。

### P1-11 底栏磨砂三路触发并存，控制器丢尾且 BlurEffect 被反复创建

- **文件:行号**：`ui/BrowserScreen.kt:638-704, 715-725`；`browser/WebViewBrowserController.kt:1219-1245`。
- **问题**：URL/加载状态、固定两次 900ms、scrollY collectLatest 三路都可抓 frost；控制器 in-flight/90ms 直接 return，没有保存最新请求，UI 的停滚补抓也可能被吞。GPU 化已去除 frost 主线程 boxBlur，但 `BlurEffect` 在 graphicsLayer 内构造，layer 更新时会重复创建效果对象。
- **修法方向**：合并为一个事件采集器，离散事件和滚动事件统一去重；控制器单 flight + trailing latest，携带 tab/bounds/scroll 版本。BlurEffect 在组合中 remember 后复用，固定两次延迟改为真实加载/停滚事件。

## P2

### P2-1 转场仍有确定死状态/恒空参数；fullShot、activeShot、shotSeq 则应保留

- **文件:行号**：`ui/BrowserScreen.kt:186, 200-207, 893-908, 1160-1199`；`ui/TabSwitcherOverlay.kt:124-151, 161-166, 321-370, 725, 833`。
- **问题**：`tabsMounted`、`showWebShot` 只写不读；`tabsThumb` 没有赋值来源，仅以 null 传给 `thumb`；`lockedIndex` 只赋值不读取。它们是旧机制残留，会增加重组状态和维护负担。相反，`fullShot` 用于飞行图和 activeShot，`activeShot` 用于当前卡片，`shotSeq` 用于拒绝过期回调，`tabsFullShotTabId` 用于归属校验，均有实际用途。
- **修法方向**：删除上述四个死状态和 Overlay 的 `thumb` 参数/fallback；保留并简化仍有效的 fullShot 链，避免按名称误删造成视觉回归。

### P2-2 无调用方法、无用状态和重复实现可一次清理

- **文件:行号**：`browser/BrowserController.kt:29-43`、`browser/WebViewBrowserController.kt:1406-1420`、`browser/PreviewCache.kt:62, 87`、`ui/BrowserScreen.kt:224-245, 334-335`、`ui/glass/GlassModifier.kt:46-54`。
- **问题**：`refreshPreview()` 和私有 `scaleDown()` 无调用；`PreviewCache.get/size` 无调用；`backToBrowser()`、`lastScreen`、`secondaryState` 没有有效读取；通用 `glassSurface()` 无调用，HomeScreen 另有一份同名私有实现。`TabWebView.kt:117-123` 还重复设置 cacheMode。
- **修法方向**：删除无调用 API 和状态，收敛到一套实现；清理不是性能收益的主要来源，应排在 P0/P1 后，避免为删代码改变行为。

### P2-3 阅读模式重复在主线程读取 90KB 资产并构建大字符串

- **文件:行号**：`browser/WebViewBrowserController.kt:762-781, 1145-1149`；`reader/ReaderExtractor.kt:188-195, 239-249`。
- **问题**：每次打开阅读模式都重新读取 Readability.js、生成大段注入脚本；JS 回主线程后又同步解析 JSON、拼接整页 HTML。大文章/多页合并时会增加主线程分配。
- **修法方向**：缓存资产和静态脚本骨架；JSON/HTML 处理放 Default，只把最终结果切回 Main。不要每次重新读取相同资产。

### P2-4 首页预览复用和磁盘缓存仍制造不必要的状态/IO 次数

- **文件:行号**：`browser/WebViewBrowserController.kt:166-171, 1422-1445`；`browser/PreviewCache.kt:50-59, 65-75, 95-99`。
- **问题**：`setBlankPreviews()` 对每个空白标签单独 updateTab，造成 N 次全局状态发射；磁盘回填逐张更新也会触发连续重组。每次 WebP 写入都全目录 list+sort，clear/remove 与在途写任务没有统一先后。
- **修法方向**：一次 update 批量更新全部目标；磁盘结果汇总后发布。写入按 tab 去重，trim 延迟合并，清理与写任务串行。

### P2-5 启动仍有可推迟工作和重复初始化风险

- **文件:行号**：`di/ServiceLocator.kt:101-116`；`MainActivity.kt:55-57, 77-86, 105-113`；`browser/WebViewPool.kt:27-46`。
- **问题**：`updateRepository` 虽声称 lazy，仍在 Application.init 强制创建，随后首组合也立即读取；深链已建真实 WebView 后，300ms 预热仍可再建一个空槽。广告 ensureLoaded 每个 Activity 实例都能启动，loaded 的检查不是单飞。
- **修法方向**：更新仓库只在设置页首次访问时创建；已有视图或已释放时不预热。广告规则用 Application scope + Mutex 保证一次加载。

### P2-6 高频 Room Flow 查询缺少过滤/排序索引，导入也缺少单事务

- **文件:行号**：`data/entity/HistoryEntity.kt:7-12`、`data/dao/HistoryDao.kt:16-17`、`data/entity/DownloadEntity.kt:10-20`、`data/dao/DownloadDao.kt:26-30`、`data/dao/BookmarkDao.kt:20-24`、`data/repo/BookmarkRepository.kt:57-61`。
- **问题**：历史按 deleted + lastVisitedAt 查询，实体没有对应索引；每次历史写入触发首页/历史页重查，数据增长后会扫描排序。下载和书签观察查询也主要按非索引列过滤/排序。
- **修法方向**：依据实际行数和查询计划补 deleted+排序列复合索引并做 Room 迁移；书签导入用 DAO 事务批量写，避免逐文件夹操作。

### P2-7 列表和绘制中有可记忆的重复计算/分配

- **文件:行号**：`ui/screens/BookmarksScreen.kt:61-75, 117-123`；`ui/TabSwitcherOverlay.kt:116-122, 556-564`；`ui/design/AllegroComponents.kt:97-113`；`ui/BrowserScreen.kt:595-607, 771-808`。
- **问题**：书签每次重组都过滤全量列表，行内又线性查 folder，可能形成 B×F；标签排序随状态更新重复执行，SITE 还重复 URI 解析。顶栏每次 draw 创建渐变 Brush；底栏无限 shimmer 不随加载停止，进度可见时反复创建 Path/PathMeasure。
- **修法方向**：过滤和 folder map、标签排序用 remember 按输入缓存；Brush 在组合中记忆。流光只在加载时启动，按尺寸缓存路径。

### P2-8 静态 JS 模块与页面 host 有小幅热路径重复工作

- **文件:行号**：`js/JsRegistry.kt:14-17`；`browser/WebViewBrowserController.kt:726-743`。
- **问题**：每次注入都重新 filter+sort 固定模块；每个子资源请求都重新从 activeTab.url 计算 pageHost，并做白名单读取。相比 WebView.draw/脚本文件 IO 收益较小，但属于高频路径。
- **修法方向**：注册时缓存各 InjectAt 的有序模块；仅在活动 URL 变化时更新 pageHost 缓存，保持后台标签判定语义不变。

### P2-9 低频设置/站点操作仍有同步系统 IO 或锁等待

- **文件:行号**：`util/LogExporter.kt:19-67`、`ui/screens/SettingsScreen.kt:469-510`；`browser/WebViewBrowserController.kt:948-967`；`MainActivity.kt:122-127`、`adblock/AdBlockRepository.kt:229-239`。
- **问题**：日志复制、保存、清空由点击回调同步执行文件/MediaStore IO；清除站点数据在主线程同步 getCookie/setCookie/flush/WebStorage；onPause 直接调用带 `@Synchronized` 的统计 flush，可能等待 WebView 工作线程持有同一把锁。
- **修法方向**：这些低频操作统一改 suspend 并放 IO，主线程只提示结果；统计 flush 使用单 writer/后台调度，生命周期回调只做非阻塞标记。

## 推荐实施顺序

1. **先做 P0 三项**：活动 WebView.draw、下载 latch、用户脚本缓存/异步化，直接消除长阻塞。
2. **再统一抓帧与状态模型**：sheet 后台化、抓帧 Job 化、拆分 BrowserScreen 状态订阅，解决持续卡顿和重组。
3. **随后处理持久化与文件 API**：保存去重、导入导出/离线页 IO 下移、结构化协程。
4. **最后清理转场层与死代码**：减少 GPU 层后，再做无调用 API、死状态和微分配清理；每项用帧时间、内存和回归测试确认，不把删行数当性能指标。

**总体评价：新单次 PixelCopy 和 GPU frost 已消除一部分旧热点，但性能瓶颈尚未闭环；当前仍有三个明确主线程长阻塞源，以及 sheet 主线程模糊、粗粒度重组和无界任务/状态。先处理这些高收益项，收益会明显大于继续微调动画参数。**
