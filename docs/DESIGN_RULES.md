# Allegro 设计规范（DESIGN_RULES）

> 目标：给"新写一个页面/组件"提供明确决策依据，避免每个开发者各自发明。
> 对应 `docs/reviews/UI_RENEWAL_PLAN.md` 的 P0-7。

---

## 1. 尺寸与间距（只用令牌，不写裸 dp）

### 页面边距

| 场景 | 令牌 | 值 | 状态 |
|---|---|---|---|
| **所有页面的左右边距**（目标规范）| `Spacing.page` | **16.dp** | 新代码用；旧页面仍是 `Dimens.PagePadding = 12`，由 P1 迁移 |
| 对话框内边距 | `Spacing.dialog` | 24.dp | 新代码用；旧调用点待接入 |
| 卡片内行首缩进 | `Dimens.RowStart` | 18.dp |
| 卡片内行尾缩进（chevron 贴边）| `Dimens.RowEnd` | 14.dp |

### 通用间距

```kotlin
Spacing.xs = 4.dp    // 紧凑元素（图标与文字之间）
Spacing.s  = 8.dp    // 卡片内行距、按钮间距
Spacing.m  = 12.dp   // 卡片间距、网格间距
Spacing.l  = 16.dp   // 分组间距
Spacing.xl = 24.dp   // 大间距
Spacing.xxl = 32.dp  // 页面级留白
```

**规则**：
- 卡片之间的间距用 `Spacing.m`（12dp）
- 分组之间的间距用 `Spacing.l`（16dp）
- 不要再写 `8.dp` / `12.dp` / `16.dp` 这类裸值

### 图标尺寸

| 场景 | 令牌 | 值 |
|---|---|---|
| 列表行图标 | `IconSize.row` | 24.dp |
| 空态主图标 | `IconSize.empty` | 48.dp |
| 把手/指示器 | `IconSize.handle` | 36.dp |

### 圆角（只允许引用 `Shapes`）

| 场景 | 令牌 |
|---|---|
| 分组卡片 | `Shapes.Card`（24dp）|
| 标签页预览卡 | `Shapes.Tile`（20dp）|
| 底部面板 | `Shapes.Panel`（topStart/topEnd 28dp）|
| 四角浮层 | `Shapes.FloatingPanel`（28dp）|
| 列表项按压高亮 | `Shapes.RowHighlight`（16dp）|
| 小圆角（指示条）| `Shapes.Tiny`（8dp）|
| 胶囊按钮 | `Shapes.Capsule`（percent=50）|

**禁止**：页面里直接写 `RoundedCornerShape(xx.dp)`。

---

## 2. 字号与字重（只用 `TypeScale`）

| 场景 | 令牌 | 值 |
|---|---|---|
| 页面标题 | `TypeScale.Title` | 20.sp |
| 行主文案 | `TypeScale.Body` | 16.sp |
| 行副文案/说明 | `TypeScale.Secondary` | 13.sp |
| 网格标签/极小说明 | `TypeScale.Caption` | 12.sp |
| **卡片外悬浮标签名** | `TypeScale.Micro` | 11.sp |
| 折叠后顶栏标题 | `TypeScale.Collapsed` | 17.sp |
| 地址栏输入 | `TypeScale.Field` | 14.sp |

字重：

```kotlin
TypeScale.TitleWeight   = FontWeight.SemiBold   // 页面标题
TypeScale.RowWeight     = FontWeight.Medium     // 行主文案
TypeScale.BodyWeight    = FontWeight.Normal     // 正文
```

**不要**再写裸 `17.sp` / `14.sp` 这类值。

---

## 3. 页面结构

### 二级页统一走 `ScreenScaffold`

```kotlin
ScreenScaffold(
    title = "标题",
    onBack = { pop() },
    actions = { /* 可选操作 */ },
) { contentModifier ->
    /* 内容 */
}
```

- **不要**自己写 `Scaffold` + `SmallTopAppBar`
- **不要**自己处理返回键
- `contentUnderBar` 表示**内容延伸到顶栏下、页面自管顶部 padding**（滚动穿透）。
  当前二级页**不录制玻璃**（性能原因，见 ScreenScaffold.kt 的说明），不要再按玻璃采样理解。

### 设置页是模板（不动）

`SettingsScreen` + `SettingsKit` 的结构是**数据驱动**的：

```kotlin
SettingsSection(
    title = "分组标题",
    icon = ...,
    keywords = listOf("搜索关键词"),
    rows = listOf(...),    // 数据驱动，自动分隔线
)
```

其他页面**学这个思路**，但**不要动设置页本身**。

---

## 4. 动效

### 时长令牌（`Motion.Duration`）

| 场景 | 令牌 | 值 |
|---|---|---|
| 按下反馈、图标高亮 | `Instant` | 120ms |
| 小面积进出、指示器 | `Quick` | 160ms |
| 标准进出（面板、菜单、颜色）| `Standard` | 200ms |
| **折叠/展开、紧凑过渡** | `Compact` | **240ms** |
| 较大位移（整页滑入、sheet）| `Emphasized` | 260ms |
| **页面级过渡（ScreenScaffold 内容）** | `Screen` | **280ms** |
| 全屏级转场（二级页、首页入场）| `Long` | 320ms |

### 弹簧（`Motion.Springs`）

```kotlin
Motion.Springs.Snappy   // 0.85 / 380 —— 按压、小交互
Motion.Springs.Gentle   // 1.0 / 260 —— 默认
Motion.Springs.Bouncy   // 0.7 / 420 —— 需要回弹的地方
```

**不要**再写裸 `spring(dampingRatio=..., stiffness=...)`。

### 页面转场

标签页转场用 `PhysicalSpring`（`ui/motion/PhysicalSpring.kt`，Luna 同款自研弹簧）：

```kotlin
PhysicalSpring(SpringSpec(dampingRatio = 1f, stiffness = 520f))
```

---

## 5. 空态与加载态

### 列表为空

```kotlin
if (list.isEmpty()) {
    // icon 是必需参数（ImageVector）；装饰性内容可传 AllegroIcons.Background
    EmptyState(
        icon = AllegroIcons.Background,
        title = "暂无数据",
        subtitle = "说明文案",
        actionText = null,      // 可选：配"去添加"等动作按钮
        onAction = null,
    )
}
```

### 加载中

```kotlin
if (loading) {
    LoadingState()
}
```

**所有列表页**都必须有这两个分支，不要显示空白。

---

## 6. 无障碍（contentDescription）

| 场景 | 写法 |
|---|---|
| **功能性图标**（关闭、返回、更多、添加）| **必须** `contentDescription = stringResource(R.string.xxx)` |
| **装饰性图标**（占位图、光斑、纯美术）| `contentDescription = null` |
| 图片内容 | 同上判断 |

**判断标准**：用户**能不能通过读屏理解这个元素的作用**。
如果点了会做事，就必须有描述。

---

## 7. 滚动容器选型

| 内容特征 | 用哪个 |
|---|---|
| **长列表**（可能几十上百条）| `LazyColumn` / `LazyVerticalGrid` |
| **短内容**（一屏或两屏能放下）| `Column` + `verticalScroll` |
| 需要分页/无限滚动 | `LazyColumn` |

**不要**把短内容包进 LazyColumn（过度设计），
**也不要**把长列表放进 verticalScroll（性能问题）。

---

## 8. 提示反馈

目前历史上有三套：
- `Toast.makeText`（22 处）
- 页面内自绘提示（BrowserScreen 底栏，6 处）
- `Snackbar`（0 次）

**目标（P2-7 待实现）**：统一抽 `AllegroToast()`（跟主题、不被 WebView 遮挡）。

**当前阶段（该组件尚未实现）**：新代码沿用现有的 `Toast.makeText`，
BrowserScreen 这类 WebView 遮挡场景用页面内自绘提示。
等 `AllegroToast` 落地后，旧代码再逐步替换。

---

## 9. 组件使用优先级

1. **`AllegroComponents`**（`design/AllegroComponents.kt`）—— 首选
   - `AllegroTopBar` / `AllegroCard` / `AllegroRow` / `AllegroIconButton`
2. **`GroupedCard`** —— 通用分组卡片
3. **`SettingsKit`** —— 仅设置页使用
4. **miuix 组件** —— 上述都不满足时

**不要在页面里手写行/卡片**——重复造轮子且容易走样。

---

## 10. 反模式清单（禁止）

| 反模式 | 原因 |
|---|---|
| 裸 `xx.dp` | 令牌混乱的根源 |
| 裸 `RoundedCornerShape` | `Shapes.kt` 已禁止 |
| 裸 `17.sp` 等 | 野生字号 |
| 自己写 `Scaffold + SmallTopAppBar` | 应用 `ScreenScaffold` |
| 长列表用 `verticalScroll` | 性能 |
| 功能性图标 `contentDescription = null` | 无障碍 |
| 动效裸写时长/弹簧参数 | 应用 `Motion` 令牌 |
| 给 Miuix 组件套 `height()` | 会裁字，用 `heightIn(min=)` |
| 页面自己处理返回键 | `ScreenScaffold` 已处理 |
