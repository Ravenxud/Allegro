# Allegro UI 设计大改方案

> **历史快照**（2026-11）：本文记录当时的方案。其中 `Radius` 对象已在 P0 删除，圆角现统一走 `Shapes.*`（见 theme/Shapes.kt）。


> 依据：`LUNA_DEEP_ANALYSIS.md`、`ANIMATION_RULES.md`、`DESIGN_SYSTEM.md`，以及当前 `ui/theme/`、`ui/design/AllegroComponents.kt`、`HomeScreen.kt`、`BrowserScreen.kt` 和内嵌 miuix 材质栈。
> 本文是目标方案，不是已落地说明；本次没有修改产品代码，也没有真机画面。所有“预期看到什么”都需用户真机验收。
> 核心判断：**SDF 连续圆角、Downsample4x/2x 多级模糊、8 轴 GlassStyle 已经存在于当前工程**。大改的重点是统一设计语言和入口，而不是再写一套渲染器。

---

## 1. 设计愿景：柔光、连续、清楚、有物理感

### 1.1 整体方向

| 维度 | 大改后的规则 | 预期整体观感 |
|---|---|---|
| 材质 | **玻璃只服务悬浮 chrome 与首页内容卡**；设置行、长列表和大面积正文仍用实色 surface。玻璃必须同时保证文字可读，不能为折射牺牲对比度。 | 首页有壁纸氛围，浏览器有轻量悬浮底栏，二级页清楚稳定；不再每页各自理解“磨砂”。 |
| 圆角 | 保留现有 **20 / 24 / 28dp** 半径体系，将大面从普通圆角升级为连续曲率；胶囊继续 50%。不透明面 smoothing **0.8**，SDF 玻璃面 smoothing **1.0**。 | 角部更软、更连续，但卡片尺寸和布局不变化；不是简单把圆角越拉越大。 |
| 色彩 | 只有一个 primary 强调色；普通内容使用 surface/onSurface，辅助文字使用 onSurfaceVariantSummary，destructive 才使用 error。发丝线统一 onSurface **8%**。 | 当前标签、新建主按钮等少数重点更明确；页面不再同时出现多种蓝框、白罩、灰板。 |
| 层次 | 三层模型：**氛围背景 → 内容卡 → 悬浮 chrome**。用材质、明度和内描边分层，不用外部阴影堆层级。 | 前后关系一眼可懂；深色不脏、浅色不发灰，滚动时内容可进入栏下但不撞标题。 |
| 动效 | 完全遵循 `ANIMATION_RULES.md`：宏观转场同一 spring 主进度，spring 后不叠贝塞尔；大面无过冲，小反馈克制。 | 首页、标签页、二级页像同一个系统；可打断、不跳位，视觉变化与运动节奏不再各自为政。 |

### 1.2 不追求“玻璃越多越好”

目标不是 Luna 截图复刻，也不是 HyperOS 光效堆叠。Allegro 的识别度应来自：

1. 壁纸/网页氛围与柔光玻璃的连续衔接；
2. 20/24/28dp 连续曲率轮廓；
3. 四档字号、六档间距和单一强调色；
4. 可打断、同进度的物理转场。

**验收**：把首页、标签页、设置页截图并排时，圆角、标题、行高、描边和主按钮像同一套产品，而不是三个独立皮肤。

---

## 2. 分模块方案

### 2.1 设计令牌：先消除“同名不同值”和私有样式

**位置**

- `ui/theme/Tokens.kt:5-29`
- `ui/theme/Dimens.kt:12-66`
- `ui/theme/Shapes.kt:12-35`
- `ui/theme/Squircle.kt:18-26`
- `ui/theme/BrowserTheme.kt:27-43`

**具体改法与样式值**

1. **间距只留一个来源**：以 `Spacing` 为准，固定 `4 / 8 / 12 / 16 / 20 / 32dp`。当前 `Tokens.kt:11` 的 `Spacing.xl=24dp` 与 `DESIGN_SYSTEM.md` 的 20dp 不一致，目标统一为 **20dp**；`Dimens.Spacing*` 逐步变成兼容别名，页面不再混用两套。
2. **尺寸**：页面边距 12dp、分组间距 12dp、行最小高 60dp、顶栏内容高 56dp、胶囊常规最小高 40dp、标签页主胶囊 52dp。行首/行尾由当前 18/14dp 收到 **20/16dp**。
3. **圆角**：`Card=24`、`Tile=20`、`Panel=28`、`FloatingPanel=28`、`RowHighlight=16`、`Indicator=6`、`Capsule=50%` 全部保留。大改曲率，不改这些布局半径。
4. **Squircle 双通道**：
   - 不透明卡/面板：`Modifier.squircle(radius, smoothing=0.8f)`；
   - 玻璃：`GlassShape(radius, smoothing=1f)`，让 SDF mask、边缘受光和折射共用轮廓；
   - 不再给同一玻璃面叠一个普通 `clip(RoundedCornerShape)` 作为最终轮廓，避免边缘两圈抗锯齿。
5. **色彩语义**：
   - 实色内容卡：`surface 100%`；需要叠在氛围上的轻卡：`surface 88%`；
   - 普通发丝线：`onSurface 8%`；选中描边继续 primary **85%**；
   - primary 只用于主按钮、当前态和加载进度；error 只用于关闭/删除语义；
   - 深浅色玻璃用 `GlassDefaults.style(isDark)` / `GlassMaterials.forTheme(...)`，页面不得写死白色玻璃。
6. **首页壁纸色令牌**：把 `HomeScreen.kt:253-260,383-399` 的私有 ink/frost 收到主题层。保留现有亮壁纸深字 `#141414`、暗壁纸白字，辅助透明度固定 **62% / 42%**；页面只读 `HomeInk` / `HomeInkDim` / `HomeGlass` 等语义，不再自行拼颜色。
7. **字号只有四档**：`Title 20sp / SemiBold`、`Body 16sp`、`Secondary 13sp`、`Caption 12sp`。首页 19sp 标题归 Title，15sp 行标题归 Body，12sp 副标题归 Caption；标签数 11sp 归 Caption。

**预期看到什么**

- 页面边线、行高和标题基线一致；首页不再比设置页多一套 19/15/14sp 字号。
- 卡片角部更柔和，但没有整体变胖、变小或飞行目标偏移。
- 深色模式不再误用固定浅色 GlassStyle，壁纸上的文字仍跟随壁纸明暗。

**风险与回退**

- `Spacing.xl 24→20` 会改变首页 section 顶部留白和现有空态 padding，必须在这两个调用点分别截图对比；迁移期先保留旧值，不能接受时只回退对应调用点，不回退整个令牌体系。
- Squircle clip 与普通 border 轮廓可能不一致；首阶段只在 `ShaderSmokeScreen`/设置试点验证，不能全项目直接替换。
- 回退以令牌文件为单位；保留旧 `Dimens` 别名直到所有页面迁移完成，避免中途编译断裂。

---

### 2.2 组件库：七个组件成为真正唯一入口

**位置：`ui/design/AllegroComponents.kt`**

| 组件 | 当前问题 | 目标改法与样式值 |
|---|---|---|
| `AllegroTopBar` (`75-164`) | 已支持玻璃，但固定使用 `CommonMediumRegularLowLight`，深色的主题选择不完整；fade 与玻璃逻辑只在这里可用。 | 保持 56dp、标题整行居中和现有 **28dp / 55%** 栏下渐变。玻璃改为 `GlassDefaults.style(isDark)` + `puredThinGlass(isDark)`；无 Backdrop 时用 surface 实底/透明声明，不能假装有模糊。 |
| `AllegroIconButton` (`168-184`) | 44dp 同时是视觉与命中区，低于 48dp 最小触摸目标。 | **44dp 视觉圆 + 48dp 透明命中区**，图标 20dp；统一 `Motion.Press`，不加外部阴影。Primary/Neutral 只改背景与内容色。 |
| `AllegroCard` (`191-209`) | 只有实色 `Surface(Shapes.Card)`，注释写 squircle 但实际是普通 Shape；首页无法复用。 | 增加 `Solid / Glass` variant。Solid：surface + 24dp squircle 0.8；Glass：24dp `GlassShape` 1.0 + 共享 Backdrop。可选 1dp/onSurface 8% 内描边；禁止 elevation。 |
| `AllegroRow` (`230-301`) | 已是较完整行组件，但仍有私有 10dp 垂直 padding 和 18/14dp 缩进。 | 最小高 60dp、行首 20dp、行尾 16dp；标题 Body 16sp、摘要 Secondary 13sp；点击/长按仍由组件提供，页面不得再加 clickable。 |
| `AllegroPillButton`（补齐） | 旧 `PillButton` 和标签页新建胶囊仍在页面外自造。 | `Shapes.Capsule`；Regular 最小 40dp，Large 52dp；Body 16sp；Primary=primary/onPrimary，Neutral=surface 86%/onSurface。 |
| `AllegroSheet`（补齐） | `MiuixSheet` 仍独立维护材质、标题和拖拽结构。 | 先包装现有实现，不重新写手势；`Shapes.Panel` 顶部 28dp，Solid/Glass 两档。无可靠 Backdrop/快照时必须 Solid。 |
| `AllegroEmptyState`（补齐） | 各页面仍直接摆图标和文字。 | 图标 32dp、标题 Body、说明 Secondary；内容切换 `Crossfade(Standard)`；不添加装饰性循环动画。 |

**预期看到什么**

- 设置页、首页和标签页使用同一组件后，按钮按压、卡片圆角、行文字和空态切换完全一致。
- 顶栏标题始终真正居中；内容滚到栏下时有柔化渐变，不出现生硬接缝。
- 小图标更容易点中，但视觉尺寸没有膨胀。

**风险与回退**

- 共用组件改动可能同时影响多页。先新增 variant/参数并保持默认行为不变，只在设置页试点；旧组件待全部迁移后再删。
- `AllegroSheet` 首版只做委托，不改 MiuixSheet 手势和动画；若玻璃异常，切回 Solid，不回滚业务内容。
- 任何页面迁移后若长按丢失，立即回退该页，不通过另加 clickable 掩盖组件缺陷。

---

### 2.3 首页：从“占位卡片集合”变成壁纸上的三层内容

**位置：`ui/HomeScreen.kt`**

**结构与组件（`154-244`）**

1. 水平边距由 16dp 统一为 **12dp**；section 顶部间距使用 **20dp**、标题到底部卡 **8dp**。
2. 保留“隐私 → 最常访问/最近 → 书签”的信息顺序；删除默认首页的 **AI 助手 / AI 产物占位卡**（`232-241`），功能真正存在后再以同一组件加入。
3. 所有 `GlassCard` 改用 `AllegroCard(Glass)`；`SiteRow` 改用支持壁纸语义色的 `AllegroRow` variant，点击回调不变。
4. SectionHeader 使用 **Title 20sp / SemiBold**，“查看全部”使用 Secondary 13sp；去掉私有文字阴影，依靠壁纸 scrim 与 ink 令牌保证可读。
5. 首页进入只保留 `Motion.enter(Standard)` 和小组件 0.96→1 的克制反馈，不为五张卡分别做长错峰。

**材质与色彩（`253-460`）**

- 玻璃卡保留内嵌 miuix `Modifier.glass`，材质按**壁纸明暗**选择 Light/Dark，而不是只看系统深色。
- 目标磨砂叠色：亮壁纸白色 **32%**、暗壁纸黑色 **36%**（替代当前 62% / 40% 的重白罩/黑罩）；该颜色只在主题语义令牌中定义。若文字对比不足，优先升到 40% / 44%，不加文字阴影或外阴影。
- 默认壁纸继续使用**径向渐变而不是全屏 blur**。光斑由三团减为两团：primary **45%** 位于左上，现有青色 **28%** 位于右下，移除橙色第三光斑；色彩值只留在主题令牌。
- Scrim 简化为两段并纳入首页语义色令牌：亮壁纸黑色顶部 **12%** → 底部 **20%**；暗壁纸黑色顶部 **36%** → 底部 **44%**。与玻璃叠色分阶段验收，不一次同时调。
- `layerBackdrop` 仍只记录“壁纸 + scrim”（`144-152`），卡片不得进入采样层，避免自采样。

**预期看到什么**

- 首页更短、更安静，壁纸成为主角；隐私与常用网站仍是第一眼可操作内容。
- 卡片能透出柔和颜色但不显脏，标题和网站行在任何壁纸上都清楚。
- 默认首页从多彩光斑变成更克制的双色柔光；没有新增全屏离屏模糊。

**风险与回退**

- 删除 AI 占位是可见内容变化，需要在发布说明单列；若产品仍需保留入口，只回退该两块，不影响其他改版。
- 亮壁纸降低白罩后可能文字变浅；按 32%→40% 单变量调整，不改玻璃 IOR 来“修对比度”。
- 回退仅恢复 `HomeScreen.kt`；仓库观察、最近关闭读取和打开链接逻辑不动。

---

### 2.4 浏览器根：底栏从整面磨砂条变成悬浮操作 Dock

**位置：`ui/BrowserScreen.kt:584-930,1233-1261`**

**具体改法与样式值**

1. 底栏外侧增加 **水平 12dp、底部 12dp + navigationBars** 的悬浮间距；内部 Dock 使用 **28dp** 连续圆角，最小内容高 **56dp**。不再让渐变磨砂直接贴满屏幕两侧。
2. Dock 仍使用现有事件驱动 `frost` 小快照，叠加 surface 渐变：顶部 **68%**、底部 **94%**；加 1dp/onSurface 8% 内描边，不加外部阴影。
3. 地址输入框圆角 **22dp→24dp**，与 `Radius.field` 一致；进度环路径同步使用 24dp，线宽 **2.5dp**、primary **95%** 不变。不得给 Miuix TextField 套固定 height。
4. 后退/标签/更多按钮统一为 **48dp 命中区**，视觉图标 20dp；聚焦展开使用 `Springs.Snappy`，保持可打断。标签数文字 **11sp→Caption 12sp**，边框 22dp→24dp，1.5dp/onSurface。
5. 进度追赶/完成改用 `ANIMATION_RULES` 的 Standard/Quick 语义；减少动画时停用流光，只保留确定进度的必要显示。
6. 保留 72dp 横滑切标签阈值、现有焦点/IME 逻辑、快照归属和加载状态；只改呈现与令牌，不改控制器。

**预期看到什么**

- 底栏像一块轻盈悬浮 Dock，网页四角和底部内容不再被一条满宽灰板压住。
- 地址栏、进度环、标签数和按钮共用一套圆角/字号/按压；聚焦时两侧按钮连续让位。
- 滚动与加载时磨砂仍跟随，但静置不新增捕获；键盘弹起和收起不跳位。

**风险与回退**

- 悬浮 Dock 改变 `barBounds` 和磨砂采样区域，必须核对截图位置；不能把 WebView 祖先接入 Backdrop。
- 底部留白会改变可见网页面积；用户若更偏好满宽底栏，回退 `bottomBar` 容器即可。
- IME、系统返回收键盘、横滑切标签、视频全屏必须逐项验证。任何异常只回退 `BrowserScreen.bottomBar`，不碰 WebView 宿主。

---

### 2.5 标签页：沿用已验证层次，统一连续曲率与组件

**位置：`ui/TabSwitcherOverlay.kt`**

**具体改法与样式值**

- 背景保持 `198-237`：stub **26%** + surface 纵向 **10%→48%**，正常绘制、不挖洞；不新增全屏 Backdrop。
- 顶栏 `485-543` 迁入 `AllegroTopBar` 的 Floating variant：surface **78%**、1dp/onSurface 8%、28dp 连续曲率；**68dp 总高不变**。
- 网格 `553-605` 保持两列、页面 12dp、间距 8dp；`gridCardRect` (`403-421`) 完全冻结。
- 卡片 `713-944` 使用 Tile **20dp / squircle 0.8**，外层 surface **88%**；普通卡 1dp/onSurface 8%，当前卡继续 **2dp/primary 85% + primary 6%**，无外部阴影。
- 标题保留当前上行 4dp、下行 2dp、水平 8dp，字号 13sp；关闭保留 **48dp 命中区 + 28dp 视觉圆**。
- 底部 `608-682` 迁入 `AllegroPillButton(Large)`：新建 primary 92%，隐身/完成 surface 86%，最小高 52dp。
- 飞行 `321-370` 保持 `e=p`、全分辨率快照和窗口/内容补偿；宏观进度按动画规则统一，不为新材质添加额外 Easing。
- 最近关闭与排序继续使用 Solid Sheet，不因为组件迁移改成玻璃。

**预期看到什么**

- 标签页与首页、设置页圆角和按钮语言一致，但网页预览仍是绝对主体。
- 当前标签一眼可辨，普通卡边界干净；标题不裁切，关闭更易点。
- 飞行落点、快照清晰度和首行位置与改版前完全一致。

**风险与回退**

- Tile 曲率变化必须与飞行末端的 20dp 轮廓一起对照；若出现边缘接缝，飞行先保留原圆角，卡片新曲率单独回退。
- 顶栏迁移不能改变 68dp；标题区也不能额外加高，否则后续行的飞行目标会偏。
- 回退仅恢复 `TabSwitcherOverlay.kt` 的组件/Modifier；快照、数据和手势回调不动。

---

### 2.6 二级页：统一“内容穿透玻璃栏 + 实色内容卡”

**位置**

- `ui/design/AllegroComponents.kt`
- `ui/screens/ScreenScaffold.kt:56-115`
- `ui/nav/BrowserNav.kt:29-43`

**具体改法与样式值**

1. 页面根继续由统一外壳提供不透明 `background`；内容层先 `layerBackdrop` 再 `background`，顺序不能反。
2. 每页迁移时使用 `contentUnderBar=true` + `allegroContentPadding()`：首项留出状态栏 + **56dp** 顶栏，后续滚动可进入栏下；不得双重 padding。
3. 顶栏使用共享 Glass preset，底部 **28dp / 55%** 渐变化开接缝；内容卡使用 **Solid 24dp squircle**，不让整页所有卡片都折射。
4. 设置/书签/历史/下载等全部使用 AllegroCard + AllegroRow；页面 12dp、分组 12dp、行 60dp、行首/尾 20/16dp、发丝线 onSurface 8%。长页继续 LazyColumn。
5. 导航继续 `NavTransitions.MiuixDefault`，一次性转场使用 **Long 320ms**；不换 Modal，不在页面手写另一套推入形状。
6. 参考 Luna 将效果数据化，但第一轮只集中现有参数：`backgroundScaleDrop=0.06`、`dimAmount=0.08`、`motion=Long 320`、`blockInputDuringTransition=false`。裁角继续跟随库默认，不直接照搬 Luna 的 50% 暗化或强裁角。

**预期看到什么**

- 所有二级页标题、返回键、卡片和行一致；滚动时内容在玻璃栏下柔化消失，而不是被硬切。
- 推入/返回统一 320ms，背景只轻微后缩和 8% 压暗；无白闪、无网页重载。
- 设置页作为首个试点通过后，再机械推广到其他页面。

**风险与回退**

- `contentUnderBar` 与顶部 padding 配错会遮首项或留下双倍空白；每页单独截图，不把多页批量改动合成一次验收。
- Backdrop 录制继续 **120ms 节流**；若滚动卡顿，先查录制与列表结构，不用关闭上一页绘制掩盖问题。
- 回退单页到旧 ScreenScaffold 参数；导航栈、路由和返回逻辑不改。

---

## 3. 从 Luna 学到的实现，如何落到现有 miuix 栈

### 3.1 Squircle SDF：复用已有距离场，不再复制 shader

**现有证据**

- `material/agsl/MaterialAgsl.kt:30-70` 已有 `roundedBoxSdf`、`supercircleSdf`、四角 radii 和 `in_smoothing`。
- `material/GlassShape.kt:29-35,89-125` 已把半径和 smoothing 作为形状数据。
- `ui/theme/Squircle.kt:18-26` 已有不透明面的 `squircleClip` 入口，默认 smoothing 0.8。

**落地方式**

1. 玻璃卡、浮动面板只传 `GlassShape(radius, smoothing=1f)`；折射、mask、edge、reflect 共用 SDF。
2. 不透明卡用 `squircle(radius, 0.8f)`；按钮和胶囊仍用普通圆角，避免小尺寸无效开销。
3. 内容若必须 clip，使用同一半径/曲率的 squircle，不再在最外层补普通 RoundedCornerShape。
4. 首轮固定 smoothing，不动画 SDF 参数；先确保静态边缘一致，再考虑面板形变。

**预期**：斜角和圆弧过渡更自然，边缘没有双环、毛刺或玻璃外漏。
**风险/回退**：不同 GPU 的抗锯齿需用 ShaderSmokeScreen 验证；异常时该组件恢复普通 Shape，其他组件不受影响。

### 3.2 Kawase 式多级模糊：使用现有下采样金字塔

**现有证据**

- `blur/DrawBackdropModifier.kt:513-583` 已串联 half → Downsample4x → Downsample2x → remainder。
- `blur/internal/Shaders.kt:349-378` 已有 2x 四点与 4x 十六点采样。
- `blur/BackdropEffects.kt:43-96` 已有半径缓存、量化层级和效果链缓存。
- `blur/LayerBackdropModifier.kt:24-25,63-73` 已有 **120ms** 录制节流。

**落地方式**

- 首页和二级页顶栏直接通过现有 `Modifier.glass` / Backdrop 使用，不在业务层另写 Kawase。
- 固定材质 blur 档位，避免每帧改变半径导致缓存和采样层级反复变化。
- 噪点默认继续按性能选择；当前 `noiseCoefficient=0` 的调用不为了“像 Luna”强行开启。只有真机出现色带才在共享 preset 评估 **0.0045** 既有默认值。
- 浏览器网页底栏继续使用小区域、事件驱动快照；不为它复制一条全屏 Kawase 链。

**预期**：模糊柔和、没有明显色带和层级跳变，滚动时不因每帧重录整页而卡顿。
**风险/回退**：模糊异常先回退共享 preset 或 GlassQuality，不改下采样 shader；禁止引入同包 Maven 与内嵌源码重复。

### 3.3 玻璃 8 轴：做语义预设，不做第二套引擎

`material/GlassStyle.kt:22-32` 已有 `blend / inner / edge / reflect / light / refract / background / blur` 八轴。当前首页和顶栏直接使用 `CommonMediumRegularLowLight` + `puredThinGlass`，已经具备基础。

| 预设 | 数据来源 | 目标调整 | 用途 |
|---|---|---|---|
| `AllegroGlass.Chrome` | `GlassDefaults.style(isDark)` + `puredThinGlass(isDark)` | 保持现有 **20dp material blur**；顶栏 shape 0，浮层 shape 28；noise=0 | 顶栏、菜单、允许的悬浮 chrome |
| `AllegroGlass.HomeCard` | 同一主题 preset | 首轮只把 `refract.ior` 从 CommonMediumRegularLowLight 的 **3.0** 降到 **1.5**；其余七轴不变，玻璃叠色由首页语义令牌负责 | 首页内容卡，减少文字后的画面扭曲 |
| `AllegroGlass.Off` | 无 Backdrop / 用户关闭材质 | surface **92%** + 1dp/onSurface 8%，无折射、无实时模糊 | 技术回退与减少材质场景 |

**执行纪律**

- 页面只能选择 `Chrome / HomeCard / Off`，不能逐页修改八轴。
- 新增预设必须说明改变哪一轴、为什么、预期画面；不允许复制整份 GlassStyle 后随意改十几个值。
- `GlassQuality` 管材质档位，`Motion.reduceMotion` 管运动；不要新增第三套相互冲突的降级判断。
- 玻璃捕获层只包含背景，不包含玻璃自身；WebView 及其祖先不接入。

**预期**：同一玻璃在首页、顶栏和菜单中表现一致；首页卡片少扭曲，关闭材质后仍有清楚实色界面。
**风险/回退**：IOR 调整可能降低“玻璃感”，只回退 HomeCard 的 `refract` 字段；Chrome 和底层 shader 不动。

### 3.4 动效与转场数据化：借类型约束，不改既定数值

- 保留 `Motion.kt` 现有五档时长、Easing、Tabs/Lists/Springs 全部数值。
- 可在后续无视觉变更阶段用 sealed `Spring/Tween` 描述 spec，并增加开发期断言：阻尼 <1 必须显式承认允许过冲。现有 Cards、Lists、Snappy、Bouncy 属于显式允许；Gentle/Snap 默认禁止过冲。
- 不断言用户 release 运行时崩溃；用单测/debug 检查阻止新页面制造全屏果冻。
- 二级页效果集中描述 motion、scaleDrop、dimAmount 和输入策略；页面不再各自写一份。

**预期**：视觉不变，但新增不符合规则的弹簧会在开发/测试阶段被发现；导航效果不再散落。
**风险/回退**：这是类型迁移，必须独立于 UI 改版交付；保留旧工厂适配层，直到调用点迁移完成。

---

## 4. 分阶段实施：大改拆成可独立交付的小版本

| 阶段 | 只做这一件事 | 预期真机验收 | 风险与回退 |
|---|---|---|---|
| P0 令牌与材质预设 | 新增 Chrome/HomeCard/Off 预设和兼容别名，只记录 Spacing.xl 冲突，不改现有值或业务调用点；在 ShaderSmokeScreen 展示 | 业务页面视觉完全不变；测试页能看到 20/24/28dp 连续圆角与深浅色玻璃 | 只影响新代码；异常删除预设，业务无需回滚 |
| P1 组件与设置试点 | 补齐组件 variant，设置页单独迁移 TopBar/Card/Row | 设置页标题居中、行高一致、卡片软圆角；返回/长按/开关全部正常 | 只回退 Settings 调用；共享组件默认行为不变 |
| P2 首页结构与排版 | 首页迁到共享 GlassCard/Row，四档字号、12dp 页边距，移除 AI 占位；暂不改壁纸 scrim | 首页更短、更整齐，链接和隐私入口不变，玻璃文字可读 | 只回退 HomeScreen 结构与组件调用 |
| P3A 首页玻璃叠色 | 只把亮/暗壁纸叠色调到 32%/36%，不改 scrim、光斑或 Backdrop | 卡片折射更清楚，文字仍可读；无自采样 | 对比不足只回退/调整语义 alpha，其他首页参数不动 |
| P3B 首页 Scrim | 只把四段黑罩改成两段语义渐变 | 亮/暗壁纸文字仍清楚，背景不过灰、不过黑 | 只回退 Scrim；卡片和光斑保持上一阶段 |
| P3C 默认壁纸光斑 | 只把三团径向光斑减为两团；不新增全屏 blur | 默认首页更克制，无新增离屏和白闪 | 只回退 DefaultBackdrop 的光斑参数 |
| P4 浏览器 Dock | 只改 BrowserScreen bottomBar 容器、地址框和按钮样式/令牌 | 悬浮底栏对齐、进度环不裁切，IME/横滑/加载/视频正常，静置零新增回读 | 回退 bottomBar；WebView 宿主与快照控制器不动 |
| P5 标签页 | 迁移组件和连续曲率，冻结 gridCardRect/68dp 顶栏/标题行高/快照 | 标签页与全站同语言，飞行落点不变，当前态清楚，按钮更好点 | 曲率接缝则回退 Tile；其他页面不受影响 |
| P6 二级页推广与收口 | 设置试点通过后逐页迁移；逐调用点完成 Spacing.xl 20dp 收口，最后集中导航效果并删除旧组件/别名 | 每页独立截图通过，320ms 进出一致，无双重 padding、白闪、长列表卡顿 | 每页可单独回退；旧组件最后才删，避免中途无退路 |

**每阶段共同门槛**：构建成功；深浅色、大字体、减少动画各过一次；无 adb 时由用户按“预期看到什么”验收；发布说明写清单项回退。上一阶段未确认，不进入下一阶段。

---

## 5. 明确不动的部分

1. **浏览器核心**：不改 `BrowserController`、WebView 创建/复用池、TabWebView 生命周期、加载/返回/JS 注入、渲染进程恢复。
2. **数据层**：不改 Room、SharedPreferences、Repository、下载/同步/广告过滤/阅读器数据结构；UI 只消费现有状态与回调。
3. **导航事实源**：栈底 BrowserRoot、路由、push/pop 规则不变；只收拢呈现参数，不换 Activity 架构，不引入 Hilt。
4. **标签快照与几何**：`gridCardRect`、fullShot 归属、异步序号、先抓后开、过期回调丢弃、卡片 activeShot 选择全部不动。
5. **WebView 层级与性能红线**：不把 WebView 或祖先接入玻璃离屏；不新增逐帧 PixelCopy、全屏实时模糊或常驻 GPU 回读。
6. **历史回归修复**：不换 NavTransitions.Modal，不停画转场中的首页，不颠倒 layerBackdrop/background，不给 Miuix TextField/Button 固定 height，不在 draw 中调用 composable。
7. **依赖边界**：不引入新图片/网络/动画库，不让内嵌 miuix 与同包 Maven 重复；squircle 继续使用现有依赖，SDF/模糊继续使用内嵌源码。
8. **可访问性与交互**：现有 contentDescription、长按、拖拽、横滑、返回、TalkBack 顺序不得因换组件丢失；48dp 命中区只增不减。

---

## 6. 最终视觉验收对照

大改完成后，应在同一设备、同一主题下拍以下对照，而不是只看单张漂亮截图：

- **首页 / 标签页 / 设置页并排**：Title 20sp、Card 24dp/Tile 20dp、12dp 页边距、onSurface 8% 发丝线一致。
- **浅色 / 深色**：玻璃不使用错误主题预设，文字和辅助色可读，窗口底色切换不闪白。
- **默认壁纸 / 亮照片 / 暗照片**：首页 ink 与 scrim 正确，玻璃不脏，无自采样。
- **静止 / 滚动 / 加载 / IME**：底栏磨砂不错位，进度环连续，按钮不裁字，视频与输入法正常。
- **打开 / 中途反向 / 关闭 / 快速连点**：同一主进度，无速率分裂、无位置跳变、无残留遮罩。
- **正常 / 减少动画 / 低 RAM / Glass Off**：信息和功能完整，装饰效果按规则消失，不出现空白页。

任何一项失败都回到对应阶段单点回退；不要用“再叠一层阴影/模糊/动画”掩盖结构问题。
