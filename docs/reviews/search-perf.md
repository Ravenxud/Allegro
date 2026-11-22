# 搜索流畅度研究报告（地址栏输入 → 搜索 → 结果页加载）

> 范围：`BrowserScreen.kt`（地址栏输入/submit）、`UrlParser.kt`（输入解析）、
> `WebViewBrowserController.kt`（openTab/load/loadUrl）及其直接依赖
> （WebViewPool / TabWebView / FilterEngine / AdBlockRepository / JsInjector / PerfTrace）。
> 仅静态代码分析，未改任何源码；行号基于当前工作区。

---

## 1. 搜索链路全貌（耗时点逐段拆解）

```
键盘 Go / 粘贴按钮
  → submit()                        BrowserScreen.kt:405
  → UrlParser.toUrl()               UrlParser.kt:10        （纯字符串/正则，<1ms）
  → controller.load(url)            WebViewBrowserController.kt:323
      ├─ _state.update { tabs.map… }（整表拷贝 + 全局状态发射） :329-333
      └─ ensureView(activeId).loadUrl(url)  :334
           └─ pool.get()：池满时同步 saveState/destroy 旧 WebView（主线程） WebViewPool.kt:63-72
  → WebView 导航
      ├─ shouldInterceptRequest（每条子资源）   TabWebView.kt:210
      │    └─ shouldBlockRequest → FilterEngine.shouldBlock 线性扫全规则 :709-727
      │         └─ onRequestChecked → _blocked.value 发射（每请求一次） AdBlockRepository.kt:271-277
      ├─ onPageStarted              :483
      │    ├─ isRedirectLoop（轻）   :135
      │    ├─ applySiteSettings：无条件写 6 项 WebSettings :516-530
      │    └─ jsInjector DOC_START：每次导航重新拼接整段脚本 JsInjector.kt:8-14
      ├─ onProgressChanged × N 次   :639  ← 每次都 updateTab 整表拷贝 + 状态发射
      └─ onPageFinished             :611
           ├─ DOC_END 注入 + cosmetic 选择器注入 :629-630
           └─ recordHistory（IO 线程，已异步） :1512-1520
  → 期间 UI 侧伴随：
      ├─ 底栏进度环每帧重建 Path + PathMeasure   BrowserScreen.kt:771-827
      ├─ 磨砂底图 PixelCopy + 主线程 boxBlur    BrowserScreen.kt:643-680 / 控制器 :1211-1350
      └─ 每次状态/计数发射 → BrowserScreen 外层函数整体重组
```

### 逐段评估

| 阶段 | 位置 | 耗时性质 | 严重度 |
|---|---|---|---|
| 输入解析 | UrlParser.kt:10-28 | 正则预编译、URLEncoder 小串，可忽略 | 无 |
| submit → loadUrl | 控制器 :323-335 | 整表 `tabs.map` 拷贝 + 一次状态发射；通常 <2ms | 低 |
| WebView 冷路径 | WebViewPool.kt:60-80 | 首次搜索若池满，主线程 `saveState+destroy` 旧实例（数十 ms 级）；启动已 prewarm（MainActivity.kt:108-111），首个搜索页一般吃到预热 | 中（多标签场景） |
| 每请求广告过滤 | FilterEngine.kt:58-69 | **O(规则数) 线性扫描**，`ignoreCase contains/endsWith`；EasyList 子集数千条时，结果页几十上百个资源每个都全量扫，在 WebView 网络线程排队 → 资源就绪变慢 | **高** |
| 每请求状态发射 | AdBlockRepository.kt:271-277 | `_blocked.value = value` 每请求一次 → `blockedCount`（BrowserScreen.kt:354）所在的外层重组域**每次发射整体重组** | **高** |
| 进度回调 | 控制器 :639-641 | 一次加载约 10-30 次 `onProgressChanged`，每次都整表 map + 新 BrowserState → 全屏重组一轮 | **高** |
| onPageStarted | 控制器 :506-508 | `applySiteSettings` 每次导航无条件写 6 项 WebSettings（含 userAgentString）；WebSettings 写入会同步到内核，部分机型触发额外 relayout | 中 |
| JS 注入 | JsInjector.kt:8-14 | DOC_START/DOC_END 各拼接一次整段脚本字符串（joinToString + 各模块 js(context)），主线程 | 低-中 |
| 历史落盘 | 控制器 :1512-1520 | 已在 IO 协程，无问题 | 无 |
| 进度环绘制 | BrowserScreen.kt:778-792 | **每帧** `new Path + PathMeasure.setPath`，且 shimmer 无限动画在加载期强制逐帧重绘 | 中（低端机加载期掉帧） |
| 磨砂抓帧 | BrowserScreen.kt:643-704 + 控制器 :1211-1350 | `tab.url/isLoading` 变化即重启 effect 抓帧；PixelCopy 回调在**主线程**做 480 宽缩放 + 3 遍 boxBlur（约 3-8ms/次）；一次搜索加载触发 2-4 次 | 中 |

### 耗时结论（搜索链路）

1. **纯链路本体（解析→loadUrl）是快的**，UrlParser 与 load() 合计 <2ms，不是瓶颈。
2. **慢在"结果页加载期间的 UI/内核争用"**：进度回调 × 每请求计数发射造成
   BrowserScreen 外层（168-560 行那段 setup 体）在一次加载中重组 **几十到上百次**；
   同时主线程还要跑进度环逐帧路径重建和磨砂 boxBlur。
3. **每请求线性扫规则**拖慢资源就绪（网络线程被过滤器占住），结果页"白屏等资源"时间变长。

## 2. 输入响应卡顿点

- **onValueChange 本身很轻**（BrowserScreen.kt:831，`field = it` 只重组 TextField 子树）。
  卡顿不在"打一个字的成本"，而在**打字与加载期状态风暴的争用**：
  - `val state by controller.state.collectAsState()`（:168）与
    `val blockedCount by adBlock.blocked.collectAsState()`（:354）都在外层声明并读取，
    任何进度 tick / 广告计数变化都让整段外层函数重跑（remember 缓存虽在，但 400 行 setup 体仍逐次求值），
    打字帧就排在这些重组后面。
- **进度环 drawWithContent**（:771-827）：加载中每帧重建 Path/PathMeasure + shimmer 逐帧重绘，
  正好发生在"输入→搜索→加载"的时间窗内。
- **field 同步回写**（:397-403）：加载中 URL 每变一次（重定向链）就回写一次 TextFieldValue → 一次额外重组。
- **IME 动画期**：`imeVisible`（:609-610）与 `imePadding`（:736）在键盘弹收期间参与组合，
  叠加上面的重组风暴时首字/出字延迟可感知。
- **首个搜索页的 WebView 触达**：`load()` 里 `ensureView` 若触发池淘汰
  （WebViewPool.kt:63-72），saveState/destroy 在主线程同步执行，表现为"按了 Go 顿一下才转进度"。

## 3. 优化项（按收益排序）

### ① 状态粒度治理：进度节流 + 广告计数聚合 + collectAsState 下沉 【最推荐】

- **改哪里**：
  - `WebViewBrowserController.kt:639-641` `onProgressChanged`：量化/节流——
    只有 `progress` 相对上次变化 ≥5 或距上次更新 ≥100ms 才 `updateTab`；
    `onUrlChanged`/`onTitleChanged`（:643-653）同理加 `distinctUntilChanged` 式短路。
  - `AdBlockRepository.kt:271-277` `onRequestChecked`：本地计数累加，
    每 ≥250ms（或每 20 次）才写一次 `_blocked.value`。
  - `BrowserScreen.kt:354`（以及 :168 若可行）：把 `blockedCount` 的 collectAsState
    移进真正显示它的菜单/统计子 composable，让发射只重组那一小块。
- **预期效果**：结果页加载期全屏重组从预估 50-150 次降到 ≤15 次；
  打字、进度动画、加载后滚动的掉帧显著减少（这是唯一同时改善"输入响应"和"结果页流畅"的项）。
- **风险 / 回退**：进度环步进略粗（视觉几乎无感）；广告计数显示最多滞后 250ms。
  三处改动互相独立，任一异常单独回退即可（都是删节流/恢复原发射）。

### ② 进度环路径缓存 + shimmer 仅加载时运行

- **改哪里**：`BrowserScreen.kt:778-792`——把 `Path`/`PathMeasure` 提到
  `remember(size)`（或 rememberCoroutineScope 外的 remember），只在胶囊尺寸或 `progress`
  变化时重建；`BrowserScreen.kt:595-607` shimmer 改为 `tab?.isLoading == true` 才启动
  （或 idle 时把动画时长停掉）。
- **预期效果**：加载期每帧省掉一次 Path 构建 + PathMeasure.setPath（低端机约 0.3-0.8ms/帧），
  加载期掉帧减少；静置时彻底零动画开销。
- **风险 / 回退**：胶囊展开/收起时需按新尺寸重建（key 带 size 即可）；
  个别机型 PathMeasure 复用要注意 `setPath` 后重置。回退就是把两段搬回原处。

### ③ 广告过滤规则索引化（host 哈希 + 子串规则分桶）

- **改哪里**：`FilterEngine.kt:58-69` `shouldBlock` 及 `parse`（:109-178）：
  解析时把 `hostSuffix` 规则按域名建 `Map<host, List<NetworkRule>>`，
  匹配时沿 host 的父域链查表；纯 `substring` 规则按首字符/长度分桶或改 Aho-Corasick；
  exception 优先语义保持不变。
- **预期效果**：每请求从 O(N) 全扫（数千条 ignoreCase contains）降到近 O(1)~O(父域数)，
  shouldInterceptRequest 所在网络线程耗时下降一个数量级，结果页几十个资源的排队等待明显缩短。
- **风险 / 回退**：命中顺序/例外语义是安全关键——必须让 `FilterEngineTest` 全绿再合入；
  保留旧线性实现为开关可一键回退。

### ④ 磨砂抓帧：blur 离开主线程 + 加载期合并抓取

- **改哪里**：`WebViewBrowserController.kt:1230-1234`——PixelCopy 回调里 `blurForSheet`
  改为拷贝像素后丢到后台线程（或直接用 RenderEffect 模糊）；
  `BrowserScreen.kt:643-680`：加载期间把 url/isLoading 触发的抓帧合并
  （如只在 progress≥50 与 finish 各抓一次），`repeat(2)` 补抓保留。
- **预期效果**：加载期主线程少 2-4 次约 3-8ms 的缩放+3 遍 boxBlur，
  搜索加载时的输入/动画帧更稳。
- **风险 / 回退**：磨砂底图短暂滞后一张（本来就是低频抓，观感影响小）；
  后台 blur 需注意 Bitmap 线程安全（blurForSheet 内本就拷贝新图，天然可搬）。
  回退即恢复主线程同步 blur。

### ⑤ applySiteSettings 按需 diff 写入

- **改哪里**：`WebViewBrowserController.kt:516-530`——为每台 TabWebView 缓存上次写入的
  6 项设置（js/images/UA/wideViewport/overviewMode/autoLoadImages），仅值变化时才写
  `view.settings`，特别是 `userAgentString` 每次导航无条件 set 可避免。
- **预期效果**：每次导航省一轮 WebSettings 同步开销；规避部分机型 settings 写入
  引发的内核 relayout，结果页首屏更早出内容。
- **风险 / 回退**：WebView.settings 本身是全局单例、跨 tab 共享——缓存要挂在
  "当前 view 当前值"而不是全局；改错会出现站点设置串台，需按 tab 记录并测
  `SiteSettingsTest` 场景。回退简单（删 diff 判断）。

## 4. 附：现有打点的缺口

`PerfTrace` 只测"启动后首个页面"（PerfTrace.kt:143-171），**搜索链路没有专用打点**。
建议随优化①顺手加一条：`submit()` 时 `DiagLog.log("search-submit", url)`，
`onPageStarted/onPageFinished` 里已有 page-start/page-finish 可对齐，
即可从用户导出的 diag.log 直接读出"按 Go → 结果页开始/完成"的真实耗时，验证以上优化。
（DiagLog 写入已异步，DiagLog.kt:45-52，可放心在主线程调用。）

---

*报告生成：静态代码分析；未运行构建、未改源码。*
