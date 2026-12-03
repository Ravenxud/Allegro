# 0.84 标签页管理界面动效评审

> 范围：`TabSwitcherOverlay.kt`、`theme/Motion.kt`、`BrowserScreen.kt`，以及 `ANIMATION.md` / `DESIGN_SYSTEM.md` / `GOTCHAS.md`。
> 本次仅只读审核，没有修改产品代码，也没有构建或真机验证。行号以本次检出为准。
> 目标不是“更弹、更炫”，而是减少等待、突跳和多层曲线互相抵消，让打开、关闭、拖拽都有连续的速度与清晰的空间关系。

## 结论先行

最推荐先做 **优化项 1：把标签面板的主进度拆成“打开”和“关闭”两条规格**。它只改 `tabsProgress` 的时间参数，不改截图、飞行矩形、卡片布局或手势，几乎每次操作都能感知，且最容易单独回退。

其余四项按收益排序为：**统一共享元素与卡片入场 → 对齐关闭与补位 → 消除拖拽重排瞬跳 → 接续下滑手势速度**。五项均可单独落地、单独验收，不建议合并成一个“动画大改”。

---

## 1. 现有动画清单

### 1.1 标签面板主链路

| 位置 | 动作 | 当前曲线 / 时长 / 节奏 |
|---|---|---|
| `BrowserScreen.kt:343-350` | 标签面板唯一主进度 `tabsProgress` | 打开、关闭共用 `spring(dampingRatio=1, stiffness=115)`；`reduceMotion` 时为 `tween(0)`。低刚度、无过冲，但收尾长尾较长。 |
| `BrowserScreen.kt:648-651` | 底栏随标签面板退场 | 直接读同一个 `tabsProgress`：`alpha=chromeAlpha*(1-p)`，下移 `32dp*p`。没有自己的退场曲线，因此也继承主进度长尾。 |
| `TabSwitcherOverlay.kt:203-216` | 预模糊页面背景 | 透明度 `0→0.22*p`、缩放 `0.99→1`，都随 `p` 线性映射；位图已预模糊，此处没有动态 blur 半径动画。 |
| `TabSwitcherOverlay.kt:220-230` | 黑色遮罩 | 最大透明度 `0.32*p`；下滑时再乘 `dragFade`，最多额外衰减 70%。 |
| `TabSwitcherOverlay.kt:233-266` | 网格整体入场 | 透明度为 `p`；有截图时缩放 `0.92→1`，无截图时 `0.86→1`，均线性跟随 `p`；`simplify` 时缩放恒为 1。无截图时还有 `28f` **像素**上移，不是 28dp。 |
| `TabSwitcherOverlay.kt:237-254` | 顶部下滑关闭 / 取消 | 拖动距离直接跟手；超过 `96dp` 关闭，否则用 `Motion.Tabs.Snap = spring(1,520)` 归零。未接释放速度；`animate(initialValue,targetValue)` 默认初速度为 0。 |
| `TabSwitcherOverlay.kt:313-351` | 页面预览飞向卡片 | 普通模式把 `p` 再做一次 `smoothstep`，然后线性插值整屏矩形到目标矩形；`simplify` 时直接用 `p`。飞行图仅在最后 18% 行程淡出，且该段对 `e` 是线性的。 |
| `TabSwitcherOverlay.kt:327-343` | 飞行图圆角 / 阴影 | 圆角在前 30% 行程用 `smoothstep` 从 `0→20dp`，之后保持 20dp；阴影全程固定 `10dp`。目标矩形只包含预览框，这是正确约束。 |
| `TabSwitcherOverlay.kt:403-413` | 局部缓动函数 | `easeOutBack` 的 `c1=1.28`；`smoothstep(t)=t²(3-2t)`。二者叠加在主弹簧之上，形成多层时间变换。 |
| `TabSwitcherOverlay.kt:493-499,647-660` | 卡片错峰入场 | 索引步长为 `0.05` **主进度单位**，不是注释所称的固定 20ms；索引封顶 6，实际覆盖 0…6 共 7 张。单卡窗口为 `0.62` 进度；透明度 `smoothstep`，位移 `28f` 像素，缩放 `0.92→1` 使用 `easeOutBack`。 |
| `TabSwitcherOverlay.kt:647-660` | 卡片拖动抬升 | `dragging` 时缩放直接切到 `1.04`，没有抬升/落下动画；与父网格缩放、入场缩放、关闭缩放相乘。 |
| `TabSwitcherOverlay.kt:285-293,634-638` | 关闭单张卡片 | `closingProgress` 用 `tween(180)`，默认 `FastOutSlowInEasing`（等同当前 `Motion.Easing.Standard` 的 `(0.4,0,0.2,1)`）；外层等待固定 `200ms` 后真正移除。 |
| `TabSwitcherOverlay.kt:652-659` | 关闭时的形变 | 透明度乘 `1-closingProgress`，缩放额外乘 `1-0.12*closingProgress`，即最终缩到原尺寸的 88%，直至完全透明。 |
| `TabSwitcherOverlay.kt:493-496` | 增删 / 重排补位 | `Modifier.animateItem()` 使用 Compose 默认规格，没有显式接到 `Motion.Lists.Placement`；因此设计令牌中的 `spring(0.9,320)` 并不是这里已确认的实际参数。 |
| `TabSwitcherOverlay.kt:519-533` | 长按拖拽排序 | 拖动偏移直接跟手；每次跨格调用 `onMove` 后立即把 `dragOffset` 清零，松手也直接清零，视觉位置可能瞬跳。 |
| `TabSwitcherOverlay.kt:633-641,701-714` | 卡片横滑关闭 | 最大左移 `120dp`，释放超过 60%（即 `72dp`）关闭；未达到阈值用 `Motion.Tabs.Snap = spring(1,520)` 归零。同样没有接释放速度。 |
| `Interactions.kt:24-42`（由 `TabSwitcherOverlay.kt:694` 调用） | 卡片按压 | 缩放 `1→0.96`、透明度 `1→0.9`，均为 `tween(120)` 默认缓动；抬起后使用相同时长反向。 |

### 1.2 `BrowserScreen.kt` 中相关动效与材质节奏

| 位置 | 动作 | 当前曲线 / 时长 / 节奏 |
|---|---|---|
| `BrowserScreen.kt:324-330,881-909` | 二级页背景后缩与压暗 | `spring(0.9,320, visibilityThreshold=0.001)`；WebView 缩放 `1→0.94`，黑色遮罩 `0→8%`。 |
| `BrowserScreen.kt:332-336,558-562` | 底栏透明度和颜色 | `Motion.color()`，即 `tween(120, Standard)`；透明度还参与底栏位移公式。 |
| `BrowserScreen.kt:551-556` | 预测性返回 | 跟手进度线性映射：缩放最多减 `0.06`，透明度最多减 `0.25`，对应 `Motion.PredictiveBack`。 |
| `BrowserScreen.kt:587-593` | 地址栏聚焦展开 | `spring(stiffness=520,dampingRatio=0.9)`；两侧按钮宽度 `40dp→0`、透明度 `1→0`。 |
| `BrowserScreen.kt:568-580` | 进度环流光 | `1400ms`、`LinearEasing`、`Restart` 无限循环；高光长度为已加载弧段的 32%。绘制只在进度大于 0.002 时可见，但动画状态本身持续运行。 |
| `BrowserScreen.kt:594-610` | 加载进度环 | 普通进度用 `240ms LinearOutSlowInEasing` 追赶；到 100% 先用 `220ms tween` 到满，停留 `380ms`，再用 `260ms tween` 归零。 |
| `BrowserScreen.kt:919-923` | 首页进入 / 退出 | 进入：`200ms Standard` 淡入 + 同曲线滑动 `1/24` 高度；退出：`120ms Standard` 淡出。 |
| `BrowserScreen.kt:947-950,990-993` | 上下文菜单 / 应用菜单 | 进入：`160ms Standard` 淡入 + `200ms Standard` 滑动 `1/4` 高度；退出：淡出和滑出均为 `120ms Standard`。 |
| `TabSwitcherOverlay.kt:165-179` + `BrowserScreen.kt:1095-1122` | 面板关闭收尾 | `tabsProgress<=0.001` 后才回调 `onDismissed`、清 `tabsStub`；`simplify=lowRam`。这套生命周期不能因“优化时长”而跳过。 |

### 1.3 PixelCopy 磨砂不是动画，但直接影响“丝滑”

- `BrowserScreen.kt:611-631`：按标签、URL、覆盖层、加载状态等触发一次底栏区域捕获；位图已预模糊，不叠第二层 RenderEffect。
- `BrowserScreen.kt:632-645`：加载中每 `900ms` 补抓一次，最多两次；静置时没有轮询，必须保持。
- 风险点：`BrowserScreen.kt:614` 把**动画中的** `chromeAlpha` 放进 `LaunchedEffect` key。其值在 120ms 动画期间变化时可能反复重启 effect；本次不建议借动效优化新增捕获，后续若改这里，应单独验证 GPU 回读次数。
- 不要把 `tabsProgress`、飞行进度或逐帧 `dragOffset` 加入捕获 key，更不要为了“模糊跟着动画走”恢复逐帧 PixelCopy。

### 1.4 动效令牌现状

`Motion.kt` 是后续实现的唯一参数来源；`ANIMATION.md` 前半部分保留了旧版 100/220/300/380ms 等历史规格，不能拿来覆盖当前代码令牌。

| 位置 | 令牌 | 数值 |
|---|---|---|
| `Motion.kt:22-37` | Duration | `Instant=120`、`Quick=160`、`Standard=200`、`Emphasized=260`、`Long=320` ms |
| `Motion.kt:40-52` | Easing | Standard `(0.4,0,0.2,1)`；Decelerate `(0,0,0.58,1)`；Accelerate `(0.42,0,1,1)`；Overshoot `(0.64,1.56,0.34,1)` |
| `Motion.kt:58-63` | Tabs | Cards `spring(0.9,320)`；Snap `spring(1,520)` |
| `Motion.kt:65-72` | Lists | Placement `spring(0.9,320)`；`FADE_MS=180` |
| `Motion.kt:74-79` | Press | 缩放 `0.96`、透明度 `0.9`、`120ms` |
| `Motion.kt:81-106` | 减少动画 | 应用开关、系统动画为 0、低 RAM 均进入降级；低位移动效应压缩，不能只保留面板主进度降级而新增复杂运动。 |
| `Motion.kt:108-120` | Springs / PredictiveBack | Snappy `(0.85,380)`；Gentle `(1,260)`；Bouncy `(0.7,420)`；返回缩放 `0.06`、透明度 `0.25`、圆角 `28dp` |
| `Motion.kt:124-145` | 工厂 | enter 默认 200ms，exit 默认 120ms，slide 默认 200ms，color 默认 120ms，均默认 Standard 曲线 |

注意：`Tabs.Cards` 和 `Lists.Placement` 虽已定义，但标签卡入场和 `animateItem()` 当前并未显式使用它们。后续不要继续在调用点新增裸 `tween(`。

---

## 2. 机械感 / 生硬感的具体来源

### 2.1 打开与关闭共用同一条慢弹簧，动作语义相反却没有分轨

`BrowserScreen.kt:343-350` 的 `spring(1,115)` 同时负责进入和退出。打开需要建立空间关系，可以稍有铺垫；关闭则应更快让位。当前底栏、网格、背景、遮罩和共享元素都继承同一条长尾，关闭容易显得“拖着不收”。

### 2.2 主弹簧上再套多层缓动，起步和落点被重复减速

- 飞行图：主弹簧 `p` → `smoothstep(p)` → 矩形插值（`TabSwitcherOverlay.kt:327-336`）。
- 卡片：主弹簧 → 分段进度 → `smoothstep` 透明度 + `easeOutBack` 缩放（`TabSwitcherOverlay.kt:647-659`）。
- 网格自身还做一层线性缩放。

同一打开动作实际上有多套时间映射。飞行图起步比主进度更慢，卡片又在不同阶段弹一下，容易形成“先等、再动、最后各走各的”的机械感，而不是单一连贯运动。

### 2.3 入场曲线被反向用于退出，缩放与透明度的节奏不一致

卡片缩放使用 `easeOutBack`，透明度使用 `smoothstep`。关闭整个面板时同一公式反向播放，缩放在部分区间会大于 1，而透明度已经下降，可能看到轻微“先鼓一下再消失”。此外父网格 0.92 与卡片 0.92 相乘，有截图时理论初始合成缩放约 0.846，形变比单看任一参数更大。

### 2.4 错峰是“进度错峰”，不是固定时间错峰

`0.05` 是主进度单位，实际每张间隔随弹簧速度变化；注释中的“20ms/张”并不成立。索引封顶 6 还实际包含第 7 张。打开速度一旦调整，如果仍按“固定毫秒”理解这些参数，就会得到不可控的节奏。

### 2.5 手势释放丢速度，重排时还会清掉跟手偏移

- 下滑和横滑释放都从初速度 0 开始回弹，手指还在运动，画面却先“刹停”再回位。
- 下滑超过阈值后只调用 `onDismiss`，没有在收尾后重置 `dragOffset`；若偏移被保留到下一次打开，网格会带着上次位移出现。
- 拖拽排序每跨一格就清零偏移，松手也立即清零；布局位置已经改变，视觉位置没有补偿，因此容易瞬跳。

这些比“曲线不够漂亮”更容易被用户感知为生硬。

### 2.6 关闭动画与真正移除是两个独立时钟

卡片动画 180ms，数据删除固定 200ms，中间存在约 20ms 的“已透明但尚未补位”间隔；随后 `animateItem()` 又用未显式声明的默认规格开始补位。旧卡退出和邻居补位不是一段连续编排。

### 2.7 底栏和进度环不是本轮首要改造对象

底栏随面板打开退场，会直接受益于优化项 1，不必另加动画。进度环主要在网页加载时可见，与标签面板不是同一视觉阶段；本轮同时改它会扩大回归面。PixelCopy 更应优先保持“静置零回读”，不能为了材质运动牺牲全局流畅度。

---

## 3. 可独立落地的优化项（按收益排序）

> 实施原则不变：一次只做一项 → 构建 → 用户真机验收 → 再下一项。下列“预期看到什么”是验收标准，不是已在真机观察到的事实。

### 1）主进度打开 / 关闭分轨（最推荐）

**改哪里**

- `app/src/main/java/com/ravenxud/allegro/ui/theme/Motion.kt:58-63`：在 `Motion.Tabs` 新增具名规格，不把裸参数写进页面。
- `app/src/main/java/com/ravenxud/allegro/ui/BrowserScreen.kt:343-350`：`tabsTransition.animateFloat` 按 `targetState` 选择打开或关闭规格。

**具体参数**

- 打开：`spring<Float>(dampingRatio=1f, stiffness=320f)`。主进度保持无过冲，避免背景透明度、底栏透明度和矩形进度出现负值或大于 1 的反弹。
- 关闭：`tween<Float>(durationMillis=200, easing=Motion.Easing.Accelerate)`，Accelerate 为 `(0.42,0,1,1)`。
- `reduceMotion` 仍为 `tween(0)`，不变。
- 本项不改任何 `graphicsLayer` 公式、不改卡片错峰、不改飞行矩形。

**预期用户看到什么**

- 点标签数后，网格和飞行图更快进入主要行程，不再有明显的前段等待与长收尾。
- 点空白、点完成或选标签关闭时，面板约 200ms 内明确离场；底栏同步回来，不再慢半拍。
- 动画中途反向仍由原 transition 接管，不应出现白闪、整屏截图突然换图或触控遮罩残留。

**风险与回退**

- 风险：子元素的错峰使用归一化 `p`，主弹簧变快后卡片错峰也会变快；若真机觉得“太赶”，只调整打开刚度到 `260`，不要同时改卡片公式。
- 回退：恢复 `BrowserScreen.kt:347` 原来的 `spring(1,115)`，删除新增两个令牌即可；截图与布局没有迁移成本。

### 2）统一共享元素与卡片入场，去掉重复缓动和反向过冲

**改哪里**

- `app/src/main/java/com/ravenxud/allegro/ui/TabSwitcherOverlay.kt:327-343`：飞行图进度与末段交接。
- `app/src/main/java/com/ravenxud/allegro/ui/TabSwitcherOverlay.kt:647-660`：卡片错峰、透明度、位移和缩放。
- 密度相关的 dp→px 转换放在组合外层的已知 density 变量中，不在 `graphicsLayer` 内调用 composable。

**具体参数**

- 飞行图普通模式：`e = p.coerceIn(0f,1f)`，不再对主弹簧额外做 `smoothstep`；`simplify` 行为不变。
- 飞行图交接：最后 **30%** 行程淡出，`alpha = 1 - smoothstep(((e-0.70f)/0.30f).coerceIn(0f,1f))`，替代最后 18% 的线性淡出。
- 卡片：仅前 **6 张**错峰，即索引 `0…5`；步长改为 `0.035f` 主进度，单卡窗口 `0.70f`。
- 卡片透明度继续 `smoothstep(raw)`；缩放改为 `0.96f + 0.04f*fade`，不再用 `easeOutBack`；上移量改为 `16dp`（先转 px），替代 `28f` 像素。
- 保持父网格缩放、飞行位图来源、`gridCardRect()` 和 20dp 最终圆角不变。

**预期用户看到什么**

- 飞行图点击后更直接地开始移动，接近卡片时柔和交接；不再到末段才出现一段略显生硬的透明度过渡。
- 前六张卡片以较轻、较均匀的波浪落位，没有轻微放大过冲；整层面板退出时也不会反向“鼓一下”。
- 飞行结束前后仍是同一张预览，标题始终露出，目标位置不变。

**风险与回退**

- 风险：取消过冲会降低“俏皮感”；30% 交接若与卡片透明度配合不佳，可能短暂感到两层影像。必须确认使用的是同一 `tab.preview`，不能用换图来掩盖。
- 回退：飞行图恢复 `smoothstep(p)` 与 18% 淡出；卡片恢复 `0.05/0.62/0.92+easeOutBack/28f`。本项不依赖优化项 1，可单独 revert。

### 3）对齐卡片关闭、数据移除与邻居补位

**改哪里**

- `app/src/main/java/com/ravenxud/allegro/ui/theme/Motion.kt:58-72`：补 `Tabs.Close`，并把列表补位规格明确用于 `animateItem` 所需的 `IntOffset` 类型。
- `app/src/main/java/com/ravenxud/allegro/ui/TabSwitcherOverlay.kt:285-293`：移除等待与关闭时长对齐。
- `app/src/main/java/com/ravenxud/allegro/ui/TabSwitcherOverlay.kt:493-496,634-638,652-659`：关闭曲线、缩放幅度和补位规格。

**具体参数**

- `Tabs.Close = tween<Float>(180, Motion.Easing.Accelerate)`；不要用调用点裸 `tween`。
- 关闭缩放由当前最终 88% 改为最终 **94%**，即额外倍率 `1-0.06f*closingProgress`；透明度仍 `1→0`。
- 数据移除等待由 `200ms` 改为与动画相同的 **180ms**，再执行 `onClose` 和移除 `closingIds`。
- `animateItem` 的 placement 显式使用 `spring(dampingRatio=0.9f, stiffness=320f)`；稳定 key `tab.id` 不变。

**预期用户看到什么**

- 关闭按钮或横滑达到阈值后，卡片轻微缩小并加速淡出，不再明显“被吸走”。
- 旧卡完全让位后，相邻卡片立即以同一弹簧补位；180ms 动画和删除之间不再有约 20ms 的空拍。
- 关闭中间卡、第一张和最后一张时，其余卡片不跳位，最后一张关闭也不白闪。

**风险与回退**

- 风险：固定 180ms 删除依赖动画确实完成；快速连点、最后一项删除要重点回归。如果末帧偶发不完整，优先恢复 200ms 等待，而不是提前删除。
- 回退：恢复 `tween(180)` 默认缓动、88% 终值、200ms 等待和无参 `animateItem()`；不要改底层 `closeTab` 逻辑。

### 4）拖拽跨格保留视觉位置，松手用弹簧收掉剩余偏移

**改哪里**

- `app/src/main/java/com/ravenxud/allegro/ui/TabSwitcherOverlay.kt:515-533`：跨格移动与松手收尾。
- 只改展示偏移，不改 `onMove(index,target)` 的底层标签顺序语义，也不改稳定 key。

**具体参数与算法**

- 跨格后不要直接 `dragOffset=Offset.Zero`。按 2 列网格补偿新旧布局差：
  - X 减去 `(newCol-oldCol)*(cardWidthPx+spacingPx)`。
  - Y 减去 `(newRow-oldRow)*(cardHeightPx+spacingPx)`。
  - 这样“新布局位置 + 补偿后偏移”等于跨格前的屏幕位置。
- 松手 / 取消时，将残余 X、Y 用现有 `Motion.Tabs.Snap = spring(1,520)` 归 0，完成后再清 `dragId`；不要同帧直接清零。
- 本项不必同时修改 1.04 拖动缩放，避免把“位置瞬跳”和“抬升手感”混在一起。

**预期用户看到什么**

- 长按卡片拖到相邻列或跨行时，卡片始终留在手指附近，不会跨格瞬间跳半张卡。
- 松手后剩余短距离平滑吸附到网格，其他卡片继续补位；取消拖拽也不会瞬移。

**风险与回退**

- 风险：两列网格的左右换行补偿最容易出现符号错误；重点测 0→1、1→2、2→1 以及快速连续跨格。
- 回退：仅撤销偏移补偿和松手动画，恢复原来的清零路径；`onMove` 和数据层无需回滚。

### 5）下滑关闭接释放速度，并在不可见后清理残留位移

**改哪里**

- `app/src/main/java/com/ravenxud/allegro/ui/TabSwitcherOverlay.kt:237-254`：下滑释放判定与回弹。
- `app/src/main/java/com/ravenxud/allegro/ui/TabSwitcherOverlay.kt:165-175`：主进度归零、面板即将卸载时清理手势状态。

**具体参数**

- 保留“仅在列表到顶、向下拖”这一前提。
- 满足任一条件才关闭：位移 `>=96dp`，或向下释放速度 `>=1200dp/s`；在手势层采集 px/s，并用组合外层已取得的 density 转成 dp/s 后比较，不能在 draw 回调里读取 composable。
- 未达关闭条件：回弹仍用 `Motion.Tabs.Snap = spring(1,520)`，但把释放时的 Y 速度作为 `initialVelocity`，不再从 0 起跳。
- 达到关闭条件：沿用主面板退出，不额外起一条抢控制权的位移动画；等 `p<=0.001`、确认不可见后再把 `dragOffset` 归 0。

**预期用户看到什么**

- 慢慢下拉一点再松手，网格顺着手的势头自然回到原位，不再先停一下再回弹。
- 向下快速一甩可以关闭，小幅慢拖不会误触。
- 下滑关闭后再次打开，网格位于正常顶部，不残留上一次的向下偏移。

**风险与回退**

- 风险：速度阈值过高会失去“甩动关闭”，过低会误关；首轮只调 `1200dp/s` 这一个数。必须保持列表滚动与顶部下拉的现有分工。
- 回退：恢复 96dp 单阈值和零初速度回弹；清理残留位移的修复可单独保留，它不改变曲线。

---

## 4. 明确不能动的回归红线（GOTCHAS）

| GOTCHAS | 本次实施时的禁止项 / 正确做法 |
|---|---|
| 1 玻璃灰板 | 不改玻璃 Modifier 顺序；始终 `layerBackdrop` 在前、`background` 在后。五项都不需要动玻璃链。 |
| 2 文字裁切 | 不给 `TextField` / `Button` 套固定 `height()`；底栏展开仍只动已有尺寸与透明度，不顺手改组件高度。 |
| 3 标题偏右 | 不借动画改造重排顶栏；标题若要居中必须独立铺满，按钮另层叠加。 |
| 4 首页瞬间消失 | 二级页转场期间首页必须持续绘制；不能用 `visible=false` 或 draw 拦截“优化性能”。 |
| 5 导航 Modal | 不把标签面板或二级页改成 `NavTransitions.Modal`；导航仍用 `MiuixDefault`，只覆盖 motion。 |
| 6 飞行变两张图 | 飞行与卡片必须继续用同一 `tab.preview`；禁止回退到模糊整窗 PixelCopy 充当飞行末帧。 |
| 7 飞行盖住标题 | `gridCardRect()` 目标仍只含预览框；网格与飞行矩形继续共用常量。优化项 2 不改目标几何。 |
| 8 PixelCopy 死循环 | 禁止逐帧、轮询或随动画进度抓图；只在既有标签 / URL / 加载事件与最多两次补抓链路内工作，静置零回读。 |
| 9 二级页卡顿 | 不把 backdrop 改成每帧重录；保留 120ms 节流，长页继续用 `LazyColumn`。 |
| 10 首开卡顿 / 缩略图丢失 | 不在打开动画前同步抓 N 张预览；仍每次最多 3 张、`postDelayed` 摊帧、`measuredWidth` 兜底，并接受逐步补齐。 |
| 11 空白帧 / 首帧闪烁 | `BrowserScreen.kt:820-837` 仍须先抓、先糊、再置 `showTabs=true`；失败走预模糊底色 / 降级，不得先显示空面板。 |
| 12 重复依赖 | 不为了动效引入新动画库，也不让内嵌玻璃源码与同包 Maven 依赖并存。 |
| 13 expect/actual | 纯 Android 工程不新增 `expect/actual`；新令牌直接写在现有 `Motion.kt`。 |
| 14 版本未生效 | 真正实施每项后跑 `assembleDebug`，检查 `versionName`，出包后用 aapt2 核验；只跑 Kotlin 编译不算交付。 |
| 15 draw 中调 composable | 不在 `graphicsLayer` / `drawBehind` 内调用 `isSystemInDarkTheme()`、`LocalDensity` 等；dp 转 px、颜色和密度读取提前放到外层。 |

另外保留两条现有生命线：

- `TabSwitcherOverlay.kt:177-179`：关闭且收尾后必须停止渲染，避免全屏遮罩吞触摸。
- `TabSwitcherOverlay.kt:316-350`：所有逐帧值继续在 `graphicsLayer` / `drawBehind` 读取，不能退回到组合期逐帧重组。

---

## 5. 真机验收顺序（无 adb，交给用户观察）

1. **每次只装一项改动**，先记录当前版本对照；最好各拍一段打开、关闭、拖拽的慢动作视频。
2. 优化项 1：连续打开 / 关闭 5 次，并在中途反向；看是否更利落，且无白闪、无底栏迟到、无点击被遮罩吞掉。
3. 优化项 2：分别在有预览、无预览、6 张以上标签时打开；看飞行是否同图落位、标题不遮挡、卡片是否不再过冲。
4. 优化项 3：关闭第一张、中间一张、最后一张，再快速连续关闭；看补位是否连贯、列表是否跳位。
5. 优化项 4：覆盖同排、跨行、反向和取消拖拽；看卡片是否始终跟手。
6. 优化项 5：分别慢拖、阈值附近释放、快速下甩，然后立刻重开；看回弹是否接续、是否误关、是否残留偏移。
7. 每项都补测深色模式、应用“减少动画”与低 RAM 降级；降级时应减少位移，不得因为新增曲线反而更复杂。

若某项出现回归，只回退该项，不用撤销已经验收的其他项。本文不建议首轮改进度环、PixelCopy 触发策略、导航形状或玻璃材质，它们都不应成为“标签页动画更丝滑”的捆绑改动。
