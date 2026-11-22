# Luna 深度逆向分析（面向 Allegro 的可借鉴清单）

> 样本：`/root/workspace/luna-re`（`luna.apk` + jadx 反编译源码 `src/sources`，15,180 个 Java 文件）
> 业务包 `com.mt.luna`，框架/三方库在 `androidx.*`、`coil3.*`、`defpackage.*`
> 分析方式：只读源码与 APK 资源（`unpacked/`：assets、META-INF 版本文件、`lib/` 原生库）
> 日期：2026-11-22

## 0. 先读这一段：证据的边界

Luna 用 R8 全量混淆，**没有 mapping.txt**：

- 只有 **140 个类保留了 `com.mt.luna.*` 包名**（Activity、`view/TabWebView`、`js/*`、`reading/*`、Room 库、Worker）；
- 其余业务代码（含全部 Compose UI、玻璃材质引擎、广告拦截管线）被压缩进 `defpackage.*`，类名/方法名不可读；
- 但 **字符串常量、`android.*` / `androidx.*` 的公开 API 符号、数值字面量都完好**，所以下面的结论分两类：
  - **实锤**：能贴出反编译片段与行号（数值、调用顺序、控制流）；
  - **解读**：由类型形状 + 调用点推断“这是干什么用的”，已标注。
- 之前 `docs/LUNA_STUDY.md` 里几处文件引用（`ule.java:602` 的进度回调、`captureStub/blurForSheet` 的命名）在本轮核对中**对不上**：进度回调实际在 `wwe.java:767`，抓图管线没有可读函数名。本文以逐行核对为准，旧结论不冲突的部分保留。

---

## 1. 组件库与架构

### 1.1 依赖清单（来自 `unpacked/META-INF/*.version` 与 `lib/`）

| 领域 | 库 / 版本 | 备注 |
|---|---|---|
| UI | Compose **1.13.0**（ui / foundation / animation / runtime / runtime-saveable）、material3-window-size-class 1.5.0、activity-compose 1.13.0 | 全是稳定通道，无 BOM 痕迹（版本号逐个写在 META-INF） |
| 生命周期 | lifecycle **2.11.0**（含 `runtime-compose`、`viewmodel-compose`）、savedstate 1.5.0、navigationevent 1.2.0 | `lifecycle-viewmodel-compose` 说明 Compose 侧用 `viewModel()` 取 VM |
| DI | **Hilt / Dagger 2.60.1**（`hilt-core`、`hilt-android`、`dagger`、`dagger-lint-aar`） | 生成类齐全：`Hilt_BrowserActivity`、`Hilt_SettingsActivity`… 共 15+ 个 |
| WebView | **androidx.webkit 1.17.0** | `ProcessGlobalConfig`、`WebViewFeature` 特性门控 |
| 数据 | Room **2.7.0** + **Room3 3.0.3**（过渡期双版本共存）、sqlite 2.7.1、**SQLCipher**（`libsqlcipher.so`）、**MMKV**（`libmmkv.so`） | 8+ 个数据库 + 每域名一份 MMKV |
| 后台 | WorkManager **2.12.0**、startup-runtime 1.2.0、**profileinstaller 1.4.1** | 见 1.4 的 Worker 清单 |
| 网络/序列化 | kotlinx-coroutines 1.11.0、kotlinx-serialization（大量 `$$serializer`）、**Ktor**（`META-INF/native-image/io.ktor/ktor-network`）、**jsoup** | Public Suffix List 打成 `assets/…/publicsuffixes.gz` |
| 图片 | **Coil 3**（`coil3.target.ImageViewTarget`、`R.id.coil3_request_manager`） | 见 2.5 |
| 其它重资产 | PDFBox（tom_roush）、zxing-cpp（`libzxingcpp_android.so`）、Bugly（`libBugly_Native.so`）、proot（`libproot_*.so`、`libpty_bridge.so`）、LaTeX FFI（`libratex_ffi.so`） | 说明 Luna 已经不只是浏览器：内置 AI agent、Linux 容器、排版引擎 |
| 广告拦截 | **Rust 引擎** `libLunaAdblock.so`（`com.mt.luna.adblock.rust.AdblockEngine`）+ `assets/adblock/*.json` | 见 2.6 |
| 阅读模式 | `assets/readability`、`assets/reader`（Readability.js 派生物）+ `js/Reader*.java` | 双层：JS 抽取 + Kotlin 合并 |

### 1.2 模块划分（包名即模块边界）

```
com.mt.luna
├── activity/    15+ 个 Activity（Browser/Library/Settings/Player/CodeEditor/Downloads/OfflinePages/…）
├── browser/     tabgroups/TabGroup（会话分组）
├── tabs/        db/TabsDatabase（标签持久化）
├── view/        TabWebView、PullToRefreshLayout（View 体系，不是 Compose）
├── js/          18 个 JS 注入包（PageTint、TextReflow、NestedScrollDetect、Cosmetic…）
├── reading/     ReaderStyle/Theme/Palette/Extractor/PageMerger/ArticleCache（阅读模式）
├── adblock/     rust/AdblockEngine + 订阅/统计
├── autofill/    凭据、信用卡、地址（含 `autofill.vault` KeyStore 别名）
├── agent/       AI 会话、工具、任务（TaskRunService、AgentDatabase）
├── translation/ 页面翻译 + 缓存库 + 清理 Worker
├── userscript/  用户脚本引擎 + 更新 Worker
├── download/    DownloadJobService/ForegroundService/HLS→MP4 Worker
├── webdavsync/  同步 Worker
├── historysync/ savedsites/ search/ readaloud/ tabswitcher/ player/ scan/
└── maintenance/ 订阅表更新 Worker
```

### 1.3 架构模式（与我们对比）

| 维度 | Luna | Allegro 现状 | 评价 |
|---|---|---|---|
| UI 载体 | **混合**：Activity 宿主 + `ComposeView` 嵌入（`v01/m9/bsc` 都 `new ComposeView`），Web 内容仍是 `TabWebView extends WebView` | 单 Activity + `NavDisplay`，全 Compose | Luna 的混合是历史包袱，但**换页成本极低**（新功能 = 新 Activity + Hilt） |
| 依赖注入 | **Hilt**：构造注入 + `@HiltViewModel` + `EntryPoint`（`App.getXxx$app()` 全是 `@InstallIn(SingletonComponent)` 的入口） | 手写 `ServiceLocator` | Luna 可测试性更好，但注解处理器让冷启动多一层类加载；我们 0 反射，启动更轻 |
| 导航 | `NavDisplay`（navigation-compose 新 API）+ `@Serializable` 路由：`SettingsRoute` 是 sealed class，配套 `SettingsRoute$About$$serializer` 等几十个序列化器；`LocalNavTransitionScope` 有明确报错文案（`l68.java:92`） | `NavDisplay` + `SnapshotStateList<NavKey>`，转场在 `BrowserNav.kt` 覆盖 `motion` | 方向一致；Luna 把**转场效果也数据化**了（见 3.6） |
| 状态 | `SnapshotStateList` + `StateFlow`；`BrowserActivity.a0()` 暴露一个 `MutableState<Int>` 给进度条（`wwe.java:778`） | Compose state + VM | 相近 |
| 持久化 | Room 多库分治 + 每域名 MMKV + SQLCipher | Room 单库 v3 + SharedPreferences | Luna 的分库是为了**多账号/多域名隔离**与增量同步 |
| 后台 | WorkManager 十余个常驻 Worker（`BlockListUpdateWorker`、`AppUpdateCheckWorker`、`UserScriptUpdateWorker`、`WebDavSyncWorker`、`HlsToMp4Worker`、`TranslationCacheCleanupWorker`、`TaskRunnerWorker`…） | 少量 | 我们把“订阅更新/缓存清理”做成前台触发，Luna 全交给 WorkManager 约束执行 |

**判断**：Luna 的架构复杂度（Hilt + 15 Activity + 3 个 AI/容器子系统）**不建议照搬**；值得偷的是它把“策略”抽象成数据类的那套习惯（1.4、3.4、3.6）。

### 1.4 启动期初始化顺序（可借鉴的骨架）

`App.onCreate()`（`com/mt/luna/App.java:749-870`）的顺序是刻意排的：

1. **super.onCreate 之前**：清理历史遗留的“按域名 MMKV”垃圾（读 `pending_domain_store_deletions` 清单 → `MMKV.removeStorage`，`App.java:758-848`）。把一次性迁移放在最早期、且**先落盘清单再删**，可重入。
2. `zug.h = getApplicationContext()`、`registerActivityLifecycleCallbacks(this)`、`super.onCreate()`、`plantTimberLogs()`（日志最后装，避免拖慢前两步）。
3. `seedDesktopModeDefault()`：只在 `smallestScreenWidthDp >= 600` 且用户没设过时写默认值（`App.java:406-414`）。
4. `prepareWebView()`：WebView 进程级配置 + provider 预热（见 2.1）。
5. `FairMemoryHandler.initialize()`：起 `HandlerThread("FairMemory")` 并注册内存压力广播（`App.java:859-863`）。

`attachBaseContext()` 里只做 `MMKV.initialize`（`App.java:437`）——**重活一律不在这里**。

---

## 2. 性能优化方式

### 2.1 启动：把 WebView 的初始化搬到首帧之后

`App.prepareWebView()`（`App.java:310-388`）做了三件事，每件都有特性门控与兜底：

```java
// App.java:313-341
aub aubVar = (aub) getWebViewStartupOptimizer$app();
if (aubVar.b.compareAndSet(false, true)) {          // 幂等
  if (wtbVar.a(flg.j)) {                            // WebViewFeature.isFeatureSupported(...)
    ProcessGlobalConfig processGlobalConfig = new ProcessGlobalConfig();
    processGlobalConfig.a = -1;                     // 启动特性位掩码全开
    processGlobalConfig.b(this);
    ProcessGlobalConfig.a(processGlobalConfig);
    ...
    tcf.a.e("WebView startup moved off the UI thread", new Object[0]);
  } else {
    tcf.a.e("Async WebView startup unavailable; the provider loads on the UI thread", ...);
  }
}
// App.java:342-371：用 Executor + 期望 profile 集合把 WebView provider 提前拉起
ms msVar = new ms((ExecutorService) aubVar2.c.getValue());
msVar.A();  msVar.z(A1);  wlg k = msVar.k();
k.a().execute(new zce(k, r2aVar, this, (byte) 9));
```

然后**首帧绘制后**才预热 renderer：

```java
// App.java:416-431
ViewTreeObserver vto = activity.getWindow().getDecorView().getViewTreeObserver();
if (vto.isAlive()) {
  bi0 bi0Var = new bi0(); bi0Var.a = decorView; bi0Var.b = this; bi0Var.c = vto;
  vto.addOnDrawListener(bi0Var);            // 第一帧画完 → 再 warmUpRenderers
}
```

配套：`profileinstaller 1.4.1`、`startup-runtime`（ContentProvider 初始化框架）、`SplashActivity` 单独一个壳。失败路径只记日志不抛（`o8c.b(n)` 取 Throwable → `tcf.a.k(...)`）。

**借鉴点**：预热 WebView 的正确时机不是 `onCreate`，而是**首帧 OnDraw 之后**；`ProcessGlobalConfig` 与 provider 预热都要先 `WebViewFeature.isFeatureSupported` 再调，并把“不可用”当正常分支。

### 2.2 WebView 管理：没有池，靠“严格生命周期 + 拆除顺序 + 进程死亡兜底”

Luna **不做 WebView 复用池**（每 tab 一个 `TabWebView`，随 tab 销毁），但把销毁做成了一套协议：

1. **所有公开入口都有守卫**，销毁后调用只记一次日志：
```java
// TabWebView.java:453-462
public final boolean h(String str) {
  if (!this.iDestroyed) return false;
  if (!this.p) { this.p = true; tcf.a.j(xj3.i("Dropped ", str, " on a destroyed WebView")); }
  return true;
}
```
`loadUrl/loadData/goBack/clearCache/evaluateJavascript…` 全部 `if (h("xxx")) return;` 开头（`TabWebView.java:242-529`）。

2. **拆除顺序是“先断回调，再拆原生”**（`TabWebView.java:315-343`）：
   换空 `WebViewClient/WebChromeClient` → `stopLoading()` → `onPause()` → `clearHistory()` → `setVisibility(GONE)` → `removeAllViews()` → `destroyDrawingCache()` → `destroy()`；同时把所有未完成的 Blob 读回调以 `"WebView destroyed"` 失败收尾，**不让回调悬挂**。

3. **主线程保证**：`f()` 判断当前 Looper，非主线程就 `getMainHandler().post(...)`（`TabWebView.java:307-313`）；`iTearingDown` 防重入。

4. **渲染进程崩溃**（`nxe.java:1357-1398`）：
```java
if (webView != F) { rcfVar.j("onRenderProcessGone: Not our WebView"); return true; }  // 必须 true，否则系统杀进程
dr1Var2.v0 = new dx5(rneVar2.h());          // 记录崩溃现场
rneVar2.l(); rneVar2.q(null);               // 解绑 webview
dr1Var2.D().k(); dr1Var2.z().c(); dr1Var2.G().a(); dr1Var2.A().k();  // 清 4 个子系统
cw0.Q(activity, R.string.message_render_process_crashed);
browserActivity.s0().a0(index, false, false);   // 关掉这个 tab
```
   注意 `return true` 这个细节——返回 false 会让系统把整个 App 判死。

5. **首帧"没画出来"的补救**（`nxe.java:706-715`）：
```java
rcfVar.e("Load finished with no visible commit; forcing recomposition");
webView.onPause(); webView.onResume();
```
   这是 WebView 偶发“加载完成但画面空白”的经验性兜底，触发条件很克制（`!isShown()`、reader 模式、已有 overlay 时不触发）。

### 2.3 加载路径：只在必要时写状态、只在必要时注入 JS

**进度回调（`wwe.java:767-823`）**——之前 `LUNA_STUDY.md` 引的文件号有误，实际实现：

```java
if (dr1Var2.p0 || z) {                                  // z = (i >= 100)
  ((oqd) browserActivity.a0().b).setValue(Integer.valueOf(i));   // 只在“加载中”或“刚完成”写
}
...
if (i > 10 && dr1Var2.x().d) { ...evaluateJavascript(iconJs)... }   // 图标提取只做一次
if (i < 100) { if (z2 && dr1Var2.x().c) { ...tintJs... } }          // 页面取色只做一次
else { ...完成后补采一次... }
```

**完成回调先短路**（`nxe.java:530-557`）：

```java
boolean z = this.x || webView.getProgress() != 100;   // 不是 100% 就当“假完成”
...
if (z2) return;                                       // 直接跳过全部 JS 注入与 reader 检测
```

真正要做的事分批：同步一批（图标/媒体嗅探/元素选择器/`invert page`），**第二批 `postDelayed(..., 3000)`**（`nxe.java:668-677`），避免完成瞬间和首帧抢主线程。

**滚动**：
- 页面滚动条**自己画**，不用系统 overlay：`dispatchDraw` 末尾 `pageScrollbar.b(canvas)`（`TabWebView.java:251-255`）；
- 隐藏/显示有 **500ms 节流**：`j()` 里 `if (uptimeMillis - this.k < 500) return;`（`TabWebView.java:490-500`）；
- 触摸状态机决定何时展示：`dispatchTouchEvent` 把 MotionEvent 归一成 `qu5` 状态，抬起时 `postDelayed(runnable, su5Var.c(...))` 延迟收尾（`TabWebView.java:258-288`）。

**嵌套滚动仲裁**（`PullToRefreshLayout.java:53-59`）：下拉刷新容器通过反射拿到 `SwipeRefreshLayout.mTarget`，再看目标 WebView 的 `isTouchOnNestedScrollable`（由注入的 `NestedScrollDetect` JS 维护）：

```java
public final boolean b() {                 // canChildScrollUp 的覆写
  this.O.invoke(this, null);               // ensureTarget()
  View view = (View) this.P.get(this);     // mTarget
  TabWebView wv = view instanceof TabWebView ? (TabWebView) view : null;
  return (wv != null && wv.isTouchOnNestedScrollable) || super.b();
}
```

即“**页面里有横向/内层可滚动区域时，刷新手势让位**”。

### 2.4 内存：有预算、有截止时间的主线程回收

`com.mt.luna.memory.FairMemoryHandler` 是本轮最值得抄的一块（`App.java:859-990` + `lg5.java`）。

- 触发源：广播（`m63.X(intent)` 解析出压力事件），回调里启动一轮回收；
- **总预算 2750ms**，且每一步都换算成“还能等多久”，上限依次 1800ms → 600ms → 500ms：

```java
// App.java:891-947
long j = uptimeMillis2 + 2750;                       // 总 deadline
long wait = j - SystemClock.uptimeMillis();
if (wait > 1800) wait = 1800;
boolean ok = lg5Var.a(wait, () -> {                  // 投递到主线程并“等它做完”
    vme.R();            // 回收 tab 缩略图/预览
    c.a(); d.b();       // 两个缓存
});
...
long wait2 = (2750 + uptimeMillis2) - SystemClock.uptimeMillis();
if (wait2 > 500) wait2 = 500;
// 再投一次：遍历所有 tab，tabWebView.clearCache(false)
```

```java
// lg5.java:34-47
public final Object a(long j, jx5 jx5Var) {
  if (j > 0) {
    CountDownLatch latch = new CountDownLatch(1); nxb box = new nxb();
    if (g.post(new o1(box, jx5Var, latch, (byte) 19))) {
      if (latch.await(j, TimeUnit.MILLISECONDS)) return box.a;
      tcf.a.j(xj3.f(j, "Gave up waiting ", "ms for the main thread"));   // 超时就放弃
      return null;
    }
  }
  return null;
}
```

配套：`Application.onTrimMemory` 只记录不做事（`App.java:1228-1236`）——**压力处置集中在一处**，不散落在各 cache 的 `onTrimMemory` 里。

### 2.5 图片：Coil 3 单例 + 按可用空间自适应的磁盘缓存

缓存大小不是常量，而是**按剩余空间算**（`ckf.java:100-135`）：

```java
case 23:
  yoa e = kk5.b.e("coil3_disk_cache");                 // 通过 SingletonImageLoader.Factory 提供的目录
  long j = 10485760;                                    // 10MB 下限
  try {
    File file = e.toFile(); file.mkdir();
    StatFs statFs = new StatFs(file.getAbsolutePath());
    j = xk7.k( (long)(0.02d * statFs.getBlockSizeLong() * statFs.getBlockCountLong()),
               10485760L, 262144000L );                // 2% 可用空间，clamp [10MB, 250MB]
  } catch (Exception unused) {}
  ... // 普通的 DiskLruCache：journal/journal.tmp/journal.bkp，LinkedHashMap(0, .75f, true)
```

- Coil 的 request manager 通过 Hilt 提供（`R.id.coil3_request_manager`），UI 里用 `AsyncImage`/`ImageViewTarget`；
- 内存缓存裁剪交给 Coil 自己的 `ComponentCallbacks2`（`u80.java:67-111`：`>=40` 清空、`>=20` 收缩、`>=10` 减半）——**库内建，不用自己写**。

> 注：`grep okhttp3.OkHttpClient` 无命中，OkHttp 在本样本里被 R8 改名或经 Coil 的 network 模块间接使用；能确认的是广告拦截的**请求重写**走的是 App 内的 HTTP 客户端（`gfc.java:228-242` 构造请求 → 执行 → 回填 cookie）。

### 2.6 广告拦截：Rust 引擎在 `shouldInterceptRequest` 里的完整决策树

原生库 `libLunaAdblock.so`，JNI 入口 `AdblockEngine.nativeCreate()`，判据调用统一是
`AdblockEngine.m(handle, url, sourceUrl, type, method, 16)` → 返回 `tc1`（`gfc.java:178-253`）。`tc1` 有四个可用字段：`e`（放行）、`a`（直接拦）、`c`（重定向到 `data:` URL）、`d`（改写到另一 URL）。

拦截顺序（`nxe.java:1482-1617` → `gfc.java:153-259`）：

1. **HTTPS-only 升级**：http 主框架请求命中白名单外 → 直接返回内置错误页，子资源返回空 `text/plain`（`nxe.java:1506-1532`）；
2. **隐私重定向防护**：子资源且 `Referer`/`Origin` 与目标跨站、且主框架时间在 **10 秒**内 → 计数并拦截（`nxe.java:1533-1578`，`privacy_redirect_tracker_drops_`）；
3. **Rust 引擎判定**：命中 → 要么改写（走本地 HTTP 客户端重新取，`gfc.java:223-252`），要么返回 `data:` 重定向资源，要么直接空响应；
4. **CNAME 解伪装**：未命中时查 `assets/adblock/cname.json` 的 host→canonical 映射，用改写后的 authority **再跑一次引擎**（`gfc.java:195-222`），命中就拦；
5. **按请求类型分流**：`e6c.a(uri, headers, isMainFrame)` 生成引擎用的资源类型字符串（`document/script/image/…`）。

订阅是**目录驱动**的（`assets/adblock/catalog.json`，47 行）：EasyList / EasyPrivacy / Adblock Warning Removal / EasyList China / CJX…，字段 `uuid/title/url/langs/defaultEnabled/permissionMask/format`，**全部 `defaultEnabled=false`**（合规友好，由用户显式开启），更新交给 `BlockListUpdateWorker`（WorkManager）。

元素级隐藏另有 `js/Cosmetic.java` / `CosmeticPicker.java`，走独立的 cosmetic bridge（`TabWebView.cosmeticBridge`）。

### 2.7 截图管线：抓之前先"化装"，失败必回收

标签页预览用 `PixelCopy.request(window, rect, bitmap, ...)`（`fx1.java:157-171`），但抓之前会临时关掉滚动条，避免预览里出现"幽灵滚动条"：

```java
// fx1.java:139-150
Boolean v = webView != null ? webView.isVerticalScrollBarEnabled() : null;
Boolean h = webView != null ? webView.isHorizontalScrollBarEnabled() : null;
if (webView != null) { webView.setVerticalScrollBarEnabled(false); webView.setHorizontalScrollBarEnabled(false); }
aka pageScrollbar = tabWebView != null ? tabWebView.getPageScrollbar() : null;
if (pageScrollbar != null) pageScrollbar.h(true);        // 自绘滚动条也一起藏
```

回调里（`poe.java:17-31`）：**成功且仍 attach** 才交付；否则 `bitmap.recycle()` + 记日志（`"No preview: PixelCopy result=%d, attached=%s"`），并把空 rect 传回。裁切矩阵按 RTL 修正（`fx1.java:120-138`）。

---

## 3. 美学实现方式

### 3.1 材质：玻璃是一个 8 轴的**数据模型**，不是一个 Modifier

`GlassStyle`（`p66.java:41-43`）：

```java
"GlassStyle(blend=" + a + ", inner=" + b + ", edge=" + c + ", reflect=" + d
 + ", light=" + e + ", refract=" + f + ", background=" + g + ", blur=" + h + ")"
```

默认预设（`q66.java:16`，数值均为实锤）：

```java
new p66(
  new s36(0.2f, 2.0f, 0.2f),                                        // blend
  new d56(0.04f, zug.M(0.9f, 0.9f, 0.9f, 0.0f, 24), 1.0f, 0.0f, 1.0f, 1.0f), // inner + 内描边色
  new p46(60.0f, 4.0f, 80.0f),                                      // edge(width, pow, thickness)
  new e66(1.0f, 0.8f),                                             // reflect
  new f56(),                                                        // light
  new f66(3.0f),                                                    // refract
  new r36(0.0f, 0.0f),                                              // background
  new u36());                                                       // blur
```

边缘模型单独一个类，`toString` 就说明了公式形状（`p46.java:32`）：
`GlassEdge(width=…, pow=…, thickness=…, reflectOffset=600.0)`。

**关键差异**：同一套参数在**设置结构里也是数据**，可以运行时重建材质（`wh1.java:1818`）：

```java
new p66(new s36(g56Var.k, g56Var.e, g56Var.f),
        new d56(g56Var.g, g56Var.h, zug.M(0.9f, 0.9f, 0.9f, 0.0f, 24)),
        new p46(g56Var.a, 2.5f, g56Var.b),      // 宽/厚度来自用户设置，pow 固定 2.5
        new e66(g56Var.c, g56Var.d),
        new f56(), new f66(8.0f), ...);          // 设置页里折射固定 8.0
```

即：**材质 = 纯数据 + 一个 Composable 消费它**，所以能做“玻璃参数调节器”而不改代码。

### 3.2 玻璃着色器：RuntimeShader 与 RenderEffect 串联，模糊在采样之前

- 编译入口 `qs9.i(String agsl)`：`new RuntimeShader(str)` 包成 `na0`（`qs9.java:1797-1805`）；
- 组合方式（`wm8.java:22-42`）：

```java
RenderEffect e = RenderEffect.createRuntimeShaderEffect(runtimeShader, "content");
if (blur > 0) e = RenderEffect.createBlurEffect(f, f, e, Shader.TileMode.CLAMP);
ka0Var.b = e;      // 整条链做一次，缓存进 ka0
```

- 模糊链不是一次高斯，而是 **Kawase 式多级下采样**：`Downsample4x`（±1px 四点平均）、`Downsample2x`（±0.25px）多次串接（`uv4.java:1213`、`uv4.java:1243`），再叠 `NoiseDither` 抖动**去色带**：

```glsl
// uv4.java:284 NoiseDither
float3 p3 = fract(float3(xy.xyx) * float3(0.1031, 0.1030, 0.0973));
p3 += dot(p3, p3.yxz + 33.33);
float3 n = (fract((p3.xxy + p3.yzz) * p3.zyx) - 0.5) * noise_coeff * float(color.a);
```

- 还有一整条**混合模式**着色器（Porter-Duff + 分离/非分离 blend，`ibd.java:32` 的 `mi_blend_*` 一整套）、`ColorControls`（亮度/对比度/饱和度，`r14.java:576`）、`SoftLight` 变体（`zh2.java:1388`）。

> 解读：这是一个**通用图像效果图（effect graph）**，玻璃只是其中一组节点；这也是 Luna 能在同一套 shader 缓存上做反射、内阴影、柔光的硬件。

### 3.3 圆角：squircle（连续曲率）而不是 `RoundedCornerShape`

`sz4.java:26` 内嵌 SDF 着色器，四角独立半径 + 平滑因子：

```glsl
uniform float4 in_radii;      // topLeft, topRight, bottomRight, bottomLeft
uniform float in_smoothing;   // 0 = circular corner, 1 = continuous corner
float sdfShape(float2 p, float2 b, float r) {
  float box = roundedBoxSdf(p, b, r);
  if (in_smoothing <= 0.001 || r < 0.5) return box;
  float tile = min(1.528665 * r, minHalf);
  return mix(box, supercircleSdf(p - b, tile), in_smoothing);
}
```

`supercircleSdf` 用 4 次多项式拟合超椭圆（`(-0.7391197·r + 2.4034927)·r² …`），即**图标/卡片级圆角是画出来的超椭圆**，和 Android 默认圆角不是同一条曲线。

我们的 `Shapes.Card = 24dp squircle` 依赖 miuix 的形状实现；Luna 的做法是**自己掌控 SDF**，好处是任意半径/任意角平滑度连续可调（面板展开时可以动画 `in_smoothing`）。

### 3.4 动效令牌：sealed 类型 + **构造期断言**

只有两种 spec（`vr9` 接口，实现类 `tr9`/`ur9`）：

```java
// tr9.java:36-37  →  Spring(dampingRatio=, stiffness=, clampOvershoot=)
// ur9.java:30-31  →  Tween(durationMillis=, easing=)
```

默认值（`tr9.java:40-42`）：

```java
public /* synthetic */ tr9() { this(1.0f, 146.0f, true); }   // 临界阻尼、刚度 146、禁止过冲
```

**最有意思的是构造器里的设计约束**（`tr9.java:10-19`）：

```java
if (f >= 1.0f || !z) return;                     // damping >= 1，或明确允许过冲 → 放行
g88.q(y92.k("An underdamped spring (dampingRatio = ", f,
       ") overshoots by construction; pass clampOvershoot = false to acknowledge the bounce."));
throw null;
```

欠阻尼弹簧**默认编译期/启动期就炸**，除非调用方显式写 `clampOvershoot = false` 承认“我就是要弹”。这是一条把设计规范写进类型系统的范例。

整套动效令牌是 3 个 spec 的容器（`gr9.java:11-13`）：`(Spring(1.0,146), Spring(1.0,146), Tween(500ms, rr9.a))` —— 前两个是“进入/退出”，第三个是长转场。

标签页弹簧来自用户设置，因此显式放开过冲（`zm8.java:143-145`）：

```java
gpe gpeVar = z ? zkeVar.b : zkeVar.a;                  // 两档预设
tr9 tr9Var = new tr9(gpeVar.a, gpeVar.b, false);       // 用户可选，允许弹
return new gr9(tr9Var, tr9Var, tr9Var);
```

### 3.5 曲线：用阻尼振荡的解析解当 easing

`rr9.java:10-17` 造了一个 `qr9`，参数来自数值解：

```java
qr9Var.b = (float)(Math.sqrt(24.05716559930144d) / 2.0d);   // ω ≈ 2.4520
qr9Var.a = -7.4612823f;                                     // 衰减指数
qr9Var.c = (-7.4612823f) / qr9Var.b;                        // ≈ -3.042
```

```java
// qr9.java:11-16
public final float g(float f) {
  double exp = Math.exp(this.a * f);
  return (float)(((Math.sin(this.b * f) * this.c) + (-Math.cos(this.b * f))) * exp + 1.0d);
}
```

即 `f(t) = (c·sin(ωt) − cos(ωt))·e^{at} + 1`：`f(0)=0`、`f(1)≈1`，**是一条真正的弹簧位移曲线**，拿它当 500ms tween 的 easing，所以“补间”也有物理味，不会出现贝塞尔收尾发硬的问题。

### 3.6 转场：效果参数做成 `NavDisplayEffects`

`iq9.java:47-49`：

```java
"NavDisplayEffects(enableCornerClip=" + a + ", cornerClipRadius=" + b
 + ", cornerClipMode=" + c + ", dimAmount=" + d
 + ", blockInputDuringTransition=" + e + ", backdropColor=" + f + ")"
```

默认（`iq9.java:18-30`，位掩码缺省）：`enableCornerClip=true`、`cornerClipRadius=0`、`dimAmount=0.5`、`blockInputDuringTransition=false`、`backdropColor=transparent`；文件里还预置了两个变体（mask `63` 与 `38`）。应用点：`qf1.java:703` 用主题半径 + 主题背板色构造一份再交给 `NavDisplay`。

**含义**：转场不只是时长/曲线，还包括“新页面是否按半径裁角进入”“背后暗化多少”“转场期是否吞输入”“背板什么颜色”——这些都可由导航层统一覆盖，页面不用各自造。

### 3.7 阅读模式：双表示调色板 + 6 档字号

`ReaderTheme` = `AUTO / LIGHT / SEPIA / DARK`（`ReaderTheme.java:19-24`），解析成 3 套调色板（`ReaderStyleKt.java:10-12`）：

```java
// 白
new ReaderPalette("#ffffff", "#202124", "#1a73e8", "#dadce0", "#5f6368", "#1a73e8",
                  -1, -14671580, -10525848, -15043608);
// 米黄（sepia）
new ReaderPalette("#fef7e0", "#3e2723", "#1967d2", "#d9c4af", "#6d5a4b", "#1967d2",
                  -67616, -12703965, -9610677, -15112238);
// 深色
new ReaderPalette("#202124", "#ffffff", "#8ab4f8", "#3c4043", "#9aa0a6", "#8ab4f8",
                  -14671580, -1, -6643546, -7686920);
```

`ReaderPalette` 同时存 **6 个 hex 字符串**（注入给 WebView 的 CSS）和 **4 个 ARGB int**（给原生/Compose 的 chrome 用）（`ReaderPalette.java:13-22, 72-78`）——保证“页面里的正文”和“页面外的控件”永远同色，不会出现两套主题。

字号是离散档位，默认第 3 档（`ReaderStyle.java:10-11, 45-47`）：

```java
public static final int[] e = {10, 14, 18, 22, 26, 30};   // 6 档 px
public static final int f = 6;
... (i2 & 4) != 0 ? 2 : i                              // 默认 index 2 → 18px
```

字体族是枚举 `ReaderFontFamily`，主题/字体/字号/系统深色四元组构成 `ReaderStyle`（data class），整体可序列化保存。

### 3.8 其它材质细节

- **镜像折叠**：下拉/面板下沉时对内容做镜像采样，AGSL 里 `mirrorFold` + `clamp(sampleCoord, 3.0, size-4.0)`，注释写明了为什么要留 3px：*"the band between the sunk page and its mirror comes out see-through — the hairline gap, which the blur then smears into a grey stripe"*（`l68.java:116`）。这是把“渲染瑕疵的根因”写进 shader 注释的典型。
- **滚动条自绘**（`pageScrollbar`），保证圆角、粗细、淡出和玻璃材质一致（`TabWebView.java:251-255`）。
- **阴影/内描边**由 `d56`（inner）与 `p46`（edge）共同表达，而不是 `Modifier.shadow`。

---

## 4. 可借鉴清单（按性价比排序）

### ① 动效规范写进类型：`Spring` 构造器默认禁止过冲
- **Luna**：`tr9.java:10-19`（欠阻尼 + clamp 直接抛 `IllegalStateException`，文案要求显式 `clampOvershoot=false`）；默认 `Spring(1.0, 146)`（`tr9.java:40-42`）。
- **我们**：`ui/theme/Motion.kt` 是一组常量 + `spring(...)` 工厂，任何页面都能随手写 `dampingRatio = 0.6f`，没有拦截。
- **差距/做法**：把 `Motion.kt` 的 spec 工厂换成 `sealed interface Spec { data class Spring(d, s, clamp) ; data class Tween(ms, easing) }`，在 `init` 里断言；页面只允许传令牌，不传裸 `Float`。这条不需要改任何 UI 就能立刻止住“全屏果冻”。

### ② 转场效果数据化（圆角裁剪 + 暗化 + 输入阻断 + 背板色）
- **Luna**：`iq9.java`（`NavDisplayEffects`，默认 `dimAmount=0.5`、`enableCornerClip=true`），应用点 `qf1.java:703`。
- **我们**：`ui/nav/BrowserNav.kt` 只覆盖 `motion`（时长/曲线），裁角、暗化、背板色散落在各页面。
- **差距/做法**：给 `NavDisplay` 的 entry 传一个 `TransitionEffects` 数据类，二级页统一“按 28dp 半径裁角进入 + 0.5 暗化 + 转场期吞输入”，页面不许自己写 `graphicsLayer` 裁角。

### ③ WebView 预热放到首帧之后，且全程特性门控
- **Luna**：`App.java:313-341`（`ProcessGlobalConfig` + `"WebView startup moved off the UI thread"`）、`App.java:342-371`（provider 预启动）、`App.java:416-431`（`addOnDrawListener` 首帧后 `warmUpRenderers`）。
- **我们**：`ROADMAP` 阶段 1 写了“WebView 预热”，但目前没有“首帧门槛”，也没有 `ProcessGlobalConfig`。
- **差距/做法**：`ServiceLocator` 里加 `WebViewStartup`：`isFeatureSupported` → `ProcessGlobalConfig` → provider 预热；renderer 预热挂到 `BrowserScreen` 首次 `onDraw`（`Modifier.drawWithContent` 里置一次性标记）。

### ④ 进度/注入只在必要时刻发生
- **Luna**：`wwe.java:776-783` 只在 `progress>=100 || isLoading` 时写状态；`>10` 才注入图标提取且只一次；`nxe.java:530-557` 完成时 `progress != 100` 直接 return；第二批 JS `postDelayed 3000ms`（`nxe.java:668-677`）。
- **我们**：`onProgressChanged` 每 1% 写 state，进度环跟得紧但会带来每 % 一次重组；JS 注入没有“完成前短路”。
- **差距/做法**：回调里只写 `Int` 且加 `if (i == 100 || loading)` 闸门，动画完全在 UI 层用 `Animatable` 追；页面注入改成“完成 + 100% + 非 Reader”才执行。

### ⑤ 有预算、可放弃的主线程内存回收（FairMemoryHandler）
- **Luna**：`App.java:891-990`（总预算 2750ms，单步 1800/600/500ms 递减）、`lg5.java:34-47`（`CountDownLatch.await(j)` 超时即放弃并记 `"Gave up waiting Nms for the main thread"`）。
- **我们**：`onTrimMemory` / `onLowMemory` 里各做各的，没有总预算，容易在内存压力下反而卡主线程。
- **差距/做法**：加 `MemoryReclaimer`：`HandlerThread` + 单个 `Handler`，按“缩略图缓存 → 图片缓存 → 各 tab `clearCache(false)`”顺序投递，每步带 deadline；总时长 < 3s 且**允许放弃**。顺带把 `PixelCopy` 预览缓存也纳入（当前 preview LRU 上限还没定）。

### ⑥ 截图/快照的“化装 + 回收 + 坐标系”三件套
- **Luna**：`fx1.java:139-171`（抓前关系统滚动条与自绘 `pageScrollbar`，失败 `recycle()`，RTL 修正裁切）；`poe.java:17-31`（成功但 `!isAttachedToWindow` 也丢弃）。
- **我们**：底栏 `PixelCopy` 抓条状区域，已有 480 宽预模糊与“只在切标签/加载中抓”，但没有“抓前隐藏滚动条/自定义 overlay”和“失败必回收 + attach 校验”。
- **差距/做法**：抽一个 `Snapshotter.capture(view/window, rect)`：`try { hideDecorations(); request(); } finally { restore(); }`，回调里统一 `recycle` 与 attach 检查；返回值带 `SrcRect`（面积/偏移），供飞行缩略图算矩阵。

### ⑦ 嵌套滚动仲裁：让内层可滚动区域“举手”，外层手势让位
- **Luna**：`PullToRefreshLayout.java:53-59`（反射取 `mTarget` + `TabWebView.isTouchOnNestedScrollable`）；该标志由 `js/NestedScrollDetect.java` 注入的 JS 维护。
- **我们**：下拉刷新/手势返回靠启发式（`canScrollVertically`），WebView 内部的横向轮播、地图、代码块横向滚动经常误触。
- **差距/做法**：注入最小 JS（touchstart 时判断 `target.closest('[data-scrollable], .overflow-auto, iframe')` 或 `scrollWidth > clientWidth`）回写一个 flag，`SwipeRefresh`/`NestedScrollConnection` 读它决定是否消费。

### ⑧ 阅读模式：调色板双表示 + 离散字号档
- **Luna**：`ReaderStyleKt.java:10-12`（hex + ARGB 双份）、`ReaderStyle.java:10-11`（6 档 `{10,14,18,22,26,30}`，默认 18）、`ReaderTheme` 4 值。
- **我们**：`reader/` 有主题，但“注入 CSS 的颜色”和“Compose 控件颜色”是两处维护，字号是自由 `sp`。
- **差距/做法**：定义 `ReaderPalette(background, foreground, link, border, muted, accent)` 一次性推导 hex 与 `Color`，字号只允许 6 档并映射到 `Type.*`；主题切换时只换 palette，注入的 CSS 变量同源生成。

### 不建议照搬的部分

| 项 | 原因 |
|---|---|
| Hilt + 15 个 Activity | 注解处理与类加载成本换来的“模块化”，对我们 26.5k 行的单体是负收益；`NavDisplay` 单 Activity 更轻 |
| 自建 8 轴玻璃材质 + 全套 AGSL effect graph | 我们已内嵌 miuix 玻璃栈（38 文件，`GLASS_VENDOR.md`）；再造一套等于两次维护。**只借它的参数化思路**（把 `MiuixGlass` 的常量提升为 `GlassStyle` 数据类，便于低端机降级） |
| proot / AI agent / LaTeX | 与浏览器核心无关，且极大增加包体与崩溃面 |
| 以字符串拼 JS 注入（18 个 `js/*.java`） | 维护成本高、无类型检查；我们若做同类能力，优先 Kotlin 侧 DSL 生成 + 单测 |

---

## 附：本次分析的关键证据索引

| 主题 | 文件:行 |
|---|---|
| 启动顺序 / WebView 预热 / 首帧预热 | `App.java:310-388`、`:416-431`、`:749-870` |
| WebView 生命周期守卫 / 拆除顺序 | `TabWebView.java:307-343`、`:453-462` |
| 渲染进程崩溃 | `nxe.java:1357-1398` |
| 完成回调短路 / 首帧兜底 / JS 分批 | `nxe.java:530-557`、`:668-677`、`:706-715` |
| 进度回调闸门 | `wwe.java:767-823` |
| 请求拦截决策树 | `nxe.java:1482-1617`、`gfc.java:153-259` |
| Rust 引擎 / CNAME / 订阅 | `gfc.java:178-253`、`ckf` 同目录 `libLunaAdblock.so`、`assets/adblock/catalog.json` |
| 内存回收预算 | `App.java:884-990`、`lg5.java:34-47` |
| Coil3 磁盘缓存 | `ckf.java:100-135` |
| 截图管线 | `fx1.java:139-171`、`poe.java:17-31` |
| 玻璃材质模型 | `p66.java:41-43`、`q66.java:16`、`wh1.java:1818`、`p46.java:32` |
| 模糊/混合/抖动 | `uv4.java:284`、`:1213`、`:1243`、`ibd.java:32`、`zh2.java:1388` |
| squircle / 镜像折叠 | `sz4.java:26`、`l68.java:116` |
| 动效令牌 / 弹簧断言 / 解析式 easing | `tr9.java`、`ur9.java`、`gr9.java:11-13`、`rr9.java:10-17`、`qr9.java:11-16` |
| 导航转场参数 | `iq9.java:18-49`、`qf1.java:703` |
| 阅读器主题与字号 | `ReaderTheme.java`、`ReaderStyleKt.java:10-12`、`ReaderStyle.java:10-11` |
