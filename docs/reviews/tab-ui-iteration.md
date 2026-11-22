# 标签页管理页 UI 美化迭代方案

> 基于当前 `TabSwitcherOverlay.kt`（887 行）只读评审；本次只出方案，没有修改产品代码或做真机验证。
> 已按 0.86.6+ 的最新层级理解：全分辨率 `fullShot` 负责飞行，当前卡片优先显示 `activeShot`，管理页位于上层，背景正常绘制且不挖洞。
> 目标：提升首屏层次、操作主次和留白，不改变飞行几何，不用阴影或额外全屏离屏制造“高级感”。

## 推荐结论

优先做 **① 卡片层次与标题留白**。卡片占据管理页绝大部分面积，收益最大；只改颜色、内描边和文字区域，不动预览尺寸、网格间距、`activeShot` 或飞行目标，风险最低。

后续顺序：**② 底部新建主胶囊 → ③ 顶栏轻玻璃 → ④ 背景氛围**。四项可分别提交、分别真机验收，不建议捆绑。

---

## 1. 现状视觉清单

| 区域 | 当前实现 | 视觉判断 |
|---|---|---|
| 顶栏 | `TabSwitcherOverlay.kt:476-495`：页面左右 12dp；Row 垂直 padding 12dp，标题 20sp；右侧“更多 / 关闭”各 44dp，中间间隔 8dp。按钮来自 `CircleIconButton`，底色为 `surface 92%`（`GroupedCard.kt:127-143`）。 | 信息清楚，但标题直接浮在背景上，两个高不透明度圆钮较重；没有统一的顶栏容器。Row 总高为 **68dp**，与飞行几何中的 header 一致，不能随意加高。 |
| 两列网格 | `TabSwitcherOverlay.kt:505-516`：固定两列，水平/垂直间距均 8dp；卡片 20dp 圆角（`Shapes.Tile`），预览宽高比 0.72。 | 密度合理。8dp 已写入 `gridCardRect`，不能为了“更通透”直接改成 12dp。 |
| 卡片主体 | `TabSwitcherOverlay.kt:711-758`：外层和预览底均为 `surfaceVariant`，外层整体 clip 20dp；明确不用 Surface/Card 默认 elevation，因此没有外部阴影。当前标签优先显示全屏 `activeShot`，其他标签显示 `tab.preview`，无图时有主题色 7% 渐变和 30dp 图标。 | 预览是视觉主体，但普通卡与背景的颜色层次接近；非选中卡缺少细腻边界。全分辨率当前页快照已经是清晰度基础，不应再叠锐化、模糊或缩放补偿。 |
| 选中态 | `TabSwitcherOverlay.kt:799-812,831-842`：预览为 **2dp / primary 85% 描边 + primary 6% 淡罩**；标题为 primary + Medium。 | 当前标签足够醒目，应保留，不再加外发光、阴影或更粗蓝框。美化重点应放在普通卡和文字区。 |
| 标题行 | `TabSwitcherOverlay.kt:815-843`：预览与标题间 6dp；标题行水平 padding **6dp**，用于避开外层圆角裁切；favicon 15dp、图标间距 6dp、文字 13sp，单行省略。 | 水平 6dp 是修复过的安全距离，不能归零；但底部没有明确留白，文字区略显贴着卡片下缘。 |
| 卡片关闭 | `TabSwitcherOverlay.kt:781-797`：右上角 6dp padding，26dp 圆形底，`surface 82%`，13dp 关闭图标。 | 视觉轻巧，但 26dp 同时也是点击区域，目标偏小；可扩大透明命中区而不放大视觉噪声。 |
| 背景 | `TabSwitcherOverlay.kt:197-226`：`surface` 实底 + 已预模糊 `stub`，截图透明度 22%；再叠黑色 32% 遮罩。0.86.6 后背景正常，无挖洞。 | 层级稳定，但浅色模式下统一黑罩容易显灰、显闷；上下一样重，顶部网页氛围和底部可读性没有分工。 |
| 新建与底部操作 | `TabSwitcherOverlay.kt:560-599`：52dp 中性“+”、隐身胶囊、标签数胶囊、弹性空位、52dp primary“✓”。Row 另有水平/垂直 12dp padding。 | 真正主任务“新建”是中性色，反而“完成”最醒目；标签数与顶栏标题重复。四个控件在窄屏偏挤，底部水平 24dp 总缩进也没有和 12dp 网格边线对齐。 |
| 最近关闭 | `TabSwitcherOverlay.kt:363-387,603-617`：收进顶栏更多菜单，再打开 `solid=true` 的 Sheet；每行有时钟图标、标题和域名，空态为 20dp padding + 次要色文案。 | 实心 Sheet 保证可读性，入口层级合理。本轮不必改成玻璃，也不需再占据底部主按钮。 |
| 排序 | `TabSwitcherOverlay.kt:269-275,618-623`：更多菜单中的“排列方式”行显示当前值；点击按“打开时间 → 标题 → 网站”循环。 | 当前值可见、结构简单。保留 SheetRow 和现有排序行为，不做分段控件或额外说明卡。 |

---

## 2. 四项可独立落地的美化（按收益排序）

### ① 卡片层次与标题留白（最推荐）

**改哪里**

- `app/src/main/java/com/ravenxud/allegro/ui/TabSwitcherOverlay.kt:711-758`：卡片底色、普通预览的内描边。
- `TabSwitcherOverlay.kt:781-843`：关闭按钮命中区与标题行留白。
- 不改 `TabSwitcherOverlay.kt:505-516` 的网格尺寸，不改 `749-758` 的 `activeShot` 选择和 `ContentScale.Crop`。

**具体样式**

- 外层卡片底色：`surfaceVariant` → **`MiuixTheme.colorScheme.surface.copy(alpha=0.88f)`**。预览无图时的底仍可取 `surfaceVariant`，避免占位图标失去承托。
- 普通预览：增加 **1dp 内描边**，颜色 **`onSurface.copy(alpha=0.08f)`**，形状继续 `Shapes.Tile`（20dp）。只画内边界，不加 elevation / shadow。
- 当前标签：完整保留 **2dp / primary 85% + primary 6% 淡罩**，不要再叠普通卡描边；标题继续 primary + Medium。
- 标题区采用**总高度不变**的留白再分配：预览后的 Spacer **6dp→4dp**，标题 Row 增加 **bottom=2dp**；水平 padding 从 6dp 调到 **8dp**。上 4dp + 下 2dp 仍等于原 6dp，不改变卡片行高。字号继续 `TypeScale.Secondary = 13sp`，非选中颜色继续 `onSurface`。
- favicon 保持 **15dp**，与文字间距 **6dp** 不变，避免无意中增高标题行。
- 关闭按钮：视觉圆底 **26dp→28dp**、圆底颜色 **`surface.copy(alpha=0.88f)`**、图标 **14dp / onSurface 84%**；外层提供 **48dp 透明点击区**，视觉圆底居中。不要用放大外部阴影来强调。
- 两列、页面 12dp、卡片间距 8dp、预览 0.72、20dp 圆角全部不变。

**预期用户看到什么**

- 普通卡从背景中轻轻浮出来，边界干净但没有“黑投影”或粗框；网页截图仍是唯一视觉主体。
- 当前标签仍是唯一强调色卡片，普通卡不会与它争夺注意力。
- 标题获得 2dp 底部留白且总行高不变，圆角附近文字安全；关闭按钮看起来仍轻巧，但更容易点中。
- 当前页全分辨率快照的裁剪位置、清晰度和飞行落点完全不变。

**风险与回退**

- 风险：标题区只重新分配原有 6dp，不改变行高；仍需真机确认 2dp 底部留白在不同字体缩放下的观感，不能继续额外加高。
- 风险：`surface 88%` 在极亮/极暗网页背景上可能对比不足；先提高到 94%，不要改用阴影。
- 回退：恢复 `surfaceVariant`、移除普通卡 1dp 描边、标题恢复上方 6dp / 无底部 padding / 水平 6dp、关闭恢复 26dp；活动卡代码无需回滚。

### ② 底部改为“新建主胶囊”，完成按钮降为中性

**改哪里**

- `app/src/main/java/com/ravenxud/allegro/ui/TabSwitcherOverlay.kt:560-599`。
- 保留 `onNew`、`onNewIncognito`、`onDismiss` 三个既有动作，不改控制器和标签创建逻辑。

**具体样式与布局**

- 底部 Row 的**水平额外 padding 12dp→0**，使内容与既有的页面 12dp 边线对齐；垂直 padding 继续 12dp，`navigationBarsPadding()` 不变。
- 左侧“+”升级为占剩余宽度的主胶囊：
  - `Modifier.weight(1f)`，最小高度 **52dp**，`Shapes.Capsule`。
  - 背景 **primary 92%**，文字与图标 **onPrimary**。
  - 水平 padding **20dp**，Add 图标 **20dp**，图标与文字间距 **8dp**。
  - 文案用现有 `R.string.tabs_new`，字号 **TypeScale.Body 16sp / Medium**。
- 中间保留“隐身浏览”次胶囊：最小高度 **52dp**，水平 padding **16dp**，背景 **surface 86%**，文字 **onSurface / TypeScale.Secondary 13sp**。
- 移除底部重复的“N 个标签页”胶囊；数量仍由顶栏标题展示。它原本也是关闭动作，功能由右侧“✓”保留。
- 右侧完成按钮保持 **52dp** 和 24dp 图标，但背景由 primary 改为 **surface 86%**，图标改为 **onSurface**。
- 三个控件间距均 **8dp**；继续使用 `pressScale()`，不加外部阴影。

**预期用户看到什么**

- 底部第一眼只有一个明确主动作“新建标签页”，完成按钮退居次要层级。
- 控件不再四处挤占；左右边线与网格卡片对齐，底部更像一个稳定的操作区。
- 点主胶囊仍新建普通标签，点次胶囊仍新建隐身标签，点“✓”仍关闭管理页。

**风险与回退**

- 风险：极窄屏或超大字体下，“新建 + 隐身 + 完成”仍可能拥挤；此时优先让隐身文案按现有省略规则收缩，不给 Miuix Button/TextField 套固定高度。
- 风险：部分用户可能习惯点击底部标签数关闭；需在交付说明中明确该重复入口被“✓”和顶栏关闭替代。
- 回退：完整恢复 `560-599` 的原 Row；本项不触碰网格与飞行，可独立撤销。

### ③ 顶栏轻玻璃化，但复用现有模糊背景

**改哪里**

- `app/src/main/java/com/ravenxud/allegro/ui/TabSwitcherOverlay.kt:476-495`。
- 只给现有 Row 加材质和内部 padding，并降低两个图标按钮自身的底色；不接入新的 Backdrop。

**具体样式**

- 顶栏 Row 使用 **`Shapes.FloatingPanel`（28dp）**，背景 **`surface.copy(alpha=0.78f)`**，内部描边 **1dp / onSurface 8%**。
- Row 内部增加 **水平 12dp** padding；**垂直 padding 仍 12dp**，按钮仍 **44dp**，所以含 Row 的总高继续保持 **68dp**。
- 标题保持 **TypeScale.Title 20sp**，字重 **SemiBold**，颜色 **onSurface**。
- 更多和关闭按钮改用透明底的 44dp `IconButton`（或给共用组件增加默认不变的透明容器参数）：图标 **20dp / onSurface 84%**，两者间距继续 **8dp**，保留原 contentDescription 和按压反馈。
- 这里称为“轻玻璃”是因为半透明顶栏下面是**已有的预模糊 stub**；不要调用需要新捕获层的 `appGlass`，也不要新增实时 blur。

**预期用户看到什么**

- 标题和两个动作被收进一个轻盈、边缘细腻的浮动顶栏，和下方卡片形成清楚的“导航层 / 内容层”。
- 更多与关闭不再像两个独立白色圆盘，标题仍是顶栏最强文字。
- 打开、关闭和飞行过程中，顶栏位置与网格首行位置不变。

**风险与回退**

- 风险：78% surface 在某些背景上可能不够可读；只允许把 surface 提到 88% 做修正，不新增全屏离屏。
- 风险：顶栏内部水平 padding 会缩短标题可用宽度；超大字体下允许标题单行省略，不增加 Row 高度。
- 回退：移除 Row 的 shape/background/border/水平 padding，恢复两个 `CircleIconButton`；68dp 几何从未改变。

### ④ 背景改成主题色纵向渐隐，保留正常无挖洞背景

**改哪里**

- `app/src/main/java/com/ravenxud/allegro/ui/TabSwitcherOverlay.kt:197-226`。
- 只调现有 `stub` 的透明度和遮罩颜色/分布；不新增位图、截图、模糊或离屏层。

**具体样式**

- 已预模糊 `stub` 的透明度由 **22%→26%**；现有 `0.99→1` 缩放和 `ContentScale.Crop` 不变。
- 将全屏统一 **黑色 32%** 遮罩改为基于 **`MiuixTheme.colorScheme.surface`** 的纵向渐变：
  - 顶部：`surface.copy(alpha=0.10f)`。
  - 底部：`surface.copy(alpha=0.48f)`。
- 渐变的整体绘制 alpha 继续乘 `p * dragFade`，保留下滑时遮罩减弱的既有反馈。
- Brush 与主题色在外层计算/记忆，`drawBehind` 内只读进度并绘制，避免每帧创建 Brush，也避免在 draw 内读取 composable。

**预期用户看到什么**

- 顶部能稍微辨认出当前网页的色彩氛围，底部则更安静，为新建胶囊和卡片标题提供稳定承托。
- 浅色模式不再被统一黑罩压成灰色；深色模式仍使用主题深色 surface，不会发白。
- 背景仍是正常整屏绘制，没有洞；全分辨率飞行快照和当前卡片显示不受影响。

**风险与回退**

- 风险：26% stub 在信息很密的网页上可能略显嘈杂；优先把 stub 降回 22%，不要加新模糊层。
- 风险：深色主题若底部过暗，可把底部 surface alpha 从 48% 调到 42%，不要恢复固定黑色作为长期方案。
- 回退：恢复 stub 22% 和 `Color.Black.copy(alpha=0.32f*p*dragFade)`；其余三项不受影响。

---

## 3. 明确不动的部分与实施约束

1. **冻结 `gridCardRect` 几何**：`TabSwitcherOverlay.kt:391-410` 的 12dp 边距、8dp 间距、68dp header、0.72 预览比例和行列公式全部不改。顶栏不能增加总高，网格不能改 8dp 间距。
2. **冻结飞行与快照链路**：`TabSwitcherOverlay.kt:310-359` 的全分辨率 `fullShot`、窗口/内容双层补偿、`gridCardRect` 目标均不改；`activeShot` 的选择和卡片 Crop 也不改。
3. **背景不挖洞**：保留 `197-213` 的完整背景结构和管理页上层模型，不恢复下层 WebView 透出方案。
4. **不加全屏离屏**：本页不新增 `rememberGraphicsLayer` / `rememberLayerBackdrop` / 全屏 `drawBackdrop` / RenderEffect。顶栏轻玻璃只利用已有预模糊 stub。
5. **不加外部阴影**：卡片、顶栏和底部按钮都不用 `shadowElevation` / `Modifier.shadow`；层次由主题色、透明度和内描边完成。保留 `711-712` 的既有决策。
6. **颜色来自主题**：所有 surface、primary、onSurface、onPrimary 均取 `MiuixTheme.colorScheme`；不新增硬编码白色玻璃或固定黑色遮罩。字号、间距和形状优先使用 `TypeScale`、`Spacing` / `Dimens`、`Shapes`。
7. **最近关闭与排序保持实心 Sheet**：`solid=true`、SheetRow、现有循环排序和恢复逻辑不动；不在本迭代另做玻璃或新导航。
8. **不牺牲可访问性**：关闭卡片的视觉圆钮可以小，但命中区必须扩到 48dp；保留所有 contentDescription、单行省略与按压反馈。
9. **逐帧绘制规则不变**：颜色和 Brush 在外层准备，`graphicsLayer` / `drawBehind` 内不调用 composable；关闭收尾后仍须停止渲染，避免透明容器吞触摸。

## 4. 真机验收建议

- 每项单独出包；准备浅色/深色、普通/隐身、有图/无图、2 张/多张标签的对照。
- 项①：看普通卡边界是否清楚但不脏，当前卡是否仍最醒目，长标题与 favicon 是否被圆角裁切，关闭是否更容易点。
- 项②：在窄屏和系统大字体下看底部是否挤压；确认普通新建、隐身新建、完成三个动作均正确。
- 项③：确认首行卡片与飞行落点没有因顶栏材质而移动；在亮/暗网页背景上检查标题可读性。
- 项④：确认背景无洞、无额外白闪，浅色不发灰、深色不发白；静置时不应出现新增 GPU 回读或持续重绘。

若某项不达预期，只回退该项。不要同时改动画参数，否则无法判断视觉变化来自材质还是运动节奏。
