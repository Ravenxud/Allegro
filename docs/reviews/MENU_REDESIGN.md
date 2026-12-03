# Allegro 菜单 UI、动画与性能重设计方案

> 范围：App 主菜单、网页元素上下文菜单、标签卡 AnchoredMenu、标签页顶栏溢出菜单，以及共用的 Sheet/SheetRow/SheetGrid 和网页磨砂快照。
> 本文只读分析并给出目标方案；没有修改代码或真机验证。行号以当前检出为准。
> 原则：先消除重复动画、等待抓帧和主线程模糊，再统一视觉。所有动效遵循 `ANIMATION_RULES.md`，材质借鉴 Luna 的数据化思路，但不另写一套玻璃引擎。

## 核心诊断

1. **主菜单和上下文菜单有双层进出场**：`BrowserScreen` 的 `AnimatedVisibility` 与 `MiuixSheet` 内部的 `AnimatedVisibility` 同时滑动/淡入淡出。
2. **网页菜单首击被快照阻塞**：点击后先整窗 PixelCopy，再发布菜单；`captureForSheet` 回调还在主线程做 480 宽、3 遍 boxBlur。
3. **小菜单缺少完整退出**：`AnchoredMenu` 在 `expanded=false` 时立即从组合移除，只能看到进场，不能看到可逆退出。
4. **滚动会造成不必要重组和抓帧竞争**：`sheetScrollDelta` 在 BrowserScreen 组合期读取；可见滚动同时存在 200ms 周期刷新、220ms 停滚补抓，且没有整窗快照 in-flight 合并。

推荐交付顺序：**统一动画状态源 → 抓帧后台化/合并 → 即时反馈与绘制态优化 → 主菜单与上下文菜单视觉 → AnchoredMenu → 顶栏溢出菜单**。

---

## 1. 菜单现状清单

### 1.1 App 主菜单

| 方面 | 当前实现 | 问题 / 机会 |
|---|---|---|
| 触发 | `BrowserScreen.kt:911-917`：网页时先 `captureForSheet { showAppMenu=true }`，首页直接打开；`Overlays.kt:201-222` 当前走普通 MiuixSheet，`useDialogWindow=false`。 | 网页首击反馈依赖整窗抓图与模糊完成，不能满足“100ms 内看到反馈”的目标。 |
| 内容 | `Overlays.kt:147-199`：19 个 SheetItem，4 列、每页 12 个；第二页 7 个，设置按钮在右上。 | 页面操作、浏览导航、设置/主题混排，用户主要依赖记位置；分页没有语义标题。 |
| 材质 | `MiuixSheet.kt:152-213`：首页可用 Backdrop 玻璃；网页用整窗模糊 bitmap，底对齐绘制，再叠 surface **55%**；无快照时 surface **72%**。 | 语义合理，但无快照/抓图失败的 72% 纯色不一定够可读；材质状态没有统一数据类型。 |
| 布局 | `MiuixSheet.kt:341-493`：56dp 圆、24dp 图标、12sp 标签、104dp 格高；4 列，页面指示点 6/7dp。 | 白色圆底 **92%** 在玻璃上较重；19 个入口可分组但当前未分组。 |
| 动画 | BrowserScreen `1053-1057` 再做一次 Quick 淡入 + Standard 四分之一屏滑动；Sheet `108-120` 又做全高 spring(0.9,320) 滑动 + Quick 淡入。格子另有 18ms 逐项 delay + Tabs.Cards (`435-456`)。 | 双层位移与透明度，加上逐格独立时钟，进出场速率和总时长难以预测。 |
| 背景联动 | 面板外点击层只有透明度过渡，不绘制 dim；滚动时快照通过 `scrollOffsetPx` 平移。 | 可以保持网页位置，但缺少统一、轻量的模态层级提示。 |

### 1.2 网页元素上下文菜单

| 方面 | 当前实现 | 问题 / 机会 |
|---|---|---|
| 触发 | `WebViewBrowserController.kt:1153-1168`：长按后先抓帧，再 `_menu.value=request`；BrowserScreen `1010-1025` 保留 lastMenu 以完成退出。 | 与主菜单一样等待；URL、tab 归属和新旧快照需要在异步返回时绑定。 |
| 结构 | `Overlays.kt:82-108`：与主菜单共用 Sheet，title 是完整 URL，ActionRegistry 生成 SheetRow。 | 可复用性好；但长 URL 只有一行 15sp 次要文字，可读性一般。 |
| 行 | `MiuixSheet.kt:506-527`：固定 60dp、水平 20dp、15sp 标题、13sp value。 | 固定高度对大字体不友好；15sp 与设计系统 Body 16sp 不一致。 |
| 动画/材质 | 与主菜单相同，BrowserScreen `1010-1013` 与 Sheet 内部重复驱动。 | 需要与主菜单共用单一进度和材质策略，但动作列表保持原顺序。 |

### 1.3 标签卡 AnchoredMenu

| 方面 | 当前实现 | 问题 / 机会 |
|---|---|---|
| 结构 | `AnchoredMenu.kt:47-80`：Popup，宽 232dp，优先锚点下方、空间不足翻上方。 | 定位逻辑完整，应保留；transformOrigin 可随上/下方向改变。 |
| 材质 | `66-78`：surface 实色、28dp FloatingPanel、**12dp 外部阴影**。 | 与全站“内描边分层、少用外阴影”的方向不一致；不需要为它新增 Backdrop。 |
| 行 | `MenuActionRow.kt` 同文件 `114-137`：水平 16dp、垂直 13dp、20dp 图标、15sp 文案。 | 建议统一为最小 52/60dp 语义行、16sp Body；删除动作应有分组与 error 色。 |
| 动画 | `53-59` 未展开直接 return；进场 Animatable 从 0 重新播放，spring(0.9,480)，缩放 0.92→1 + 淡入。 | 无退出、连续开关会重播；scale 起点偏大，且与 Sheet 的弹簧不是同一语义。 |

### 1.4 标签页顶栏溢出菜单

- `TabSwitcherOverlay.kt:687-707`：与最近关闭/排序共用 `MiuixSheet(solid=true)`，两个 SheetRow。
- 好处：不抓网页快照、不需要玻璃，结构简单。
- 问题：标题样式仍是 Sheet 私有 15sp 次要色，行样式与其他菜单不统一；应复用统一 Sheet 动画与实色材质，**不要为了统一而给它加网页玻璃**。

### 1.5 快照与滚动性能链

| 位置 | 当前成本 |
|---|---|
| `WebViewBrowserController.kt:1177-1195` | 每次整屏 decor PixelCopy，随后 `blurForSheet`；Activity/decor 无效的早退路径不一定回调 onReady。 |
| `1251-1281` | 每次按全屏尺寸创建 ARGB bitmap，失败路径有 recycle；成功后才进入缩小/模糊。 |
| `1352-1377` | 宽 480 降采样，复制一份 bitmap，再分配两个 `w*h IntArray` 做 3 次横/纵 boxBlur；当前在 PixelCopy 主线程回调里执行。 |
| `1322-1346` | 可见滚动时先平移快照，停滚 220ms 补抓，连续滚动最多每 200ms 抓一次；没有整窗 in-flight/dirty 合并，隐藏时也只改 flag，未取消已排队的 idle task。 |
| `BrowserScreen.kt:231-250` + `MiuixSheet.kt:197-200` | scroll delta 先 collectAsState 再作为 Int 传入，滚动事件会触发组合；最终只是在 drawBehind 里用该值平移图片。 |

---

## 2. UI 重设计：统一语义，而不是四种菜单强行同形

### 2.1 统一材质模型

在菜单组件层定义三档语义材质（可由数据类/sealed 描述），页面只声明场景，不各自拼背景：

| 材质 | 样式值 | 适用 | 降级 |
|---|---|---|---|
| `Solid` | surface **96–100%**，Panel 顶部 28dp / Floating 28dp；1dp/onSurface 8% 内描边；无实时模糊 | 顶栏溢出、标签卡菜单、无快照、减少材质、抓帧失败 | 永远是最终可用状态，不等待 bitmap |
| `SnapshotGlass` | 使用**本次打开对应的新鲜网页快照**，底对齐；surface **55%** 叠色保持现状；Panel 28dp | 网页上的主菜单、上下文菜单 | 抓帧中/失败先用 Solid；就绪后只做 Instant 120ms 颜色衔接 |
| `BackdropGlass` | 沿用现有首页 Compose Backdrop + appGlass，形状 28dp；不新增第二层捕获 | 首页上的主菜单/上下文菜单 | 无 Backdrop 自动 Solid，不显示灰板 |

实施纪律：

- 这三档是**语义统一**，不要求本阶段合并 `com.kyant.backdrop` 与内嵌 miuix 两套底层适配；后续再按总 UI 方案收口。
- Luna 的 8 轴 GlassStyle 用于共享玻璃 preset 的灵感，不给 AnchoredMenu 或 Solid Sheet 新增离屏。
- 玻璃圆角使用现有 GlassShape/连续曲率能力；实色面板可使用同半径 squircle。首版固定 smoothing，不动画圆角。

**预期看到什么**：网页菜单能透出当前网页的柔光色彩，首页菜单与首页玻璃一致；标签页溢出和卡片菜单仍然清爽、实色、易读，抓图失败也不会出现透明灰板。

### 2.2 共享布局规格

| 元素 | 目标规格 |
|---|---|
| 底部 Sheet | 顶部圆角 **28dp**，最大内容高度继续屏高 **58%**；拖拽条 **36×4dp / onSurface 24%**；导航栏 inset 不变 |
| 标题 | 普通命名菜单用 **Title 20sp / SemiBold**；URL 等上下文标题用 **Secondary 13sp**，最多 **2 行**；不再一律 15sp 次要色 |
| 列表行 | **heightIn(min=60dp)**，不用固定 height；水平 **20dp**；图标 **20dp**；标题 **Body 16sp**；value/说明 **Secondary 13sp** |
| 分组 | `SheetSection` 保持 **13sp / onSurfaceVariantSummary**，行首 20dp、上 12dp、下 4dp；分隔线 1dp/onSurface 8% |
| 网格 | 4 列、每页 12 个、格高 **104dp**；圆形图标底 **56dp**、图标 **24dp**、标签 **Caption 12sp**；圆底由 surface 92% 降为 **72%** |
| 选中态 | 图标圆底 primary **12%** + 1.5dp/primary **85%**；不使用外部发光；主题开关仍沿用 active 数据，不改变行为 |
| 按钮命中区 | SheetCircleButton 视觉 40–44dp，但透明命中区至少 **48dp**；统一 Motion.Press |

**预期看到什么**：文字不再被大行高裁切，标题/正文/辅助文字层级一致；玻璃上的圆形图标不再像一排排实心白盘，active 状态更清楚。

### 2.3 各菜单内容与层级

#### App 主菜单：保留两页网格，但让分页有语义

- 第 1 页建议命名为 **“页面”**：阅读、朗读、保存离线、分享、页面深色、桌面版、广告过滤、站点设置、元素选择、用户脚本、隐私报告、主题，共 12 项。
- 第 2 页命名为 **“浏览”**：首页、收藏、书签、历史、下载、离线页、标签组，共 7 项。
- 设置继续位于右上，不重复塞进网格；页标题用 Secondary 13sp，指示点保留 6/7dp。
- 顺序调整只涉及 `Overlays.kt:147-196` 的声明，不改各 action 回调。

**预期**：用户先看到与当前网页相关的操作，再到第二页找导航；设置不再与 19 个图标竞争注意力。
**风险**：老用户肌肉记忆受影响；必须单独交付，可只回退 item 顺序而保留新材质。

#### 上下文菜单：以目标 URL 为标题，动作保持原顺序

- `Overlays.kt:90-107` 保留 ActionRegistry 和 execute 逻辑。
- URL 标题改 Secondary 13sp、最多两行；动作行改共享 60dp 最小行高、20dp 图标、16sp 正文。
- 链接与图片不新增网络缩略图，不为了美观再抓一次目标资源。

**预期**：长按后先看清操作对象，再看到与主菜单一致的清晰动作列表；长 URL 不再只是一条被截断的 15sp 文本。

#### AnchoredMenu：轻量浮层，不做第二个 Sheet

- 保留 232dp 宽与上下翻转定位；surface **96%**、28dp、1dp/onSurface 8%，`shadowElevation` 从 **12dp→0**。
- 行使用水平 16dp、最小 **52dp**、20dp 图标、16sp 正文；复制成功仍显示 ✓ 600ms。
- “关闭其他 / 移动分组 / 复制链接”与最后的“关闭标签”之间加分隔线；最后一项图标和文字使用 error。

**预期**：菜单仍贴着卡片，但更轻、更克制；删除动作与常用动作有明确分组，退出时不会突然消失。

#### 顶栏溢出菜单：继续使用 Solid Sheet

- 与主菜单共用标题、行高、进出场和 dim 规则；最近关闭和排序行为不变。
- 不传 snapshot/backdrop，不新增抓帧；排序 SheetRow 的当前值仍用 Secondary 13sp。

**预期**：看起来与全站菜单同属一套系统，但没有多余网页透出或 GPU 成本。

---

## 3. 动画方案：一个菜单只有一个主状态源

### 3.1 底部 Sheet：删除双层驱动

**改哪里**

- `BrowserScreen.kt:1010-1025`：去掉 ContextMenu 外层 `AnimatedVisibility`。
- `BrowserScreen.kt:1053-1144`：去掉 AppMenu 外层 `AnimatedVisibility`。
- `MiuixSheet.kt:97-135`：由内部统一 transition 负责面板、遮罩与内容进度；lastMenu/visibleState 保留，确保退出内容仍在。

**目标参数**

| 通道 | 进入 | 退出 |
|---|---|---|
| Sheet 位移 | `Motion.Springs.Gentle`（1/260），从底部当前位置进入，大面无过冲 | `Motion.spec(Standard=200, Accelerate)` 滑出 |
| Sheet 透明度 | `Motion.enter(Quick=160)` | `Motion.exit(Instant=120)` |
| 背景联动 | 同一主 `p` 驱动黑色 **0→8%** 遮罩；网页不做额外缩放/离屏 | 同一 `p` 反向回 0 |
| 网格内容 | 首版跟随 Sheet 主 `p`，取消每格独立 delay/spring | 与 Sheet 同步，不逐项滞留 |

`MiuixSheet.kt:435-456` 的 18ms 独立延迟和 Tabs.Cards 首版删除。若真机仍需要错峰，只能在同一 `p` 上为前 4 格做最大 **0.12p** 的局部窗口，不允许每格自己开协程。

**预期看到什么**

- 面板只滑一次、只淡一次，不再“外层走一段、内层又走一段”。
- 背景只轻微压暗 8%，网页仍保持原位置；连续打开/关闭 5 次不会叠两层或越变越慢。
- 主菜单 19 个图标作为整体落位，不在面板停稳后继续逐格弹跳。

**风险与回退**

- 单层动画会改变既有节奏，这是修复目标；先保持材质与布局不变单独验收。
- 若退出内容消失，检查 lastMenu/visibleState，而不是把外层动画加回来。
- 回退 BrowserScreen 两处 wrapper 与 Sheet transition 即可，不影响 action。

### 3.2 AnchoredMenu：可逆、按锚点方向缩放

**改哪里：`AnchoredMenu.kt:47-80`**

- 用持久 `MutableTransitionState` 管理 expanded；只有“未展开且动画已 idle”才移除 Popup。
- 进入：缩放 **0.96→1**，使用 `Motion.Springs.Snappy`；透明度 `Quick 160ms`。
- 退出：缩放 **1→0.96**，透明度 `Instant 120ms + Accelerate`，不再立即 return。
- 锚点下方弹出时 origin 在顶部，翻到上方时 origin 在底部；X 方向根据菜单相对锚点的位置取近侧，避免从屏幕中心凭空出现。
- `MenuActionRow` 继续 `Motion.Press`，不与菜单容器缩放叠加第二条入场动画。

**DampedSpringEasing 的可选边界**

`Motion.kt:155-166` 已有解析阻尼曲线，可在小浮层做一次 A/B：

- 只允许用于 AnchoredMenu 的 **scale**，候选 `Motion.spec(Quick 160, DampedSpringEasing)`；
- alpha 必须独立使用不 overshoot 的 spec 并钳制到 0…1；
- 不得再叠在 spring 的 p 后，不得用于底部 Sheet、整页进度或 19 格逐项动画；未通过真机对比就保留 `Springs.Snappy`。

**预期看到什么**：菜单从卡片附近轻轻展开，关闭时沿原路收回；连续点两张卡不会硬切或留下旧菜单。

**风险与回退**：Popup 的退出保留期可能短暂多一层命中区，必须在 idle 后移除并验证外部点击；异常先恢复立即退出，不保留半退出 Popup。

### 3.3 减少动画与降级

- `reduceMotion=true`：Sheet/AnchoredMenu 位移与缩放 0ms，透明度最多 Instant 120ms；格子无错峰，背景 dim 直接到目标。
- 无快照/低 RAM/Glass Off：使用 Solid，不为了保留动画再抓图。
- 转场期外部点击行为必须一致，不能因去掉外阴影或增加退出而吞掉下一次点击。

---

## 4. 性能优化方案

### 4.1 把菜单模糊移出主线程

**改哪里：`WebViewBrowserController.kt:1177-1195,1352-1377`**

当前 `requestCopy` 在主线程回调后直接 `blurForSheet`。目标：

1. PixelCopy 成功后，将 bitmap 交给控制器级、可取消的 `Dispatchers.Default` 工作协程；不要在每次抓帧时新建无父级裸 scope。
2. 480 宽缩放、bitmap copy、两个 IntArray 和 3 遍 boxBlur 全部在后台执行。
3. 主线程只做最新结果发布、`capturedScrollY` 更新、`_sheetScrollDelta=0` 与 onReady。
4. 只 recycle **从未发布**的过期 bitmap；已被 UI 持有的旧图不能在 draw 期间强行 recycle。

**预期**：点击和滚动时不再出现主线程数组遍历造成的长帧，菜单动画不被 boxBlur 卡住。
**风险/回退**：后台返回顺序会变化，必须配合序号；若出现错图，回退发布逻辑而不是把主线程模糊继续留在关键路径。

### 4.2 整窗抓帧只允许一个在途，隐藏即取消排队

**改哪里：`WebViewBrowserController.kt:1284-1296,1322-1346`**

- 增加 `sheetInFlight + sheetCaptureDirty + sheetCaptureSeq`：在途时只记最新 dirty，完成后最多再补一次，不排队叠加 PixelCopy。
- 序号同时绑定 **tabId、菜单可见状态和抓帧目的**；过期结果不发布，未发布 bitmap 回收。
- `setSheetVisible(false)` 时取消 `idleCapture`，递增 seq；已排队的 220ms 任务执行前再次检查 visible。
- 保留“滚动中只平移、停滚 **220ms** 校正一次”的策略；连续滚动 **200ms** 节流先不变，通过 in-flight 合并解决重叠。只有 trace 仍显示回读过多时，才单独评估 **250ms**。
- 所有早退路径都应通知 UI 失败/空结果，避免菜单永远等待；刷新失败时保留当前画面，初次失败使用 Solid。

**预期**：静置和关闭菜单后零整窗回读；快速滚动时最多一个在途抓帧，不出现旧图覆盖新图或隐藏后继续耗时。

### 4.3 打开反馈不等待抓帧

**改哪里**

- `BrowserScreen.kt:911-917`
- `WebViewBrowserController.kt:1153-1168`
- `MiuixSheet.kt:174-178`

**目标行为**

1. 点击/长按后立即打开菜单并给出按压/面板反馈。
2. 没有本次新鲜快照时先显示 **Solid 96%**，明确 `snapshotLoading`，不使用上次旧图冒充当前网页。
3. 新鲜快照就绪且菜单仍属于同一 tab/seq，才切换 SnapshotGlass；材质变化用 `Motion.color(Instant)`，**不重新播放面板位移动画**。
4. 菜单已关闭或抓图失败：丢弃过期结果或保持 Solid。

**预期**：100ms 内能看到菜单；性能较好的设备随后几乎无感地呈现玻璃，失败设备仍是完整实色菜单。
**风险**：Solid→Glass 的材质变化可能被感知，只能做 120ms 颜色衔接，不能通过等待旧逻辑来掩盖；用户不接受时可回退“立即打开”这一项，保留后台化与合并优化。

### 4.4 把滚动 delta 改成绘制态读取，减少重组

**改哪里**

- `BrowserScreen.kt:231-232`
- `Overlays.kt:139-142,211-219`
- `MiuixSheet.kt:93-94,129-130,197-200`

将 `scrollOffsetPx: Int` 改为 `State<Int>`/受控 provider，并让最终 `drawBehind` 读取 state.value：滚动时只 invalidate draw，不在 BrowserScreen 组合期读取 delta。`SheetPagedGrid` 的 pages/ghosts 可用 `remember(items, columns, rowsPerPage)` 缓存，避免菜单因其他状态更新反复 chunked。

**预期**：菜单打开后滚动网页，快照仍即时平移，但 19 个 SheetItem、Pager 和整棵 BrowserRoot 不随每个 scrollY 重组。

### 4.5 离屏与内存红线

- 不为菜单新增全屏 Backdrop、RenderEffect 或 Kawase 业务副本；首页沿用已有 Backdrop，网页沿用事件快照。
- 不在动画每帧抓图，不把 Solid 菜单也变成实时玻璃。
- `SheetGrid`/行重组优化放在状态源修复之后；480 宽 scratch buffer 复用属于后续可选优化，必须先有 in-flight 单线程保证和内存验收。
- 继续遵守失败 recycle、attach/seq 校验；已发布 bitmap 的生命周期由 UI/控制器共同明确，不能边 draw 边回收。

---

## 5. 分阶段实施

| 阶段 | 改动范围 | 预期真机验收 | 回退 |
|---|---|---|---|
| P1 单一动画状态源 | BrowserScreen 两处 wrapper、MiuixSheet transition、SheetGridCell 独立 delay | 主菜单/上下文菜单只滑一次，背景 dim 同步，连续开关不叠层、不逐格拖尾 | 恢复外层 wrapper 与旧 Sheet spec；视觉材质不变 |
| P2 抓帧后台化与调度合并 | captureForSheet blur 移 Default；seq/inFlight/dirty、隐藏取消 idle、早退回调 | 滚动/连点无明显主线程模糊长帧；关闭后零回读，旧图不覆盖新图 | 可回退 capture 调度，不动 UI；错图立即停止发布过期结果 |
| P3 即时反馈与绘制态 | 点击先 Solid，ready 后 120ms 颜色衔接；scroll delta 改 State draw 读取 | 首击 100ms 内有菜单，滚动时图标/列表不随 delta 重组，玻璃不平白闪回 | 可单独恢复“抓完再开”或旧 delta 传参，互不影响 |
| P4 主菜单与上下文菜单 UI | 统一材质语义、共享标题/行/网格规格；重排两页内容 | 页面/浏览分组清晰，URL 可读，圆底不厚重，深浅色均可读 | 只回退 Overlays 内容顺序或样式；保留性能优化 |
| P5 AnchoredMenu | 96% surface、0 阴影、52dp 行、删除分组、可逆进出场 | 菜单贴卡展开/收回，复制反馈正常，连续切换不硬切，不吞下一次点击 | 恢复旧 Surface/立即 return/行样式；定位 Provider 不动 |
| P6 顶栏溢出与总验收 | 溢出菜单接入共享 Solid Sheet 规格；覆盖减少动画/低 RAM/失败路径 | 最近关闭/排序行为不变，全站菜单风格一致，无新增抓帧和离屏 | 只回退顶栏调用参数，不影响其他菜单 |

**每阶段独立出包、独立验收**。必须覆盖：首页/网页、浅色/深色、短 URL/长 URL、大字体、减少动画、低 RAM、抓帧失败、滚动中关闭、连续快速打开两个菜单。

### 最终“预期看到什么”

- 点菜单立即有回应，面板与背景只走一套节奏，可中途反向。
- 网页菜单透出的是当前网页而不是旧快照；失败时是一张完整实色菜单，而非透明灰板。
- 主菜单分组能读懂，上下文 URL 能辨认，标签卡浮层有退出动画，顶栏溢出保持简单。
- 静置和关闭后没有抓帧，滚动不引发整页重组，视频、输入法和网页触摸不受新增离屏影响。
