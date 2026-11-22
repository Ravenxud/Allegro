# AGENTS.md — 接手这份代码的 AI 请先读这一页

> 项目：**Allegro**（仓库内部名 SimpleBrowser）— 极简 Android 浏览器
> 当前版本：**0.83.0-beta / versionCode 187**
> 分支：`refactor/navdisplay-rewrite` → `origin` = `github.com/Ravenxud/Allegro`
> 最近一次可交付包：`Allegro-0.83.0-beta-debug.apk`

---

## 0. 三条铁律

1. **没有构建成功 = 没做**。每次改动必须跑一次 `assembleDebug`（见 §4），编译不过就不算完成。
2. **不要凭想象改视觉**。本环境没有 adb（见 §4），看不到画面。改动画/颜色/间距时，
   先写清"预期看到什么"，交给用户验证，再继续。
3. **一次只改一件事**。这个项目历史上有 8 次"一次改太多导致回归"，全部记在
   [docs/GOTCHAS.md](docs/GOTCHAS.md)。改完 → 构建 → 交付 → 等确认 → 再下一步。

---

## 1. 这是什么

Android 13+（minSdk 33）的单 Activity 浏览器：WebView 池化、标签页、广告过滤、
书签/历史/下载/离线页/用户脚本、阅读模式与朗读、WebDAV 同步、玻璃材质 UI。

- 包名 `com.ravenxud.allegro`
- 语言：**界面文案目前只有中文**（`values/strings.xml`），1.0 前要补 `values-en`
- 代码量：169 个 Kotlin 文件 / 约 26.5k 行；其中 38 个文件是从 miuix 内嵌的玻璃栈（见 §5）

---

## 2. 目录地图（找东西从这来）

```
app/src/main/java/com/ravenxud/allegro/
├── MainActivity.kt / SimpleBrowserApp.kt   Application、崩溃兜底
├── browser/            WebViewBrowserController（核心）、BrowserState、TabWebView
├── ui/
│   ├── BrowserScreen.kt        浏览器根：底栏（地址栏+磨砂进度环）、WebView 宿主、覆盖层
│   ├── HomeScreen.kt           首页：壁纸（默认/Bing/自定义）+ 玻璃卡
│   ├── TabSwitcherOverlay.kt   标签页：卡片、飞行缩略图、关闭/重排动画
│   ├── screens/                二级页（ScreenScaffold + 12 个页面）
│   ├── design/AllegroComponents.kt  设计系统组件（TopBar/Card/Row/IconButton）
│   ├── nav/BrowserNav.kt       导航宿主 + 转场（560ms / 取消 320ms）
│   └── theme/                  令牌：Motion / Dimens / Shapes / TypeScale
├── data/               Room（v3）+ SettingsRepository（SharedPreferences）
├── adblock/            规则引擎、订阅、隐私统计
├── sync/  download/  reader/  js/  desktop/  update/   各功能模块
└── top/yukonga/miuix/kmp/   内嵌的 miuix-glass / blur / material（Apache-2.0）
```

**内嵌玻璃栈是重点**：它不是 Maven 依赖，而是 38 个源文件（`miuix-glass` 在 0.9.4 时还没发布）。
改动前先读 [docs/GLASS_VENDOR.md](docs/GLASS_VENDOR.md)。

---

## 3. 架构要点（30 秒版）

- **导航**：`NavDisplay`（miuix-nav）+ `SnapshotStateList<NavKey>`。栈底恒为 `BrowserRoot`，
  二级页是 push 进来的 entry。转场在 `BrowserNav.kt` 里通过委托覆盖 `motion`（只改时长，不改形状）。
- **浏览器 UI**：`BrowserScreen` 内部是 `Scaffold`，**顶栏已移除**，地址栏并入底栏（`bottomBar`）。
  WebView 是 `AndroidView`，铺满全屏（底栏浮在它上面）。
- **底栏磨砂**：`PixelCopy` 抓「底栏上方一条」→ 480 宽预模糊 → 只在切标签/加载中抓，**不做轮询**。
- **玻璃顶栏**：二级页用 `rememberLayerBackdrop()` + `layerBackdrop()` 录制内容，顶栏 `Modifier.glass` 采样。
  录制被**节流到 120ms**（`LayerBackdropModifier.kt`），否则长列表滚动会卡。
- **首页**：壁纸三种来源；文字/磨砂底色跟随**壁纸平均亮度**（`LocalBrightWallpaper`）。
- **标签页**：2 列网格，卡面只放预览，标题在卡外；共享元素从 `tab.preview` 飞到卡片位。

---

## 4. 构建与验证（本环境特有，务必照做）

```bash
cd /workspace/SimpleBrowser
export GRADLE_USER_HOME=/opt/gradle-home
/opt/tools/gradle-9.9.1/bin/gradle :app:assembleDebug --console=plain \
  -Pandroid.aapt2FromMavenOverride=/opt/aapt2shim/aapt2
```

- **没有 `./gradlew`**（这个检出里没有 wrapper），用上面的绝对路径
- **aapt2 必须走 shim**，否则会去 `dl.google.com` 拉 aapt2 并 TLS 失败
- **adb 不可用**（PRoot 下 `Illegal instruction`）→ 无法装机、无法截图
- 产物：`app/build/outputs/apk/debug/app-debug.apk`，复制到 `/chat/outputs/` 交给用户装
- 版本号的唯一来源：`app/build.gradle.kts` 的 `versionCode / versionName`
- 改完记得在 `RELEASE_NOTES.md` **顶部**加一节（格式照旧，含"根因/改动/回退"）

细节与排错：[docs/BUILD.md](docs/BUILD.md)

---

## 5. 必须知道的坑（全部踩过）

完整清单在 [docs/GOTCHAS.md](docs/GOTCHAS.md)，这里只列最致命的五条：

1. `layerBackdrop` 必须写在 `background` **之前**，否则玻璃采样到透明 → 渲染成灰板
2. 别给 Miuix 组件套 `height()`，会裁字；用 `heightIn(min = …)`
3. 二级页打开时**不能**跳过首页绘制（`visible=false` 或 draw 拦截），否则"点下去首页瞬间消失"
4. `NavTransitions.Modal` 不是 Luna 的"页内再进一层"效果；用 `MiuixDefault` + 自定义 `motion`
5. 标签页"飞行目标矩形"与网格卡片必须共用常量，否则飞行图会盖住标题

---

## 6. 下一步（1.0 计划，已排好序）

| 阶段 | 内容 |
|---|---|
| 0 | 打点：冷启动/首屏/首开页 + 掉帧计数，写进 DiagLog |
| 1 | 启动优化：ServiceLocator 延迟初始化、DiagLog 异步、WebView 预热 |
| 2 | 内存与稳定性：WebView 池上限、preview LRU、`onRenderProcessGone` 兜底 |
| 3 | 设备分级：低端机关玻璃折射/关底栏 PixelCopy/缩短转场 |
| 4 | 发布工程：Baseline Profile、R8 与资源收缩、CI |
| 5 | 合规：`values-en`、隐私说明、许可补 miuix、WebDAV 密码加密 |

现状与逐项状态见 [docs/HANDOFF.md](docs/HANDOFF.md) 与 [docs/ROADMAP.md](docs/ROADMAP.md)。

---

## 7. 约定

- **版本号**：修 bug 用 patch（0.83.1），加功能用 minor（0.84.0）；每版都写 RELEASE_NOTES
- **文案**：界面中文；注释中文；提交信息用 `feat(scope): x.y.z-beta — 说明` 格式
- **设计系统**：页面优先用 `AllegroTopBar / AllegroCard / AllegroRow`，不要在页面里手写行
- **颜色/间距/圆角**：取自 `ui/theme` 令牌，不要硬编码 dp
- **不做**：不加统计 SDK、不加账号系统、不引入新的图片/网络库（已有 OkHttp）

---

## 8. 历史背景（为什么代码长这样）

- 0.73 起内嵌 miuix 玻璃栈，之前只有"半透明色块"
- 0.75 起地址栏移到底栏，顶栏删除
- 0.79–0.82 标签页重做（卡外标题、0.72 比例、飞行、关闭动画）
- 0.80.4–0.80.6 一轮性能返工（去掉常驻 PixelCopy、设置页 LazyColumn、layerBackdrop 节流）
- 0.83 设置页加分组关键词搜索，作为 1.0 的第一步
- 版本总量：仓库内 130 个版本号（0.22.3 → 0.83.0），tag 只打到 `v0.73.0-beta`
