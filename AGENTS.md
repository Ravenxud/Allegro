# AGENTS.md — 接手这份代码的 AI 请先读这一页

> 项目：**Allegro**（仓库内部名 SimpleBrowser）— 以浏览器为中枢的 Android 复合工具
>
> **定位（2026-11 调整）**：不再是"极简浏览器"。五个功能域并列：
> 浏览 / 阅读 / 净化 / 自动化 / 数据。见 [docs/POSITIONING.md](docs/POSITIONING.md)
> 当前版本：**1.5.0-beta / versionCode 284**
> 分支：`refactor/navdisplay-rewrite` → `origin` = `github.com/Ravenxud/Allegro`
> 最近一次可交付包：`/sdcard/Download/DSH-Go/Allegro-1.5.0-beta-debug.apk`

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
- 代码量：约 140 个 Kotlin 文件 / 约 1.9 万行。**内嵌 miuix 玻璃栈已在 1.0.0 全部删除**
  （9185 行 → 0），现为单一引擎：kyant backdrop（见 §5）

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
│   ├── screens/                二级页（ScreenScaffold + AboutScreen 等）
│   ├── screens/settings/       设置页（数据驱动分组 / 折叠头部 / 搜索）
│   ├── motion/                 动效原语（EnterFromBottom / animatedCount）
│   ├── design/AllegroComponents.kt  设计系统组件（TopBar/Card/Row/IconButton）
│   ├── nav/BrowserNav.kt       导航宿主 + 转场（560ms / 取消 320ms）
│   └── theme/                  令牌：Motion / Dimens / Shapes / TypeScale
├── data/               Room（v3）+ SettingsRepository（SharedPreferences）
├── adblock/            规则引擎、订阅、隐私统计
├── sync/  download/  reader/  js/  desktop/  update/   各功能模块
└── ui/glass/               唯一材质入口（appGlass + GlassSpec，背后是 kyant backdrop）
```

**玻璃只走一个引擎**：`ui/glass/GlassModifier.kt` 的 `appGlass()` 是唯一入口，
背后是 kyant backdrop（`blur` / `lens` 折射 / `highlight` 边缘光 / `innerShadow`）。
旧的内嵌 miuix 玻璃栈（38 文件 / 9185 行）已在 1.0.0 删除，**不要再引回来**。

---

## 3. 架构要点（30 秒版）

- **导航**：`NavDisplay`（miuix-nav）+ `SnapshotStateList<NavKey>`。栈底恒为 `BrowserRoot`，
  二级页是 push 进来的 entry。转场在 `BrowserNav.kt` 里通过委托覆盖 `motion`（只改时长，不改形状）。
- **浏览器 UI**：`BrowserScreen` 内部是 `Scaffold`，**顶栏已移除**，地址栏并入底栏（`bottomBar`）。
  WebView 是 `AndroidView`，铺满全屏（底栏浮在它上面）。
- **底栏磨砂**：`PixelCopy` 抓「底栏上方一条」→ 480 宽预模糊 → 只在切标签/加载中抓，**不做轮询**。
- **顶栏（现状）**：二级页顶栏**实色 + 栏下渐隐**，**不录制玻璃**。
  原因是 0.99.x 实测：整页离屏录制（~10MB）与转场同帧就会顿，延后只是换个位置顿。
  玻璃只保留在**静态内容之上**（首页壁纸、菜单快照）。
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

## 6. 下一步（按 docs/POSITIONING.md 的模块路线）

1.0 计划的五个阶段（打点 / 启动优化 / 内存稳定 / 发布工程 / 合规）已完成大半，
当前重点转向「功能域做透」：

| 优先级 | 项 | 说明 |
|---|---|---|
| 高 | JS 模块资源化 | 现在 JS 写在 Kotlin 字符串里，无高亮、转义差 |
| 高 | Public Suffix List | 站点规则匹配才能正确处理 `co.uk` / `com.cn` |
| 中 | 拖拽排序（reorderable 3.1.0）| 书签 / 标签组 / 脚本排序 |
| 中 | 数据库加密 | Room 现在是明文 |
| 低 | PDF / 二维码 / 标注 | 新模块，按准则评估 |

---

## 7. 约定

- **版本号**：修 bug 用 patch（0.83.1），加功能用 minor（0.84.0）；每版都写 RELEASE_NOTES
- **文案**：界面中文；注释中文；提交信息用 `feat(scope): x.y.z-beta — 说明` 格式
- **设计系统**：页面优先用 `AllegroTopBar / AllegroCard / AllegroRow`，不要在页面里手写行
- **颜色/间距/圆角**：取自 `ui/theme` 令牌，不要硬编码 dp
- **不做**：不加统计/崩溃上报 SDK、不加强制账号、不引入新的图片/网络库（已有 OkHttp）
- **定位**：见 [docs/POSITIONING.md](docs/POSITIONING.md)。已不是"极简浏览器"，
  加模块按该文档 §5 的三条准则判断

---

## 8. 历史背景（为什么代码长这样）

- 0.73 起内嵌 miuix 玻璃栈，之前只有"半透明色块"
- 0.75 起地址栏移到底栏，顶栏删除
- 0.79–0.82 标签页重做（卡外标题、0.72 比例、飞行、关闭动画）
- 0.80.4–0.80.6 一轮性能返工（去掉常驻 PixelCopy、设置页 LazyColumn、layerBackdrop 节流）
- 0.83 设置页加分组关键词搜索，作为 1.0 的第一步
- **1.0.0**：删除内嵌 miuix 玻璃栈（9185 行），统一到 kyant 单引擎；首页改 canvas 背板（零录制）
- **1.1–1.2**：设置页重写（数据驱动 + 吸顶搜索 + 折叠头部）
- **1.3**：UI 统一性与动效五阶段（令牌收口 / 列表动效 / 微交互 / 页面入场 / 滚动联动）
- **1.4**：设置页精简 + 新增「关于」页（低频入口收纳）
- **1.5**：动效原语库（弹簧化按压、数字滚动）
- 版本总量：仓库内 160+ 个版本号（0.22.3 → 1.5.0），tag 只打到 `v0.73.0-beta`
