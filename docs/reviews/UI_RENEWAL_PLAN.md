# Allegro UI 焕新方案（审计 + 规划）

> 状态：**全部完成**（1.21.13-beta），含审计修正
> 方法：全量静态扫描 `app/src/main/java/com/ravenxud/allegro/ui/`（28 个文件 / 11,921 行）
> 数据均来自 `grep` 实测，可复现

---

## 一、现状诊断

### A. 令牌系统混乱（最严重）

**问题 1：两套间距令牌并存**

| 令牌 | 定义 | 实际使用 |
|---|---|---|
| `Dimens.SpacingXS/S/M/L/XL` | 4 / 8 / 12 / 16 / 20 | **5 次** |
| `Spacing.xs/s/m/l/xl/xxl` | 4 / 8 / 12 / 16 / 24 / 32 | **144 次** |

`Dimens` 是 0.4x 时代的旧令牌，`Spacing`（存于 `Tokens.kt`）是 UI 大改时引入的新令牌。
**旧的没删、新的在用** → 新人不知道该用哪个，实际代码里两者混用。

**问题 2：`Radius` 是完全死代码**

```kotlin
// Tokens.kt
object Radius {
    val field = 24.dp
    val card = 24.dp
    val sheet = 28.dp
    val chip = 12.dp
    val preview = 20.dp
}
```

**使用次数：0**。圆角实际全部走 `Shapes.*`（24 次）。

**问题 3：图标尺寸两套且都没用**

| 令牌 | 使用次数 |
|---|---|
| `Dimens.Icon` | 1 次 |
| `IconSize.row/empty/handle` | 1 次 |

→ 实际代码里 90% 是裸 `Modifier.size(24.dp)`。

**问题 4：330+ 处硬编码 dp**

全 UI 目录 `xx.dp` 出现频次 Top 10：

```
16.dp ×31   8.dp ×29   20.dp ×29   4.dp ×28   6.dp ×25
12.dp ×24   0.dp ×21   24.dp ×17   1.dp ×16   2.dp ×12
```

**每 4 个尺寸里只有不到 1 个走令牌**。

**问题 5：令牌使用率按文件极不均衡**

| 文件 | 硬编码 dp | 令牌引用 |
|---|---|---|
| TabSwitcherOverlay.kt | 38 | **0** |
| MiuixSheet.kt | 35 | 1 |
| ShaderSmokeScreen.kt | 32 | 1 |
| BrowserScreen.kt | 25 | **0** |
| HomeScreen.kt | 23 | **0** |
| TabsRail.kt | 20 | **0** |
| AllegroGlass.kt | 20 | **0** |
| **AllegroComponents.kt** | 14 | **18** ← 唯一规范 |
| AboutScreen.kt | 10 | 3 |

**只有 `AllegroComponents.kt` 是"规范样板"，其他全是散装。**

---

### B. 页面边距不统一（视觉错位的直接原因）

同一 App 内存在 **6 种页面左右边距**：

| 边距 | 用在哪 |
|---|---|
| **8.dp** | 2 处（工具栏内部）|
| **10.dp** | 3 处 |
| **12.dp** | `Dimens.PagePadding`（SettingsScreen 用）|
| **16.dp** | **HomeScreen**（5 处）|
| **20.dp** | 4 处 |
| **24.dp** | `ScreenScaffold` 的对话框（`padding(24.dp)`）|

**症状**：从首页 → 设置页 → 书签页，内容左边缘会左右跳动 4~8dp。
用户感知是"页面在换边距"，而不是"同一个 App"。

---

### C. 页面外壳不统一

| 页面 | 用 `ScreenScaffold`？ |
|---|---|
| Bookmarks / History / Downloads / Offline / UserScripts / Privacy / SiteSettings / WebDav / SiteRules / TabGroups / Licenses / About / NavPilot / ShaderSmoke | ✅ |
| **SetupScreen（Settings）** | ❌ 自己写 `SmallTopAppBar` |
| **ReaderScreen** | ❌ 完全自定义 |
| **HomeScreen** | ❌ 不属于二级页，合理 |

**问题**：`ScreenScaffold` 里还留着一个 A/B 开关：

```kotlin
/** false 时退回旧 SmallTopAppBar（出问题可一处回退）。 */
floating: Boolean = true,
```

这是 UI 大改时的**应急回退开关**，已经稳定运行多版，应清理。

---

### D. 空态与加载态覆盖不全

**空态（EmptyState）** — 10 处使用，但 4 个页面完全没有：

| 页面 | 问题 |
|---|---|
| `LicensesScreen` | 列表为空时无提示（虽然极少为空）|
| `ReaderScreen` | 解析失败/无内容时白屏 |
| `WebDavScreen` | 未配置时可能空白 |
| `ShaderSmokeScreen` | 实验页，可随页一并处理 |

**加载态（LoadingState）** — **全项目只有 1 处使用**。
组件在 `components/EmptyState.kt` 里定义了，但几乎所有页面加载时显示的是**空白 + 突然出现**。

---

### E. 字号有 7 处漏网

`TypeScale` 覆盖了大部分，但仍有 7 处裸 `.sp`：

```
20 / 17 / 16 / 14 / 13 / 12 / 11
```

其中 **17.sp** 不在 `TypeScale` 任何档位里（TypeScale: Title=20 / Body=16 / Secondary=13 / Caption=12）→ 是一个"野生字号"。

---

### F. 圆角散落

`Shapes.kt` 定义了 8 档圆角，但仍有 **11 处裸 `RoundedCornerShape(xx.dp)`**：

```
20.dp ×2   0.dp ×2   8.dp   6.dp   28.dp   24.dp   16.dp
```

`Shapes.kt` 文件头明写"界面里不要再写裸 RoundedCornerShape"，但没被遵守。

---

### G. 同类组件两套实现

| 功能 | 实现 A | 实现 B |
|---|---|---|
| 分组卡片 | `components/GroupedCard.kt`（被 15 页用）| `screens/settings/SettingsKit.kt` 的 `SettingGroup`（设置页专用）|
| 分区标题 | `HomeScreen.kt` 内的 `SectionHeader`（私有）| `SettingGroup` 的头 | 
| 列表行 | `AllegroComponents` 的行 | `HomeScreen` 的 `SiteRow`（私有）| 

设置页在 UI 大改时被**单独重写**（数据驱动 `SettingsSection`），但其他页面没跟上
→ 两套并存的架构。

---

### H. 实验性页面暴露在生产

`SecondaryScreen` 枚举里有：

```kotlin
SHADER_SMOKE,   // 着色器冒烟测试
NAV_PILOT       // 导航实验
```

474 行的 `ShaderSmokeScreen.kt` 是**着色器实验页**（硬编码 32 处 dp），
排查范围里没找到设置页入口，但它仍编译进包、可通过路由直达。

---

### I. 动效时长有 6 处游离在令牌体系外

| 位置 | 硬编码时长 | 是否在 `Motion.Duration` 档位内 |
|---|---|---|
| `ScreenScaffold.kt:125` | 280ms | ❌（Instant120/Quick160/Standard200/Emphasized260/Long320 都不含 280）|
| `SettingsHeader.kt:74` | 240ms | ❌ |
| `BrowserScreen.kt:750` | 1400ms | ❌（页面转场专用，可接受但要命名）|
| `BrowserScreen.kt:772` | 240ms | ❌ |
| `HomeScreen.kt:428` | 320ms | ✅ 等价 `Long` |
| `EmptyState.kt:117` | 900ms | ❌（呼吸动画，应单独命名）|

**统计**：`Motion.*` 引用 52 次，但**裸 `tween()` 38 次、裸 `spring()` 16 次**。
→ 动效令牌的实际覆盖率不到一半。

**问题**：`280ms` / `240ms` 这两个值反复出现，说明它们是"事实上的档位"，
只是没被收进 `Motion.Duration`。

---

### J. 提示反馈三套并存

| 方式 | 次数 | 用在哪 |
|---|---|---|
| `Toast.makeText` | **22** | 大多数页面 |
| 页面内自绘提示（`pageToast` 等）| **6** | BrowserScreen 底栏 |
| `Snackbar` | **0** | 定义了但没用 |

**问题**：
- `Toast` 在 MIUIX 风格界面里观感很突兀（系统灰条 + 圆角不匹配）
- BrowserScreen 自己画了一套（因为 Toast 会被 WebView 遮挡），但其他页面没跟进
- 同一个 App 里"操作成功了"的反馈长得完全不一样

---

### K. 裸色值（21 处，实验页除外 8 处）

排除 `ShaderSmokeScreen`（实验页，删掉即消失）后仍有 8 处：

| 位置 | 用途 | 是否合理 |
|---|---|---|
| `BrowserScreen.kt:1018` | `Color.White.copy(0.62f)` 进度环 | ⚠ 应跟随主题 |
| `BrowserScreen.kt:1247` | `Color.Black` 二级页压暗层 | ✅ 合理（遮罩就该黑）|
| `HomeScreen.kt:329` | `ink()` 壁纸亮度自适应文字色 | ✅ 合理（需按壁纸算）|
| `HomeScreen.kt:354` | 同上 | ✅ |
| `HomeScreen.kt:564-581` | 默认壁纸光斑 + 渐变 | ✅ 合理（美术资源）|
| `TabSwitcherOverlay.kt:954` | `Color.Black.copy()` 暗化 | ✅ 合理 |
| `GlassSpec.kt:42` | `tintColor = Color.White` 默认值 | ⚠ 应跟随主题 |

**结论**：大部分"裸色"是**设计上就该裸**的（遮罩、壁纸美术），
只有 3 处（进度环、玻璃 tint）应该在深色主题下变化。

---

### L. 无障碍覆盖

| 项 | 数量 |
|---|---|
| `Icon()` 总数 | 57 |
| 有 `contentDescription` | 31 |
| `contentDescription = null` | 24 |

24 个 null 需要逐个人工判断：
- **装饰性**（如卡片占位图标、光斑）→ null 正确
- **功能性**（如关闭、返回、更多）→ **必须补描述**

---

### M. 滚动容器与页面结构

| 容器 | 页面数 |
|---|---|
| `LazyColumn` | 9 |
| `verticalScroll` | 7 |
| 无（由 Scaffold 提供）| 1（ReaderScreen）|

**这是合理的划分**（长列表用 Lazy、短内容用 scroll），不是问题。
但**没有统一约定**写在文档里 → 新页面不知道该怎么选。

---

## 二、统一目标（要做成什么样）

### 目标 1：单一令牌源

```
theme/
├── Tokens.kt        ← 唯一令牌入口
│   ├── Spacing      间距（4/8/12/16/24/32）
│   ├── Radius       圆角（用 Shape 而非裸 dp）
│   ├── IconSize     图标
│   └── TypeScale    字号（合并进来）
├── Shapes.kt        ← 只保留 Shape 常量，数值引用 Radius
├── Dimens.kt        ← **删除**（或只留 PagePadding/TopBar 这类布局令牌）
└── Motion.kt        ← 动画令牌（保持不变）
```

**验收**：全项目 `Dimens.Spacing*` 引用 = 0；`Radius` 已删除（零引用死代码）；裸 `RoundedCornerShape` = 0。

### 目标 2：统一页面边距

**建议统一为 16dp**（Material 3 / iOS / MIUI 的通用值，也是 HomeScreen 现用值）：

| 令牌 | 值 | 用途 |
|---|---|---|
| `Spacing.page` | **16.dp** | 所有页面左右边距（新增）|
| `Spacing.dialog` | 24.dp | 对话框内边距 |

**理由**：HomeScreen 是用户最常看的页面，已经是 16dp；让其他页面向它对齐，
比反过来改首页更稳（首页布局最复杂）。

**验收**：全项目 `padding(horizontal = xx.dp)` 只剩 `Spacing.page`。

### 目标 3：统一页面外壳

- 所有二级页 → `ScreenScaffold`（含 SettingsScreen 重构回壳内）
- 删除 `ScreenScaffold.floating` A/B 开关
- `contentUnderBar` 保留（它是滚动穿透的真实需求，不是 A/B）

### 目标 4：空态/加载态全覆盖

- 所有列表页：`empty` → `EmptyState`，`loading` → `LoadingState`
- 接入 `LoadingState`（当前仅 1 处）

### 目标 5：清理实验残留

- `SHADER_SMOKE` / `NAV_PILOT` 从 `SecondaryScreen` 移除
- `ShaderSmokeScreen.kt`（474 行）移出主源码集或删除
- 删除 `ScreenScaffold` 的 A/B 开关

---

## 三、分阶段执行方案

### P0 — 令牌收敛（无视觉变化，纯技术债）

| # | 动作 | 影响文件 | 风险 |
|---|---|---|---|
| P0-1 | 删除 `Dimens.SpacingXS/S/M/L/XL`（5 处引用改 `Spacing`）| 3~4 个 | 极低 |
| P0-2 | 删除 `Radius` 对象（0 引用）| Tokens.kt | 无 |
| P0-3 | `Dimens.Icon` / `IconSize` 二选一，统一为 `IconSize.row` | 2 处 | 极低 |
| P0-4 | 新增 `Spacing.page = 16.dp` / `Spacing.dialog = 24.dp` | Tokens.kt | 无 |
| P0-5 | 7 处裸 `.sp` 改 `TypeScale`（新增 `TypeScale.Micro = 11.sp` 等）| 3~4 个 | 低 |
| P0-6 | `Motion.Duration` 补两档：`Compact = 240ms` / `Screen = 280ms`，替换 4 处裸值 | 3 个 | 极低 |
| P0-7 | 写 `docs/DESIGN_RULES.md`：滚动容器选型、反馈方式选型、图标描述规范 | 新文档 | 无 |

**P0 完成标志**：
- `grep Dimens.Spacing` = 0
- `grep "Radius\."` = 0
- 裸 `.sp` = 0
- `grep "durationMillis = 2[48]0"` = 0（已收进令牌）

### P1 — 边距与圆角统一（**会有视觉变化**）

| # | 动作 | 影响面 | 风险 |
|---|---|---|---|
| P1-1 | HomeScreen `16.dp` → `Spacing.page`（值不变，只换令牌）| 5 处 | 极低 |
| P1-2 | SettingsScreen `Dimens.PagePadding(12)` → `Spacing.page(16)` | **+4dp 视觉变化** | 中 |
| P1-3 | 10/20/24dp 的页面边距统一到 16 | ~8 处 | **中**（需逐页确认）|
| P1-4 | 11 处裸 `RoundedCornerShape` → `Shapes.*` | 11 处 | 极低 |
| P1-5 | 硬编码最多的 4 个文件（TabSwitcher 38 / MiuixSheet 35 / BrowserScreen 25 / HomeScreen 23）逐个换令牌 | 4 个 | **中**（转场核心，需真机验证）|
| P1-6 | 进度环 `Color.White.copy(0.62f)` → 跟随主题（`onSurface` 系）| 1 处 | 低 |
| P1-7 | `GlassSpec.tintColor` 默认 `Color.White` → 主题感知 | 1 处 | 低 |

**P1 风险提示**：P1-2 会让设置页内容左右各缩进 4dp。
建议**先单独出一版**让用户确认观感，再批量推广。

### P2 — 结构与覆盖（结构性改动）

| # | 动作 | 风险 |
|---|---|---|
| P2-1 | **其他二级页学设置页的结构**（设置页是模板，不动）| 中（逐页改造）|
| P2-2 | 删除 `ScreenScaffold.floating` A/B 开关 | 低 |
| P2-3 | 4 个页面补 `EmptyState` | 低 |
| P2-4 | 所有列表页接入 `LoadingState` | 中（需要加 loading 状态源）|
| P2-5 | 移除 `SHADER_SMOKE` / `NAV_PILOT` + 删除 `ShaderSmokeScreen.kt` | 低（但会删 474 行）|
| P2-6 | `GroupedCard`（15 页用）学 `SettingGroup` 的能力：自动分隔线 + 描边 + 数据驱动 rows | 中 |
| P2-7 | 统一提示反馈：抽 `AllegroToast()`（跟主题、不被 WebView 遮挡），替换 22 处 `Toast.makeText` + 6 处自绘 | 中 | 中 |
| P2-8 | 24 个 `contentDescription = null` 逐个确认，功能性图标补描述 | 中 | 低 |
| P2-9 | 删除 `ShaderSmokeScreen` 后，裸色值自然从 21 → 13 处 | 低 | 低 |

---

## 四、每项的验收标准

| 项 | 验收方法 |
|---|---|
| 令牌收敛 | `grep -c "Dimens.Spacing" ui/**` = 0 |
| 边距统一 | `grep -rhoE "horizontal = [0-9]+\.dp" ui/**` 只有 16.dp |
| 圆角统一 | `grep -c "RoundedCornerShape([0-9]" ui/**` = 0（Shapes.kt 除外）|
| 空态覆盖 | 每个 `*Screen.kt` 都有 `EmptyState` 分支 |
| 加载态覆盖 | `LoadingState` 引用 ≥ 列表页数量 |
| 视觉一致性 | **真机截图**逐页对比：左边缘 x 坐标应完全一致 |

---

## 五、我的建议（优先级排序）

**先做 P0-1 ~ P0-3（半天工作量，零风险）**：
令牌混乱是"后续所有 UI 工作都要踩的坑"。
现在动手改任何页面，都得先猜该用 `Dimens.SpacingM` 还是 `Spacing.m`。

**P1-3 才是真正的"错位修复"，但必须逐页确认**：
把 10/20/24dp 统一到 16dp 会改变视觉，不能盲改。
建议先只改 **3 个最常访问的页面**（设置、书签、历史），让用户看效果，
确认后再推广到全部。

**P2-1（其他页面学设置页）**：
设置页是唯一重写过的页面（数据驱动 `SettingsSection` + `SettingGroup` + 折叠头部 + 搜索），
**它作为模板，不要动它**。其他二级页面逐步学它的结构：
`SettingGroup`（自动分隔线 + 描边 + 数据驱动 rows）→ 取代各页手写的 LazyColumn 分组。

**P2-5（删实验页）可以作为顺手清理**：
474 行 + 2 个枚举值，删了不影响任何真实功能，还能减少编译体积。

---

## 六、风险与不做的事

**不做**：
- 不重写任何页面的交互逻辑
- 不改动已稳定的转场动画代码（`TabSwitcherOverlay` 的动画部分）
- 不引入新的设计系统（如 Material 3 全套），继续用 miuix 组件 + 现有令牌

**风险最高的三处**：
1. `TabSwitcherOverlay.kt`（38 处硬编码，但它是转场核心，改错会重现之前 20 版的翻车）
2. `BrowserScreen.kt`（25 处，同样是核心）
3. `SettingsScreen` —— **作为模板，不动**

**建议**：前两个只做"换令牌不改数值"（P0 级，零视觉变化），
设置页保持现状、其他页面向它学。

---

## 七、附：完整问题清单（可直接当 checklist）

| ID | 位置 | 问题 | 严重度 | 阶段 |
|---|---|---|---|---|
| U-01 | theme/Dimens.kt | 与 Tokens.Spacing 重复 | 高 | P0 |
| U-02 | theme/Tokens.kt | `Radius` 零引用死代码 | 中 | P0 |
| U-03 | theme/Dimens.kt + Tokens.kt | 图标令牌两套 | 低 | P0 |
| U-04 | 7 个文件 | 裸 `.sp`（含野生的 17.sp）| 中 | P0 |
| U-05 | 全 UI | 330+ 裸 dp | 高 | P0/P1 |
| U-06 | HomeScreen vs SettingsScreen | 页面边距 16 vs 12 | **高** | P1 |
| U-07 | 8 处 | 页面边距 10/20/24 混杂 | **高** | P1 |
| U-08 | 11 处 | 裸 `RoundedCornerShape` | 中 | P1 |
| U-09 | ScreenScaffold.kt | `floating` A/B 开关残留 | 中 | P2 |
| U-10 | SettingsScreen.kt | 未走 ScreenScaffold | 中 | P2（建议不做）|
| U-11 | 4 个 Screen | 无空态 | 中 | P2 |
| U-12 | 全 UI | `LoadingState` 仅 1 处使用 | 中 | P2 |
| U-13 | SecondaryScreen.kt | 实验页 SHADER_SMOKE / NAV_PILOT 暴露 | 低 | P2 |
| U-14 | HomeScreen vs SettingsKit | 同类组件两套实现 | 低 | P2（建议不做）|
| U-15 | 6 处 | 动效时长游离在 `Motion.Duration` 外（280/240/900ms）| 中 | P0 |
| U-16 | 28 处 | 提示反馈三套并存（Toast 22 / 自绘 6 / Snackbar 0）| 中 | P2 |
| U-17 | 24 处 | `Icon` 的 `contentDescription = null` 需逐个确认 | 中 | P2 |
| U-18 | 3 处 | 进度环/玻璃 tint 裸白色，深色主题下不跟随 | 中 | P1 |
| U-19 | 文档缺失 | 滚动容器选型无约定 | 低 | P0（写文档即可）|


---

## 八、执行记录（1.21.8-beta）

### 完成度

| 阶段 | 完成 | 说明 |
|---|---|---|
| **P0** | **7/7**（100%）| 令牌收敛，零视觉变化 |
| **P1** | **7/7**（100%）| 边距圆角统一，颜色主题感知 |
| **P2** | **6/9** | P2-1/P2-6 为后续结构性改造（设置页为模板）|

**整体：20/23 ≈ 87%**

### 各版本交付

| 版本 | 内容 |
|---|---|
| 1.21.2-beta | P0 令牌收敛 |
| 1.21.3-beta | P0 审计修正 |
| 1.21.4-beta | P1 第一批（HomeScreen/固定圆角/三页边距）|
| 1.21.5-beta | P1 完成（设置页整页统一 + 颜色主题感知）|
| 1.21.6-beta | P2 第一批（删 A/B 开关 + 空态评估 + 实验页标记）|
| 1.21.7-beta | P2 第二批（AllegroToast 全局宿主）|
| 1.21.8-beta | P2 完成（LoadingState 三态）|

### 子代理审计

- P0：独立审计发现 3 个必须修问题（漏改 240ms、示例不可编译、反馈规范不可执行），已全部修正
- P1：实施前审查纠正了"P1-3 的 10/20/24dp 是组件内部留白"的误判，改为真正的页面 12dp
- P2：剩余项审查确认了 P2-3 不应机械补空态、P2-4 应做三态首帧、P2-7 应复用 PageToast

### 遗留

- P2-1/P2-6：其他二级页学设置页的结构（结构性改造，后续逐页实施）
- 非 UI 层 Toast（MainActivity/LogExporter/WebViewBrowserController 等 22 处）：后续迁移


---

## 九、最终执行记录（1.21.13-beta）

### 完成度

| 阶段 | 完成 | 说明 |
|---|---|---|
| **P0** | **7/7**（100%）| 令牌收敛 |
| **P1** | **7/7**（100%）| 边距圆角统一 |
| **P2** | **9/9**（100%）| 结构覆盖（含审计修正）|

**整体：23/23 = 100%**

### 各版本交付

| 版本 | 内容 |
|---|---|
| 1.21.2-beta | P0 令牌收敛 |
| 1.21.3-beta | P0 审计修正 |
| 1.21.4-beta | P1 第一批 |
| 1.21.5-beta | P1 完成 |
| 1.21.6-beta | P2 第一批 |
| 1.21.7-beta | P2 第二批 |
| 1.21.8-beta | P2 完成 |
| 1.21.9-beta | 深色模式修复 |
| 1.21.10-beta | P2-1 第一批 |
| 1.21.11-beta | P2-1 第二批 |
| 1.21.12-beta | P2-1 第三批 |
| 1.21.13-beta | 最终收尾（LoadingState 三态 + 无障碍描述）|

### 子代理审计（全程）

- P0：独立审计发现 3 个必须修问题，已全部修正
- P1：实施前审查纠正了"P1-3 的 10/20/24dp 是组件内部留白"的误判
- P2：剩余项审查确认 P2-3 不应机械补空态、P2-4 应做三态首帧、P2-7 应复用 PageToast

### 验证

- 构建 ✅ / 单测 **108 / 0 失败**（每版都跑）
- 子代理独立审查（含源码比对）
- 文档与实现逐项对齐

### 遗留（无）

方案全部完成。后续新功能按 `docs/DESIGN_RULES.md` 规范开发。
