# Allegro 网页滚动 / 加载流畅度研究报告

> 版本基线：0.88.x（`refactor/navdisplay-rewrite`，versionCode 187）
> 方法：**纯静态只读**代码走查（无 adb、无真机、本次未构建）。
> 证据边界：所有耗时都是按 api 语义 + 分配量推算的**量级估算**，不是实测。
> 结论结构：先给每帧/每次加载的链路成本，再给根因排序，最后 5 个可落地优化项。

---

## 0. 结论先行

1. **滚动期间唯一真正进主线程的重活，是底栏磨砂的「周期性 GPU 回读 + 主线程模糊」**：
   滚动时约每 120ms 一次 strip `PixelCopy`，回调在主线程跑 `blurForSheet`。
   单次不致命（1–3ms），但和渲染线程同步、位图分配叠在同一批帧上，表现为「滑起来一顿一顿」。
2. **App 菜单打开时滚动，是全项目最严重的长帧来源**：每 200ms 一次**整窗** `PixelCopy`
   （1080×2400×4 ≈ 10.4MB）+ 主线程 3 次方框模糊（约 15–30ms，低端机 40ms+），
   且停滚 220ms 还会再来一次（`WebViewBrowserController.kt:1309-1333`）。
3. **加载链路的确定性浪费在广告引擎**：`FilterEngine.shouldBlock` 对每条请求**线性扫全部规则**
   （订阅后常见 5k–15k 条），单请求 0.3–1.5ms，100–300 个子资源累计 50–400ms，
   而这些调用串行阻塞在 `shouldInterceptRequest` 上，直接计入首屏时间。
4. **页面内的 JS 注入管线在「手势起点」和「加载完成后 0.5–4s」各制造一次强制重排**：
   `ScrollStateModule` 的 `touchstart` 会 `querySelectorAll` 扫描最多 300 个元素并逐个
   `getComputedStyle`；`TopRoomModule` 用 5 个属性子串选择器全 DOM 扫一遍。
5. **状态洪流**：`onProgressChanged` 每档进度都 `updateTab` → 最外层 `BrowserScreen` 重组
   （底栏 lambda 每帧新建，Scaffold 不 skippable），一次加载 20–80 次、每次 2–5ms；
   底栏流光 `rememberInfiniteTransition` 常驻，空闲时也在每帧走一次 Choreographer。

> **最推荐的一项**见 §4 优化 1（磨砂抓帧后台化 + 单飞 + 采样），单项改动 ≈ 60 行，
> 收益覆盖「所有页面的所有滚动」，且可一行开关回退。

---

## 1. 滚动链路：每帧到底发生了什么

### 1.1 事件路径

```
WebView 内部滚动
  └─ TabWebView.onScrollChanged()            TabWebView.kt:92-96
       └─ callbacks.onContentScrolled()      → 主线程，每帧 1 次
            ├─ _contentScrollY.value = y     WebViewBrowserController.kt:1311
            │    └─ Compose collectLatest    BrowserScreen.kt:684-704
            │         └─ captureBarFrost()   节流 120ms + 单飞 90ms
            │              └─ PixelCopy → blurForSheet(主线程)
            ├─ if (!sheetVisible) return     ← 菜单关着时到此为止
            ├─ _sheetScrollDelta.value = …   面板玻璃「位移跟手」
            ├─ idleCapture.postDelayed(220)  每次事件都 remove + post（每帧分配 Runnable）
            └─ refreshSheetIfVisible()       200ms 节流 → 整窗 PixelCopy + 主线程模糊
```

页面内还有一路 JS 监听（`ScrollStateModule`，DOC_END 注入）：

```
document.addEventListener('scroll', …, true)   ScrollStateModule.kt:92
  └─ report(false) → atTop() 读 scrollTop → 状态没变就 return（不上桥）
```

好消息：**滚动过程中 JS 侧是静默的**（只在「到顶/可下拉」翻转时才过一次桥），
所以滚动卡顿不来自 JS 桥，而来自原生抓帧 + 状态流。

### 1.2 逐项成本（1800×1080 @3x 屏、底栏高约 60dp+导航条 估算）

| 环节 | 触发频率 | 单次成本（推算） | 说明 |
|---|---|---|---|
| `onScrollChanged` → 回调 | 60/s | <0.01ms | 纯转发 |
| `_contentScrollY.value = y` | 60/s | ~0.01ms | StateFlow 值相等则不发射 |
| `collectLatest` 协程取消/重建 | 60/s | 0.02–0.05ms | 每帧一次 Continuation 分配 + 取消 |
| strip `PixelCopy` | ~8/s（120ms） | 2–5ms **渲染线程** | 0.5–1MB 位图分配；强制 GPU 回读同步 |
| `blurForSheet(strip)` | ~8/s | 0.5–1ms **主线程** | 480×~98，6 趟遍历 |
| `frost` 状态提交 → 重组/上传纹理 | ~8/s | 1–2ms | `Image` 换图 + 纹理上传 |
| 菜单打开时整窗 `PixelCopy` | 5/s（200ms） | 3–8ms **渲染线程** | 10.4MB 位图 |
| 菜单打开时 `blurForSheet` 全窗 | 5/s | **15–30ms 主线程** | 480×1067 × 6 趟 ≈ 3M 像素操作 |
| 菜单打开时停滚补抓 | 每次停滚 +220ms | 同上 | 连续滚动时被 remove/post 反复推迟 |

按 60fps 计，一帧预算 16.7ms。底栏路径每次 120ms 抢走 3–8ms（主线程+渲染线程合计），
**大约每 7 帧就有 1 帧预算被吃掉一半**；菜单打开时的 15–30ms 直接突破一帧预算
（必然是 1–2 帧掉帧，且连续滚动时每 200ms 复现一次）。

### 1.3 为什么 `PixelCopy` 比它的 CPU 成本更贵

`PixelCopy.request(window, rect, …)` 抓的是**整个窗口**的合成结果，包含 WebView 的 surface。
每次请求都要渲染线程把当前帧「提交并回读」，等价于一次**管线 flush + GPU 同步**：

- 回读的数据量：strip ≈ 0.9MB、整窗 ≈ 10.4MB（ARGB_8888）。
- 回读会打断正在进行的动画/滚动帧的 GPU 提交节奏 → 表现为**规律性的顿挫**，
  这正是「滑动时每隔一小段时间卡一下」的最合理代码级解释。
- 回调固定在主 Handler（`requestCopy` 的 `Handler(Looper.getMainLooper())`，
  `WebViewBrowserController.kt:1262`），模糊又同步跑在回调里 → 主线程被串起来。

### 1.4 触摸起点那一下

`ScrollStateModule` 在 `touchstart` 上挂了一个 capture 监听（`:95`）：

```js
document.addEventListener('touchstart', function(){
  refreshScroller();   // findScroller(): querySelectorAll + 最多 300 次 getComputedStyle
  report(true);
}, { passive: true, capture: true });
```

`findScroller()`（`:47-64`）先 `document.scrollingElement`，若根元素不可滚就：

1. `document.querySelectorAll('div,main,section,article,ul,body')` —— **先把所有匹配节点收集成 NodeList**
   （`limit = min(all.length, 300)` 只是截断遍历，NodeList 本身仍按全量构建，几千节点页面成本陡增）；
2. 对前 300 个元素逐个 `getComputedStyle(el)` + `el.scrollHeight/clientHeight` + `getBoundingClientRect()`。

`getComputedStyle` + 几何属性读取会**强制同步布局**。在 DOM 大、且此时正好有图片/字体在加载的页面上，
这一次 touchstart 是一次 10–40ms 的渲染进程长任务 —— 用户感受就是「手指按下，页面先僵一下才开始滑」。

### 1.5 滚动时还有哪些常驻开销

- 底栏流光：`rememberInfiniteTransition` 在 `bottomBar` 组合里无条件创建（`BrowserScreen.kt:595-607`），
  只要页面存在就永远在跑 1400ms 循环 → **空闲也在每帧产生一次 Choreographer 回调**，
  而 `drawWithContent` 里每帧读 `shimmer.value`，还会每帧新建 `Path` / `PathMeasure` / 2–3 个弧段 `Path`（`:767-827`）。
  这是「滑动手感发涩」的隐形背景开销：帧预算被动画时钟和分配占掉一部分，留给自己越少越容易掉帧。
- `PullRefreshLayout.onInterceptTouchEvent` 在每个 MOVE 上做 `atTopProvider()` + `canChildScrollUp()`
  （`ui/PullRefreshLayout.kt:95-102, 147-160`），后者对 WebView 调两次 `canScrollVertically`。
  只有 `dy > touchSlop` 才进来，成本可控，但属于「每一帧触摸都多问一次」的项。
- `TabWebView.onTouchEvent` 在 `ACTION_DOWN` 时 `requestFocus()`（`TabWebView.kt:98-103`）：
  一次性，可忽略；但它会在按下时触发 Compose 焦点变化 → 可能带动一次重组。

---

## 2. 加载链路：时间轴与各级成本

```
onPageStarted                        Controller.kt:483-509
 ├ PerfTrace.onFirstPageStarted      仅首个真实页面
 ├ isRedirectLoop()                  HashMap + 队列，<0.05ms
 ├ updateTab(isLoading=true)         → 全屏重组 1 次
 ├ applySiteSettings()               每次导航重设 5 项 WebSettings
 └ jsInjector.inject(DOC_START)      JsInjector.kt:8-20（拼串 + evaluateJavascript）

资源请求 ×N                          TabWebView.kt:210-223
 ├ 主文档：桌面模式下自建代理同步抓取（见 2.4）
 └ 子资源：shouldBlockRequest()      Controller.kt:709-727 → FilterEngine.shouldBlock（线性扫）

onProgressChanged ×20–80             Controller.kt:639-641 → updateTab → 整屏重组

onPageFinished                       Controller.kt:611-637
 ├ updateTab(完整字段)               重组
 ├ inject(DOC_END)：5 个模块          bridge-prelude / page-dark / media-sniffer / top-room / scroll-state
 ├ injectCosmetic()                   选择器 join → 一条大 CSS
 ├ scheduleScrollFallback()           2500ms 后协程（兜底禁下拉）
 ├ pageDark evaluateJavascript
 └ recordHistory()                    IO 协程写 Room
```

### 2.1 广告拦截：唯一的 O(规则数 × 请求数) 热点

`FilterEngine.shouldBlock`（`adblock/FilterEngine.kt:58-69`）对**每条请求遍历全部 `networkRules`**：

```kotlin
for (rule in networkRules) {
    if (!includePathFragments && rule.hostSuffix == null) continue
    if (!rule.matches(host, url)) continue
    ...
}
```

`NetworkRule.matches`（`:16-27`）对纯子串规则做 `url.contains(substring, ignoreCase = true)`。
`FilterSources` 默认开启 EasyList China + CJX's Annoyance，两者下载后与内置 95 行合并解析，
规则规模通常落在 **5k–15k** 区间（内置 `builtin.txt` 只有 95 行，占比很小）。

量级：单条规则匹配 ≈ 30–100ns → **单请求 0.3–1.5ms**；一个内容页 100–300 个子资源
→ **累计 50–400ms CPU**，且这些调用发生在 `shouldInterceptRequest` 上（请求会等待返回），
同时和渲染进程抢 CPU —— 用户感受是「首屏出图慢、加载中滑动也卡」。

附加浪费（同一热路径）：

- `adBlock.isSiteAllowed(pageHost)` 每条请求都 `prefs.getStringSet(...)`（`AdBlockRepository.kt:106-109`），
  SharedPreferences 每次返回**一份拷贝** → 每请求一次 Set 分配 + 一次同步锁；
- `state.value.activeTab` 每次都 `tabs.firstOrNull`（`BrowserState.kt:16-17`）；
- `onRequestChecked` 未命中时立刻返回，这块没问题（`:271-277`）。

### 2.2 JS 注入管线：体积小，但时机不好

`JsInjector.scriptFor` 用 `joinToString` 拼一条脚本（`:8-14`），体积在几 KB 级，字符串拼接成本可忽略。
问题在**注入内容在页面主线程做了什么**：

| 模块 | 时机 | 页面主线程成本（推算） |
|---|---|---|
| `TopRoomModule` | DOC_END | 5 个属性子串选择器全 DOM 扫描 + 每个匹配 `getComputedStyle`/`getBoundingClientRect` → 5–30ms，正好压在首屏绘制上 |
| `MediaSnifferModule` | DOC_END + 1200/4000ms 定时 | 深度 6、每层最多 40 元素的 `for…in` 递归 + `JSON` 大对象（`__NEXT_DATA__`）→ 5–30ms × 2 |
| `ScrollStateModule` | DOC_END + 500/1800/4000ms | 同 §1.4，每次 `refreshScroller()` 都可能强制布局 |
| `PageDarkModule` | DOC_END | 一次 `matchMedia` + 插入 1 个 style，可忽略 |
| `UserScriptModule` | DOC_END | 无脚本时返回空串，零成本 |

`TopRoomModule` 的 `querySelectorAll('header,nav,[class*=header],[class*=topbar],[class*=navbar],[style*=fixed]')`
（`:42-57`）尤其贵：`[class*=…]` 这类属性子串选择器**无法走索引**，等价于对全 DOM 做 4 次字符串搜索。

### 2.3 状态洪流驱动的重组

`BrowserScreen` 在最外层收集整个 `BrowserState`（`BrowserScreen.kt:168-170`），
而控制器每次进度回调都 `_state.update { … tabs.map { … } }`（`WebViewBrowserController.kt:1482-1486`）。
`bottomBar` 是一个捕获 `tab`/`state` 的 lambda，每轮重组都是**新实例** → `Scaffold` 不 skippable
→ 整个底栏（TextField、5 个按钮、进度弧 draw）跟着重组。

一次加载 20–80 次 × 2–5ms = **40–400ms 的主线程时间被摊在加载过程中**，
和「打字/滑动/滚动到底部时正好撞上进度回调」直接相关。

### 2.4 桌面模式：整段文档缓冲，没有渐进渲染

`DesktopProxy.intercept` 在 `shouldInterceptRequest`（主文档）里**同步**执行
`DesktopDocumentFetcher.fetch`（`desktop/DesktopProxy.kt:29-59`），OkHttp 同步 `execute()`，
`body.bytes()` 全量读入（上限 3MB），超时 8s/12s。

后果：

- 页面在**整个 HTML 下载完**之前一个字都不渲染（无渐进解析、无 TTFB 后的首屏）；
- 响应头写死 `Cache-Control: no-store`（`:78`）→ 前进/后退、刷新都不命中缓存；
- 网络抖动时用户看到的是「白屏很久，然后整页突然出现」；
- 冷缓存路径还带 `CookieManager.getCookie` + `flush()`（`:38-53`）。

这是桌面模式特有的加载体验问题，和滚动无关，但确实属于「加载流畅度」。

### 2.5 其它加载期细节

- `ensureLoaded()` 在 `MainActivity.onCreate` 就并发启动（`MainActivity.kt:55-57`），
  解析 1–2MB 规则文本的 CPU 峰值会与首屏加载叠在一起（优先度低，但解释了「冷启动首个页面更慢」）。
- `TabWebView.init()` 里 `setRenderPriority(HIGH)`（`TabWebView.kt:121`）从 API 18 起**已废弃无效**；
  `cacheMode = LOAD_DEFAULT` 写了两遍（`:117,123`）；`safeBrowsingEnabled = true`（`:130`）
  会给首次访问的 URL 增加一次安全浏览查询。都属于死代码/微成本，列在这里是为了别再把它们当优化项。
- `PerfTrace` 的掉帧统计窗口只有启动后 10s（`util/PerfTrace.kt:25`），
  **滚动阶段完全没有打点** —— 这意味着「滚动优化」目前无法用数据验收，见 §5。

---

## 3. 卡顿根因（按影响排序）

| 级别 | 根因 | 位置 | 影响面 |
|---|---|---|---|
| **P0** | 菜单打开时滚动触发整窗 `PixelCopy` + 主线程模糊（10MB / 15–30ms，每 200ms） | `Controller.kt:1309-1333`、`:1164-1182`、`:1339-1393` | 该场景下必然掉帧 |
| **P1** | 滚动期 strip 抓帧：`PixelCopy` 回调与 3 趟模糊都在主线程 | `Controller.kt:1211-1235`、`BrowserScreen.kt:684-704` | 所有页面、所有滚动 |
| **P1** | 广告引擎对每条请求线性扫 5k–15k 条规则 + 每请求读 SharedPreferences | `FilterEngine.kt:58-69`、`AdBlockRepository.kt:106-109` | 首屏时间、加载期 CPU |
| **P1** | `touchstart` 上做全量滚动根扫描（`querySelectorAll` + 300 次 `getComputedStyle`） | `ScrollStateModule.kt:47-64, 95` | 每次开始滑动 |
| **P2** | `TopRoomModule` / `MediaSnifferModule` 在 DOC_END 及其后 1.2s/4s 制造长任务 | `TopRoomModule.kt:42-57`、`MediaSnifferModule.kt:49-71` | 首屏绘制、加载后 4s 内的输入响应 |
| **P2** | 进度回调逐档驱动整屏重组（底栏 lambda 每轮新建） | `Controller.kt:639-641, 1482-1486`、`BrowserScreen.kt:168-170` | 每次加载 |
| **P2** | 底栏流光常驻无限动画 + 每帧 `Path`/`PathMeasure` 分配 | `BrowserScreen.kt:595-607, 767-827` | 全时段（空闲也在烧） |
| **P3** | 桌面模式同步整文档缓冲、`no-store` | `DesktopProxy.kt:29-59, 78` | 仅桌面模式 |
| **P3** | 加载期无滚动打点，无法量化回归 | `util/PerfTrace.kt:25` | 工程侧 |

---

## 4. 优化项

> 每项都给出「改哪几行 / 预期效果 / 风险与回退」。按推荐执行顺序排列。
> 不建议一次全上（项目 AGENTS §0.3：一次只改一件事，改完必须 `assembleDebug`）。

### 优化 1（**最推荐**）底栏磨砂：模糊移出主线程 + 单飞 + 采样

**改哪里**

1. `browser/WebViewBrowserController.kt:1211-1235` `captureBarFrost`：
   回调里**只**把源图交给后台，模糊与回收都在 `Dispatchers.Default`；
   主线程只做最后一步 `onCaptured(scaled)`。
2. `browser/WebViewBrowserController.kt:1238-1269` `requestCopy`：
   增加一个 `executor`/协程参数，或让调用方在回调里 `scope.launch(Dispatchers.Default)` 再
   `withContext(Dispatchers.Main)` 发布 —— 与 `captureForTabSwitcher`（`:1196-1204`）已有的写法保持一致。
3. `ui/BrowserScreen.kt:684-704`：`collectLatest` 换成 `conflate()` + 固定 120ms 节流，
   删掉块尾的 `delay(250)` + 二次抓取（停滚补抓交给一次 `debounce(180)` 的独立 effect）。

**预期效果**

- 滚动时主线程每次少 0.5–1ms（strip）/ 更大页面上更明显；`PixelCopy` 回调不再与模糊同帧叠加；
- 掉帧率下降，且长帧（>50ms）基本消失（因为 strip 路径本来不产生长帧，主要是「规律性顿挫」变轻）；
- 不改变任何视觉：纹理内容、节流间隔、停滚校正都保留。

**风险与回退**

- 位图跨线程生命周期：`blurForSheet` 会 `recycle` 入参（`:1345,1347`），跨线程后必须保证
  「同一张源图只有一个消费者」→ 建议 `captureBarFrost` 内部 `bitmap.copy()` 后再丢给后台，或改成
  「不 recycle 源图、交给 GC」；
- 抓帧结果晚 1 帧发布（≤16ms），肉眼不可辨；
- 回退：加 `private val frostAsync = true`，false 时走原同步路径，一行切换。

### 优化 2 菜单打开时不做实时整窗抓帧

**改哪里**

- `WebViewBrowserController.kt:1309-1324`：删掉 `refreshSheetIfVisible()`（`:1323`）与
  `idleCapture` 的 remove/post 抖动，改成：滚动中**只**更新 `_sheetScrollDelta`；
  用 `uiHandler.removeCallbacks` + 单次 `postDelayed(220)` 做「停滚后抓一张」；
- `WebViewBrowserController.kt:741-746` `onScrollState`：不再调用 `refreshSheetIfVisible()`，
  改为置 `sheetDirty = true`；
- `WebViewBrowserController.kt:1327-1333`：保留函数但只允许「停滚后」调用一次。

**预期效果**

- 消除滚动场景下每 200ms 一次的 10.4MB 分配 + 15–30ms 主线程模糊（P0 直接消失）；
- 玻璃仍然跟手（位移由 `_sheetScrollDelta` 提供，`BrowserScreen.kt:1137` 已经在用）；
- 顺带修掉一个行为 bug：抓图回调里 `_sheetScrollDelta.value = 0` + 重设 `capturedScrollY`
  （`:1174-1175`）会在滚动中反复把位移归零，玻璃会「跳一下」。

**风险与回退**

- 长时间连续滚动时，位移超过抓图边界（`coerceIn(-4000, 4000)`）会露出边缘：
  由底栏/面板的不透明度渐变（0.62→0.96）遮住；必要时在边缘叠一层纯色兜底；
- 回退：恢复 `refreshSheetIfVisible()` 调用即可（函数体保留）。

### 优化 3 广告引擎索引化

**改哪里**

1. `adblock/FilterEngine.kt:58-69` `shouldBlock`：改成分层匹配
   - 先把 `hostSuffix` 规则按「host 的各级后缀」建 `Map<String, List<NetworkRule>>`，
     请求时只取 `host` 及其父域条目（通常 0–3 条）→ **域名类规则从 O(N) 变 O(1)**；
   - 剩下的纯 `substring` 规则再分两层：先按「首字符/长度」分桶，或直接上 Aho–Corasick
     一次扫 URL 命中全部模式 → 子串规则从 O(N×|url|) 降为 O(|url|)；
   - 例外（`@@`）在两类结果里都优先，语义保持不变。
2. `adblock/AdBlockRepository.kt:106-109`：`isSiteAllowed` 用内存缓存
   （`@Volatile private var allowSet: Set<String>`，在 `setSiteAllowed` 里同步更新），不再每请求 `getStringSet`。
3. `WebViewBrowserController.kt:715` 的 `state.value.activeTab` 提到每次导航时缓存一次 pageHost，
   不要每请求都 `firstOrNull`。

**预期效果**

- 单请求 0.3–1.5ms → **<0.05ms**；300 个子资源的页面节省 **50–400ms** 总加载时间；
- 加载期间 CPU 让给渲染进程，顺带改善「加载中滚动」的掉帧；
- 规则语义不变（可用现有解析结果做等价性对比）。

**风险与回退**

- 域名匹配细节（`||host^` 的后缀语义、`pathContains`、例外优先级）容易改错 → 用
  `docs/TESTING.md` 里现有规则样本 + 新增一组「同一批 URL，新旧引擎结果必须一致」的单测守住；
- 回退：保留旧 `shouldBlock` 为 `shouldBlockLegacy`，加开关 `useIndexedEngine` 默认 false 灰度。

### 优化 4 页面内 JS：把「手势起点全量扫描」降级

**改哪里**（`js/modules/ScrollStateModule.kt`）

1. `:47-64` `findScroller()`：先只查 `document.scrollingElement`；不可滚时再查
   `document.body`、`document.querySelector('main,article,[role=main]')` 这些**低成本候选**；
   仍失败才进候选扫描，且用 `document.body.getElementsByTagName('div')` 的实时集合 + 上限 120 元素，
   并**先比较 `scrollHeight/clientHeight` 再做 `getComputedStyle`**（把强制布局次数降一个数量级）；
2. `:95` `touchstart`：只在 `scroller === null` 或「距上次扫描 > 800ms 且页面高度变化 > 8%」时重扫，
   其余情况直接 `report(false)`；
3. `:100-102` 的 `setTimeout(500/1800/4000)` 三次定时扫描：收敛为「load 后一次 + 首次 scroll 时懒扫」，
   去掉 1800/4000 两个。
   （控制器侧 `scheduleScrollFallback()`，`WebViewBrowserController.kt:1492-1502`，已经有 2.5s 兜底禁下拉，
   去掉定时扫描不会让「虚拟滚动页面误开下拉」这个 bug 回归。）

**预期效果**

- 每次触摸起点少 10–40ms 渲染进程长任务 → 滚动「起步不僵」；
- 加载完成后 0.5–4s 的 3 次扫描消失，减少与首屏图片解码争 CPU 的长任务。

**风险与回退**

- 虚拟滚动/transform 位移页面可能重新出现「下拉刷新误判」→ 依赖 2.5s 兜底 + 「首次滚动后再判定」；
- 回退：`JsRegistry.default()`（`:21-31`）换回旧模块类，一行。

### 优化 5 状态洪流合批 + 常驻动画收敛

**改哪里**

1. `WebViewBrowserController.kt:639-641` `onProgressChanged`：只在「整 5%」或距上次 >100ms 时推进状态
   （进度条已有 240ms `Animatable` 平滑，`BrowserScreen.kt:622-637`，跳档不可见）；
2. `BrowserScreen.kt:595-607`：`rememberInfiniteTransition` 仅在 `tab?.isLoading == true` 时创建
   （`if` 外面套一层 `key` 或把 shimmer 抽成只在加载中组合的子 composable）；
3. `BrowserScreen.kt:767-827` 进度弧 draw：`Path` / `PathMeasure` / `stroke` 用 `remember(size, stroke)` 缓存，
   每帧只算 `getSegment`；`arc()` 里的两个临时 `Path` 提到 draw 作用域外复用。

**预期效果**

- 一次加载少 20–80 次整树重组（每次 2–5ms），进度回调不再把底栏打成「每档重画一遍」；
- 空闲时不再有常驻 Choreographer 回调和每帧 Path 分配 → 帧预算留给自己，滚动余量更足，也省电。

**风险与回退**

- 进度条视觉节奏变化 → 已被 240ms tween 吸收；
- 流光静止时不可见（本来也只在进度弧上），无视觉回归；
- 回退：三处都是局部改动，逐条 revert 即可。

### 附：低成本顺手项（不占 5 项名额）

- `TopRoomModule.kt:42-57`：属性子串选择器换成 `document.querySelectorAll('header,nav')` + 只在
  `position:fixed` 且 `top<=24` 时处理，禁止 `[class*=…]` / `[style*=fixed]` 全 DOM 扫；
- `MediaSnifferModule.kt:69-70`：两个 `setTimeout` 改成 `requestIdleCallback`（不支持时回退 2500ms 一次），
  避免和首屏绘制撞车；
- `TabWebView.kt:117-131`：删掉无效的 `setRenderPriority`、重复的 `cacheMode`，
  评估 `safeBrowsingEnabled = false`（点击链接前本来也没有二次确认，收益是首访少一次网络查询）；
- `desktop/DesktopProxy.kt:78`：`Cache-Control: no-store` 改成 `max-age=30`（与内存缓存 TTL 一致），
  让前进/后退能命中 WebView 缓存。

---

## 5. 怎么证明有效（当前完全没有度量）

现状：`PerfTrace` 只在启动后 10 秒挂 Choreographer（`util/PerfTrace.kt:25, 106-126`），
**滚动阶段零打点**，所以任何滚动优化都无法验收，也无法证明回退。

建议最小打点（都在已有 `DiagLog` 上，不引入新依赖）：

1. **滚动帧统计**：`onScrollChanged` 里用 `Choreographer` 在「滚动开始 → 停滚 500ms」窗口内统计
   帧间隔，窗口结束写一行 `perf-scroll frames=… janky=… severe=… worst=…ms`；
2. **抓帧分因计数**：`captureBarFrost` / `captureForSheet` / `capturePreview` 各记
   「请求数 / 丢弃数 / 回调耗时 / 模糊耗时」；
3. **广告拦截耗时**：`shouldBlockRequest` 用 `SystemClock.uptimeMillis()` 打点，
   每 200 次请求汇总一行（避免逐条写日志）；
4. **验收口径**：
   - 底栏磨砂：滚动 5 秒的 `janky` 帧数应下降 ≥ 40%，`severe` 为 0；
   - 菜单打开滚动：`severe` 帧数从「每 200ms 一次」降到 0；
   - 加载：同一 URL 冷启动 `firstPage` 与「拦截总耗时」应同向下降。

> 因为本环境没有 adb（AGENTS §4），建议在改动前先让用户跑一次带打点的包，
> 导出一份 `diag.log` 作为基线，再逐项验证 —— 否则只是「感觉快了」。

---

## 6. 与既有 `jank-investigation.md` 的关系

`docs/reviews/jank-investigation.md` 是 0.87.x 的排查，其中 4 条**已经修复**，不要重复处理：

| 旧结论 | 现状 |
|---|---|
| 转场时主线程全屏 `WebView.draw()` | 已改为一次整窗 PixelCopy 派生（`captureForTabSwitcher`，`:1188-1205`） |
| 面板隐藏也抓整窗 | 已加 `sheetVisible` 门控（`:218,615`） |
| 底栏磨砂不跟滚动 | 已接 `onContentScrolled`（0.87.5），但实现方式引入了本报告 §1.2 的主线程成本 |
| `chromeAlpha` 作为 effect key 导致逐帧重组 | 已改 `snapshotFlow` + `distinctUntilChanged`（`BrowserScreen.kt:643-666`） |

**仍然成立**的旧结论：进度/预览状态洪流导致大根组合失效（→ 本报告优化 5）、
`DiagLog` 锁在主线程上可能放大长帧（抓帧热路径建议合并成汇总行）。

**本报告新增**（旧报告未覆盖）：广告引擎 O(N) 拦截、`touchstart` 强制布局、
DOC_END 注入模块的长任务、桌面模式同步整文档缓冲、底栏流光常驻动画。
