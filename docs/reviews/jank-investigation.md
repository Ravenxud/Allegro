# Allegro 卡顿与底栏磨砂只读排查

## 结论先行

1. **极端长帧的首要代码级嫌疑是 `captureFullForTransition()`：在主线程把全尺寸 WebView 同步 `draw()` 到软件 Bitmap。** 它发生在标签动画开始阶段，选中无预览标签的退出路径还可能再次执行；重页面、渲染进程/GPU 背压或内存分配压力下，这一调用可一直占住主线程。
2. 打开面板并非“一次异步抓帧”：普通网页路径是 **2 次整窗 PixelCopy + 1 次主线程全屏 WebView.draw**，首页路径是 **3 次整窗 PixelCopy**；PixelCopy 成功后的缩放/三轮模糊也全部在主线程执行。与此同时还可能补抓最多 3 张预览。
3. **持续卡顿的重要来源是“隐藏面板也抓整窗”**：`onPageFinished()` 和 `selectTab()` 都没有按 App 菜单可见性门控 `captureForSheet()`，成功回调随后在主线程模糊。日志中的 `sheet-capture` 只在这一条路径记录，因此 66 次代表 66 次该抓图的回调收尾（含返回 null 的失败项），还不包含 stub/thumb/frost。
4. 标签转场进度本身大多只在 `graphicsLayer` / `drawBehind` 中读取，**没有发现它驱动整页每帧重组**；持续 GPU 成本主要来自全屏 stub、网格父层、每张卡片、双层飞行快照及动态圆角裁剪同时绘制。另有 `chromeAlpha` 被放进 `LaunchedEffect` key，导致底栏在 chrome 动画期间逐帧重组并反复请求抓帧。
5. **底栏磨砂不实时的直接原因不是刷新率太低，而是滚动事件根本没接到底栏。** 普通网页滚动时 `onContentScrolled()` 因 `sheetVisible=false` 立即返回；底栏只响应 URL、标签、加载状态、chrome 可见性等事件，且 throttle 会直接丢掉触发，没有“最后一次补抓”。

> 证据边界：本次仅静态只读排查。5948/739/8223ms 与主线程阻塞特征吻合，但当前 `PerfTrace` 记录的是两次 Choreographer 回调的间隔，不是某段函数的耗时，后台无 VSync、进程调度也可能计入。因此下文区分“确定的阻塞调用”和“放大因素”；极端长帧的最终定量仍需 Perfetto/方法耗时佐证。

## 一、极端长帧与打开面板卡顿

### 1.1 全分辨率 WebView.draw 是最明确的主线程同步阻塞点

- **文件:行号**：`browser/WebViewBrowserController.kt:159-175`；调用点：`ui/BrowserScreen.kt:372-391, 1141-1149`。
- **根因**：`captureFullForTransition()` 按 WebView 实际宽高分配 ARGB Bitmap，并直接执行 `view.draw(Canvas(bmp))`。该 Canvas 由 Bitmap 支持，不是正常硬件加速窗口的异步显示链路；WebView 内容仍必须在主线程完整绘制并等待结果。`LaunchedEffect(showTabs)` 也运行在主线程，所以动画目标刚变为 true，就会在首帧前后同步做这项工作。
- **额外路径**：`onSelect` 先切标签；若目标没有 `preview`，又在关闭转场起点同步调用一次 `captureFullForTransition()`。重页面或刚恢复的 WebView 都可能在这里卡住退出动画。
- **修法方向**：不要在转场主线程做任何 WebView.draw。用**一次异步 PixelCopy 的清晰源图**同时派生 fullShot、thumb 和 stub；图未就绪时使用现有缩略图/淡入兜底，不用同步全屏抓取补洞。退出时优先使用目标卡片已有预览，禁止为了补预览在动画起点再抓新 WebView。

### 1.2 一次打开产生 2～3 个整窗请求，主线程后处理与内存分配叠加

- **文件:行号**：`ui/BrowserScreen.kt:865-882, 372-391`；`browser/WebViewBrowserController.kt:1192-1212, 1244-1290, 1355-1409`。
- **实际链路**：
  - 非低内存设备点击标签按钮，先同时调用 `captureStub()` 和 `captureThumb()`，两者都分配一张整窗 ARGB Bitmap 并各自请求 PixelCopy。
  - `captureStub()` 回调在主线程做三轮 box blur，完成后才把 `showTabs=true`；普通网页随后在 `LaunchedEffect` 再做第 1.1 条的同步 WebView.draw。
  - 首页进入 `LaunchedEffect` 后又调用一次 `captureThumb()` 作为 `tabsFullShot`，所以总计三次整窗 PixelCopy、一次模糊和两次缩放。
- **为什么卡**：PixelCopy 本身没有在这里被 `runBlocking`/锁等待，但整窗 Bitmap 分配在主线程，回调固定投递主 Handler；模糊、缩放与后续动画共享主线程。多张全屏位图同时存活还会增加 GC/内存压力。stub 回调才打开面板，也把异步 GPU 回读延迟直接转化为“点击没反应”。
- **修法方向**：建立单个抓帧协调器，一次请求生成全部所需尺寸；全屏源图只保留一份，缩略图和模糊图按需派生。缩放、像素数组和 box blur 放到有并发上限的后台执行器，主线程只发布最终 `ImageBitmap`。用序号处理过期回调，避免重复点击积累任务。

### 1.3 页面完成和切标签在面板隐藏时也预抓整窗，解释 sheet-capture 66 次

- **文件:行号**：`browser/WebViewBrowserController.kt:221-227, 615-620, 1168-1185`。
- **根因**：`onPageFinished()` 只检查 `_menu.value == null`，不检查 App 菜单是否可见；`selectTab()` 也在确认标签是否变化之前先调用 `captureForSheet()`。`sheetVisible` 明明由 UI 维护，却没有用于这两个预抓入口。后台标签完成加载也可能触发对当前窗口的无关抓图。
- **为什么卡**：每次命中都是整窗 PixelCopy，成功后主线程执行缩放、Bitmap 复制、两个全尺寸 IntArray 分配和六趟像素遍历。`sheet-capture` 在 PixelCopy 成功或失败回调后都会记录，所以 66 次是该抓图链路的回调完成数（含 null 失败项），并非普通诊断计数。
- **修法方向**：面板不可见时只标脏，不抓图；真正打开菜单前再抓一次。页面完成事件仅在“当前活动标签 + 面板可见/即将打开 + 内容已变化”时请求刷新，切标签不要预抓隐藏面板。所有可见抓图也要单 flight 合并。

### 1.4 打开/切换时还可能在主线程连续做多次软件 WebView.draw

- **文件:行号**：`browser/WebViewBrowserController.kt:201-227, 1427-1474`；入口：`ui/BrowserScreen.kt:865-881`。
- **根因**：点击标签按钮先 `refreshPreviews()`，磁盘未命中且有活 WebView 时最多安排 3 次 `capturePreview()`；每次都执行 `view.draw()`。`openTab()` / `selectTab()` 也会对旧活动页再抓一次预览。虽然输出只有 360 宽，WebView.draw 仍是同步主线程调用，不能把它当成廉价缩略。
- **修法方向**：转场开始前只使用已缓存预览；缺图用占位，不与动画抢主线程。只补当前必需的一张，其他预览在动画完全结束、主线程空闲后分批处理；长期仍应统一到异步窗口抓帧，不再通过 WebView.draw 生成预览。

### 1.5 captureForSheet / captureBarFrost 没有显式等待 PixelCopy，但回调仍占主线程

- **文件:行号**：`browser/WebViewBrowserController.kt:1168-1185, 1218-1241, 1259-1290, 1355-1409`。
- **结论**：源码中没有等待 PixelCopy 完成的阻塞锁、`runBlocking` 或 future.get。`showTabs` 的打开效果也没有直接调用这两个函数；打开路径用的是 stub/thumb/fullShot。真正需要区分的是：
  - PixelCopy 请求异步返回；
  - 成功回调固定在主线程；
  - `blurForSheet()` 在主线程同步跑完；
  - `captureForSheet()` 还写 StateFlow 和日志，继续触发重组/锁等待。
- **修法方向**：保留异步 PixelCopy，不把等待引入主线程；把回调中的重计算移走，并给所有入口统一单 flight、取消/过期策略。

### 1.6 DiagLog 是长帧放大器，不是当前最优先的独立根因

- **文件:行号**：`util/DiagLog.kt:45-51, 109-117, 125-135`；与抓帧结合点：`browser/WebViewBrowserController.kt:1180-1183`。
- **根因**：日志 worker 持有同一把 `lock` 做 append 和轮转读写；主线程 `DiagLog.log()` 入队时必须抢这把锁。每次 `sheet-capture` 完成后又在主线程打日志，因此慢存储或轮转会把 worker 的磁盘时间转嫁成主线程锁等待。
- **修法方向**：锁只保护队列，单 writer 在锁外独占文件 IO；轮转不与业务线程共享监视器。抓帧热路径可先合并统计，结束后写一条汇总。
- **判断**：它完全可能制造额外长帧，但不能仅凭 66 次 sheet 日志断定 5～8 秒都来自这里；优先先移除同步 WebView.draw 和主线程模糊。

### 1.7 PreviewCache 没有主线程直接磁盘 IO，但回填会干扰转场

- **文件:行号**：`browser/PreviewCache.kt:49-75, 89-99`；`browser/WebViewBrowserController.kt:1427-1450`。
- **核对结果**：WebP 压缩、文件写入、目录清理均由 `ioScope` 执行；`loadFromDisk()` 通过 `withContext(Dispatchers.IO)` 解码，未发现主线程 read/write。**所以“PreviewCache 磁盘 IO 直接堵住主线程”不成立。**
- **次级问题**：磁盘回填逐张恢复后逐张 `updateTab()`，每次状态更新都会让收集整个 `controller.state` 的 BrowserScreen 重组；回填完成后又可能安排主线程预览抓取。每次写入还独立执行一次 `listFiles + 排序 + trim`，属于 IO 放大，但不是秒级主线程阻塞首因。
- **修法方向**：转场前预加载并批量发布结果，或等转场结束再回填；预览写入去重、trim 合并，避免每次写文件都扫描目录。

## 二、转场期间持续卡顿

### 2.1 同时存在多层全屏/卡片图形层，动态圆角飞行层成本最高

- **文件:行号**：`ui/TabSwitcherOverlay.kt:198-214`（全屏 stub）；`240-274`（网格父层）；`322-371`（双层飞行快照）；`751-768`（每张卡片独立 layer）；`782-843`（卡片圆角与预览）。
- **根因**：
  - stub 已预模糊是正确取舍，但它仍作为全屏纹理做 alpha + scale。
  - 整个 LazyGrid 父容器做 alpha/scale/translation，同时可见卡片又逐张做错峰 alpha/scale/translation，形成嵌套层。
  - 飞行图外层全屏 `graphicsLayer` 开启 `clip=true`，圆角 shape 每帧变化；内层又用一个全屏 `graphicsLayer` 做等比补偿。大图要经过内外两层变换和动态圆角裁剪，GPU 离屏/填充率成本远高于这些矩形插值算术。
  - 活跃卡片和飞行层还同时绘制同一张 fullShot，转场末段存在交叉淡化，不能简单视为只有一张图。
- **修法方向**：优先把飞行快照合并为**单层**变换/裁剪，复用每帧只算一次的矩形和进度；固定圆角或使用更便宜的绘制方式，转场结束后立即移除飞行层。入场只动画网格父层或少量可见卡片之一，避免父子所有层同时缩放。stub 保留预模糊，可去掉无必要 scale，只保留透明度过渡。

### 2.2 tabsProgress 没有导致整页每帧重组，但 chromeAlpha 的 key 会

- **文件:行号**：`ui/BrowserScreen.kt:354-363, 658-675, 692-696, 1134-1140`；`ui/TabSwitcherOverlay.kt:161-179, 264-274, 331-362, 755-768`。
- **核对结果**：`tabsProgress` 通过 `progressProvider` 传入，实际读取位于 `graphicsLayer`、`drawBehind` 或关闭时的 `snapshotFlow`，这部分设计正确，不建议把矩形计算当成主要 CPU 根因。
- **真实重组点**：底栏 `LaunchedEffect(..., chromeAlpha, ...)` 在组合期读取动画 Float。chrome 动画每一帧都会产生新 key，重启 effect 并重组底栏；effect 内又请求 `captureBarFrost()`。虽然控制器有 90ms 节流，这仍形成“逐帧重组 + 周期性 GPU 回读”。
- **修法方向**：effect 只使用稳定 key；用独立 `snapshotFlow` 把 chromeAlpha 转成“可见/不可见”并 `distinctUntilChanged()`，只在阈值穿越时触发抓帧。alpha 本身继续只在 graphicsLayer 读取。

### 2.3 加载进度与预览回填会让大根组合频繁失效，不是动画进度本身的问题

- **文件:行号**：`ui/BrowserScreen.kt:166-168`；`browser/WebViewBrowserController.kt:620-656, 1432-1439`；`ui/TabSwitcherOverlay.kt:556-580`。
- **根因**：BrowserScreen 在最外层收集整个 BrowserState；WebView 的 progress、title、favicon、URL 更新以及每张磁盘预览回填都会替换状态。面板打开时，这些更新与动画并发，网格也收到新 state 并重新组合，站点排序还会重新解析 URL。
- **修法方向**：按 UI 区域拆分状态订阅，底栏单独收集 progress/loading，标签面板只接收稳定 tabs 快照；预览批量更新，排序结果按 `tabs + sort` 记忆。先保证转场期间没有无关状态洪流，再优化微观计算。

### 2.4 底栏流光是额外常驻逐帧工作，虽不是秒级长帧首因

- **文件:行号**：`ui/BrowserScreen.kt:611-624, 755-808`。
- **根因**：`rememberInfiniteTransition` 不随加载状态停止；进度可见时 draw 阶段每帧读取 shimmer，并创建 Path、PathMeasure 和弧段 Path。它会持续制造动画时钟和绘制分配。
- **修法方向**：仅在实际加载且需要显示高光时启动无限动画；按尺寸缓存 Path/PathMeasure，闲置时完全停掉。该项优先级低于抓帧与飞行层。

## 三、底栏磨砂为什么不实时

### 3.1 当前触发点清单：没有网页滚动

- **文件:行号**：`ui/BrowserScreen.kt:655-689`；`browser/TabWebView.kt:92-96`；`browser/WebViewBrowserController.kt:1327-1349`。
- **当前会触发**：
  1. `tab.id`、`tab.url`、`tab.isLoading` 改变；
  2. `overlayActive` 改变，以及 `chromeAlpha` 动画值改变；
  3. 加载开始后固定延迟 900ms 的两次补抓。
- **当前不会触发**：普通网页滚动。TabWebView 原生滚动确实回调到控制器，但 `onContentScrolled()` 第一行在 `sheetVisible=false` 时返回；后续只更新 App 菜单的 sheet 快照，从未调用 `captureBarFrost()`。因此底栏一直拉伸旧 strip，页面下方内容已经变化也不会跟手。
- **根因结论**：这是事件接线缺失，不是把现有 90ms 改成 16ms 就能解决的问题。

### 3.2 现有 throttle 会直接丢最新请求，且首次布局/位置变化没有可靠补抓

- **文件:行号**：`browser/WebViewBrowserController.kt:1215-1241`；`ui/BrowserScreen.kt:607-608, 658-675, 710-712`。
- **根因**：`frostInFlight` 或距上次不足 90ms 时直接 return，不保留回调，也不安排 trailing capture； rapid events 中最后一次、也是最接近当前内容的一次可能恰好被丢弃。首次 effect 运行时 `barBounds` 可能仍为 null，之后 `onGloballyPositioned` 只更新 bounds，但 bounds 不是 effect key，因此不一定补抓；尺寸/位置变化也没有独立刷新语义。
- **修法方向**：节流必须保存“最新请求”并在 in-flight 完成或窗口到期后补一次；用序号丢弃过期结果而不是丢最新意图。把稳定的 bounds 尺寸/位置纳入事件源，首次可用和实际变化时触发。

### 3.3 推荐方案：滚动事件驱动 + 视觉跟手 + 单 flight 节流 + 停滚校正，不轮询

- **涉及位置**：`browser/TabWebView.kt:92-96`；`browser/WebViewBrowserController.kt:1218-1241, 1327-1349`；`ui/BrowserScreen.kt:655-711`。
- **方案方向**：
  1. **接事件**：把当前活动标签的原生 scrollY/滚动结束事件提供给底栏；并保留标签切换、主文档开始/完成、可见性、bounds 变化等离散事件。删除“固定 900ms 两次”的猜测式补抓。
  2. **先跟手**：滚动过程中可先按 scroll delta 平移最近一张 frost，类似现有 sheet 的 `sheetScrollDelta`，避免等待 PixelCopy 才变化；位移超界时用半透明底色过渡。
  3. **再校正**：连续滚动期间最多约 90～120ms 请求一次小 strip，所有请求共用一个 in-flight；只保留最新 scrollY，完成后若已有新位置则继续补最新一帧。停滚约 120～180ms 后必做一次最终校正。
  4. **不重算在主线程**：PixelCopy 保持异步；strip 缩放/模糊放后台，主线程只替换 `frost`。底栏条带可进一步降低采样宽度，避免按全屏 480 宽策略处理所有场景。
  5. **避免过期图**：请求携带 tabId、scrollY、bounds 版本和递增序号；切标签/关闭面板后忽略旧回调。可见性消失时停止请求，不安排常驻循环。
- **预期效果**：视觉上滚动即响应，实际 GPU 回读维持低频且有界；每次内容变化最终以最新一帧收敛，不靠 16ms 轮询或每帧 PixelCopy。

## 建议修复顺序与验证标准

1. **第一刀**：删除转场中的全屏/预览 WebView.draw；一次 PixelCopy 复用源图，缩放和模糊离开主线程。
2. **第二刀**：隐藏 sheet 不抓图，打开标签面板只保留一个抓帧协调器；普通网页打开应从 2 次 PixelCopy + 1 次 draw 降为 1 次异步抓帧，首页从 3 次降为 1 次。
3. **第三刀**：飞行层减为单层，修掉 `chromeAlpha` 作为 effect key；批量处理预览状态。
4. **第四刀**：按 3.3 接通底栏滚动事件和 trailing capture。
5. **验证**：给 fullShot、stub、thumb、sheet、frost 分原因记录“请求数/回调耗时/模糊耗时/丢弃数”，配合 Perfetto 看主线程、RenderThread、WebView 和 GC。面板隐藏时 `sheet-capture` 应为 0；同次打开不应出现多路整窗抓图。
6. **修正指标**：`util/PerfTrace.kt:106-124` 应在生命周期暂停/恢复时重置 `lastFrameAt`，排除后台无 VSync 间隔；同时增加抓帧函数实际耗时，才能确认 5948/8223ms 是否真由主线程执行造成。

**总体判断：本轮不是单一“转场动画太重”，而是同步 WebView 软件绘制、重复整窗抓帧、主线程模糊、隐藏面板预抓和多层 GPU 动画叠加；底栏磨砂则是独立的滚动事件缺失与丢尾问题。先切断主线程抓帧链，再谈动画参数调优。**
