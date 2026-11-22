# 架构

> 最后更新：0.83.0-beta（versionCode 187）

## 分层

```
MainActivity ──▶ BrowserScreen（唯一根 UI）
                     │
                     ├── NavDisplay（miuix-nav）
                     │      ├── BrowserRoot  → 浏览器根（底栏 + WebView + 覆盖层）
                     │      └── SecondaryRoute → 12 个二级页
                     │
                     ├── BrowserController（接口）
                     │      └── WebViewBrowserController（WebView 池、导航、快照）
                     │
                     └── ServiceLocator（单例仓库聚合）
                            ├── AppDatabase（Room v3）
                            ├── SettingsRepository（SharedPreferences）
                            ├── AdBlockRepository（规则引擎 + 拦截统计）
                            ├── Bookmark/History/Tabs/TabGroup/Download Repos
                            └── SyncRepository / UpdateRepository / DownloadCenter
```

## 关键组件

| 组件 | 文件 | 职责 |
|---|---|---|
| 浏览器根 | `ui/BrowserScreen.kt` | 底栏（地址栏 + 进度环 + 磨砂）、WebView 宿主、覆盖层（菜单/标签页/上下文菜单） |
| 控制器 | `browser/WebViewBrowserController.kt` | WebView 池（复用/回收）、标签状态、快照（PixelCopy / `view.draw`）、下载、JS 注入 |
| 导航 | `ui/nav/BrowserNav.kt` | `SnapshotStateList<NavKey>` 即事实源；转场 = `MiuixDefault` + 自定义 `motion` |
| 首页 | `ui/HomeScreen.kt` | 壁纸三源（默认/Bing/自定义）、玻璃卡（隐私/最常访问/书签/AI 占位） |
| 标签页 | `ui/TabSwitcherOverlay.kt` | 2 列网格、飞行缩略图、关闭/重排动画、卡片菜单 |
| 二级页骨架 | `ui/screens/ScreenScaffold.kt` | 玻璃顶栏 + `contentUnderBar`（内容从栏下穿过） |
| 设置 | `ui/screens/SettingsScreen.kt` | `LazyColumn` 26 item + 分组关键词搜索 |
| 设计系统 | `ui/design/AllegroComponents.kt` | `AllegroTopBar / AllegroCard / AllegroRow / AllegroIconButton` |
| 令牌 | `ui/theme/` | `Motion`（弹簧/时长）、`Dimens`、`Shapes`、`TypeScale` |
| 玻璃栈（内嵌） | `top/yukonga/miuix/kmp/{glass,material,blur}` | `Modifier.glass`、AGSL 着色器、Backdrop 录制 |

## 数据流

- **UI 状态**：控制器暴露 `StateFlow<BrowserState>`；页面只读 `collectAsState`，写操作一律走控制器方法。
- **导航**：`navStack.pushSecondary(screen)` / `popSecondary()`；栈底恒为 `BrowserRoot`（库不允许空栈）。
- **快照**：
  - `captureStub` → 整窗 PixelCopy → 480 宽 + 三次方框模糊（面板/切换器背景）
  - `captureThumb` → 720 宽、不模糊（已不再使用，飞行改用 `tab.preview`）
  - `capturePreview(tabId)` → `WebView.draw()` → 360 宽，存 `TabState.preview`
  - `captureBarFrost` → 底栏上方一条 → 预模糊（节流 90ms，UI 侧只在事件发生时调用）
- **玻璃**：`rememberLayerBackdrop()` → `Modifier.layerBackdrop()` 录制内容 → 顶栏 `Modifier.glass(backdrop…)` 采样。
  录制被节流到 120ms（见 `docs/GOTCHAS.md` §9）。

## 线程约定

| 工作 | 位置 |
|---|---|
| WebView 创建/销毁/截图 | 主线程（WebView 硬要求） |
| 规则解析、文件读写、壁纸解码、WebDAV、下载 | IO（`Dispatchers.IO`） |
| 状态发布 | 主线程（`MutableStateFlow` 主线程赋值） |

**已知问题**：`ServiceLocator.init()` 在 `Application.onCreate` 主线程创建 9 个对象（含 Room builder、OkHttp 客户端），
是冷启动的固定成本 —— 1.0 计划里要拆成"立即需要 / 首次使用时"。

## WebView 池

- 每标签一个 WebView，切换时复用（不重载）
- 已关闭标签的 WebView 才回收；**目前没有池上限**（1.0 计划：上限 5 + LRU）
- 桌面版模式走自建代理（`docs/DESKTOP_MODE.md`），主文档不参与广告拦截

## 构建与版本

- 版本号唯一来源：`app/build.gradle.kts`
- 每次改动：顶部加 `RELEASE_NOTES.md` 一节 → 构建 → 交付 APK
- 构建命令与坑：`docs/BUILD.md`

## 相关文档

| 文档 | 内容 |
|---|---|
| `AGENTS.md` | 给接手 AI 的第一页（铁律、地图、下一步） |
| `docs/GOTCHAS.md` | 15 条真实回归与正确做法 |
| `docs/BUILD.md` | 本环境构建、aapt2 shim、无 adb 的验证方式 |
| `docs/GLASS_VENDOR.md` | 内嵌 miuix 玻璃栈的来源、改动、用法 |
| `docs/LUNA_STUDY.md` | 对 Luna 实现的逆向研读结论 |
| `docs/DESIGN_SYSTEM.md` | 组件/令牌/页面映射 |
| `docs/HANDOFF.md` | 当前状态、已完成/未完成、发布流程 |
