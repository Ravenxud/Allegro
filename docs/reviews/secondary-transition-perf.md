# 二级页转场流畅度调研（设置 / 书签 / 历史等）

> 0.83.0-beta · 2026-11 · 静态代码调研（本环境无 adb，未做真机帧采集；bash 受限，
> miuix-nav / kyant-backdrop 为二进制依赖无法读源码，涉及其内部行为处已标注【待实测】）
> 范围：二级页从浏览器根推入/返回的转场链路。标签页面板转场另见
> `docs/reviews/jank-investigation.md`，不在本文范围。

---

## 1. 当前转场链路

### 1.1 栈与触发

- 栈是唯一事实源：`BrowserScreen.kt:212-213`（`rememberBrowserStack()` + `currentSecondary()` 派生
  `screen`）；`pushSecondary` / `popSecondary`（`BrowserNav.kt:61-72`）。push 当帧 `screen` 就变，
  **三条动画时钟同时起跑**（见 1.3）。
- 宿主：`BrowserNavHost`（`BrowserNav.kt:82-101`）→ miuix-nav 0.9.4 的 `NavDisplay`
  （`gradle/libs.versions.toml:6,23`，二进制 Maven 依赖）。根页 = 浏览器 UI（WebView + 底栏），
  二级页 = push 进来的 entry；转场形状用 `NavTransitions.MiuixDefault`，只覆盖时长
  （`BrowserNav.kt:40-43`，GOTCHAS §5：不许换 Modal）。

### 1.2 二级页内部结构

- `ScreenScaffold`（`ScreenScaffold.kt:88-114`）：`layerBackdrop`（先）+ 不透明底色（后）包裹内容，
  `AllegroTopBar` 浮在上面做真玻璃（内容穿透到栏下，`contentUnderBar=true`）。
- `SettingsScreen` 有一份**同构的自建实现**（`SettingsScreen.kt:132-139` 录制、`:544-547` 玻璃顶栏），
  没走 ScreenScaffold。设置/书签/历史/下载等列表页均为 `LazyColumn`
  （GOTCHAS §9 的整改结果；`verticalScroll` 整页组合的旧坑只剩 Licenses/SiteRules/NavPilot 等短页）。

### 1.3 三条并行时钟（关键结构）

| 时钟 | 参数 | 驱动什么 | 位置 |
|---|---|---|---|
| A. NavDisplay 入/退场 | `Tween(560, FastOutSlowIn)`；手势取消 `Tween(320, FastOutLinearIn)` | 二级页位移/透明度（形状=MiuixDefault） | `BrowserNav.kt:29-33` |
| B. `secondaryProgress` | `spring(damping 0.9, stiffness 320)`，约 300-400ms 收敛 | WebView 后缩 1→0.94、全屏压暗 8% | `BrowserScreen.kt:337-343`，用在 `:953-959`、`:964-971` |
| C. `chromeAlpha` | `Motion.color()` = **120ms**（`Motion.kt:143`） | 底栏淡出 + 下移 32dp | `BrowserScreen.kt:345-349`，用在 `:706-712` |

返回时（pop）三条时钟同样各自反向：页面退场 560ms（programmatic）/320ms（手势取消），背景弹簧 ~350ms 回位，
底栏 120ms 淡回。三条曲线互不对齐——违反 `ANIMATION_RULES.md:33` 的「同一转场共享同一个主进度」原则；
560ms 也超过 `ANIMATION_RULES.md:54` 规定的全屏转场上限 `Long=320ms`。

---

## 2. 每帧成本拆解（560ms ≈ 33 帧 @60fps）

### 2.1 转场期间每帧常驻

1. **双栈全屏同时绘制**：根页层（WebView 或首页壁纸+玻璃卡）+ 二级页层（底色 + LazyColumn 首屏）。
   GOTCHAS §4 红线：转场期首页**必须一直画**，不能用 visible=false/draw 拦截省。
2. **玻璃顶栏 shader**：`AllegroTopBar` 的 `glass` 管线（`Glass.kt:160-171`）每帧对整页录制图层做
   blur + colorBlend + 折折射采样（仅 48dp 条，但采样源是全屏图层），另加栏下渐变接缝
   （`AllegroComponents.kt:101-116`）。
3. **layerBackdrop 录制**：内容 invalidate 时重录整页，已节流 120ms
   （`LayerBackdropModifier.kt:24-25, 63-74`）。转场若由图层变换驱动，内容不失效则不重录【待实测】。
4. **首页 backdrop**：`homeBackdrop`（kyant `backdrop:2.0.1`，`BrowserScreen.kt:236-240, 992`）记录首页层；
   二进制依赖，**未见节流证据**，若每帧重录则进入二级页时首页每帧双绘【待实测，重点嫌疑】。
5. **三条时钟各自 tick** 的层失效：WebView scale 层、压暗 drawBehind、底栏层（均已只在
   graphicsLayer/drawBehind 读进度，不触发重组，`BrowserScreen.kt:336` 注释、`jank-investigation.md:8`）。

### 2.2 一次性成本（集中在转场头几帧，掉帧最显眼处）

- 二级页**首次组合**：LazyColumn 首屏（设置页 26 item 量级）+ 搜索框 + 各 `collectAsState`，
  发生在 push 的第 1-2 帧，与转场动画抢同一 16.6ms 帧预算。
- **首次整页录制**：`empty` 短路强制立即 record（`LayerBackdropModifier.kt:69-72`）——正好落在起步帧。
- 玻璃管线/RenderEffect 首次建立（`GlassPipeline` 等值可复用，仅首帧建）。

### 2.3 返回路径额外成本

- `chromeAlpha` 上穿 0.05 触发一次 `captureBarFrost`：**PixelCopy GPU 回读 + 主线程模糊**，
  与 pop 转场同帧竞争（`BrowserScreen.kt:643-666`，0.87.4 已把「每帧抓帧」修成「穿越时抓一次」，
  但这一次仍落在转场起点）。下穿时只清空 frost（`:662-664`）。
- 底栏滚动跟随抓帧（`:684-704`）与加载补抓（`:668-680`）在转场期被 `chromeAlpha<=0.05` 挡住，不叠加。

---

## 3. 卡顿根因（按影响排序）

- **R1 三条时钟互相打架**（主因）：560ms 补间 / ~350ms 弹簧 / 120ms 淡入出。
  背景 ~350ms 就停、页面还在滑到底 560ms，底栏 120ms 就飞走——感知为「速率不统一、拖、卡」。
  560ms 本身还超出设计令牌 `Long=320ms` 上限，把后续每处掉帧都放大一倍时间。
  （`motion-consistency.md` 对标签转场得出过同样结论：宏观转场必须单进度。）
- **R2 起步帧过载**：首次组合 + 首次整页 record + shader 预热全在头 1-2 帧。
  动画起步掉帧最易被眼睛捕捉（GOTCHAS §11 的「先抓先糊再动画」正是同类教训）。
- **R3 全屏 overdraw ×2-3 + 玻璃全屏采样**：低端机 GPU 带宽吃紧（`ROADMAP` 阶段 3「设备分级」的伏笔）。
- **R4 返回起点 PixelCopy GPU 回读**与 pop 动画抢帧（§2.3）。
- **R5 pop 手势取消曲线 `FastOutLinearIn`**：末端速度最大、戛然而止，加剧「顿」感
  （`BrowserNav.kt:31`）。
- GOTCHAS §9 的两个旧根因（每帧整页重录、Column+verticalScroll 整页组合）**已修**；
  现存问题在时钟与首帧成本，不在录制节流本身。

---

## 4. 优化项（各自独立可落地，按推荐顺序）

### O1 统一转场主进度 + 时长收敛 320ms ★最推荐

- **改哪几行**：
  - `BrowserNav.kt:29-33`：`SoftMotion` commit/programmatic → `Tween(320, FastOutSlowInEasing)`，
    cancel → `Tween(240~260, FastOutLinearInEasing)`（或同曲线减速，顺带修 R5）。
  - `BrowserScreen.kt:338-343`：`secondaryProgress` 的 `transitionSpec` 从 `spring(0.9,320)` 改为
    `tween(320, FastOutSlowInEasing)`（与 A 同曲线同时长）。
  - `BrowserScreen.kt:345-349`：`chromeAlpha` 的 `Motion.color()`（120ms）改为
    `Motion.enter(Motion.Duration.Long)` 或显式 `tween(320, FastOutSlowInEasing)`。
- **预期**：三层同曲线同时长，消除「背景已停、页面还在滑」；转场总时长 560→320ms 合规；
  R1/R5 一次解决，主观流畅度提升最大（约减 40% 掉帧暴露时间）。
- **风险 / 回退**：560ms 是 0.81.x 嫌默认「闪一下」主动拉长的（`HANDOFF.md:24`），可能觉得偏快；
  三处常数改回即完全回退；不碰形状、手势、预测性返回，零结构风险。若嫌 320 快，
  可先只统一曲线（全用 spring 或全用 tween）再单独调时长（单变量原则）。

### O2 返回转场期延后底栏 PixelCopy

- **改哪几行**：`BrowserScreen.kt:643-666`：`snapshotFlow` collect 里，`visible==true`（上穿）时
  不立即 `captureBarFrost`，先等转场结束（`delay(350)` 或等 `secondaryProgress==1f`）再抓；
  `:662-664` 的清空分支保留（仅隐藏/首页时才清）。
- **预期**：pop 转场头 ~350ms 无 GPU 回读 + 主线程模糊，返回起段不再与动画抢帧（R4）。
- **风险 / 回退**：底栏磨砂短暂显示旧图（底栏 120ms 淡入 + 渐变遮罩下不明显）；抓帧逻辑一处改动，
  恢复原 collect 即回退。

### O3 转场期玻璃顶栏降级为纯色材质

- **改哪几行**：`AllegroComponents.kt:85-96` 给 `glassMod` 透传 `enabled`（`Glass.kt:71` 已有该参数，
  false 时 drawBackdrop 直接画内容）；`ScreenScaffold.kt:108-113` 与 `SettingsScreen.kt:544-547`
  在组合期派生「转场进行中」（如 `secondaryProgress.value < 1f` 的组合期等价态，或 NavDisplay
  转场状态）传入；落位后 enabled=true 并可加 120ms 淡入遮掩切换。
- **预期**：转场期省掉全屏图层的 blur+colorBlend+折射 shader（每帧 GPU 大头），直击 R3。
- **风险 / 回退**：落位瞬间材质切换可能有一帧跳变，需 alpha 过渡遮掩；`enabled` 恒 true 即回退。
  注意 GOTCHAS §1：`layerBackdrop` 在 `background` 之前的顺序不能动。

### O4 首次整页录制延后一帧（起步帧减负）

- **改哪几行**：`LayerBackdropModifier.kt:69-73`：`empty` 短路不再当帧强制 record，改为
  「空层首帧先以底色绘制、首次 record 延后一帧（post/withFrameNanos）」；
  或转场期临时把 `RECORD_INTERVAL_MS` 提到 240ms。
- **预期**：起步帧省一次整页 record 重放（长列表首屏成本高），缓解 R2 的一半。
- **风险 / 回退**：首帧玻璃可能采到空层（GOTCHAS §1 灰板、§11 空白帧教训）——必须有底色兜底并真机
  验证首帧；此项中风险，回退恢复 `empty` 即时录制。可与 O3 叠加（转场期本来就没玻璃，首录延后就无感）。

### O5（进阶）转场期根页静态化：画位图而非活内容

- **改哪几行**：`BrowserScreen.kt:981-1007`：`pushSecondary` 时用现有 PixelCopy 通道
  （同 `tabsFullShot` 机制）抓一张首页/网页快照，转场期间根页层画该位图代替活的
  HomeScreen/WebView（GOTCHAS §4 明确允许「改画什么」，不允许「改画不画」）；
  转场结束恢复活内容并清快照。
- **预期**：转场期从「双活层」变「单活层 + 位图层」，CPU/GPU 双降，低端机收益最大（R3 根治）。
- **风险 / 回退**：快照与真实内容差一帧；滚动中进入会定格 320ms；实现量最大。
  建议在 O1 收敛到 320ms 后、作为设备分级（ROADMAP 阶段 3）的一部分做；按开关回退。

**零成本附带清理**：`BrowserScreen.kt:334-335` 的 `secondaryState` 是死代码（只赋值未使用），可顺手删除。

---

## 5. 验证方法（本环境无 adb，需真机）

1. 载体：`NavPilotScreen`（「转场实验」页，`NavPilotScreen.kt`，设计系统指定的 NavDisplay 对照页）+
   设置/书签/历史真页。
2. 开发者选项「GPU 呈现模式：在屏幕上显示为条形图」看转场期蓝/红条；或 Perfetto 抓
   `Choreographer#doFrame` 与 `RenderThread`。
3. 预期看到什么（铁律 2）：
   - O1 后：进入 320ms 内背景缩放、页面滑入、底栏淡出**同步停在同一帧**；返回无「飞走」感。
   - O2 后：返回起段 GPU 条无明显回读尖峰，底栏磨砂在动画结束后一拍补齐。
   - O3 后：转场中顶栏为纯色/静态材质，落位后 120ms 内玻璃化，无灰板（GOTCHAS §1）。
4. 每项单独构建 `assembleDebug`、单独交付验证（一次只改一件事）。

---

## 6. 最推荐项（≤150 字）

**O1 统一三条转场时钟**：把 NavDisplay 560ms、secondaryProgress 弹簧、chromeAlpha 120ms
统一为同一 320ms FastOutSlowIn 补间（`BrowserNav.kt:29-33` + `BrowserScreen.kt:338-349` 三处常数）。
消除「背景已停、页面还在滑」的速度打架，转场时长回到设计令牌上限，主观流畅提升最大，
零结构风险，三行改回即回退。
