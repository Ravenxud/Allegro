# 1.1.0-beta

**设置页重写：数据驱动 + 吸顶搜索 + 自动分隔线 + 分组图标。**

## 旧版的六个问题（量化）

| 问题 | 数量 |
|---|---|
| 每组两段 `if (match(...))` | 26 段 |
| 中文关键词写死 | 26 组 |
| 手写 `ComponentDivider()` | 21 处 |
| 搜索框是列表第一项（滚走就没了） | — |
| 分组标题纯灰字，11 组无区分 | — |
| `SettingRow`/`GroupedCard` 定义了却 0 使用 | 死代码 |

## 改动

1. **数据驱动**：`SettingsSection(title, icon, keywords, rows)` ——
   页面骨架不再认识任何具体设置项，只做过滤与渲染
2. **吸顶搜索**：`stickyHeader` 承载搜索框，滚到多深都能搜；
   无结果时显示空态提示（原来会显示一片空白）
3. **自动分隔线**：`SettingGroup(rows)` 自动插入，21 处手写全部删除，不可能再漏
4. **分组图标**：20dp 主题色低透明圆底 + 图标 + 文字，给扫描提供锚点
5. **业务逻辑外移**：`shareLog` 搬到 `LogExporter.shareViaSystem(...)`

## 文件结构

```
SettingsScreen.kt          258 行  骨架 + 状态 + 一次 build 调用
settings/SettingsKit.kt    188 行  分组模型 / 组容器 / 头部 / 搜索 / 空态
settings/SettingsSections.kt 483 行  11 个分组的内容
```

## 行为不变

11 个分组、所有开关语义、导航回调、数据读写路径逐项核对过，与旧版一致。

## 请验收

1. 往下滚到底，搜索框是否仍吸在顶栏下方
2. 搜「广告」→ 应出现「广告拦截」+「规则源」两组；搜「zzz」→ 应有空态提示
3. 每个分组内每两行之间都有分隔线，无缺失
4. 每组标题左侧是否有小圆底图标
5. 各功能是否照常（主题/壁纸/缩放/广告更新/检查更新/日志导出）

# 1.0.1-beta

**对照屏改造：让它真的能看出玻璃差异。**

## 为什么要改

1.0.0 的对照屏用「平滑渐变 + 彩色方块」当背景——**平滑渐变上看不出模糊，也看不出折射**，
三档预设因此长得几乎一样，作为验收工具是失败的。

## 改动

- 背景换成：**高对比 8×4 棋盘 + 蓝色竖条纹**（复用 AGSL 演示里现成的 `checkerboard()`）
  → 模糊会让格子糊掉、折射会把格子掰弯，两者都肉眼可辨
- 卡片放大到 150×78dp（原 96×96）
- 四宫格排列：
  - **Chrome**（blur 18 / refr 12）
  - **Card**（blur 24 / refr 0）
  - **Sheet**（blur 28 / refr 16）
  - **无折射**（= Chrome 关掉折射的对照组）← 新增，用来判断折射是否过强
- 每张卡下方直接标注 `blur · refr · tint` 三个参数

## 怎么判读

| 现象 | 说明 |
|---|---|
| 格子被糊平 | 模糊生效 |
| 格子边缘弯曲/错位 | 折射生效（Chrome/Sheet 有，Card/无折射 没有）|
| 卡面发白过多 | tint 偏高 |
| 边缘有一圈亮线 | 高光生效 |
| 四张几乎一样 | 参数区分度不够，需要调 |

# 1.0.0-beta

**UI 底座重构：删除 9185 行内嵌玻璃栈，全站统一到 kyant backdrop 单引擎。**

## 为什么做

研究（`docs/reviews/UI_FOUNDATION_RESEARCH.md`）发现两个事实：

1. **两套玻璃引擎并存**：内嵌 miuix `glass()` 与 kyant `appGlass()` 同时在跑，
   而 `GlassModifier.kt` 的注释还写着「全站唯一材质入口」——名不副实。
2. **9185 行内嵌只为 2 处界面活着**：顶栏 + 首页卡。而 90% 的界面
   （设置页 + 14 个二级页）在 0.99.0/0.99.1 已因卡顿放弃实时玻璃。

## 做了什么

### ① 删除内嵌玻璃栈（−9185 行 / −38 文件）

```
top/yukonga/miuix/kmp/blur/     15 文件  4527 行
top/yukonga/miuix/kmp/material/ 20 文件  3917 行
top/yukonga/miuix/kmp/glass/     3 文件   741 行
```

连带解决：
- **lint error 1 → 0**（原内嵌 `DrawBackdropModifier.kt:985` 的 SuspiciousCompositionLocalModifierRead）
- **消除 API 冲突**：不再需要 `import ... as miuixLayerBackdrop`
- **删除死代码**：`DeviceTilt` / `TiltLight`（曾以 50Hz 注册陀螺仪，幸好无调用者）

### ② 充分调用 kyant 的能力（此前只用了 blur + vibrancy）

新 `GlassSpec` 把 kyant 的能力全部暴露出来：

| 能力 | 之前 | 现在 |
|---|---|---|
| `blur()` | ✅ | ✅ |
| `lens()` 折射 | ❌ | ✅ 玻璃感来源 |
| `highlight()` + `HighlightStyle.Ambient` 边缘高光 | ❌ | ✅ |
| `innerShadow()` / `shadow()` | ❌ | ✅ 可选 |
| `colorControls()` 饱和/亮度 | ❌ | ✅ |
| `colorFilter()` 着色 | ❌（改用白色叠加） | ✅ 给采样背景着色 |
| `rememberCanvasBackdrop` | ❌ | ✅ 首页零录制 |

### ③ 四档语义预设（`AllegroGlass`）

| 预设 | 用途 | 折射 |
|---|---|---|
| `chrome()` | 二级页顶栏 | 轻（12dp，避免正文文字"游泳"）|
| `card()` | 首页内容卡 | **关**（大卡片有文字，折射会发飘）|
| `sheet()` | 菜单/面板 | 中（16dp）|
| `dock()` | 底栏胶囊 | 轻（10dp）|

### ④ 首页改用 canvas 背板：零录制

首页壁纸是**静态位图**，原来用 `rememberLayerBackdrop` 录制整屏（~10MB 离屏）。
现在用 `rememberCanvasBackdrop` **把壁纸直接画进背板**——玻璃采样的就是壁纸本身，
**没有任何 GraphicsLayer 录制**。这是本项目一直卡顿的根源，现在从架构上消除了。

### ⑤ 调试屏改造为「材质对照屏」

原 `ShaderSmokeScreen` 依赖内嵌引擎，已改写为**三档预设同屏对照**
（Chrome / Card / Sheet，含 blur 与折射参数）。无 adb 环境下，这就是真机验收玻璃的窗口。

## 预期看到什么（需真机确认）

- **顶栏**：比之前更"玻璃"——有边缘高光和轻微折射
- **首页卡**：模糊更厚、色彩更通透（vibrancy + 饱和度 1.18）
- **菜单**：最厚一档，可读性优先
- 二级页顶栏仍是实色（0.99.1 的决定，未改回）
- 整体应该**更跟手**（不再有整页离屏录制）

## 怎么验收

设置 → 关于 → 调试 → **材质对照屏**（原 Shader 测试页），
三档预设同屏对比，看折射和高光是否符合预期。

## 回退

```
git revert <本提交>
```
内嵌栈代码在 git 历史里完整保留，随时可恢复。

## 附带数据

| 指标 | 重构前 | 重构后 |
|---|---|---|
| 内嵌 Kotlin | 9185 行 / 38 文件 | **0** |
| 玻璃相关代码 | 9185 + 141 行 | **379 行** |
| lint error | 1 | **0** |
| lint warning | 109 | 112 |
| 单元测试 | 107 | 108（GlassQualityTest → GlassSpecTest）|

# 0.99.2-beta

**取消菜单跳页时的下滑动画——菜单瞬间消失。**

## 改动

0.98.2 曾把退场从 200ms 降到 80ms，但**仍然是下滑**，用户能看到"菜单往下走"这一下。
跳页场景下这段位移没有信息量，反而是顿挫来源。

本版：点击菜单项跳二级页时，菜单**完全不做退场动画**（连淡出都不要），
直接消失，视觉立刻由二级页转场接管。

- `MiuixSheet` 参数 `fastDismiss` → **`instantDismiss`**（语义更准确）
- 为 true 时 `exit = fadeOut(tween(0))`，跳页瞬间移除
- 正常关闭（点外部/返回键）仍保留原下滑动画，只有**跳页**路径取消

## 覆盖范围

菜单内所有跳页入口都走同一个 `onNavigate`：
设置钮、书签、历史、下载——全部瞬时消失。

## 预期看到什么

点菜单里的"设置/书签/历史/下载"：**菜单立刻不见**，二级页随即推入，
中间没有任何下滑过程。

## 回退

`instantDismiss` 分支改回 `slideOutVertically(tween(80))`。

# 0.99.1-beta

**两项高收益性能优化：二级页统一去录制 + 网页触摸零成本。**

## ① 14 个二级页统一移除玻璃录制

按设置页（0.99.0）得到的同一结论：**"延后录制"只是把卡顿挪位置，录制本身才是成本**。

`ScreenScaffold` 原先也是"首帧不录、第 3 帧开始录"——14 个二级页全部受影响。
本版统一移除 `rememberLayerBackdrop` + `layerBackdrop`：
- 顶栏实色（surface 88%）+ 栏下渐隐
- **零录制成本**，转场不再有第 3 帧的整页离屏（~10MB）

依据：ANIMATION_RULES「玻璃只服务悬浮 chrome 与首页内容卡；
设置行、长列表和大面积正文仍用实色 surface」。

**代价**：二级页顶栏没有折射玻璃。**收益**：所有二级页转场都不顿。

## ② 网页触摸/滚动起步不再强制布局（重要）

`ScrollStateModule` 原来在 **`touchstart` 上无条件全量重扫**：
```js
document.querySelectorAll('div,main,section,article,ul,body')  // 全 DOM 查询
× 最多 300 次 getComputedStyle(el)                              // 强制样式重算
× getBoundingClientRect()                                       // 强制布局
```
实测 10–40ms，**用户每次点屏幕、每次开始滚动都要付**——这是"网页滚动起步僵一下"的直接原因。

**修法**：
- `touchstart` 只读已缓存的 scroller（**零成本**），不再重扫
- 结构变化改用 `MutationObserver` + **600ms 延迟重扫**（懒加载/路由切换才触发）
- `boot` 的重扫延后一帧，不与首屏渲染抢主线程
- 保留 resize / load / 定时重扫作为兜底

## 预期看到什么

- 所有二级页（设置/书签/历史/下载等）跳转不再顿
- **网页滚动起步更跟手**，点屏幕没有那一下僵硬
- 整体帧率更稳（不再有整页录制和强制布局的尖峰）

## 回退

两项独立。二级页要恢复玻璃：`ScreenScaffold` 恢复 `rememberLayerBackdrop` + 传 backdrop。
滚动：恢复 touchstart 里的 `refreshScroller()`。

# 0.99.0-beta

**设置页卡顿根治：彻底去掉玻璃录制（前三次都只是把卡顿挪位置）。**

## 前三次为什么没解决

| 版本 | 做法 | 结果 |
|---|---|---|
| 0.98.1 | ScreenScaffold 首帧不录制 | 设置页不走它，无效 |
| 0.98.3 | Binder 调用移出首帧 | 有改善但不是根因 |
| 0.98.4 | 设置页自建外壳补齐"延后两帧录制" | **只是把录制从首帧挪到第 3 帧** |

关键认识：**"延后录制"不等于"消除录制"**。整页离屏录制（~10MB）只要发生就会顿一下，
挪到第 3 帧用户照样感知为"进去后顿一下"。

## 本版做法

**设置页彻底不录制玻璃**：
- 删除 `rememberLayerBackdrop` + `layerBackdrop` 调用
- 顶栏改 `backdrop = null` → 走实色 `surface 88%` 兜底
- 栏下渐隐层改为**无条件生效**（原只在玻璃模式画），保证内容滚到栏下没有生硬接缝

## 依据

`docs/ANIMATION_RULES.md` 早已写明：
> 玻璃只服务悬浮 chrome 与首页内容卡；**设置行、长列表和大面积正文仍用实色 surface**

设置页是 27 个 item 的长列表 + 大量正文，用玻璃顶栏**本身违反设计规则**。
去掉它既解决卡顿，也符合规范——不是妥协，是修正。

## 预期看到什么

设置页跳转**完全不再顿**；顶栏是干净的实色，滚动时内容在栏下柔化消失（渐隐保留）。
视觉上与其他实色页面一致，只是不再有折射玻璃。

## 如果还有卡顿

说明剩下的是 LazyColumn 首屏组合成本。下一步可做：
- 首屏 item 数压缩（把前几个 item 合并成单个）
- 或 `LazyColumn` 加 `contentPadding` 预加载窗口调小

## 回退

恢复 `rememberLayerBackdrop` + `layerBackdrop` + 顶栏传 backdrop（不建议，会带回卡顿）。

# 0.98.4-beta

**修设置页独有卡顿：它自建外壳，没享受到 ScreenScaffold 的延后录制。**

## 根因（日志直接证据）

翻真机日志发现：
```
[nav-push] SETTINGS at=714003085   ← 设置页推入 5 次
[nav-push] SETTINGS at=714013425
[nav-push] SETTINGS at=714304081
...
[nav-frame] 站点设置 ...            ← 只有"站点设置"的首帧，SETTINGS 从无配对
```

SETTINGS 推入 5 次却**一次都没有 nav-frame** → 说明设置页**不经过 ScreenScaffold**。
代码确认：`SettingsScreen` 自己实现了外壳（`rememberLayerBackdrop` + `AllegroTopBar`），
所以 0.98.1 在 `ScreenScaffold` 里加的"首帧不录制"优化**没覆盖到它**。

设置页因此在转场首帧同步做整页离屏录制（~10MB），这就是它独有的顿挫；
其他二级页都走 ScreenScaffold（已延后），所以"好很多"。

全项目检查确认：**只有 SettingsScreen 是自建外壳**。

## 改动

- 设置页补齐与 ScreenScaffold 相同的延后策略：首两帧不录制，
  顶栏走 `backdrop=null` 的实色兜底（不闪）
- 补上 `nav-frame` 打点，下次日志能看到"设置"的首帧耗时

## 预期看到什么

设置页跳转不再顿一下，与书签/历史等其他页一致。

## 下次验证

导日志搜 `nav-push` / `nav-frame`，SETTINGS 现在应该能有配对记录，
差值应与其他页同量级（40–80ms）。

## 回退

去掉延后逻辑，恢复首帧录制。

# 0.98.3-beta

**修两个独立问题：设置页首帧 Binder 阻塞 + 常驻流光动画拖低帧率。**

## ① 设置页"明显顿一下"（其他页好很多）

**根因**：设置页在首次组合时同步执行两个**跨进程 Binder 调用**：
```kotlin
val kernel = remember { WebView.getCurrentWebViewPackage() ... }  // Binder
val version = remember { packageManager.getPackageInfo(...) ... } // Binder
```
`remember` 的首次计算正好落在转场首帧，可能各耗时数十 ms。其他二级页没有这类调用，
所以只有设置页明显。

**修法**：改为先给占位值（`…` / 空串），`LaunchedEffect` 首帧后异步取。

## ② 无法跑到高帧率

**根因**：底栏进度环的流光：
```kotlin
rememberInfiniteTransition().animateFloat(... infiniteRepeatable(1400ms) ...)
```
**无条件创建**——即使没在加载、进度为 0，它也在每帧推进，Compose 永不进入 idle，
系统合成器被持续占用，所以"跑不到高帧率"。

**修法**：只在实际加载时创建（`progressAnim.value in (0.002, 0.995)`），
用 `derivedStateOf` 把进度折成布尔，只在跨阈值时重组（不每帧重组）。

## 预期看到什么

- 设置页跳转不再明显顿一下（与书签/历史等其他页一致）
- 静置时 CPU/GPU 负载下降，可跑满屏幕刷新率

## 回退

两处各自独立可回退。

# 0.98.2-beta

**修"菜单进二级页的顿挫"：菜单快速退场，不再与页面首帧抢时间。**

## 从日志量化的数据

新打点在真机日志里给出关键数字：
```
[nav-push] SITE at=714009172
[nav-frame] 站点设置 at=714009252   → 差 80ms
[nav-push] SITE at=714011271
[nav-frame] 站点设置 at=714011331   → 差 60ms
```

**推入 → 二级页首帧 = 60–80ms（4–5 帧）**。这确实不是计算瓶颈，
而是**时序重叠**：菜单退出要做 **200ms 全高下移**，而页面首帧要 60–80ms 才出画，
前段画面里菜单在往下走、页面还没出来 → 用户感知为"顿一下"。

## 改动

- `MiuixSheet` 新增 `fastDismiss` 参数：为 true 时退场从 200ms 降到 **80ms**
- 菜单项点击跳页时置 `fastDismiss = true`：**页面接管视觉，菜单快速消失**，
  两者不再前段重叠
- 重新打开菜单时自动复位

## 预期看到什么

从菜单点进设置/书签/历史等页面：菜单**干脆收起**，页面随即滑入，
不再有"菜单下移一半、页面才出来"的顿挫感。

## 日志验证

下次导诊断日志，搜 `nav-push` / `nav-frame` 看首帧耗时是否仍在 60–80ms
（那部分是组合成本，与视觉顿挫无关）；顿挫应随菜单快速退场消失。

## 回退

`MiuixSheet` 的 exit 时长恢复 `Motion.Duration.Standard`（200ms）。

# 0.98.1-beta

**修"从菜单进二级页几毫秒卡顿"+ 新增二级页场景打点。**

## 根因

`onNavigate` 同一帧做两件重活：
```kotlin
showAppMenu = false      // ① 菜单退出动画启动
pushSecondary(target)    // ② 二级页首次组合：LazyColumn 测量 + shader 首编译
                         //    + layerBackdrop 首次整页录制（~10MB 离屏）
```
`ScreenScaffold` 的 `layerBackdrop` 在首次组合那帧就整页录制，与菜单退出挤在同一帧。

## 改动

1. **首帧不录制**：`ScreenScaffold` 延后两帧（`withFrameNanos` ×2）再开 `layerBackdrop`，
   让首帧只付组合/测量成本
2. **顶栏实色兜底**：`AllegroTopBar` 在 `backdrop=null` 时用 `surface 85%` 实色，
   避免这两帧顶栏完全透明闪烁
3. **二级页场景打点**（之前缺失，导致卡顿无法量化）：
   - `nav-push`：推入时刻 + 页面名
   - `nav-frame`：二级页首次组合时刻
   - `secondary-backdrop`：录制开启时刻
   三者时间戳相减即可算出"推入→首帧→录制"各段耗时

## 预期看到什么

从菜单点进设置/书签等页面**首帧更快**（菜单退出与整页录制不再同帧）；
顶栏在这两帧用实色，不闪。

## 下次排查

导出诊断日志，搜 `nav-push` / `nav-frame`：
两者时间差 = 推入到首帧耗时；若 > 50ms 说明组合仍重，需进一步拆。

# 0.98.0-beta

**转场改用真弹簧（Luna 配方）——解决"阻尼感太低、速率太快"。**

## 根因（我之前判断错了两次）

- 第一次：只把 `tween(320)` 的曲线换成阻尼 easing → 曲线前冲太猛，观感更突兀（已回退）
- 真正原因：**Luna 的 commit/cancel 用的是真弹簧，不是 tween**

反编译 `gr9.java` 确认其 NavMotion：
| spec | Luna 实现 |
|---|---|
| commit | `Spring(dampingRatio=1.0, stiffness=146, clampOvershoot=true)` |
| cancel | 同上 |
| programmatic | `Tween(500, 阻尼曲线)` |

## 本版改动

commit/cancel 改为 `NavSettleSpec.Spring(1.0f, 146f, clampOvershoot=true)`——
真 spring 的物理阻尼产生柔和收尾；programmatic 用 `Tween(500, DampedSpringEasing)`。

## 实测时长（临界阻尼 spring，ω=12.08）

| 到达进度 | 用时 |
|---|---|
| 90% | 322ms |
| 95% | 393ms |
| 99% | **549ms** |

对比原 `tween(320)`：320ms 时已 100%（匀速刹停，无阻尼尾段）。

## 同步更新

`docs/ANIMATION_RULES.md` 新增"导航转场例外"：320ms 是 **tween 时长上限**，
弹簧转场时长由物理决定、不做毫秒约束。

## 预期看到什么

点进/返回二级页时，动作**先快后缓、尾段柔和衰减**（有明显阻尼感），
整体比之前慢约 100–200ms，不再"一下就到位"。

## 回退

commit/cancel 换回 `NavSettleSpec.Tween(320, FastOutSlowInEasing)`。

# 0.97.1-beta

**回退转场曲线（实测不适合 320ms），保留暗化改进。**

## 为什么回退曲线

Luna 的阻尼振荡 easing 实测曲线：
- t=0.2 已达 **0.48**、t=0.4 已达 **0.84**、t=0.5 已达 **0.92**
- 对比 FastOutSlowIn：t=0.2 才 0.13、t=0.4 才 0.61、t=0.5 才 0.78

即"前 40% 时间走完 84% 行程"。Luna 用 500ms 可承受这种前冲，
但在我们 320ms 下会变成"猛冲 + 拖尾"，观感更突兀——属负优化，回退。

**阻尼曲线留给长时长场景**（如 500ms+ 的慢速转场），当前 320ms 继续用 FastOutSlowIn。

## 保留的改进

- **背景暗化 0.08 → 0.25**（推入二级页背景明显后退，层次清楚）
- 压暗读取 NavDisplayEffects.Default.dimAmount（参数集中）

## 附：曲线核验数据

该阻尼曲线在 [0,1] 区间**不过冲**（max 0.9993），
所以"用错场景"的风险是节奏问题，不是弹过目标。

# 0.97.0-beta

**按 Luna 研究落地转场改进（暗化 + 阻尼曲线）。**

## 改动（依据 docs/reviews/LUNA_SECONDARY_PAGES.md）

1. **背景暗化 0.08 → 0.25**：Luna 默认 0.5（50%），Allegro 玻璃 UI 偏轻取 0.25——
   推入二级页时背景明显后退、层次清楚，又不至于死黑
2. **转场曲线换 DampedSpringEasing**（0.93.0 已落地的阻尼振荡解析解）：
   尾段弹簧式收敛，不是 FastOutSlowIn 的匀速刹停；时长仍 320ms
3. **压暗读取 NavDisplayEffects**：不再写死 0.08f，参数集中

## 预期看到什么

点进设置/书签等二级页时，背景**明显后退并压暗**（层次更强）；
转场尾段有柔和收敛感。进入和返回都变。

## 回退

dimAmount 调回 0.08；BrowserNav 三处 easing 回调 FastOutSlowIn/FastOutLinearIn。

# 0.96.2-beta

**回退 0.96.x 菜单分组改动，回到原来的样式。**

## 说明

0.96.0/0.96.1 的主菜单语义分组（SheetGroupedGrid）布局有问题（标题裁切、
内容错位、溢出遮挡 Dock），按用户要求整体回退。

Overlays.kt 与 MiuixSheet.kt 恢复为 0.95.0 版本：
主菜单回到原来的 SheetPagedGrid（19 入口平铺分页），无分组标题。

0.95.0 的性能优化（切标签去主线程 draw、进度环缓存、规则索引化）保留。

# 0.96.1-beta

**修分组菜单布局错乱（标题裁切/内容错位/溢出遮挡 Dock）。**

## 根因

SheetGroupedGrid 每组都套 SheetPagedGrid——每套 Pager + 指示点，
多个 Pager 在 Column 里叠加，导致标题被裁、内容错位、整体溢出。

## 修法

组内直接用 SheetGrid（不套 Pager）；每组固定两行四列，多余入口自然排到下一行。

# 0.96.0-beta

**主菜单 19 个入口语义分组（菜单重设计收官）。**

## 改动

改为四个语义组（SheetGroupedGrid，每组带标题）：
- **阅读与内容**：阅读模式、朗读、离线保存、分享
- **站点与隐私**：站点设置、选择元素、隐私报告、站点广告过滤
- **导航**：首页、书签、书签页、标签组、历史、下载、离线页、用户脚本
- **显示与模式**：桌面版、页面深色、主题

用户不必记位置，按用途就能找到。原 SheetPagedGrid 保留给其他菜单。

## 预期看到什么

菜单按语义分组显示小标题，同类功能聚在一起，翻页只发生在组内超出时。

# 0.95.0-beta

**性能优化三项（P0-1 + 进度环缓存 + 规则索引化）。**

## P0-1 切标签主线程 WebView.draw 移除

- selectTab / openTab 的旧页 capturePreview 从"切换瞬间同步执行"改为 post 延后
- refreshPreviews 的抓屏延后 250ms（等面板动画稳定），不与转场抢主线程

## 进度环 Path 缓存

环绕路径 Path/PathMeasure 按尺寸缓存（原每帧新建，加载期 GC 压力）

## 广告规则索引化

按 hostSuffix 建 inverted index + 纯 substring 规则单列；
匹配从"全表线性扫 5k-15k 条"缩到"host 后缀链相关规则"，首屏请求 CPU 大幅下降

## 预期看到什么

切标签更跟手、加载期掉帧减少、网页首屏请求更快。

# 0.94.6-beta

**菜单：去掉模糊 + 文字居中对齐。**

## 改动

- 去掉圆底的 GPU 模糊，只留偏白底（可读性优先）
- 菜单文字加 `fillMaxWidth + TextAlign.Center`——与图标同心对齐，不再因标签长短左右偏移

# 0.94.5-beta

**回退菜单按钮为偏白底 + 低程度模糊（可读性优先）。**

## 改动

- 圆底回退 **surface 88%**（按压 100% 实底）——纯白系，可读性最好
- 加**低程度 GPU 模糊**（6f）柔化圆底，保留玻璃观感但不影响图标清晰
- 图标继续 onSurface 明确着色

# 0.94.4-beta

**修菜单可读性：底色加深 + 图标明确着色。**

## 根因

0.94.3 把圆底改成 primary 10% 太淡，叠在网页磨砂底上对比不足，
图标和文字都看不清。

## 改动

- 圆底 primary **10% → 18%**（按压 30%），对比更清楚
- 图标明确 `onSurface` 色，不再依赖默认继承

# 0.94.3-beta

**菜单按钮配色改进 + 触摸反馈增强。**

## 改动

- 圆底从**纯白 92%** → **主题色淡底 10%**（不再是突兀白块，与全站单强调色一致）
- **按压反馈**：按下时底色加深到 22%（原来只有缩放/透明度），按压更可感
- 保留 pressScale 缩放反馈

## 预期看到什么

菜单图标圆底是柔和的主题色调，不再一片白；点按时有明显"按下"的变色反馈。

# 0.94.2-beta

**菜单重设计第三批：SheetRow 行样式统一（大字体不裁字 + Body 16sp）。**

## 改动

- 固定高度 `height` → `heightIn(min)`，并加 8dp 垂直 padding——大字体渲染下不裁字（GOTCHAS §2）
- 标题字号 15sp → **Body 16sp**（设计系统四档字号统一）
- 图标统一 22dp

影响所有 Sheet 行（主菜单上下文菜单、最近关闭、排序等）。

# 0.94.1-beta

**菜单重设计第二批：AnchoredMenu 补齐退出动画 + 去外部阴影。**

## 改动（MENU_REDESIGN 诊断 #3）

1. **退出动画**：原来 expanded=false 直接 return（只能看到进场），
   现先播 120ms 加速淡出+缩小，完成后才移除 Popup——进出可逆
2. **去外部阴影**：12dp 外阴影去掉（全站"少外阴影"方向）
3. **更克制的进场**：缩放起点 0.92 → 0.96（4% 而非 8%）
4. 进场弹簧改用 SpringSpec.Stable（统一令牌，无过冲）

## 预期看到什么

长按标签卡弹出菜单时更轻盈（无硬阴影）；关闭时有柔和退出，
快速连开不再"只弹不收"。

# 0.94.0-beta

**菜单重设计第一批：动画统一 + 抓帧后台化（MENU_REDESIGN 核心诊断 #1/#2）。**

## 改动

1. **消除双层动画**：AppMenu 外层 AnimatedVisibility 去掉，只保留 MiuixSheet 内部完整进出场
   ——速率和总时长可预测（之前两层同时位移+淡入）
2. **抓帧模糊后台化**：captureForSheet 的 boxBlur 移到 Dispatchers.Default，主线程只发布
3. **latest 门控**（审查发现）：抓帧序号，过期结果丢弃，避免旧模糊后写

## 预期看到什么

菜单进出更利落、不重复位移；网页上打开菜单的等待感下降（模糊不再占主线程）。

# 0.93.0-beta

**Luna 动画借鉴全部落地（3 条，工具/令牌层，不改现有数值）。**

## 改动

1. **DampedSpringEasing**：阻尼振荡解析解 easing（Luna qr9）——普通 tween 也有弹簧物理收尾感
2. **SpringSpec sealed + 构造期断言**（Luna tr9）：欠阻尼必须显式承认过冲，
   禁意外过冲弹簧（Stable/Bouncy 两档）
3. **NavDisplayEffects 转场数据化**：转场时长/后缩/压暗/吞输入集中成数据类，BrowserNav 引用

全部复用现有 Motion 令牌，不改现有数值、不改业务行为。

# 0.92.3-beta

**UI 大改 P5：标签页卡片连续曲率 squircle。**

## 改动

标签页卡片与预览区从普通圆角改为 **squircle 连续曲率**（Tile 20dp）——
角部更软、更连续，与全站连续曲率语言统一。飞行几何/顶栏/标题行高不变。

# 0.92.2-beta

**Dock 整体上抬（底部间距 12→20dp）。**

# 0.92.1-beta

**Dock 进一步缩小：去顶部分隔线 + 上下 padding 一致 4dp。**

## 改动

去掉 Dock 顶部 1dp 分隔线；Row 垂直 padding 上下一致 4dp。
Dock 更矮更紧凑、上下对称。

# 0.92.0-beta

**底栏 Dock 更紧凑 + 上下间距一致（上下各 6dp）。**

## 改动

Dock 内部 Row 的垂直 padding 从 top 8/bottom 10 改为**上下各 6dp**——
占地面积更小、上下对称。

# 0.91.9-beta

**UI 大改 P6（收口）：顶栏玻璃统一语义预设（深色适配）。**

## 改动

AllegroTopBar 玻璃从固定 CommonMediumRegularLowLight 改为 AllegroGlass.chromeStyle()
——深色主题正确适配，全站顶栏材质统一。

# 0.91.8-beta

**UI 大改 P4：底栏改悬浮 Dock（水平/底部 12dp 悬浮间距 + 28dp 圆角）。**

## 改动

底栏外侧加悬浮间距，28dp 圆角。网页四角和底部不再被满宽灰板压住，
底栏像一块轻盈悬浮 Dock。磨砂/地址栏/进度环逻辑不变。

## 验证

悬浮后底栏位置/磨砂采样变化，需确认识别栏/进度环正常、IME/横滑/视频无异常。

## 回退

去掉 padding 与 clip 即恢复满宽底栏。

# 0.91.7-beta

**UI 大改 P3C：默认壁纸光斑三团减两团（更克制）。**

## 改动

移除橙色第三光斑；primary 45% 左上 + 青色 28% 右下。默认首页更安静克制，
径向渐变（无全屏 blur，性能不变）。

# 0.91.6-beta

**UI 大改 P3B：首页 scrim 简化为两段语义渐变。**

## 改动

四段黑罩 → 两段渐变：亮壁纸顶 12%→底 20%，暗壁纸顶 36%→底 44%。
顶部透一点壁纸氛围、底部承托文字；深浅色都不发灰不发黑。

# 0.91.5-beta

**UI 大改 P3A：首页玻璃叠色更清透（亮壁纸白罩 62%→32%、暗壁纸黑罩 40%→36%）。**

## 改动

首页玻璃卡叠色降低，卡片更清透、少"白罩/黑罩"感。
若文字对比不足，单变量回调到 40%/44%（不加文字阴影）。

# 0.91.4-beta

**UI 大改 P2（首页结构）：删 AI 占位块 + 字号统一 Title 20sp。**

## 改动

- **删除首页 AI 助手 / AI 产物占位卡**（可见内容变化）：功能尚未接入，按大改方案移除，
  真正接入时以同一组件加回。首页更短、更安静
- SectionHeader 标题 19sp → **Title 20sp**（全站四档字号统一）

首页信息顺序不变：隐私 → 最常访问 → 书签。壁纸/玻璃/链接逻辑不动。

## 回退

恢复 AI 占位两块即可（不影响其他首页改版）。

# 0.91.3-beta

**UI 大改 P1（组件库）：AllegroCard 加 Glass variant、IconButton 48dp 命中区。**

## 改动（默认行为不变）

- AllegroCard 新增 `variant: Solid/Glass`：Glass 用 AllegroGlass 语义预设 + 共享 Backdrop
  （无 Backdrop 时回退实色，不假装有模糊）
- AllegroIconButton 命中区 44dp → **48dp**（视觉图标仍 20dp，只增大可点范围）

设置页试点在下一阶段；本版组件默认行为不变。

# 0.91.2-beta

**UI 大改 P0：玻璃语义预设（业务零改动）。**

## 改动

- 新增 `ui/theme/AllegroGlass.kt`：Chrome / HomeCard / Off 三个玻璃语义预设，
  复用内嵌 miuix 栈（HomeCard 折射率 ior 3.0→1.5，减少文字扭曲）
- ShaderSmokeScreen 加预设展示（Chrome/HomeCard 玻璃卡对比）

业务页面**零改动、视觉零变化**；预设供后续阶段使用。

# 0.91.1-beta

**新应用图标：玻璃化 A + 浏览器窗口 + 清新配色。**

## 设计

- 主体：**玻璃化 A**（半透明白 + 顶部高光），Allegro 首字母
- 浏览器元素：右下小浏览器窗口（圆角矩形 + 地址栏 + 标签圆点）
- 背景：**薄荷绿 → 浅蓝**清新渐变
- adaptive icon 矢量（背景渐变 + 前景玻璃 A/窗口）

# 0.91.0-beta

**P0 性能优化（code-reviewer 前三项中的两项 + 审查闭环）。**

## 改动

1. **下载入队去主线程阻塞**：DownloadCenter.enqueue 改 suspend（删 CountDownLatch.await），
   调用方包协程
2. **UserScriptStore 内存缓存**：all() 缓存脚本列表，write() 统一失效——
   避免每次页面注入（forUrl→all）都读全部脚本文件并解析

## 审查闭环

缓存写回 also{cache=it} 已补（审查发现漏写回导致优化无效）；
enqueue suspend 调用方协程与括号核对通过。

## 预期看到什么

下载触发不卡、网页脚本注入更省时（不再每次读全部脚本）。

## 回退

各项独立可回退。

# 0.90.3-beta

**修浏览网页一直黑屏（0.90.2 压暗修饰符顺序 bug）。**

## 根因

0.90.2 把压暗改成 `background(Color.Black).graphicsLayer { alpha = ... }`——
**background 写在 graphicsLayer 前面**，黑色背景不在图层内、不受 alpha 控制，
一直全屏黑（GOTCHAS §1 同款修饰符顺序问题）。

## 修法

改为 `graphicsLayer { alpha = ... }.background(Color.Black)`——
graphicsLayer 在前，黑色背景在其图层内被 alpha 控制。浏览器根 alpha=0 不压暗。

# 0.90.2-beta

**全面性能优化（三份研究报告 + 审查闭环）。**

## 本轮优化（按场景）

**二级页转场**：
- 转场 560→320ms（符合 ANIMATION_RULES 全屏上限）
- 压暗 drawBehind → graphicsLayer alpha（消除转场每帧全屏重录，唯一恒定开销）

**搜索/加载**：
- onProgressChanged 进度量化节流（变化≥5 或≥100ms 才更新）——加载期重组从上百次大降
- 广告计数 _blocked ≥250ms 聚合发射 + trailing flush（不丢尾）

**浏览网页**：
- 底栏磨砂模糊移出主线程：captureBarFrost 回传清晰小条 + GPU RenderEffect 模糊

## 审查闭环

计数聚合丢尾已加 trailing flush；进度 100/0 强更、GPU 参数、压暗视觉等价均核对通过。

## 预期看到什么

点进二级页更快更顺、搜索/加载网页不卡、滚动更流畅。
请导日志对比掉帧与重组。

## 回退

各项独立可回退；整版可回 0.88.13。

# 0.88.13-beta

**修多个新标签页只有一个有缩略图：新标签页共用首页图。**

## 根因

新标签页（about:blank/首页）的缩略图靠整窗截图，但只有显示过的那个能抓到——
多个新标签页里只有当前显示过的有图。

## 改动

打开面板时若是首页，把整窗首页图赋给**所有 about:blank 标签**作缩略图
（`setBlankPreviews`，共用同一 Bitmap 省内存）。它们内容本来就一样，共用合理。

## 预期看到什么

多个新标签页**都有缩略图**（首页画面），不再只有一个是图、其余空白。

## 回退

打开回调里去掉 setBlankPreviews 调用即可。

# 0.88.12-beta

**回退到 0.88.11 稳定结构（用户指定）。**

## 说明

回到 0.88.11（即 0.88.1 稳定结构）：飞行快照转场 + 缩略图卡片 + 全部性能修复。
撤销 0.89.0 的信息卡改动。

# 0.89.0-beta

**管理页卡片不用缩略图，改简洁信息卡（用户决定）。转场简化，彻底摆脱缩略图问题。**

## 改动

- **卡片 = 信息卡**：中央 favicon（无则首字符圆形）+ 下方域名，主题色淡渐变底。
  不再显示网页缩略图——彻底摆脱模糊/重影/缓存/单张共存等问题
- **删掉飞行快照块**：转场改为网格整体缩放/淡入淡出（原有机制），简单可靠
- 几何不变（0.72 比例、关闭/选中/标题交互保留）

## 预期看到什么

管理页是统一、干净的信息卡网格（favicon + 标题 + 域名 + 域名小字），
选中标签描边高亮。转场是简单流畅的整体缩放，无重影、无模糊、无卡顿。

## 回退

恢复缩略图与飞行块（git 历史 0.88.x）。

# 0.88.11-beta

**回退到稳定版 0.88.1 的转场（0.88.10 引入动画消失+网页无法返回的严重问题）。**

## 说明

0.88.7–0.88.10 的转场"修复"（统一可见性、去 stub 兜底等）引入了更严重的问题：
动画消失、网页无法返回。回退源码到 0.88.1（用户确认稳定的版本）恢复可用。

## 教训（记入 GOTCHAS）

标签页转场是本项目最脆弱的区域。多次"修复"反而引入回归，
根因是**没有画面验证** + 一次改太多。后续转场改动必须：
- 一次只改一处、每处真机验证
- 不再在没有 adb 的情况下做复杂转场重构

# 0.88.10-beta

**修转场快照模糊：兜底绝不用模糊 stub 图。**

## 根因

飞行块的兜底链 `fullShot ?: activePreview ?: thumb ?: stub`——fullShot 抓帧失败时
会退到 **stub（模糊背景图）**，快照就模糊了（截图里的发白模糊）。

## 改动

兜底只用**清晰图**（fullShot / activePreview / thumb），**去掉 stub**；
都没有清晰图时不显示飞行块，直接淡入网格——绝不用模糊图冒充。

## 预期看到什么

转场快照清晰（有清晰图时）；无清晰图时直接淡入，不再出现模糊快照。

## 回退

恢复 stub 兜底（不建议）。

# 0.88.9-beta

**修"点进页面一段时间模糊"：缩略图分辨率 360→720，放大回全屏不再糊。**

## 根因

选中其他标签时用的是 360 宽小缩略图，放大回全屏就模糊，
要等真实页面加载才清晰——用户感知"点进页面有一段时间模糊"。

## 改动

`capturePreview` 的 targetWidth 360 → **720**（高度上限 720→1440）。
缩略图/磁盘缓存都更清晰，放大回全屏时不糊（720→1080 仅 1.5 倍）。
LRU 8 张内存上限不变，成本可控。

## 预期看到什么

点进页面时放大过程**清晰**，不再有一段模糊时间。

## 回退

targetWidth 调回 360（高度上限 720）。

# 0.88.8-beta

**无缝过渡：飞行快照与落位卡片交叉淡化 + 退出末端真实页提前恢复。**

## 改动

1. **交叉淡化**：active 卡片 preview 的 alpha 与飞行快照互补（进入时快照淡出、
   卡片同步淡入；退出反向）——同一内容同一时刻只在一处显示，消除重影
2. **退出末端衔接**：真实页面在退出末端（p<0.15）就恢复可见，
   快照淡出到**真实页面**而非空白背景（修审查指出的末端闪空）

## 预期看到什么

转场全程同一内容连续：快照缩成卡片时与卡片交叉淡入淡出，无重影；
放大回全屏时末端柔和融入真实页面。无缝。

## 回退

active 卡片 alpha 交叉与 visibility 阈值各自可回退。

# 0.88.7-beta

**修转场异常（截图证实）：快照不变形 + 消除多重影。**

## 根因（截图分析）

快照没等比缩成卡片、半透明、与真实页面/卡片三层叠加成多重影。
飞行块双层 graphicsLayer 补偿太复杂，且转场中真实页面和快照同时显示。

## 改动

1. **飞行块重写为简单实现**：组合期按进度布局矩形（offset+size），
   Image `contentScale=Crop`（**不变形**），单圆角 clip；进入末端淡出落位、退出末端淡出到真实页
2. **统一 WebView 可见性**：首页/面板打开/转场中都隐藏真实 WebView（快照承担视觉），
   转场完全结束才恢复——**消除多重影**。单一 effect 管，不与 AndroidView update 冲突

## 预期看到什么

转场中只有一个清晰的快照在等比缩放（不变形、不多重影、不半透明穿透），
落位/放大干净利落。

## 回退

恢复 0.88.6 的飞行块与可见性逻辑。

# 0.88.6-beta

**标签页动画略微调快（参考 Safari/iOS 曲线）。**

## Safari/iOS 曲线研究结论

Safari 与 iOS 系统转场用**强调减速 + 弹簧**，响应约 0.35s（利落但不急）。
对应 Compose 弹簧：stiffness 约 250–300 是 iOS 速度，但我们之前试过 320 偏急。

## 改动

`tabsProgress` 弹簧 stiffness 130 → **170**（响应从约 0.5s 降到约 0.45s），
略微调快、更接近 Safari 的利落，进出仍同一弹簧（速率统一）。

## 回退

stiffness 调回 130 即可。

# 0.88.5-beta

**去掉底栏模糊（用户决定）：底栏改半透明纯色，磨砂机制全部移除。**

## 改动

- 底栏 Surface：磨砂 → **半透明纯色**（surface 85%，保证地址栏可读）
- 移除 frost Image、滚动跟随抓帧、事件抓帧 effect——不再有 PixelCopy 磨砂链路

## 预期看到什么

底栏是干净的半透明纯色，不再模糊、不再闪屏、不再因磨砂产生任何延迟或卡顿。
网页在底栏后面不再透出模糊内容。

## 回退

恢复 PixelCopy 磨砂（0.88.4）或实时玻璃（0.88.3，会闪屏）。

# 0.88.4-beta

**回退实时玻璃（浏览网页闪屏），恢复 PixelCopy 磨砂 + GPU 模糊。**

## 本轮探索结论（Kyant/Haze 实时模糊）

- 底栏实时玻璃（GraphicsLayer 录制 + GPU 模糊）**磨砂生效了**——WebView 能被录制
- 但**浏览网页不断闪屏**：GraphicsLayer 实时录制会重放 drawContent，
  干扰 WebView 的正常渲染（每帧离屏重绘）→ 闪屏
- **结论**：实时录制对 WebView 磨砂不可行（干扰渲染）；
  PixelCopy 抓"已渲染的帧"不干扰，是对 WebView 更安全的方案

## 本版恢复

PixelCopy 磨砂（清晰小条 + GPU RenderEffect 模糊）+ 滚动实时跟随 + 事件抓帧。
不闪屏，磨砂近实时。

## 技术结论（写进文档）

对 WebView 的实时模糊：**没有既不闪屏又零延迟的方案**。
实时录制（GraphicsLayer）干扰渲染会闪屏；PixelCopy 不干扰但有回读延迟。
当前选择 PixelCopy（不闪屏优先），延迟靠滚动节流 + 停滚补抓压到可接受。

# 0.88.3-beta

**底栏实时玻璃模糊（内嵌 miuix 栈，与 Haze/Kyant 同机制）：替代 PixelCopy 磨砂，零抓帧延迟。**

## 方案

用内嵌玻璃栈（与 Haze/Kyant 同机制：GraphicsLayer 实时录制 + GPU 模糊）：
- 网页区 content Box 加 `layerBackdrop(webBackdrop)` **实时录制**
- 底栏 `Modifier.glass(webBackdrop, ...)` **实时模糊采样**
- 移除 PixelCopy 磨砂机制（frost Image、滚动/事件/加载抓帧 effect 全删）

底栏模糊现在直接采样实时录制的网页层，滚动时**逐帧生效**，无 PixelCopy 回读延迟。

## 验证关键（真机）

**这版是验证版**：`GraphicsLayer.record` 能否录入 AndroidView(WebView) 无法由编译保证。
- **若底栏正常显示模糊网页** → 实时模糊成立，延迟问题解决
- **若底栏空白/灰板/不模糊** → WebView 录不进（录制限制坐实），回退 0.88.2

请告知底栏是否正常显示磨砂。

## 回退

删 webBackdrop/layerBackdrop/glass，恢复 PixelCopy 磨砂（0.88.2）。

# 0.88.2-beta

**底栏磨砂 GPU 化（Kyant BlurEffect 思路）：模糊从 CPU 搬到 GPU，延迟大降。**

## 方案（研究 Kyant/AndroidLiquidGlass 后）

Kyant 的 Backdrop 录制对 WebView 无效（GraphicsLayer 录不到 Android View），
但它的 **GPU BlurEffect** 可用。本项目磨砂延迟的大头不是抓帧，而是
**CPU boxBlur 三轮像素遍历**——本版把它换成 GPU RenderEffect。

## 改动

- `captureBarFrost`：回传**清晰小条**（不再 CPU boxBlur）
- 底栏磨砂 Image：`graphicsLayer { renderEffect = BlurEffect(null, 25, 25, Clamp) }`
  ——**GPU 一次模糊**，替代 CPU 三轮遍历；离屏仅底栏大小，便宜
- 滚动实时跟随（0.87.5）保留

## 预期看到什么

底栏磨砂**跟手、延迟明显降低**（滚动时模糊即时跟上），观感不变。

## 回退

captureBarFrost 恢复 blurForSheet、Image 去掉 renderEffect 即可。

# 0.88.1-beta

**回退到稳定可靠的转场（真实缩放方案经截图证实不工作，回退）。保留全部性能修复。**

## 决定

0.88.0 的"真实 WebView 缩放 + 挖洞透出"经截图分析证实**根本不工作**
（四卡空白占位、整层半透明、标题重叠、选中卡叠删除按钮）。
在没有画面验证的条件下继续盲改复杂方案不负责任，故回退到可靠结构。

## 本版 = 稳定结构 + 全部性能修复

- 转场：**全分辨率飞行快照**（清晰、等比不变形、统一 spring、末端交叉淡出）
- 管理页在上层，按钮正常；当前卡片显示全屏快照
- 保留 0.87.4 抓帧合并（一次 PixelCopy、后台模糊、隐藏面板不抓图）
- 保留 0.87.5 底栏磨砂滚动实时跟随
- 审查修复：抓帧归属在点击瞬间锁定 tabId（异步回调不再被切标签污染）

## 预期看到什么

回到 0.87.x 那套**工作正常**的转场：清晰快照缩成卡片、点卡片放大回全屏、
按钮可用、不卡、磨砂实时。

## 真实页面缩放（暂停）

0.88.0 的尝试保留在 git 工作区历史中。这类复杂视觉方案需要 adb 截图/帧调试能力
才能可靠开发，当前环境不具备。暂停，不在无画面验证下盲改。

# 0.88.0-beta

**真实页面缩放（不再用截图）：WebView 用 Android 原生 View 变换，实时、等比、硬件圆角。**

## 技术现实

Compose 的 GraphicsLayer **录不到 WebView**（AndroidView 是独立视图），所以 Kyant 的
录制方案对网页不适用。真实页面缩放只能用真实 WebView 的变换——本版用
**Android 原生 View 变换**（等比 scale + translation + `clipToOutline` 硬件圆角），
自带正确触摸变换、无 Compose 离屏。

## 实现

- `snapshotFlow{tabsProgress}.collect` 驱动 WebView 宿主（PullRefreshLayout）原生变换：
  等比 scale = r.width/fullW、translation 到当前卡片、硬件圆角裁剪
  （outline 高度按缩放前补偿、半径补偿视觉恒 20dp）
- overlay：删飞行快照；背景四块挖洞透出**真实 WebView**（实时页面，非截图）；
  当前卡片完全透明
- 管理页在上层（按钮可用），网页在下层实时缩放

## 审查修复（3 个）

- active 卡片连背景/占位都透明（否则挡住洞）
- translationY 扣除宿主原 statusBarsPadding 偏移（对齐洞）
- effect 里实时算 activeIdx（切标签不固化）

## 预期看到什么

网页**真实、实时、等比**地缩成当前卡片（画面是活的，不是照片）；管理页背景洞里
看到的是真实网页；点卡片放大回全屏，全程连贯。按钮正常。

## 回退

删原生变换 effect、overlay 恢复飞行快照/正常背景即可。

# 0.87.5-beta

**底栏磨砂滚动实时跟随（审查问题已修）。**

## 改了什么

- controller 暴露 `contentScrollY: StateFlow<Int>`：滚动回调最前面始终记录
  （不再受面板可见性限制）
- 底栏新增滚动监听：滚动中每 120ms 节流抓一次磨砂；**停滚 250ms 后补抓一次**
  （collectLatest 新事件取消旧协程，只有停滚才执行到补抓）
- 审查修复：effect 加 key（tab?.id, overlayActive），切标签/进首页时重启，
  可用性判断不固化

性能：controller 端 90ms 节流 + frostInFlight 防重入 + UI 侧 120ms 节流，
不轮询、不常驻抓帧（GOTCHAS §8 红线未碰）。

## 预期看到什么

滚动网页时，底栏磨砂**跟着页面内容实时变化**（不再是打开时抓一次就固定）；
停滚后磨砂校正到最终画面。

## 回退

删底栏滚动 effect 与 controller 的 contentScrollY 记录即可。

# 0.87.4-beta

**卡顿与速率统一大修（jank-investigation + motion-consistency 两份报告，审查 4 问题已修）。**

## 1. 动画速率统一

飞行块不再把 spring 的 p 叠贝塞尔——所有元素（飞行/网格/背景/遮罩）共用
**同一 spring(1,130) 进度**，速率天然统一，反向换曲线的矩形跳变也消除。

## 2. 卡顿：转场抓帧合并（核心）

打开面板原来是"2–3 次整窗 PixelCopy + 主线程全屏 WebView.draw + 主线程模糊 +
最多 3 次 preview draw"，全挤在动画起点（极端长帧 5948/8223ms 的来源）。

现改为**一次整窗 PixelCopy**：
- 新增 `captureForTabSwitcher`：一次回读 → 清晰 full + 模糊 stub
- **模糊/缩放/复制全在后台线程**，主线程只发布最终图
- 首页/网页统一走整窗抓帧；删掉主线程全屏 WebView.draw（captureFullForTransition 调用点）
- 转场前不再 refreshPreviews 抓屏；onSelect 只用被点页已有缩略图

## 3. 隐藏面板不抓图

`onPageFinished`/`selectTab` 的 `captureForSheet` 加 `sheetVisible` 门控——
面板隐藏时不再整窗预抓（sheet-capture 66 次的来源）。

## 4. 底栏 frost 不再逐帧重组

chromeAlpha 移出 LaunchedEffect key，改 snapshotFlow 可见性阈值驱动抓帧。

## 审查修复（test-engineer 抓的 4 个）

- blurForSheet 回收入参原图 → full 改为**先复制副本**再模糊（后台线程）
- 打开面板回调加 shotSeq 序号门控，过期回调丢弃
- onSelect 无 preview 时置 null（不沿用旧图错配），飞行块退 stub 兜底
- frost 的 snapshotFlow 纳入 barBounds，首抓不漏

## 预期看到什么

打开面板明显不卡（主线程零同步抓取）；进出速率一致；隐藏面板不再后台抓图。
请导日志看 janky/worst 是否回落到基线（janky 12–26、worst <200ms）。

## 回退

各块独立可回退；整版可回 0.87.3。

# 0.87.3-beta

**UI 迭代第 4 项（收官）：背景主题色纵向渐隐（审查通过）。**

## 改了什么

- 预模糊 stub 透明度 22% → 26%（稍微多一点网页氛围）
- 全屏统一**黑色 32% 遮罩** → **主题 surface 纵向渐变**：顶部 10% / 底部 48%
  - 顶部透一点网页色彩氛围，底部更安静（承托新建胶囊与卡片标题）
  - 浅色模式不再被黑罩压灰，深色模式用主题深色 surface、不发白
- Brush 以主题色为 key 记忆（主题切换自动重建）；下滑 dragFade 反馈保留；
  无新增位图/离屏，绘制 lambda 内不创建 Brush

## 预期看到什么

管理页背景从上到下"由透到稳"，顶部能辨认一点当前网页的色彩，底部干净安静。
浅色不发灰、深色不发白。

## 回退

stub 降回 22%、遮罩恢复 `Color.Black.copy(alpha=0.32f*p*dragFade)` 即可；其余三项不受影响。

---

**UI 迭代四项全部完成**：① 卡片层次 ② 新建主胶囊 ③ 顶栏轻玻璃 ④ 背景渐隐。
方案与验收：docs/reviews/tab-ui-iteration.md。

# 0.87.2-beta

**UI 迭代第 3 项：顶栏轻玻璃化（审查通过，总高 68dp 不变）。**

## 改了什么（仅顶栏）

- 标题与两个动作收进一个**半透明浮层**：28dp 圆角 + surface 78% + 1dp/onSurface 8% 细描边
  （"轻玻璃"是因为浮层下面是已有的预模糊 stub，**不接新 Backdrop、不加离屏**）
- 标题 20sp/SemiBold；更多/关闭按钮改**透明底** 44dp（图标 20dp/onSurface 84%），
  不再是两个白色圆盘
- Row 总高仍 **68dp**：网格首行位置与飞行落点不变

## 预期看到什么

顶栏变成一个轻盈的浮动导航层，与下方卡片形成"导航层/内容层"的清晰分层；
更多与关闭更轻，标题仍是顶栏最强文字。亮/暗网页背景上都应可读（不够可读就把 78% 提到 88%）。

## 回退

移除 Row 的 shape/background/border/水平 padding，恢复两个 CircleIconButton 即可。

# 0.87.1-beta

**UI 迭代第 2 项：底部改"新建主胶囊"，完成按钮降中性（审查通过）。**

## 改了什么（仅底部操作区）

- **新建标签页**升级为占剩余宽度的**主胶囊**：primary 92% 底、onPrimary 图文、
  Add 图标 + 16sp/Medium 文案——第一眼就知道主动作在哪
- **隐身浏览**保留为次胶囊（surface 86%）
- **移除底部"N 个标签页"胶囊**（与顶栏标题重复；关闭功能由 ✓ 和顶栏关闭承担）
- **完成 ✓** 从 primary 降为中性（surface 86%），退居次要层级
- 左右与网格 12dp 边线对齐；全部 heightIn(min) 不裁字、pressScale 保留

## 预期看到什么

底部只有一个明确主动作"新建标签页"；完成按钮不再抢戏；控件不再挤、边线整齐。
点主胶囊新建普通标签、次胶囊新建隐身标签、✓ 关闭管理页——动作不变。

## 回退

恢复原底部 Row 即可（本项不碰网格与飞行，可独立撤销）。

# 0.87.0-beta

**UI 迭代第 1 项：卡片层次与标题留白（motion-designer 方案，审查通过）。**

## 改了什么（4 处，均在 TabSwitcherOverlay，几何零变化）

1. **卡片底色**：`surfaceVariant` → `surface 88%`，卡片从背景轻轻浮出
2. **普通卡内描边**：加 1dp / onSurface 8% 细腻边界（无外部阴影）；
   当前卡仍独占 2dp/primary 85% + 6% 淡罩，互斥不叠加
3. **标题留白再分配**：预览后间距 6→4dp，标题行底部 +2dp、水平 6→8dp——
   上 4 + 下 2 = 原 6dp，**行高不变**，文字更不贴边
4. **关闭按钮**：视觉圆底 26→28dp，外层 **48dp 透明命中区**（更好点），
   图标 14dp / onSurface 84%

## 预期看到什么

普通卡边界干净、轻轻浮出；当前卡仍最醒目；标题有底部留白；
关闭按钮看着轻巧但更容易点中。预览尺寸、飞行落点、当前页快照全部不变。

## 回退

四项各自独立可回退（详见 docs/reviews/tab-ui-iteration.md 第①项）。

# 0.86.8-beta

**动画再放缓（180→130）；新标签页（首页）也显示页面；修异步截图时序。**

## 改动

1. **动画**：弹簧 stiffness 180 → **130**（再放缓）
2. **新标签页显示页面**：首页是 Compose（无 WebView），打开面板时用
   `captureThumb` 整窗 PixelCopy 清晰截图（含首页壁纸/快捷入口）作为当前卡片内容
3. **审查修复（test-engineer）**：PixelCopy 异步回调原先无校验，旧回调可能覆写新快照。
   加**抓取序号门控**：每次抓取/换快照/关闭都递增 `shotSeq`，回调只接受最新序号的结果，
   过期回调直接丢弃

## 预期看到什么

- 开关面板更缓、更从容
- 在**新标签页**上打开管理页：当前卡片也显示首页画面（壁纸、快捷入口），不再空白
- 快速开关/切换不会出现旧图错配

## 回退

stiffness 回调；首页分支去掉即恢复空白；序号门控可去（不建议）。

# 0.86.7-beta

**动画放缓（320→180）；管理页当前标签显示网页页面；交付前子代理审查并修复其发现的问题。**

## 改动

1. **动画速率**：进出弹簧 stiffness 320 → **180**（115 嫌慢、320 嫌快，取中间）
2. **当前标签显示网页页面**：TabGrid/TabCard 新增 `activeShot` 参数，
   当前卡片优先显示全屏快照（清晰），没有再退到缩略图/占位——管理页里能看到网页内容
3. **审查修复（test-engineer 发现）**：`fullShot` 原先不绑定标签，关闭当前/其他标签后
   旧图会错配给新 active。现加 `tabsFullShotTabId`：抓取/选中时记录所属标签，
   传给 overlay 前校验 `tabId == activeTabId`，不匹配就不用（自动退回缩略图）

## 流程

本版起：**每次交付前先跑 assembleDebug + testDebugUnitTest，并交 test-engineer 静态审查**，
发现问题修复后再交付。本版即按此流程（审查→修复→复测通过）。

## 预期看到什么

- 开关面板速率适中（不快不慢）
- 管理页里当前标签卡片显示清晰的网页页面
- 关闭标签后不错位、不错图

## 回退

stiffness 回调；activeShot 传 null 即恢复原行为；tabId 校验去掉即回退（不建议）。

# 0.86.6-beta

**结构简化：用"全分辨率飞行快照"实现层级视觉，一次性解决遮罩/圆角不齐/卡顿。**

## 为什么换结构

0.86.0–0.86.5 的"下层整屏网页缩放 + 上层挖洞"结构天生昂贵：
整屏 Scaffold 的圆角 clip 要全屏离屏、挖洞又要一层，遮罩没挖洞还会罩住网页。
日志里 janky 42–59 远高于基线。

## 新结构（视觉不变，问题源全去掉）

- **取消**下层整屏网页缩放、背景挖洞、第二层遮罩压网页——Scaffold/底栏恢复可靠行为
- 网页+底栏的一体缩进改由**全分辨率飞行快照**承担：整屏 → 当前卡片
- 飞行图 = `tabsFullShot`（全分辨率，清晰），选中其他标签时换成被点页的图
- **等比不变形**：窗口层（仅卡片大小的 clip，便宜）+ 内容层等比补偿
- 进出分轨曲线、末端交叉淡出到真实页面（沿用 0.85.x 验证过的逻辑）
- 管理页在上层，按钮原生可点；背景正常，不再挖洞

## 预期看到什么

- 打开面板：网页清晰、等比地缩成当前卡片（不变形），管理页在下一层渐露
- 圆角对齐、无多余遮罩、不卡（无全屏离屏）
- 点哪张放大哪张，末端柔和淡入真实页面

## 回退

恢复 0.86.5 结构或整版回退；核心转场集中在 TabSwitcherOverlay 飞行块。

# 0.86.5-beta

**修层级转场的卡顿 / 错位 / 放大错对象（三处根因各修一处）。**

## 1. 卡顿：去掉离屏挖洞

`ClipOp.Difference` 每帧全屏离屏渲染（saveLayer），日志里掉帧 janky 50–59、
单帧最差 5948ms。改为**上/下/左/右四块矩形直绘**绕开洞：底色与淡模糊图都按块画，
**零离屏**。

## 2. 错位：洞跟随网页当前位置

洞原先固定在最终卡片位，转场中网页还在移动就对不上。改为洞 = `lerp(全屏, 卡片, p)`
的**当前网页矩形**：转场中洞随网页移动，静止时洞=卡片位，始终对齐。

## 3. 放大错对象

选中其他标签时，原来放大的是打开面板时抓的旧页快照。改为 onSelect 时
**快照换成被点页的缩略图**（与卡片上显示的一致），窗口目标 = 新 active 的卡片位——
点哪张就放大哪张；抓不到再抓全屏快照兜底。

## 预期看到什么

- 开关面板明显不卡了（离屏渲染已去）
- 缩小/放大全程网页与背景洞对齐，不错位
- 点哪张卡片就放大哪张，放大起始图与卡片内容一致

若还卡，导出诊断日志发我（看 janky/worst 是否回落到基线水平）。

## 回退

三处各自独立可回退；整版可回到 0.86.4。

# 0.86.4-beta

**修管理页按钮全失效（正确方案）：管理页移回上层 + 背景挖洞透出下层缩小的网页。**

## 根因（前几次没修对的原因）

0.86.0–0.86.3 把管理页放在网页层**下面**。Compose 的触摸命中是"上层优先"：
上层的全屏容器（NavDisplay/Scaffold）挡住了下层管理页的所有按钮——
跟 WebView 禁触摸、快照都无关，是**层级本身**的问题。

## 正确方案

- **管理页移回上层**（z-order 在网页层之上）：按钮原生可点（和旧模型一致）
- **网页在下层**继续等比缩放（快照方案保留）
- **背景挖洞**：管理页背景用 `drawIntoCanvas` + `ClipOp.Difference`，
  把当前卡片矩形挖成透明——下层缩小的网页卡片**清晰透出**，其余区域照常底色+淡模糊图
- 挖洞矩形跟随当前 activeTabId：选中其他卡片时与网页放大目标同步
- 点当前卡片 = overlay 的 onSelect → 放大回一级

## 预期看到什么

- 管理页**所有按钮恢复可用**（这次是真的，层级对了）
- 网页+底栏一体缩成卡片，透过管理页背景的"洞"清晰可见，不压缩不变形
- 选中放大回全屏，进出同一弹簧

## 回退

overlay 移回下层、背景恢复原 Box+Image、或整版回退到 0.85.6。

# 0.86.3-beta

**修管理页按钮全部失效：转场改用全分辨率快照（不再用活 WebView）；关闭动画统一回弹簧。**

## 1. 按钮全失效的根因与换方案

0.86.0–0.86.2 把**活 WebView**放在上层做缩放，但它的触摸区域不随 graphicsLayer 缩小，
全屏拦截了下层管理页的所有按钮（禁触摸/OnTouchListener 都治标不治本）。

**换方案**：转场改用**全分辨率高清快照**（Compose Image，命中随缩放正常）：
- 打开面板时先抓当前页全屏快照（`captureFullForTransition`，按 WebView 实际尺寸，清晰）
- 面板期间 WebView 本体 GONE（不再拦截任何触摸），同位置显示快照
- 快照随窗口层等比缩放，**按钮恢复可点**
- 关闭时 WebView 立即恢复，快照在末端（p<0.12）交叉淡出，衔接真实页面
- 首页是 Compose 不需快照，直接随窗口缩放

## 2. 关闭动画不自然

0.86.2 的 200ms 加速太急。进出统一回 **spring(1,320)**：同一弹簧双向播放，
速率天然一致、可打断，关闭也自然。

## 预期看到什么

- 面板里**所有按钮恢复可用**（新建/排序/最近关闭/卡片点选/关闭/长按）
- 缩小的网页卡片清晰（全分辨率快照）；选中放大回全屏时末端柔和淡入真实页面
- 进出动画同一手感，关闭不再"猛一收"

## 回退

快照方案回退：AndroidView visibility 去 showTabs 项、删快照 Image 与状态、
onDismissed 恢复；动画恢复指定 spec。

# 0.86.2-beta

**修面板按钮失效 + 动画提速（开/关分轨）。**

## 1. 标签页按钮失效

**根因（高度怀疑）**：WebView 是真实 View，触摸区域不随 graphicsLayer 缩小，
面板打开时仍全屏拦截下层管理页的触摸。

**修法**：`showTabs` 时禁用网页触摸——宿主 `isEnabled=false` +
`OnTouchListener` 消费（网页在面板打开时不响应触摸，本来就是既定边界）。

## 2. 动画偏慢

`tabsProgress` 弹簧 115 → **打开 spring(1,320)**（利落）；**关闭 200ms 加速曲线**
（motion-designer 的开/关分轨建议）。减少动画设置下仍为 0。

## 预期看到什么

- 面板里新建/排序/最近关闭/卡片按钮恢复可点（若仍有个别失效，告诉我具体哪个）
- 开关面板明显更快：打开利落、关闭更快不拖

## 回退

WebView update 恢复原样；transitionSpec 恢复 spring(1,115)。

# 0.86.1-beta

**修"压缩页面"：缩小时网页等比缩放、不变形，顶部对齐、超出卡片部分裁掉。**

## 根因

0.86.0 对整个 Scaffold 做 scaleX/scaleY 非等比缩放：卡片比例（0.72）和全屏比例不同，
网页被压扁/拉伸，内容变形。

## 改动：窗口与内容两层分离

- **窗口层**（新增外层 Box）：只负责显示窗口的位置、大小与圆角裁剪（全屏 → 卡片）
- **内容层**（Scaffold）：等比补偿——宽/高按同一比例缩，`scaleY = fullH·r.width/(fullW·r.height)`，
  网页保持原始宽高比，顶部对齐卡片，超出底部的部分被窗口裁掉（Safari 同款）

底栏仍随网页一体缩进；数学上全屏时补偿系数 = 1，无影响。

## 预期看到什么

打开标签面板：网页**不变形**地缩小，卡片里显示的是网页**顶部区域**（等比），
底部超出卡片的部分被裁掉。点回去等比放大还原。

## 回退

去掉窗口层 Box、Scaffold graphicsLayer 恢复 0.86.0 的整体非等比缩放即可。

# 0.86.0-beta

**标签页交互模型重做：Safari 式层级——网页+底栏一起缩进，管理页是下一层，选中放大回一级。**

## 新模型（用户定义的交互）

```
一级：网页 + 底栏（全屏）
  ↓ 点标签按钮：整个网页层（含底栏）缩成当前卡片，向后退
二级：管理页网格在下一层渐露；当前卡片 = 真实 WebView 缩小版（清晰、不是截图）
  ↓ 点某卡片：网页从二级放大回一级全屏
```

## 实现（4 处）

1. **整个 Scaffold 缩放**（[BrowserScreen](app/src/main/java/com/ravenxud/allegro/ui/BrowserScreen.kt)）：
   `tabsProgress` 驱动 scale/translation/圆角，网页+底栏作为一体缩进；
   变换所需量在组合期读好（GOTCHAS §15），共享 `gridCardRect`/`lerpRect`（internal 化）
2. **底栏不再淡出**：随 Scaffold 整体缩进（去掉 alpha/translation 里的 tabsProgress 项）
3. **管理页移下层**：TabSwitcherOverlay 移到 BrowserNavHost 之前（z-order 在网页下）；
   删除截图飞行元素与 FlightEasing（真实 WebView 取代，0.85.6 的模糊硬切从根上消失）
4. **当前卡片留空 + 点击遮罩**：网格里当前卡片不画缩略图（真实网页停在那）；
   点当前网页卡片 = 放大回一级（遮罩只盖当前卡片，其他卡片照常可点）

## 预期看到什么（真机验证）

- 点标签按钮：**网页和底栏一起缩小**，滑进当前卡片的位置，下面露出管理页网格
- 当前标签的卡片是**清晰的实时网页**（缩小但清晰），不是模糊截图
- 点其他卡片：那个网页放大回全屏；点当前卡片：直接放大回去
- 进出手感由同一弹簧驱动，速率一致

## 已知边界（第 1 步不做，留第 2 步）

- 转场中网页不响应触摸（缩放期间）；面板打开时点当前卡片只能回全屏
  （该卡片的关闭/长按菜单被点击遮罩挡住，第 2 步细化）
- 下滑关闭手势、其他卡片与真实网页的联动细节待第 2 步

## 回退

Scaffold graphicsLayer 恢复原 backProgress-only；底栏恢复淡出；overlay 移回上层；
恢复飞行元素（git 里 0.85.6 的代码）。改动集中，可整版回退。

# 0.85.6-beta

**修"缩略图放大回真实页面割裂"：退出末端交叉淡化，不再硬切。**

## 根因

退出转场里飞行图（360 宽旧缩略图，放大到全屏会模糊）**全程不透明**，
到全屏那一下面板移除、真实 WebView 一帧硬切出现——模糊旧图瞬间跳成清晰真页，
感知就是"割裂"。

## 改动（仅飞行图 alpha 一处）

- 进入：不变（接近卡片 e>0.82 淡出，露出真实卡片）
- 退出：最后 15% 行程（e<0.15）飞行图淡出，底下的真实 WebView 交叉淡入，
  衔接是渐变而不是硬切。方向用 0.85.1 的 flightDir，不触发重组

## 预期看到什么

选中标签关面板：缩略图放大接近全屏时**渐渐淡出**，真实页面**同步淡入**，
不再有一帧跳变。若真实页恢复慢导致末端略空，告诉我，把淡出窗口调短（0.15→0.08）。

## 回退

alpha 改回 `1f - ((e - 0.82f) / 0.18f).coerceIn(0f, 1f)` 单一表达式。

# 0.85.5-beta

**修标签卡片标题被圆角遮盖：标题行右移 6dp。**

## 根因

外层卡片 `clip(20dp 圆角)`，标题行（favicon + 文字）没有内边距、贴着卡片左边缘，
左下角的圆角裁剪会盖住文字开头。

## 改动

标题 Row 加 `padding(horizontal = 6.dp)`：favicon 与文字一起右移，避开圆角裁剪区；
右侧同样留 6dp，长标题省略号也不会贴到右圆角。

## 预期看到什么

每张卡片的标题完整显示，不再被左下圆角裁掉；标题与卡片边缘有自然间距。
若还想更靠右/靠左，只调这一个值。

## 回退

删掉该 Row 的 `modifier = Modifier.padding(horizontal = 6.dp)`。

# 0.85.4-beta

**标签页卡片精致化（UI 美化第 1 步）：选中态更醒目、占位图更美观、标题有层次。**

## 改了什么（3 处视觉微调，不动几何/阴影/飞行常量）

1. **选中态**：描边 1.5dp/45% → **2dp/85%** 主题色，并加 6% 主题色淡罩——
   当前标签一眼可辨；沿用"不用粗蓝框、不加外部阴影"的既有决策
2. **无预览占位**：Copy 图标（语义不符）→ `Background` 图片图标 + 主题色淡渐变底，
   空白卡片不再显得"坏了"
3. **标题**：当前标签标题加 Medium 字重，与其他标签拉开层次

## 预期看到什么（真机验证）

打开标签面板：当前标签有一圈更清晰的描边和极淡的主题色罩；
没缩略图的卡片是淡渐变 + 图片图标；当前标签的标题略粗。
整体更精致，但布局、卡片大小、动画完全没变。

不喜欢某一处可以单独回退（三处互不依赖）。

# 0.85.3-beta

**标签缩略图持久化：内存 LRU 8 张 + 磁盘 WebP 30 张，重启后自动回填。并修 P1-1。**

## 做了什么

[PreviewCache](app/src/main/java/com/ravenxud/allegro/browser/PreviewCache.kt) 重写为两级缓存：
- 内存 LRU 8 张（不变）；磁盘 `filesDir/previews/<tabId>.webp`（有损 WebP q80，
  单张约 20–50KB），最多 30 个文件，超出删最旧
- `refreshPreviews()` 改为：**先磁盘回填**（IO 协程，不占主线程、不抓屏），
  磁盘也没有且有活 WebView 的才抓屏（仍最多 3 张 + 摊帧）
- **隐身标签不持久化**（只留内存）；关标签删内存+磁盘文件；位图只写应用私有目录

## 修 P1-1：LRU 上限被 TabState 强引用绕过

原实现位图同时给 LRU 和 `TabState.preview`，淘汰只清缓存侧，状态侧一直持有全部位图。
现加 `onEvicted` 回调：内存淘汰时同步把对应 `TabState.preview` 置 null，
上限真正生效；被淘汰的标签下次开面板会从磁盘/抓屏补齐。

## 预期看到什么

装 0.85.3 → 开几个网页 → 杀进程重进 → 打开标签面板：
**卡片直接显示上次的缩略图**（从磁盘读），不再是一片空白等重抓。
标签特别多时，最久没看的卡片会先空着再补上（LRU 淘汰属正常）。

## 回退

PreviewCache 换回纯内存版、refreshPreviews 恢复只抓屏即可；磁盘残留文件不影响旧版。

# 0.85.2-beta

**修团队审核发现的 3 个 P0（数据丢失/崩溃源）+ 1 个截图 bug。全是稳定性修复，无 UI 变化。**

## P0-1/P0-2 深链启动或标签截断 → 永久丢标签

**根因**：冷启动带深链时完全不走 `restoreTabs()`；恢复中若用户先开了标签，
`restoreTabs()` 直接放弃已读出的存档；且恢复只 `take(8)`。
之后 `onPause` 的 `persistNow()` 拿内存里少量标签整表覆盖（先 DELETE 再插），
未恢复的标签被永久清掉。

**修法**：
- `restoreTabs()` 改为**合并**：恢复期间新开的标签保留在前，存档中不在内存的
  按原顺序追加；已在内存的以内存为准
- 深链启动也先 `restoreTabs()` 再 `openTab(deepLink)`（[MainActivity](app/src/main/java/com/ravenxud/allegro/MainActivity.kt)）
- 删除 `MAX_RESTORED_TABS` 截断：标签元数据全量恢复，内存由 WebView 池上限 +
  preview LRU 控制（元数据本身极小）

## P0-3 DiagLog 共享 SimpleDateFormat，多线程格式化可带崩进程

**根因**：`SimpleDateFormat` 非线程安全，`format()` 又在锁外执行；
主线程 WebView 回调与 `shouldInterceptRequest` 工作线程并发进入。

**修法**：换 `java.time.DateTimeFormatter`（不可变、线程安全，minSdk 33 可用）。
日志格式不变。

## 附带：Rect.intersect 忽略返回值

`captureBarFrost` 里无交集时 src 不变，会拿屏外矩形去 PixelCopy。
改为 `if (!src.intersect(...) || src.isEmpty) return`。

## 验证

- 原有 A/B 标签 → 杀进程 → 从外部链接冷启动 → 退出再进：**A/B 都还在**
- 超过 8 个标签 → 重启 → 全部保留

## 回退

三处独立：restoreTabs 恢复旧"放弃+take(8)"逻辑、MainActivity 深链分支还原、
DiagLog 换回 SimpleDateFormat（不建议，那是崩溃源）。

# 0.85.1-beta

**修"进入和退出动画速率不统一"：进出各用一条曲线，两个方向都快出慢收。**

## 根因

0.85.0 把主转场换成强调减速曲线后，进入（p 0→1）起步快、落位缓；
但**退出是同一条曲线反向播放**（p 1→0），e 在高位缓降 → 退出起步拖沓。
一进一出，速率感就对不上。

## 改动（仅飞行缩略图一处）

- 进入：仍用 `FlightEasing(0.05, 0.7, 0.1, 1)`（强调减速）
- 退出：新增 `ExitFlightEasing(0.42, 0, 1, 1)`（加速曲线）——p 下降时 e 快速离开 1，
  退出**起步快**，消失前缓收
- 方向追踪：`remember { floatArrayOf(lastP, dir) }`，普通数组在 graphicsLayer 里读写，
  **不触发重组**；手势可打断，方向每帧更新

## 预期看到什么

开面板和关面板，缩略图的"动起来那一下"都干脆，收尾都柔和——两个方向手感一致。
若退出觉得太急，把 `ExitFlightEasing` 的第一个参数调小（如 0.3）即可。

## 回退

`graphicsLayer` 里三分支改回单一 `FlightEasing.transform(p)`，删 `flightDir` 与 `ExitFlightEasing`。

# 0.85.0-beta

**标签页动画优化第 1 项：主转场改强调减速曲线（iOS/SwiftUI 风格），更跟手。**

## 改了什么（只此一处）

`TabSwitcherOverlay` 飞行缩略图的进度插值：
- 旧：`smoothstep(p)`——对称 S 曲线，起步慢、收尾也慢，快速打开时感觉"拖"
- 新：`CubicBezierEasing(0.05, 0.7, 0.1, 1)`——起步快、贴近卡片时缓收（强调减速）

新增私有 `FlightEasing`（纯函数，graphicsLayer 每帧调用安全）。
**不动**：入场卡片的 smoothstep/easeOutBack、圆角收放节奏、关闭动画、Motion 令牌。

## 预期看到什么（真机验证）

打开标签面板：飞行缩略图**起步更干脆**，接近落位时**减速更明显**；
关闭面板同理。整体"跟手"，不拖泥带水。若觉得起步太冲或落位太软，告诉我，
只调 `FlightEasing` 的四个参数即可，不影响其他动画。

## 回退

`TabSwitcherOverlay.kt` 里 `FlightEasing.transform(p)` 改回 `smoothstep(p)`，删 FlightEasing 定义。

# 0.84.6-beta

**修"点图标就闪退"：ServiceLocator 的 updateRepository 初始化顺序缺陷 + 崩溃兜底提前。**

## 根因（高度怀疑）

0.84.3 把 `updateRepository` 写成 `@Volatile var … = uninitializedUpdate()`，
而 `uninitializedUpdate()` 要访问 `appContext` 和 `settingsRepository`。
属性初始化器在**类加载时就可能跑**，此刻 `init()` 还没执行、`appContext` 未赋值
→ `UninitializedPropertyAccessException` → Application 早期就崩，UI 起不来、日志导不出。
这正是"点图标就闪退"的典型形态。

## 改动

1. **updateRepository 改 backing field + 惰性 getter**
   （[ServiceLocator](app/src/main/java/com/ravenxud/allegro/di/ServiceLocator.kt)）：
   `_updateRepository: UpdateRepository? = null`，getter 里 `?: synchronized` 惰性建。
   属性初始化器不再访问任何 lateinit 成员，彻底消除"类加载即崩"。

2. **崩溃兜底提到 onCreate 第一行**（[SimpleBrowserApp](app/src/main/java/com/ravenxud/allegro/SimpleBrowserApp.kt)）：
   先于 DiagLog.init / ServiceLocator.init。且崩溃时先 `Log.e("AllegroCrash", …)`
   打 logcat——即使 DiagLog 还没 init、文件写不了，logcat 也一定抓得到。

## 验证

装 0.84.6 → 点图标。
- **能正常打开了** → 坐实是 updateRepository 初始化顺序问题，修复生效
- **还闪退** → 用 adb / 日志工具抓 `AllegroCrash` tag，堆栈直接给出真凶；
  或告诉我你手机能否用「日志猫 / MatLog」类工具读 logcat

## 回退

updateRepository 若需回退，恢复成普通 `by lazy` 也可以（rebind 用单独的 var）；
关键是**不要在属性初始化器里碰 lateinit 成员**。

# 0.84.5-beta

**排障：加固预热与崩溃日志（用户反馈闪退，先排雷 + 确保能抓到堆栈）。**

## 背景

用户在 0.84.x 后反馈开启闪退。无 adb、无堆栈，先加固最可疑的预热路径，
并确保崩溃堆栈一定能落盘（否则永远是瞎猜）。

## 改动（3 处，都是"防崩 + 留证"）

1. **预热失败不致命**（[WebViewPool.prewarm](app/src/main/java/com/ravenxud/allegro/browser/WebViewPool.kt)）：
   整个创建过程 try/catch，失败则 `prewarmDisabled = true` 本进程不再预热，
   退回"用时再建"。预热是优化、不是必需，绝不能让优化项把 App 弄崩。
   成功/失败都记 `prewarm` 日志。

2. **预热时机后移**（[MainActivity](app/src/main/java/com/ravenxud/allegro/MainActivity.kt)）：
   `decorView.post` → `decorView.postDelayed(…, 300)`，等首帧真正绘制完再预热，
   避开 WebView 首初始化与首帧渲染的争用；dispatch 层再包一层 onFailure 记日志。

3. **崩溃行必落盘**（[DiagLog.logSync](app/src/main/java/com/ravenxud/allegro/util/DiagLog.kt)）：
   改为**先直接 append 崩溃行**（绕过队列与锁），再尽力补积压。
   即使补写失败/锁被占，崩溃行也已进文件——这是定位闪退的关键线索。

## 预期

- 若闪退由预热引起：这版应不再崩，日志里有 `prewarm failed: …`
- 若还崩：崩溃堆栈这次**一定能**导出（设置 → 诊断 → 导出诊断日志），
  发来即可精确定位，不用再猜

## 回退

三处各自独立可回退；无 UI / 数据迁移。

# 0.84.4-beta

**阶段 2 收尾：标签缩略图 LRU 缓存（上限 8 张，防内存膨胀）。**

## 做了什么

新增 `browser/PreviewCache.kt`：用 `LruCache` 统一收口标签缩略图，
上限 **8 张**（单张约 360×720 ARGB ≈ 1MB，8 张约 8MB 可控）。

- `capturePreview` 写入改走 `previewCache.put`，再同步到 `TabState.preview` 供 UI 读
- `closeTab` 清掉对应缩略图（不为已关标签占位）
- `release()` 里 `previewCache.clear()`
- 超出上限时 `LruCache` 自动回收最久未用的；被逐出的标签下次开面板时
  发现 `preview == null` 会重新抓（复用 0.84.0 的"最多补 3 张 + 摊帧"逻辑）

## 取舍

不持久化：接受"重启后逐步补齐"（GOTCHAS §10 的既定取舍）。
LRU 只解决"标签多的时候位图无限常驻内存"，不改变重启行为。

## 回退

删 `PreviewCache.kt` 与 3 处调用（put / remove / clear），
`capturePreview` 末尾恢复直接 `updateTab { copy(preview = bitmap) }` 即可。

# 0.84.3-beta

**阶段 1 第三项：ServiceLocator 拆分（重对象延迟初始化，砍启动期 23–32ms）。**

## 做了什么

`ServiceLocator` 里 13 个对象原本在 `Application.onCreate` 一次性建完。
现改为 `by lazy`，启动期只强制建首帧/首控必需的 8 个
（settings / database / tabs / history / siteSettings / tabGroup / downloadCenter / adBlock），
其余（**sync / update / userScriptStore**）推迟到首次访问。

- 更新源可改，`updateRepository` 用 `@Volatile var` + `@Synchronized rebindUpdateRepo` 保持可写
- `init()` 幂等不变；`database` 本身仍是单例 `AppDatabase.get`

## 为什么有效

基线 Application 初始化 23–32ms 里，sync（WebDAV 配置 + OkHttp）、update、userScriptStore
首屏根本用不到，却一直占着冷启动时间。拆分后冷启动只付必需成本。

## 回退

把 `by lazy` 属性换回 `lateinit var`、在 `init()` 里全部提前 new 出来即可；
`rebindUpdateRepo` 逻辑不变。无 UI / 数据迁移。

## 验证

装 0.84.3 → 冷启动 → 导出日志。
预期 `perf-app-create` 低于 0.84.0 的 23–32ms；`perf-first-frame` 冷启动也应更短。
进「同步」「更新」设置页时应正常（lazy 首次访问才建）。

# 0.84.2-beta

**阶段 1 第二项：WebView 预热（砍首开页的 ~412ms 冷启动）。**

## 做了什么

启动时先创建一个 TabWebView 但不绑任何标签，让 WebView 内核/渲染进程提前初始化；
首个真实标签到来时直接复用这个"热"实例。

- `WebViewPool` 加预热槽：`prewarm()` 在主线程创建实例挂进槽里；`get()` 优先复用；
  `clear()` 一并销毁预热实例（防泄漏）
- `MainActivity` 用 `decorView.post {}` 触发：让出主线程给首帧绘制，预热不抢首帧时间

## 为什么有效

0.84.0 基线：首开页 1466ms，其中约 412ms 是 openTab → page-start（WebView 创建 +
内核初始化）。预热把这段挪到首帧之后的空闲时间，用户点第一个链接时内核已经热了。

## 回退

删 `WebViewPool` 的 `prewarmed` 槽与 `prewarm()`、`get()` 里的复用分支，
以及 `MainActivity` 末尾的 `decorView.post {}` 块即可；无 UI / 数据依赖。

## 验证

装 0.84.2 → 冷启动 → 直接开一个网页 → 导出诊断日志。
预期 `perf-first-page` 明显低于 0.84.1 的 1466ms（若仍在 ~1400ms，说明预热没生效，
可能首开页早于预热完成，需要把触发点提前）。

# 0.84.1-beta

**阶段 1 第一项：DiagLog 异步化（主线程不再同步写文件）。顺手修 0.84.0 打点的数据 bug。
含 0.84.0 真机基线。**

## 0.84.0 真机基线（两次冷启，本机实测）

| 指标 | 冷启 #1 | 冷启 #2 |
|---|---|---|
| 冷启动（首帧） | 205ms | 151ms |
| Application 初始化 | 32ms | 23ms |
| Activity 初始化 | 22ms | 14ms |
| 首开页 | 3ms（误采 about:blank，见下） | **1466ms**（百度；其中约 412ms 是 openTab → page-start，即 WebView 创建） |
| 10s 窗口掉帧 | 1009 帧 / janky 26 / severe 9 / worst 168ms | 1158 帧 / janky 12 / severe 0 / worst 30ms |

结论：
1. 冷启动 150–200ms 已经很快，优化空间主要在**首开页的 WebView 创建（约 412ms）** → 阶段 1 的 WebView 预热直接对着它
2. 首启掉帧集中在首页渲染 + 壁纸解码 + 面板抓帧；二次冷启明显好转（缓存生效）
3. Application 初始化 23–32ms 是 ServiceLocator 一次性建 13 个对象的成本 → 阶段 1 拆延迟初始化

## 1. DiagLog 异步化

**根因**：`log()` 在调用线程同步 `appendText`，而调用点多在主线程的 UI / WebView 回调上
（导航事件、页面 start/finish、面板抓帧），属主线程 IO；0.84.0 还往上加了 3–4 条启动日志。

**改动**（[DiagLog.kt](app/src/main/java/com/ravenxud/allegro/util/DiagLog.kt)）：
- `log()` 只入队，一个守护线程统一落盘；单锁保证"队列顺序 = 文件顺序"
- 守护线程空闲时 `wait()` 阻塞，不占 CPU；轮转逻辑（256KB → 保留后半段）不变
- **崩溃路径单独走 `logSync()`**：未捕获异常时进程马上要死，异步队列来不及落盘；
  `logSync` 先按序写掉积压行再写崩溃行，顺序不会乱
- `read()` / `currentFile()`（导出入口）先 flush 再读，用户导出的是全量

## 2. 修 first-page 误采 about:blank

**根因**：新标签的 about:blank 占位页 3ms 就 finish，被 `PerfTrace` 当成首开页记了 3ms，
真开网页时却因为 `firstPageDone` 已置位而丢数据（0.84.0 日志里冷启 #2 的
`perf-first-page 1466ms` 是侥幸——那次冷启恰好没先加载占位页）。

**改动**：start/finish 两侧都跳过 `about:blank` / 空 URL。真实页面才是首开页；
另一个标签的占位页 finish 也不能抢收尾。

## 回退

两项互相独立，可分别回退：
- 异步化：`DiagLog.kt` 换回同步版，`SimpleBrowserApp` 里 `logSync` 改回 `log`
- first-page 修复：删掉 `PerfTrace` 里的 `isPlaceholder` 判断

无数据迁移、无 UI 依赖、无行为变化（用户可感知的只有日志一条不丢）。

# 0.84.0-beta

**1.0 阶段 0：性能打点（冷启动 / 首帧 / 首开页 / 掉帧计数）。只加观测，不改任何 UI 与行为。**

## 为什么先做这个

阶段 1–3 要做的都是"更快、更省"，但没有基线时改完只能凭感觉，也无法判断
某次改动到底是优化还是回归。这一版把四个数字固定写进 `DiagLog`（设置 → 诊断 →
导出诊断日志即可拿到），后续每版都能纵向对比。

## 打了什么

| 事件 | 含义 |
|---|---|
| `perf-start` 起算点 | `Process.getStartUptimeMillis()`，进程真实起点 |
| `perf-app-create` | `Application.onCreate` 耗时 + 距进程起点的总时长 |
| `perf-activity-create` | `MainActivity.onCreate` 耗时（含 `ServiceLocator.init`、控制器构造、`setContent`） |
| `perf-first-frame` | 进程起点 → 第一帧（`cold=` 即冷启动），另附距 `Application.onCreate` 的时长 |
| `perf-first-page` | 首个页面 `onPageStarted` → `onPageFinished`（加载完成代理指标） |
| `perf-summary` | 启动窗口结束时的一行汇总：`coldStart / appCreate / activityCreate / firstPage / frames / janky / severe / worst` |

## 实现要点

- 新增 `util/PerfTrace.kt`，全局一个 object，四个阶段各自只记一次
- 首帧用一次 `Choreographer.postFrameCallback` 测：比 `viewTreeObserver` 更接近
  "用户真的看到画面"，且测完即走
- **掉帧统计只在启动后 10s 窗口内**开逐帧回调，窗口一到立即不再续挂。
  刻意不常驻：GOTCHAS §8 的教训就是"常驻采样把机器拖热"
- 掉帧判定：帧间隔 > 16.7ms 记一次 `janky`，> 50ms 另记 `severe`，并保留 `worst`

## 已知局限

- `perf-first-page` 是"加载完成"，不是首屏内容可见（WebView 不暴露 FCP）；
  用作纵向对比足够，不要当成 LCP
- 掉帧窗口固定 10s：只覆盖冷启动 + 首页停留，切标签/二级页转场的掉帧要等阶段 3
  再看是否值得加按场景采样

## 回退

删掉 `PerfTrace.kt` 与 3 处调用（`SimpleBrowserApp.onCreate`、`MainActivity.onCreate`、
`WebViewBrowserController.onPageStarted/onPageFinished`）即可，无数据迁移、无 UI 依赖。

# 0.83.0-beta

**1.0 第一步：设置页加搜索（按分组关键词过滤）。**

## 做了什么

设置页顶部新增「搜索设置」输入框。输入后按 **分组标题 + 关键词** 过滤整页：

| 关键词 | 命中分组 |
|---|---|
| 主题 / 深色 / 壁纸 / 字体 | 外观 |
| 搜索 / 引擎 / 地址栏 | 搜索引擎 |
| 浏览 / 桌面版 / 缩放 | 浏览 |
| 书签 / 首页 | 首页书签 |
| 同步 / WebDAV / 冲突 | 同步 |
| 广告 / 隐私 / 拦截 | 广告过滤 |
| 规则源 / EasyList | 规则源 |
| 数据 / 清除 / 历史 | 数据 |
| 内核 / WebView / GPU | 内核 |
| 更新 / 版本 | 更新 |
| 诊断 / 日志 | 诊断 |
| 关于 / 许可 / 开源 | 关于 |

不逐控件过滤是刻意的：设置项四十多个，按控件过滤时用户得先知道那个开关叫什么；
按分组过滤更符合「我要找壁纸相关的设置」这种真实意图。

## 实现

- 用脚本把 26 个 `item` 包进 `if (match(...)) { ... }`，**布局与控件完全没动**
- 搜索框本身是 LazyColumn 的第一个 item，随列表滚动

## 下一步（I1 剩余）

分组顺序按计划重排为：外观 / 首页 / 搜索 / 隐私与广告 / 数据 / 同步 / 高级 / 关于，
并把「数据」类（书签 / 历史 / 下载 / 离线页 / 标签组）收进二级入口。

# 0.82.0-beta

**标签关闭/重排加过渡；进度环加流动光效。**

## 1. 删除标签不再"啪一下消失"

之前 `onClose` 直接调用控制器移除，卡片当帧就没了，后面的卡片硬切补位。

现在两道动画：

| 环节 | 做法 |
|---|---|
| 卡片退场 | 先标记 `closing`，卡片 180ms 内缩到 88% + 淡出，**之后**才真正移除 |
| 补位 | LazyGrid 的 `Modifier.animateItem()` —— 剩余卡片平滑重排，不再瞬移 |

刻意先动画、后删除：如果先删再动画，LazyGrid 会立刻重排，卡片位置先跳一下。

## 2. 进度环的流动光效

- 底色仍是主题色进度弧
- 在其上叠一段 **32% 弧长**的白色高光（62% 不透明），沿已加载的弧段每 1.4s 从头扫到尾
- 高光与进度同一条 `PathMeasure` 弧，越过起点时同样拆两段，闭合处不会断

高光只在 `进度 > 0` 时出现，加载完成后随进度条一起淡出。

# 0.81.3-beta

**回退 Modal；找到「点设置瞬间首页消失」的真凶 —— 是我 0.80.7 加的"跳过首页绘制"。**

## 真凶

0.80.7 为了省转场重绘，写了：

```kotlin
LaunchedEffect(secondaryVisible) { homeDraw.value = !secondaryVisible }
...
.drawWithContent { if (homeDraw.value) drawContent() }
```

`secondaryVisible` 在**点击的同一帧**就变 true —— 于是首页立刻停止绘制，
下面变成空白，只剩二级页自己的动画在播。这就是"首页先消失、然后才开始"。

功能上没错（不是崩溃），但观感完全相反：用户要的是**首页被盖住**，而不是先消失。

## 修复

- 删掉「跳过绘制」，转场期间首页始终在下面
- 转场形状回退到 `NavTransitions.MiuixDefault`（和"二级页内再进一层"同一套推入），
  时长保留 560ms / 取消 320ms

## 教训

为了 1–2 帧的绘制省事，破坏的是"谁在谁下面"的空间语义 —— 这类"优化"必须先确认视觉语义再动手。

# 0.81.2-beta

**二级页改为「整片覆盖」的转场形状（miuix Modal），时长沿用 560ms。**

## 之前的问题

用 `MiuixDefault` 时，点下去的第一帧首页就开始淡出 —— 观感是"首页先消失，然后动画才开始"。

`NavTransitions.Modal` 的 `opaqueDepth` 是 2（覆盖两层），被压住的页保持不动，
新页整片盖上来 —— 正是「像二级页内部再进一层」的那种感觉。

## 改动

```kotlin
object : NavTransition by NavTransitions.Modal {
    override val motion get() = SoftMotion   // 560ms / 取消 320ms
}
```

只换形状、不改时长；返回手势、边缘滑动仍由库处理。

# 0.81.1-beta

**转场再放慢：420ms → 560ms（取消 240 → 320ms）。**

纯参数调整，曲线与形状不变（仍走 miuix 默认 transform）。

# 0.81.0-beta

**二级页转场放慢到能看清过程（420ms / 取消 240ms），视觉形状保持 miuix 默认。**

## 做法

`NavDisplay` 支持传 `NavTransition`。这里用 Kotlin 委托继承 `NavTransitions.MiuixDefault`，
**只覆盖 `motion`**：

```kotlin
object : NavTransition by NavTransitions.MiuixDefault {
    override val motion get() = NavMotion(
        commit = NavSettleSpec.Tween(420, FastOutSlowInEasing),
        cancel = NavSettleSpec.Tween(240, FastOutLinearInEasing),
        programmatic = NavSettleSpec.Tween(420, FastOutSlowInEasing),
    )
}
```

好处：曲线形状、返回手势、边缘滑动、输入拦截全部沿用库的实现，只有时长变了 ——
不会因为我自己写 transform 而破坏预测性返回或滑动手势。

## 还没动的地方（需要你确认方向）

你说返回时像「安卓原生从下向上浮现」。那是库默认转场的形状，要改形状必须自己写
`navGraphicsTransition { ... }` 的 transform（淡入 + 缩放取代位移）。

这一步风险高于改时长：预测性返回、边缘滑动、转场期输入拦截都挂在这套 transform 上，
写错会出现"滑动返回白屏"或"手势失效"。所以我先只改节奏，形状等你验完这版再决定。

# 0.80.7-beta

**修 0.80.6 的回归（返回首页玻璃异常）；转场卡顿改为「保持组合、跳过绘制」。**

## 0.80.6 的 bug 是怎么来的

上一版为了省转场绘制，写了 `visible = isHome && !secondaryVisible` —— 二级页一开，
首页直接**从组合中移除**。但首页的 backdrop 图层是靠「绘制时录制」维护的：

```
不组合 → 不绘制 → 不录制 → 返回时图层是空的/旧的 → 玻璃采到异常内容
```

## 现在

- 恢复 `visible = isHome`（状态不销毁，图层保持有效）
- 用 `drawWithContent { if (homeDraw) drawContent() }` 在二级页期间**跳过绘制**
  （`LaunchedEffect(secondaryVisible)` 更新一个 State，读值发生在 draw 里，不触发重组）

这样：转场时首页不画（省掉每帧重绘），返回时首页状态与图层都还在。

## 关于「只有进入设置时卡」

滚动不掉帧说明列表绘制没问题，卡的是**转场那一两帧**：
首页整屏重绘 + 设置页首次组合。设置页已改 LazyColumn（26 item，只组合可见 3–5 个），
加上这次跳过首页绘制，两个来源都压下去了。

# 0.80.6-beta

**二级页卡顿（与玻璃无关）：设置页从「一次性组合 40+ 行」改成懒加载；二级页打开时不再组合首页。**

## 两个根因

1. **设置页是一次性组合的 `Column + verticalScroll`**
   13 个分组、40 多行、每行还有副文案与图标 —— 进页面第一帧要全部组合、测量、绘制，
   滚动时也全部重绘。这与玻璃无关，是布局方式的问题（0.73 之前就存在）。
2. **二级页盖上来时，首页仍在组合中**
   首页有整屏壁纸图 + 若干卡片、`AnimatedVisibility`；转场期间每帧都会被重绘一遍。

## 改动

| 项 | 之前 | 现在 |
|---|---|---|
| 设置页容器 | `Column` + `verticalScroll`（全量组合） | **`LazyColumn`**，26 个 `item`，只组合可见的 3–5 个分组 |
| 二级页打开时 | 首页继续组合/绘制 | `visible = isHome && !secondaryVisible` —— 直接不组合 |

页面内容、顺序、间距、点击行为全部不变。

# 0.80.5-beta

**二级页卡顿主因：每帧把整页重录进图层。降到约 8 次/秒。**

## 卡在哪

`Modifier.layerBackdrop` 的实现是：

```kotlin
override fun ContentDrawScope.draw() {
    drawContent()
    recordLayer(backdrop.graphicsLayer) { backdrop.onDraw(this@draw) }   // 每帧
}
```

设置页是一个很长的 `verticalScroll` + 玻璃顶栏。**每滚动一帧，就把整页内容重新录进一个硬件图层**，
再让顶栏的着色器去采样 —— 页越长、越重，代价越高。这就是"进设置页明显卡"的来源。

## 改法

录制加节流：

```kotlin
if (empty || now - lastRecordAt >= 120) {   // ≈ 8fps
    lastRecordAt = now
    recordLayer(...)
}
```

- 首帧（图层为空）必录，不会出现空白玻璃
- 之后最多 8 次/秒；玻璃条只有 48dp 高，滞后 120ms 肉眼看不出来
- 静止时几乎不录（内容不变就没有重绘）

首页、设置页、所有二级页共用这个 modifier，所以是一处改动、全局受益。

# 0.80.4-beta

**性能优化：去掉常驻的 GPU 回读与两处全屏 RenderEffect，功能不变。**

## 四处改动

| 位置 | 之前 | 现在 |
|---|---|---|
| 底栏磨砂 | 260ms **死循环** PixelCopy（整窗 GPU 回读）+ 一次模糊，静置时也在烧 | 只在**切标签 / URL 变化 / 加载中**抓一次；加载中最多再补 2 次（900ms 间隔） |
| 底栏快照显示 | 位图已预模糊，又叠一层 `blur(14.dp)` | 去掉这层 RenderEffect（白烧 GPU） |
| 首页默认底 | 实心圆 + 全屏 `blur(72.dp)` | 径向渐变直接画，观感接近，省掉整层全屏模糊 |
| 玻璃卡片 | 带噪点抖动通道（多一遍采样） | `noiseCoefficient = 0f`，肉眼几乎无差 |

顺带删掉标签卡上重复调用的 `pressScale()`（同一链上挂了两遍）。

## 为什么这几处是"全局卡顿"的来源

`PixelCopy` 是 GPU 回读，260ms 一次意味着**每秒 4 次同步等待**，而且不分场景 ——
哪怕停在首页、什么都不做，它也在跑。这是最典型的"整机都觉得卡"的元凶。

全屏 `RenderEffect` 同理：每一帧都要把整屏重新做一遍离屏渲染。

# 0.80.3-beta

**回退 0.80.2 的「取消飞行」；并让飞行图和卡片画同一张图，修掉交接跳变。**

## 先纠正我上一条的错误判断

我说过「Luna 的标签页没有飞行动画」——**这是错的**，Luna 确实有从整屏缩到卡片的飞行。
0.80.2 因此把飞行整个删掉，是个错误方向，已回退（`git revert`）。

## 真正的问题：飞行图和卡片图不是同一张

- 飞行：`stub` = 整窗 PixelCopy → 480 宽 + 预模糊
- 卡片：`tab.preview` = `WebView.draw()` → 360 宽、不模糊

两张图尺寸、内容、清晰度都不同，飞行结束的一瞬间必然"换图"。

现在飞行改用**当前标签的 `preview`**（和卡片是同一张），缺失时才退回 `stub`。
这样落位前后画的是同一张位图，交接处只剩位置对齐，没有内容跳变。

## 保留的其它修正

- 飞行目标矩形只取预览框（不含卡外标题），标题不会被盖
- 飞行图淡出起点 0.72 → 0.82

# 0.80.1-beta

**修三处：飞行图盖住标题、进度环与胶囊不贴合、飞行末段「切成缩略图」。**

## 1. 标题被盖住 / 显示不完整

`gridCardRect()` 算飞行目标时把**卡外标题**也算进了高度（`cardWidth / 0.72 + 26dp`），
于是飞行图比卡片大一圈，落到位置时正好压住下面的标题。

目标矩形改为只取预览框：`cardWidth / 0.72`（去掉 26dp 文字区）。

## 2. 进度环不贴合

原来圆角按 `(高度 - 内缩) / 2` 算 —— 胶囊高度约 56dp 时会变成**跑道形**，
而胶囊本身的圆角是 22dp，两者对不上。

改成 `22.dp - inset`，与胶囊圆角同源。

## 3. 飞行末段「切成缩略图」

飞行图淡出从 `e > 0.72` 开始，而卡片自身在 0.5 前后就已入场 —— 两者有约 20% 的重叠窗口，
会看到"动画图 → 卡片图"的跳变。淡出起点改到 **0.82**，重叠窗口收窄到 18%，
交接时飞行图几乎已经落到卡片位置。

# 0.80.0-beta

**标签页重设计：卡面只放预览，标题移到卡外，尺寸收紧到接近 Luna。**

## 对照 Luna 改的四点

| 项 | 之前（我们的） | 现在（照 Luna） |
|---|---|---|
| 卡片内容 | 预览 + **卡内 40dp 标题条** | **只有预览**，标题在卡外下方 |
| 关闭按钮 | 标题条右侧 | **卡面右上角半透明圆钮** |
| 选中态 | 2dp 蓝色粗框 | 1.5dp、45% 透明度的内圈细描边 |
| 卡片比例 | 宽/高 = 0.62（每张 1/2 屏还多） | **0.72**（更扁，一屏能看全两行） |
| 标题行高度 | 含在卡内 44dp | 卡外 26dp（15dp 图标 + 13sp 一行） |
| 页面底色 | 整屏截图（和首页壁纸抢戏） | **主题 surface 打底** + 22% 透明度截图 |

## 为什么原来"占地过大"

`cardHeight = cardWidth / 0.62 + 44dp`：0.62 的比例让卡很高，再加卡内 40dp 标题条，
两张卡就吃掉 1.5 屏。Luna 是「卡 0.72 + 卡外标题」，同样的宽度下矮了一大截。

网格卡片、共享元素飞行目标（`gridCardRect`）两处的尺寸常量已同步改成 0.72 / 26dp，
飞行落点不会和真实卡片错位。

# 0.79.5-beta

**修「首次打开只有淡入」和「巨大首字占位」。**

## 1. 为什么首次打开是淡出而不是飞行

`captureStub()` 里有一句：

```kotlin
if (activeView()?.visibility != View.VISIBLE) return onCaptured(null)
```

**首页时 WebView 是隐藏的**（首页是 Compose 壁纸 + 玻璃卡），于是返回 null →
`stub == null` → 没有飞行元素 → 整个面板只剩"淡入"，观感就是你说的「依然是淡出」。

改成仍然抓窗口（首页也是窗口内容）。现在从首页打开也能抓到壁纸截图，做整屏→卡片的飞行。

另外补了兜底：万一还是没图，网格入场幅度从 0.92 加大到 0.86 + 28dp 上浮，
至少不是"纯淡入"。

## 2. 巨大的首字占位

没有预览时原本画 `title.take(1)` 的 28sp 首字（截图里的「数」「a」「哔」），
放大在卡片中间像渲染错误。换成 28dp 的低透明度页面图标。

# 0.79.4-beta

**修标签页三个反馈：首次打开卡顿、缩略图丢失、新标签没图；并防误触弹菜单。**

## 1. 首次切换卡顿

上一版 `refreshPreviews()` 是**同步**连抓：首次进入时所有标签都没图，N 次 `view.draw()`
全压在同一帧里，主线程直接卡住。

现在：每次开面板最多补 **3 张**，用 `Handler.postDelayed(16ms × index)` 摊到后续帧，
剩下的留到下次打开时补。

## 2. 缩略图会「消失」

两个原因：

- 标签页状态从磁盘恢复时 `preview` 是 null（Bitmap 不持久化），所以重启后第一次打开是空的
- `capturePreview` 用 `view.width/height` 判断，**后台标签未布局时是 0** → 直接 return，永远抓不到

改成 `width > 0 ? width : measuredWidth`（高度同理），后台标签也能拿到图。

## 3. 新标签页没缩略图

同上是 0 宽度问题；`about:blank` 本身是白页，抓到的是白卡，这是正常结果。

## 4. 「凭空弹出管理页」

打开面板的**那一次点击**如果被识别成长按（手指停留稍久），会触发卡片的
`combinedClickable(onLongClick)` → 弹出卡片菜单（关闭其他/移动分组/复制链接），
看起来就像"自己弹出来一个管理页"。

加了 300ms 防抖：面板刚打开的 300ms 内忽略长按。

# 0.79.3-beta

**标签页重做第三步：打开面板前给所有标签补缩略图（只补缺的）。**

## 之前

`refreshPreview()` 只抓**当前**标签，其它标签的 `preview` 要么是空的（灰块），
要么是很久以前抓的旧图。所以网格里除了当前页之外，看起来「没内容是空的」。

## 现在

```kotlin
override fun refreshPreviews() {
    tabs.forEach { tab ->
        val need = tab.id == activeId || tab.preview == null
        if (need) capturePreview(tab.id)
    }
}
```

- 当前标签：每次重抓（内容最新）
- 其它标签：**只在缺图时补**，避免每次开面板都做 N 次全量重绘
- `capturePreview` 走的是 `WebView.draw(Canvas)` 到 360 宽位图，比 PixelCopy 便宜得多

打开面板时调用 `refreshPreviews()` 而不是 `refreshPreview()`。

## 仍然存在的限制

- 其它标签的缩略图只在「首次打开面板」时补齐；页面在后台继续变化（视频、轮播）不会实时更新
- 后台标签的 WebView 若被系统回收（`pool.peek` 为空），依旧只能显示占位块

# 0.79.2-beta

**缩略图飞行途中的圆角改为「跟随卡片」，并整体放慢。**

## 圆角不一致的原因

原来圆角是 `20.dp * e` —— 只有飞到终点（e=1）才是 20dp，**整个途中都比网格卡片圆角小**，
所以看着"方"、和落点的卡片对不上。

## 现在的曲线

```kotlin
val rf = smoothstep((e / 0.3f).coerceIn(0f, 1f))   // 前 30% 行程内收放
shape = RoundedCornerShape(20.dp * rf)             // 其余行程恒为 20dp = Shapes.Tile
```

含义：离开全屏时迅速长出圆角 → **中途一直是卡片圆角** → 落位时不再跳变。

## 放慢

| 参数 | 之前 | 现在 |
|---|---|---|
| 整体开合 spring | stiffness 180 | **115** |
| 单卡入场时长（除数） | 0.50 | **0.62** |

（上一版的错峰 smoothstep + easeOutBack 保留，只是整体节奏拉长。）

# 0.79.1-beta

**标签页重做第二步：卡片错峰入场改成非线性 + 轻回弹。**

## 之前为什么"生硬"

```
e = (p - i*0.045) / 0.55
alpha = e                    // 线性
scale = 0.9 + 0.1 * e        // 线性
translateY = (1-e) * 24      // 线性
```

三个通道全是**线性**：动画头尾没有缓入缓出，卡片像"匀速平移"，看起来就是机械。

## 现在

| 通道 | 曲线 |
|---|---|
| alpha | `smoothstep(raw)`（3 次平滑，起止都软） |
| scale | `0.92 + 0.08 * easeOutBack(raw)`（末尾轻微过冲再回位） |
| translateY | `(1 - fade) * 28`（跟着 fade 走，不再和 scale 各说各话） |

错峰：`min(index, 6) * 0.05`（前 6 张错开，更远的卡片不再继续落后，避免整屏"拖尾"）；
单卡时长从 0.55 收到 0.5，整体更利落。

顺手删掉了 `appeared + delay(40)` 这段死代码（声明了、赋值了，从来没人读）。

# 0.79.0-beta

**标签页重做第一步：拆出「背景用糊图 / 卡片用清图」两张快照。**

## 问题

之前全窗口只抓一张图，且**先降到 480 宽又做了三次方框模糊**，然后同一张图既当全屏背景、
又当共享元素卡片 —— 卡片放大到 1/2 屏后只有 480 像素，看起来就是"糊且不稳"。

## 改动

| 用途 | 图 | 规格 |
|---|---|---|
| 背景 | `stub`（原有） | 480 宽 + 预模糊 + 随动画压暗 |
| 卡片 | **`thumb`（新增）** | **720 宽 + 不模糊** |

- 控制器新增 `captureThumb()`：Window PixelCopy → 720 宽降采样、不做模糊
- 打开面板时同时抓两张（`captureStub` + `captureThumb`），回调各自落位
- 共享元素卡片优先用 `thumb`，缺失时退回 `stub`（低内存模式仍只抓 stub）

这一步只解决"卡片糊"，动画曲线与网格错峰还没动。

# 0.78.1-beta

**修「收键盘后地址栏还是展开的」：展开状态改为同时要求「有焦点 + 键盘真的在」。**

## 根因

`TextField` 的焦点和键盘是两件事：
按系统返回键只收键盘，**焦点仍留在输入框**（Android 默认行为），
于是 `focused == true` 一直成立，按钮就被永久收掉了 —— 截图里胶囊顶在左边、右侧按钮全没了。

## 改动

1. 展开条件改为 `focused && imeVisible`（`WindowInsets.ime` 底部高度 > 0）
2. 键盘消失时主动 `clearFocus()`，把焦点也清掉（不然下次点击不会重新触发）
3. 编辑状态下在页面区域盖一层透明点击层：点空白处即收键盘、收胶囊
   （WebView 是真实 View，收不到 Compose 的点击事件，只能靠这层）

# 0.78.0-beta

**点地址栏 → 胶囊横向撑满（右侧按钮收缩）；键盘收起 → 恢复原样。**

## 做法

- 聚焦状态驱动一个 `expand` 动画（`spring(stiffness = 520, damping 0.9)`）
- 右侧三个按钮（后退/书签、标签数、菜单）的**宽度与透明度**跟随 `1 - expand`：
  宽度 40dp → 0，透明度 1 → 0，位置让给地址栏
- 地址栏是 `weight(1f)`，按钮让出的空间它自然接管，所以"伸长"不需要单独给地址栏写动画
- 失焦即反向播放；键盘弹出时底栏本身还会被 `imePadding` 顶起来

## 为什么不用固定高度的"放大"

高度一改会碰到 `Miuix TextField` 的最小高度（上次切字就是这个坑），
所以只做**横向**伸展 —— 视觉上更接近「抽屉拉开」，也不会引起高度测量抖动。

# 0.77.1-beta

**进度条改成「沿胶囊内圈描边」，不再是一条平贴底边的直线。**

## 为什么改

上一版把细线画在胶囊内部下沿，视觉上和圆角对不齐 —— 直线进不了两端的圆角，看起来像"贴上去的"。

## 现在的做法

1. 用 `Path.addRoundRect` 构造和胶囊同心、内缩 1dp + 半个描边宽度的圆角矩形
2. `PathMeasure` 量出周长，取 `[起点, 起点 + 周长 × 进度]` 这一段
3. 起点定在周长的 **62%**（左下角附近），顺时针画 —— 进度少时从左下角起亮，多时绕到顶部再回右下
4. 段超过一周时拆成两段画（先到终点、再从 0 补），保证 100% 时是完整一圈
5. 描边 2.5dp、圆头（`StrokeCap.Round`）

## 可调

- 起点位置：`total * 0.62f`（改成 0f 就是左上角起画）
- 粗细：`stroke = 2.5.dp`
- 内缩：`inset = 1.dp + stroke/2`

# 0.77.0-beta

**进度条改成 Luna 形态：蓝色细线画在地址栏胶囊内部的下沿。**

## 参照

Luna 实测（截图）：白色胶囊，左侧图标 + 网址文本 + 右侧 ✕，**底部一条 3dp 蓝色圆头细线**，
从胶囊左内边距开始、按加载比例向右生长 —— 不是整条栏下方的全宽进度条。

## 实现

| 项 | 之前 | 现在 |
|---|---|---|
| 位置 | 底栏最下方整宽一条 | **胶囊内部下沿**，左右各内缩 12dp |
| 粗细/形状 | 默认进度条 | 3dp 圆头（`drawRoundRect`，圆角 = 半高） |
| 颜色 | 主题色 | 主题色 95% 不透明 |
| 动效 | 直接喂 `progress/100f`，每 1% 跳一次 | `Animatable` + `tween(240, LinearOutSlowInEasing)` 平滑追赶 |
| 完成 | 停在满格 | 追到 1.0 → 停留 380ms → **淡出到 0**（260ms） |

数据侧仍只在 `isLoading / progress>=100` 时更新（沿用原来的状态管线），动画全部在 UI 层做 ——
这也是 Luna 的做法：回调里不跑动画，只写状态。

# 0.76.0-beta

**首页与浏览器共用一条底栏：首页时左键变「书签」。**

## 中途否掉的方案（记录一下，免得以后重犯）

第一版想给首页单独加「标签数 / 菜单 / 书签」三个玻璃圆钮 —— 写完发现**和底栏重复**：
合并后的底栏已经有标签数和菜单，再加三个按钮就是一屏两套入口，和之前「地址栏 + 首页搜索框」
重复是同一类错误。已回退。

## 最终做法

底栏保持一条，按路由换内容：

| 位置 | 网页 | 首页 |
|---|---|---|
| 左 | ← 后退 | **书签**（首页没有后退语义） |
| 中 | 地址栏 | 地址栏 |
| 右 | 标签数 / 菜单 | 标签数 / 菜单 |

好处：入口数量不变、不需要新的玻璃层、地址输入始终在同一个位置。

# 0.75.3-beta

**修文字被上下切掉：地址栏不再硬压高度，书签页筛选项抬高。**

## 根因

`Miuix TextField` 内部自带 tag/label 的排版（约占 56dp），我却给它套了 `.height(44.dp)` ——
容器比内容矮，文字上下各切一条，看起来就是「只显示中间一横」。

书签页的筛选 Chip 同理：`Modifier.height(32.dp)` 装 13sp 文字 + `Button` 默认内边距，同样被切。

## 改法

| 位置 | 之前 | 现在 |
|---|---|---|
| 底栏地址栏 | `.height(44.dp)` | 不设固定高度，交给组件自身测量 |
| 书签页 Chip | 32dp / 圆角 16 | **36dp / 圆角 18** |

## 教训（写给自己）

给 Miuix 组件套固定高度前，先确认它的最小高度。`TextField`、`Button` 这类自带内边距和
标签动画的组件，压高度必然裁字 —— 该用 `heightIn(min = …)` 而不是 `height(…)`。

# 0.75.2-beta

**修底栏排版：地址栏与三个圆钮的尺寸/间距统一；菜单面板不再被底栏压住。**

## 排版

| 项 | 之前 | 现在 |
|---|---|---|
| 地址栏 | 48dp 高、圆角 24、贴近两侧 | **44dp 高、圆角 22**，左右各留 12/8dp |
| 按钮 | 44dp、彼此贴合、间距靠 weight 撑 | **统一 40dp**，元素间固定 4dp |
| 行内边距 | 10 / 6 / 8 / 8 | 12 / 8 / 8 / 10 |
| 标签数按钮 | 40dp 内框 36dp | 与其它按钮同尺寸 |

## 叠加层

内容现在铺满全屏（底栏浮在网页上），菜单面板最后一行会被底栏盖住 ——
`AppMenu` 内容底部补了 104dp 占位，网格不再压到地址栏上。

# 0.75.2-beta

**修底栏排版：按钮挤在一起、地址栏过高、菜单最后一行被底栏盖住。**

## 改动

| 项 | 之前 | 现在 |
|---|---|---|
| 行内边距 | 左右 10 / 6，无间距 | 左 12 / 右 8，按钮间 4dp |
| 地址栏 | 48dp 高、圆角 24 | **44dp 高、圆角 22** |
| 圆钮 | 44dp，标签钮 44 内套 40 | **统一 40dp**（触控仍够 40×40） |
| 底栏与菜单 | 菜单最后一行「收藏本页 / 书签」被底栏压住 | 菜单面板底部补 **104dp** 空白 |

## 说明

内容改成全屏后，`Scaffold` 不再给覆盖层留底栏高度，所以菜单这类全屏面板要自己补 padding ——
这一版先补 `AppMenu`，其它面板（标签面板、长按菜单）如果也有遮挡，同样处理。

# 0.75.1-beta

**底栏真·磨砂：WebView 内容通过 PixelCopy 快照糊进底栏。**

## 关键前提

之前底栏下面是 Scaffold 的空白（WebView 被 `innerPadding` 挡在底栏之上），**没有任何东西可采**。
这一版把内容改成铺满全屏（忽略 `innerPadding`），WebView 一直画到屏幕底部，底栏浮在它上面 ——
有了像素，才有磨砂。

## 实现

1. **抓图**：`PixelCopy` 抓「底栏正上方一条」（等高于底栏）→ 480 宽降采样 → 三次方框模糊，
   在控制器里预模糊，UI 只负责 `drawBitmap`
2. **节流**：UI 每 260ms 请求一次，控制器内部 90ms 防抖 + 单飞（`frostInFlight`），不会堆积
3. **渲染**：底栏里先画这张快照（Compose `blur(14.dp)` 再糊一次），上面压半透明渐变
   （62% → 84% → 96%）和 1px 发丝线
4. **回退**：页面是 `about:blank`、chrome 收起、或有覆盖层时清空快照，自动退回纯渐变

## 已知取舍

- 抓的是**底栏上方一条**而不是「底栏正后方」：底栏自身也在窗口里，抓自己会递归。放大后视觉上等价
- 每 260ms 一次 `PixelCopy`（GPU 回读）+ 一次 480 宽模糊，滚动时会有稳定开销；
  真机上若掉帧，把间隔调到 400ms 或改成「滚动停止才更新」

# 0.75.0-beta

**搜索栏与底部栏合一：地址栏搬到屏幕底部，删掉前进键。**

## 布局变化

| 项 | 之前 | 现在 |
|---|---|---|
| 地址栏 | 顶部整条 | **移到底栏内**，与按钮同一行 |
| 底栏内容 | 后退 / 前进 / 标签数 / 菜单 | 地址栏 + 后退 / 标签数 / 菜单 |
| 前进按钮 | 有 | **删除** |
| 顶栏 | 占一整条 + 进度条 | 不再有顶栏，网页从状态栏下开始 |
| 键盘 | 顶栏输入，键盘不挡 | 底栏随输入法上移（`imePadding`） |

## 磨砂质感

底栏是「竖向渐变 + 顶部 1px 发丝线 + 半透明底」的磨砂处理：
0% → 72% 不透明，45% → 90%，底部完全不透明，配合系统模糊把网页颜色透上来一点。

**注意**：这里没有用 miuix 玻璃的折射 —— 底栏下面是 `AndroidView` 装的 WebView，
不在 Compose 的绘制层里，`layerBackdrop` 采不到网页内容。要做到真正的「网页模糊透过底栏」，
只能走 Luna 的 PixelCopy 快照路线，属于独立任务（见下）。

## 其它

- 横向滑动切标签保留
- 标签数按钮改成固定 44dp，不再均分剩余宽度
- WebView 加了 `statusBarsPadding()`，页面文字不再压到状态栏图标下

# 0.74.3-beta

**文字颜色改为跟随壁纸明暗（不再跟随系统深浅色）。**

## 怎么判断

- 壁纸解码后按 **12×20 网格采样**，算 sRGB 相对亮度（`0.2126R + 0.7152G + 0.0722B`）
- 平均亮度 > **0.55** 判为「亮壁纸」→ 深字 `#141414`、卡片白色磨砂底（62%）
- 否则判为「暗壁纸」→ 白字、卡片黑色磨砂底（40%）
- 默认光斑（不设壁纸）直接按系统深浅色判断，省一次计算

## 连带调整

| 项 | 亮壁纸 | 暗壁纸 |
|---|---|---|
| 压暗层 | 18% / 6% / 10% / 26%（尽量留住照片） | 46% / 22% / 30% / 50% |
| 区块标题阴影 | 白晕 65% | 黑晕 35% |
| 分隔线 | `#141414` 10% | 白 10% |

阈值是常量 `BRIGHT_THRESHOLD = 0.55f`，觉得切换得太早/太晚改这一处即可。

# 0.74.2-beta

**去掉首页重复搜索框；修浅色壁纸下的可读性。**

## 改动

| 项 | 之前 | 现在 |
|---|---|---|
| 首页搜索 | 地址栏 + 首页各有一个搜索框，重复 | **删掉首页的搜索框**，只保留地址栏一处入口 |
| 卡片文字 | 白字直接压在折射上，浅色壁纸下发灰 | 卡片内加一层磨砂打底（浅色 55% 白 / 深色 42% 黑），文字随之**浅底深字、深底白字** |
| 区块标题 | 纯白字，浅壁纸上会糊 | 白字 + 1px 偏移、3px 模糊的阴影 |
| 整体压暗 | 顶部 38% → 底部 42% | 顶部 46% → 底部 50%，中间保留亮部 |

## 说明

- 磨砂打底画在玻璃之上、内容之下：既保住壁纸的折射，又保证字落在可读的底上
- 删掉首页搜索后，`HomeScreen` 不再需要 `searchEngine` 参数，调用点一并清理

# 0.74.1-beta

**首页壁纸三选一（默认 / Bing 每日 / 自定义），AI 区块先占位。**

## 壁纸来源

设置 → 主题卡片里改成单选，三选一：

| 来源 | 说明 |
|---|---|
| 默认（主题光斑） | 跟随深浅色，不联网 |
| **Bing 每日壁纸** | 请求 `HPImageArchive` 拿当日图，下载 1080×1920 落盘缓存；**同一天只用缓存**，跨天才重新拉；网络失败自动回退到旧图 |
| 自定义图片 | 系统文件选择器 + 持久化授权，最长边降采样到 1600 |

只在下拉/打开首页时按来源解码一次，不做定时轮询。

## AI 区块占位

首页新增「AI 助手」「AI 产物」两块，样式与其它区块一致（玻璃卡 + 行），
内容暂时是灰字占位（`暂无会话 / 暂无产物`）。**布局已经定好，功能接入时只换内容**，
不需要再动排版，也不会出现"后加区块把间距顶乱"的问题。

## 说明

- Bing 每日壁纸首次切换需要联网，失败会退回默认光斑（不白屏）
- 缓存文件在应用私有目录：`files/bing_wallpaper.jpg` + `files/bing_wallpaper_day`

# 0.74.0-beta

**首页重做：壁纸 + 玻璃卡（Luna 形态）。**

## 新首页

| 区块 | 数据来源 | 动作 |
|---|---|---|
| 搜索药丸 | 地址栏同款解析 | 回车即开新标签 |
| 隐私报告 | `adBlock.blocked` 累计拦截数 | 点进隐私报告 |
| 最常访问 | 历史最近 40 条、按域名去重取 4 条 | 点进历史 |
| 书签 | 书签库前 4 条（设置里可关） | 点进书签 |

- 壁纸铺满整屏，上下各一层压暗渐变，保证白字可读
- 玻璃走 miuix-glass：先把「壁纸 + 压暗」录进 backdrop，卡片采样的是**被折射的壁纸**
- 没设壁纸时用主题色光斑（原来的默认底，提亮了一档）

## 自定义壁纸

设置 → 主题卡片里新增「首页壁纸」：用系统文件选择器（`OpenDocument` + 持久化授权）选图，
选中后写进 `SettingsRepository.wallpaperUri`，首页按屏幕宽度降采样解码（最长边 ≤1600）后铺满。
另有「恢复默认壁纸」一键清除。

## 还没做（下一轮）

- 首页底部三个悬浮键（Luna 的「标签数 / 菜单 / 书签」）
- 区块入场动画与滚动视差
- 「AI 助手 / AI 产物」两个区块（本工程对应功能未定，先不硬塞）

# 0.73.5-beta

**顶栏下沿加渐变淡出，修内容穿过玻璃时被「拦腰切断」的接缝。**

## 改了什么

- `AllegroTopBar` 在玻璃之上叠一条 28dp 的 `surface → 透明` 竖直渐变，只在有 `backdrop` 时绘制
- 两个可调常量集中在文件顶部：`TopBarFadeHeight`（28dp）、`TopBarFadeAlpha`（0.55）
- 与上游 `GlassTopAppBar` 的 `bandBrush` 同义：让滚过栏底的内容淡出，而不是硬切一条边

## 说明

渐变画在栏的下沿**之外**（不占布局高度），因此不影响首屏位置，也不影响内容起点。

# 0.73.4-beta

**修「二级页玻璃没效果」：内容没从栏下滚过，玻璃只能采到纯底色。**

## 根因

`ScreenScaffold` 把 `padding(top = TopBar)` 加在**滚动容器外面**：

```kotlin
content(Modifier.fillMaxSize().statusBarsPadding().padding(top = TopBar))
```

于是 LazyColumn 的**视口**从栏下方开始，滚动内容在视口边界被裁掉 —— 栏底下永远只有纯底色。
玻璃采到纯底色 = 只显示一层淡色，看起来就是「没效果」。设置页能用，是因为它的 `padding`
写在 `verticalScroll` **里面**，内容本来就会滚到栏下面。

## 改法

`ScreenScaffold` 新增开关 `contentUnderBar`：

- `false`（默认）：保持旧行为，内容在栏下开始
- `true`：内容不再预留栏高，改由页面在**滚动内容内部**加顶部间距
  - LazyColumn 页：`contentPadding = PaddingValues(top = Dimens.TopBar)`
  - Column + verticalScroll 页：`.verticalScroll(...).padding(top = Dimens.TopBar)`

静止时首屏位置不变，滚动时内容会从玻璃下面穿过。

## 覆盖范围

13 个二级页全部改完：书签/下载/历史/离线页/用户脚本/隐私报告（LazyColumn）+
许可/NavPilot/站点规则/站点设置/标签组/WebDAV/着色器烟测（verticalScroll）。

# 0.73.3-beta

**玻璃铺开到全部二级页：改一处 `ScreenScaffold`，13 个页面同时生效。**

## 改了什么

| 项 | 之前 | 现在 |
|---|---|---|
| 二级页顶栏 | `ScreenScaffold` 里手写的 Row + 标题 | `AllegroTopBar(backdrop = …)`，玻璃 + 整栏居中标题 |
| 页面内容层 | 只铺底色 | `layerBackdrop(backdrop).background(底色)`，底色被录进玻璃层 |
| 受影响页面 | — | 书签/历史/下载/站点规则/WebDAV/离线页/标签组/用户脚本/许可/隐私报告/NavPilot 等 13 处 |

## 顺带修掉

- `ScreenScaffold` 里同时 import 了 Kyant 与 Miuix 两套 `rememberLayerBackdrop`，
  编译期重载歧义（0.73.2 之前未触发，是因为该文件还没调用它）
- 二级页标题此前同样偏右半个按钮宽（与设置页同一个 `weight(1f)` 原因），已统一

## 回退

- 单页回退：`ScreenScaffold(floating = false)`（走旧 `SmallTopAppBar`）
- 全局回退：`AllegroTopBar(backdrop = null)`

## 待办：浏览器地址栏

浏览器页顶栏是地址栏（TextField + 按钮），底下是 `AndroidView` 里的 WebView。
**WebView 不在 Compose 的绘制层里，`layerBackdrop` 录不到它** —— 玻璃只会采到 Compose 底色。
要在这里做玻璃，得走 Luna 的路：用 `PixelCopy` 定时抓 WebView 快照当 backdrop，
成本与节流策略需要单独评估，不放进本版。

# 0.73.2-beta

**修 0.73.1 反馈：玻璃渲染成灰板、标题被挤偏、玻璃和发丝线叠成双线。**

## 根因

| 现象 | 根因 |
|---|---|
| 深浅色都变成一块灰板，底下文字不透 | `Modifier` 顺序写反：`background()` 在 `layerBackdrop()` **外层**，背景没被录进层里，玻璃采样到的是透明 → 着色器按空 alpha 输出灰底 |
| 「设置」偏右半个按钮宽 | 标题在 `Row` 里用 `weight(1f)`，可用宽度从返回钮之后算起，文本居中只居中在剩余区域 |
| 玻璃下沿有两条线 | 发丝线画在玻璃内部，和玻璃自带的边缘受光重叠 |

## 改了什么

- `layerBackdrop` 提到 `background` 之前（与上游 demo 一致）
- 标题改为「铺满整栏 + 居中」，左右各留 `CircleButton + PagePadding` 避让按钮
- 有玻璃时不再画发丝线

# 0.73.1-beta

**内嵌 Miuix 玻璃内核（miuix-glass），设置页顶栏先做一次落地验证。**

## 改了什么

| 项 | 之前 | 现在 |
|---|---|---|
| 玻璃内核 | 无（`backdrop` 库只有模糊+着色） | **内嵌 miuix-glass + miuix-material + miuix-blur**，38 个文件 |
| `AllegroTopBar` | 透明 + 发丝线 | 新增 `backdrop` 参数：非空时走 `Modifier.glass`（AGSL 折射/受光），空时行为不变 |
| 设置页 | 内容从栏下穿过 | 内容层加 `layerBackdrop`，顶栏采样该层 |

## 说明

- 玻璃代码取自 `compose-miuix-ui/miuix` main（Compose 1.12.2 / Kotlin 2.4.21，与本工程一致），
  详见 `docs/GLASS_VENDOR.md`
- 上游 `GlassTopAppBar` 等组件依赖未发布的 miuix-ui 内部 API，故未内嵌；顶栏由工程自己搭
- **仅设置页启用**，浏览器页/首页仍是原方案

## 已知限制

- 本机构建环境 `adb` 不可用（PRoot 下 Illegal instruction），**未做真机截图验证**
- AGSL 每帧运行，长列表滚动性能待真机确认

## 回退

`AllegroTopBar(backdrop = null)` 即恢复发丝线方案，无需改其它代码。

# 0.73.0-beta

**S2：设置页迁移到设计系统组件（第一张"新样式"截图）。**

## 改了什么

| 项 | 之前 | 现在 |
|---|---|---|
| 外壳 | `ScreenScaffold`（`Scaffold` + `SmallTopAppBar`） | **`AllegroTopBar`**（透明 + 发丝线）+ 内容穿透 |
| 内容边距 | 固定 12dp，顶部无预留 | `statusBarsPadding + TopBar + PagePadding` 令牌 |
| 卡片 | `GroupedCard` | `AllegroCard`（24dp squircle） |
| 行 | `SettingRow`（52/60 混用） | `AllegroRow`（60dp、16sp/13sp、自带点击+长按） |
| 组间距 | 8dp | `Dimens.GroupGap` 12dp |

功能一行未变：开关、单选、诊断四行、页面缩放对话框、开源许可入口全部保留。

## 请验（重点是"观感对不对"，不是功能）

1. 设置页顶栏：**透明**，标题居中，下方一条细线
2. 内容向上滚时能滚到顶栏底下（穿透）
3. 卡片圆角 24dp、行高 60dp、主文案 16sp
4. 开关 / 单选 / 缩放对话框仍正常
5. 深浅色都看一下对比度

**如果这版观感方向不对，S3 之前改还来得及**（只动了这一个页面）。

---

# 0.72.0-beta

**S1：设计系统组件层（只建组件，未改任何页面）。**

按 `docs/DESIGN_SYSTEM.md` 方案 B（内容穿透顶栏）落地第一层。

## 新增 `ui/design/AllegroComponents.kt`

| 组件 | 规格 |
|---|---|
| `AllegroTopBar` | 56dp 高、透明背景、**底部发丝线**、左 44dp 圆钮 + 居中 20sp 标题 + 右侧 actions；内容可滚到栏下 |
| `AllegroIconButton` | 44dp 圆钮，图标 20dp，自带 `pressScale()` |
| `AllegroCard` | 24dp squircle 卡片 + 可选组标题 |
| `AllegroRow` | 60dp 行、16sp/13sp、可选前置图标 / 右侧值 / chevron；**点击与长按都由组件提供** |
| `AllegroDivider` | 1dp 发丝线，左右缩进与文案对齐 |
| `Modifier.allegroContentPadding()` | 页面内容统一内边距（顶部让出栏高 + 状态栏） |

## 令牌补充

- `TypeScale.Body = 16.sp`（`Row` 作为历史别名保留）
- `Dimens.SpacingXS/S/M/L/XL = 4/8/12/16/20`

## 为什么先只建组件

`solid`/`glass`、`AllegroSheet`、`AllegroPillButton`、`AllegroEmptyState` 还没建；
页面仍在用旧组件，**功能与 0.71.1 完全一致**（本版不改变任何界面）。

## 请验

只需确认 App 正常（无界面变化）：启动、标签面板、二级页返回。

---

# 0.71.1-beta

修 0.71.0 的回归：**长按不弹菜单** + **卡片出现诡异描边**。同一个原因。

## 原因

0.71.0 为了修正圆角，把 `Card(onClick, onLongPress, …)` 换成了 `Surface(…).clickable(onClick)`。

- `clickable` **只有单击**，长按事件被丢掉了 → 长按无反应
- 当前标签的蓝框原本画在 **内层缩略图**上；换成 Surface 后内层与外层圆角不再一致，
  于是边框在角上错位，看起来像"多了一圈奇怪的描边"（截图里那圈粉色/蓝色错位边）

## 改法

```kotlin
Surface(
    shape = shape,
    modifier = Modifier
        .pressScale()
        .then(if (active) Modifier.border(2.dp, primary, shape) else Modifier)  // 边框与外层同形状
        .combinedClickable(onClick = onSelect, onLongClick = onLongPress),      // 长按恢复
)
```

同时**删掉内层的 border** —— 边框只能有一处，否则必然错位。

## 请验

1. **长按标签能弹出浮动菜单**（本版核心）
2. 当前标签的蓝框与卡片圆角**完全贴合**，不再有多余描边
3. 卡片圆角上下一致
4. 三点菜单不透明、最近关闭不透明（0.71.0 的修复保持）

---

# 0.71.0-beta

标签面板三个问题，逐个修。

## 1. 卡片圆角未对齐

之前卡片是 `Card(...)` 包一层、缩略图又用 `Shapes.Tile` 裁一层 —— **两层圆角半径不同**，
角上就会露出白边/错位。

改为 `Surface(shape = Shapes.Tile, ...)`，卡片与缩略图**同一形状**，不再有第二层圆角。

## 2. 长按标签"硬弹出"小窗

`AnchoredMenu` 用的是 `Popup`，没有进场动画。现在补上：首次显示做 `0.92 → 1` 缩放 + 淡入，
`spring(0.9, 480)`，与菜单的落位手感一致。

## 3. 三点菜单弹出后，底部仍能看到原界面

标签面板里的两个 sheet（「标签页」溢出菜单、「最近关闭」列表）原来是**半透明玻璃**。
它们盖住的是**标签面板自己**，透出来就是"底栏文字穿帮"。

给 `MiuixSheet` 新增 `solid` 参数：为 true 时**完全不透明**、且不绘制网页快照。
标签面板内的两个 sheet 都改用 `solid = true`。

## 请验

1. 标签卡：**圆角上下一致**，当前标签的边框与卡片贴合
2. 长按标签：小窗**淡入+轻微放大**，不再硬闪
3. 点右上三点：菜单**不透明**，看不到底下的底栏文字
4. 「最近关闭」列表同样不透明
5. 网页菜单（点 ⋮）仍是半透明玻璃（那个场景要看得到网页）

---

# 0.70.1-beta

修「无法进入标签页」——2b3 引入的**绘制顺序**问题。

## 原因

2b3 把浏览器 UI 变成了 `NavDisplay` 的 Root entry，而 `BrowserNavHost` 是根 `Box` 里的**最后一个兄弟**，
于是它绘制在**所有东西之上**：

```
Box {                       // 根
   TabSwitcherOverlay(...)  // ← 在 NavDisplay 之前 → 被盖住
   PageToastHost(...)       // ← 同样被盖住
   BrowserNavHost(...)      // ← 最后绘制，整屏覆盖
}
```

点标签按钮其实**状态变了**，但面板被 `NavDisplay` 盖在下面，所以"进不去"。

## 改法

把 `TabSwitcherOverlay` 与 `PageToastHost` 移到 `BrowserNavHost` **之后**，绘制顺序回到正确层级：

```
Box {
   BrowserNavHost(...)         // 浏览器 UI + 二级页
   TabSwitcherOverlay(...)     // 面板在最上层
   PageToastHost(...)          // 提示在最上层
}
```

## 请验

1. **点标签数按钮能打开标签面板**（本版的核心）
2. 面板内：卡片、排序、最近关闭、关闭/新建都正常
3. 页内提示（如"已经是第一页"）能显示
4. 二级页返回、冷启动、网页滚动正常

---

# 0.70.0-beta

**A/2b3：浏览器 UI 成为 `NavDisplay` 的 Root entry —— A 方案完成。**

## 结构性改动

| 之前 | 现在 |
|---|---|
| `Scaffold(...)` 与 `NavDisplay` 是兄弟，各自渲染 | `Scaffold` 整体提取为局部 `BrowserRootView()`，作为 `NavDisplay` 的 **Root entry** |
| `NavDisplay` 仅在栈深 > 1 时挂载，栈深 ≤ 1 时不渲染 | **始终挂载**：Root entry 渲染浏览器 UI，二级页 push 进来 |
| 浏览器 ↔ 二级页：挂载即出现（无转场） | 由库提供转场 |

具体做法（避免 500 行缩进出错）：
- 用**括号配对**取到完整的 `Scaffold( ... ) { ... }` 表达式（含 trailing lambda）
- 整体包进局部 `@Composable fun BrowserRootView()`（捕获原有状态，逻辑一行未改）
- `BrowserNavHost(rootContent = { BrowserRootView() })`

## 请优先验这些（这是全项目结构改动最大的一版）

1. **冷启动**：首页正常、地址栏可用
2. **进入网页 → 滚动 → 下拉刷新**
3. 菜单 → 二级页：**有转场**；返回回网页
4. 设置 → 开源许可 → 返回：回设置
5. 标签面板开合、标签切换
6. 大屏/折叠屏：侧栏 padding 是否正常
7. 输入地址时键盘弹出，页面是否被正确顶起（`imePadding`）
8. 转场期间快速连点：不穿透

**任一条异常请立刻回滚到 0.69.0**（分支 `refactor/navdisplay-rewrite` 上 0.69.0 的提交是 `08ea43b`）。

---

# 0.69.0-beta

**A/2b2：`screen` 删除，导航栈成为唯一事实源。**

## 为什么这一步是关键

前两次回归（0.68.0 启动闪退、0.68.2 顶栏透明占位）都是同一个病根：
**存在两个可独立写入的状态**（`screen` 与 `navStack`），只要有一条路径漏同步就出错。

本版把 `screen` 整个删除：

| 之前 | 现在 |
|---|---|
| `var screen by remember { … }` + `screenHistory` + 镜像 `LaunchedEffect` | **`val screen = navStack.currentSecondary() ?: BROWSER`**（纯派生） |
| 所有跳转写 `screen = X` | 统一 `pushSecondary(X)`；回浏览器 `backToBrowser()` |
| 返回靠 `backOnce()` 维护 history | `backOnce()` = `navStack.popSecondary()` |
| `NavDisplay.onBack` 需手动同步 `screen` | 栈变了，`screen` 自动跟着变 |

代码上现在只有**一个可写入口**：`navStack`。

## 删除的代码

- `screenHistory`（38 行相关逻辑）
- 镜像用的 `LaunchedEffect(screen)`
- `NavDisplay.onBack` 里的手动 `screen = …`
- 旧的 `navigate()`（语义已被 `pushSecondary` 覆盖）

## 请验

1. 冷启动正常
2. 菜单进任意二级页 → 返回：回网页
3. 设置 → 开源许可 → 返回：回设置
4. 设置 → 站点规则 → 编辑 → 返回：回站点规则
5. 从二级页返回首页：**顶栏正常**（0.68.2 的修复保持）
6. 标签面板 / 菜单 / 网页滚动正常

---

# 0.68.2-beta

修「回到首页时顶栏消失、上方留一条空白」。

## 原因

`NavDisplay` 的返回回调只做了 `navStack.popSecondary()`，**没有同步 `screen`**。

- `secondaryVisible = screen != BROWSER` 仍为 `true`
- `chromeAlpha` 的目标值停在 0 → 顶栏**透明但占位**
- 于是首页顶部出现一条 ~215px 的空白带（就是你截图里那块）

也就是说：**栈回去了，状态没回去**。

## 改法

`onBack` 里 pop 之后立即把 `screen` 退到栈顶（或 `BROWSER`）：

```kotlin
navStack.popSecondary()
screen = navStack.currentSecondary() ?: SecondaryScreen.BROWSER
```

## 请验

1. 进二级页 → 返回首页：**顶栏（地址栏）正常显示**，上方不再有空白带
2. 从二级页用系统返回键退出：同样正常
3. 首页/网页切换、标签面板、菜单：正常
4. 冷启动：正常

---

# 0.68.2-beta

修「回到首页时顶栏消失、顶部留一条空白」。

## 原因（链条）

`NavDisplay.onBack` 里我只 pop 了栈，**没有同步 `screen`**：

```
pop 栈 → 栈空了 → NavDisplay 不渲染页面（首页露出来）
        → 但 screen 仍是旧二级页 → secondaryVisible = true
        → chromeAlpha 停在 0 → 顶栏"透明但占位"
```

于是首页顶部出现一条约 200px 的空白带（截图里正是这个）。

## 改法

`onBack` 里 pop 之后立刻把 `screen` 退到新的栈顶（栈空则 `BROWSER`）：

```kotlin
navStack.popSecondary()
screen = navStack.currentSecondary() ?: SecondaryScreen.BROWSER
true
```

## 一层反思

这是**双事实源的必然代价**：`screen` 与 `navStack` 都在写，只要有一条路径只更新了其中一个，就会出现这种"状态半更新"的怪象。
2b2 时会把 `screen` 彻底删掉，只保留栈——那时这类 bug 从结构上消失。

## 请验

1. 进任意二级页 → 返回 → 回首页：**顶栏正常显示**，顶部不再空白
2. 连续进出 5 次：每次都正常
3. 二级页之间跳转、返回：语义仍正确
4. 首页搜索框、最近关闭列表布局正常

---

# 0.68.1-beta

**紧急修复：0.68.0 启动即闪退。**

## 原因

```kotlin
LaunchedEffect(screen) {
    val route = SecondaryRoute(screen)   // ← 启动时 screen == BROWSER
    ...
}
```

`SecondaryRoute` 的 `init { require(screen != BROWSER) }` 直接抛 `IllegalArgumentException`
→ 首帧就崩，所以表现为"打开应用即闪退"。

**为什么编译期没暴露**：`require` 是运行时校验；参数在启动时恰好是非法值。

## 改法

1. 同步逻辑**先判断 `BROWSER`**，再构造 route（根页不再构造二级路由）
2. 移除 `SecondaryRoute` 里的 `require` —— 一个构造点拿到非法值就崩溃的代价太大，
   改为文档化约定 + 渲染侧对 `BROWSER` 走空分支

## 教训（已记入流程）

**不变量不要用 `require` 守在构造器里，除非所有调用点都在编译期可证合法。**
更稳的做法是让非法状态"无副作用"（渲染空），而不是让进程崩掉。

## 请验

1. 应用能正常启动（不再闪退）
2. 设置 → 开源许可 → 返回：回设置
3. 二级页之间跳转：有库自带转场
4. 二级页系统返回键、快速连点不穿透
5. 退出二级页回网页正常

---

# 0.68.0-beta

**A/2b1 落地：二级页容器换成 `NavDisplay`。**

## 结构性改动

| 之前 | 现在 |
|---|---|
| `AnimatedVisibility(visibleState = secondaryState)` + 内联 `when (lastScreen) { … }` | `BrowserNavHost`（`NavDisplay`）+ 局部函数 `RenderSecondary(routeScreen)` |
| 转场由我们手写 `slide + fade` | 转场、系统返回、边缘滑动、转场期输入拦截由 `miuix-nav` 接管 |
| `lastScreen` 记录上一页 | 删除；导航栈（`[Root, …]`）承载 |

实现要点：
- `when` 分支体**原样**搬进 `RenderSecondary`（用括号配对脚本定位，未改逻辑）
- 栈由 `screen` **单向、幂等**镜像（`LaunchedEffect(screen)`），不引入第二个可写事实源
- 栈深 ≤ 1 时不挂载 `NavDisplay`（Root entry 暂为空壳，浏览器 UI 仍在外面）

## 已知取舍（2b2 再补）

- **浏览器 → 二级页的进场动画**暂时没有（NavDisplay 是挂载即出现）；二级页**之间**的转场已由库提供
- Root entry 目前是空壳；2b2 把浏览器 UI（顶栏 + WebView + 底栏）搬进去后，才能做到"一个 NavDisplay 管所有页面"

## 请验

1. 设置 → 开源许可 → 返回：回设置（2a 的语义保留）
2. 二级页之间跳转：**有库自带转场**，不是硬切
3. 二级页里按系统返回键：能回上一页 / 回浏览器
4. 转场期间快速点击：不应穿透到 WebView 或地址栏
5. 其余功能与 0.67.0 一致

---

# 0.67.0-beta

A/2a：**修好二级页的返回语义**（在不换容器的前提下）。

## 你报的问题

设置 → 开源许可 → 返回，**直接回到网页**，而不是回设置。

原因：所有页面跳转都是 `screen = X` 直接覆盖，没有历史；`back` 一律 `screen = BROWSER`。

## 改法（2a：语义先行）

- 新增 `screenHistory`：**页内跳转**（Settings → Sync / SiteRules / ShaderSmoke / Licenses / NavPilot、SiteRules → Site）会记录来源
- 返回统一走 `backOnce()`：有历史就回上一页，没有才回浏览器
- **从浏览器进入二级页不记历史** —— 保持“从菜单进设置，返回回网页”的旧习惯
- 系统返回键同样走 `backOnce()`

## 与 NavDisplay 的关系

这一步**没有**引入 `NavDisplay`：它是可独立验证、可独立回滚的语义修正。
下一步 A/2b 再把容器换成 `BrowserNavHost`，那时只需搬运渲染，语义已经对了。

## 请验

1. 设置 → 开源许可 → **返回**：应回到**设置**（不再是网页）
2. 设置 → 站点规则 → 编辑站点 → 返回：回到**站点规则**
3. 从菜单进入设置 → 返回：回到**网页**（旧习惯保留）
4. 系统返回键：与顶栏返回行为一致
5. 连续两次返回：Licenses → Settings → 网页

---

# 0.66.1-beta

修试点页「清空栈」崩溃，并把库的硬约束写进决策记录。

## 崩溃原因（日志实证）

```
java.lang.IllegalArgumentException: NavDisplay back stack cannot be empty
    at NavDisplayKt.NavDisplay(NavDisplay.kt:1032)
```

`NavDisplay` **不允许空栈**。我原方案里「空栈 = 在浏览器主界面」的假设是错的。

## 这一条同时解释了你说的第二件事

「设置里的二级页返回会直接回到网页」——因为现在是 `replace` 语义，栈里始终只有一页，
返回没有“上一页”可回。改成 `push` 后：Settings → 开源许可 → 返回**回到 Settings**。

## 本版改动

- 试点页去掉「清空栈」，改为「弹回栈底（保留 Root）」
- `ADR-17` 写入 `DECISIONS.md`：导航栈结构定为 `[浏览器 Root, (二级页…)]`，Root 恒在栈底，任何代码不得 `clear()`
- 导航语义确定：进二级页 `push`；二级页之间 `push`；返回 `pop`；栈深为 1 时交给 Activity（网页后退 / 双击退出）

## 结算：A 方案的完整结构（下一步实施）

`BrowserScreen` 要改成 **NavDisplay 的 Root entry**：

| 现状 | 重写后 |
|---|---|
| 一个大 Box：顶栏 + WebView + 底栏 + 二级页浮层 | `NavDisplay(stack)` 的 Root entry = 顶栏 + WebView + 底栏 |
| 二级页用 `when(screen)` + `AnimatedVisibility` | 二级页是 push 进来的 entry，转场/返回/输入拦截由库管 |
| `screen` 变量是事实源 | `backStack` 是唯一事实源，`screen` 从栈顶派生 |
| 旧 `BackHandler(enabled = screen != BROWSER)` | 删除，返回交给 `NavDisplay.onBack` |

## 请验

1. 试点页点「弹回栈底」：不崩溃，回到 Root
2. Settings → 开源许可 → 返回：**目前仍回网页**（旧行为未改，A 方案实施后才变）
3. 其它功能与 0.66.0 一致

---

# 0.66.0-beta

NavDisplay 重写 **第 1 步：在试点页验证契约**（不动生产导航）。

## 背景

一份诊断意见指出我原方案的关键漏洞：把 `AnimatedVisibility` 与 `NavDisplay` 并存当"安全中间态"是
**假安全**——两套转场同时驱动同一批页面，旧 `BackHandler` 还会和 `NavDisplay.onBack` 抢返回。
该意见已采纳，重写改为「原子切换 + 唯一事实源」。

## 本版新增（试点页）

| 项 | 用途 |
|---|---|
| 栈深显示 | 直观看到 `backStack.size` 与栈顶，空栈时显示「等价于在浏览器主界面」 |
| replace 成详情页 | 验证二级页之间跳转**不叠栈**（对应 Settings → Sync 这类页内跳转） |
| 清空栈（空栈） | 验证 `NavDisplay` 对**空栈**不崩、不残留、不白屏 |

## 为什么先做这个

正式切换后，`BROWSER` 对应「空栈」。空栈行为如果没在试点验证过，就要等**上线后才第一次被验证**。

## 请验

1. 进入「设置 → 诊断 → 转场实验」
2. 「栈深」显示 1，栈顶为 `PilotRoot`
3. 点「清空栈」：页面变成空白（只剩外壳），**不崩溃、不残留旧页面**
4. 点「replace 成详情页」：栈深仍为 1（不叠栈），标题变详情页
5. push 后再按系统返回：栈深递减，回到空栈后停在空白

---

# 0.65.0-beta

动画专项收尾两件（C6 / C10）。Coil **未引入**，原因见文末。

## C6 页内提示（`PageToastHost`）

新增应用内提示浮层，替代系统 Toast：

- 从底部升起 + 淡入（`tween(Standard)`），2 秒后淡出
- 胶囊形状、`surface` 95%，跟随主题
- 先接两处：工具栏「已经是第一页 / 没有可前进的页面」

为什么不直接用 Toast：Android 11+ 的 Toast 是系统窗口，样式跟不了 App、位置固定、还会被输入法顶走。

## C10 历史页空态交叉淡入

在「空态 ↔ 列表」之间加 `Crossfade(Standard)`。上一次（0.60）做这个时把 `grouped` 的作用域挤坏了，
这次是**整段替换 + 括号配对检查**，编译通过。

## 为什么没装 Coil

原计划 0.65 引入 Coil 3，核对后放弃：我们的图片全部来自 WebView 回调的 `Bitmap`
（favicon、标签预览），**没有 URL 源**；Coil 的强项（URL → 图片 + 缓存 + crossfade）在这批数据上退化为
"Bitmap → 同一张 Bitmap"，淡入还得手写。收益≈0，代价 +300KB 与一条依赖登记。

## 进度

动画专项 **24 / 26**：仅剩 C5（元素高亮框，需改 JS）与 C2（星标，缺行内收藏入口）。

## 请验

1. 在首页按「后退」：底部出现**应用内胶囊提示**（不是系统 Toast），2 秒后消失
2. 历史页清空数据：空态与列表之间有**交叉淡入**
3. 其它功能与 0.64.1 一致

---

# Allegro 版本说明（近期）

> 只保留最近一段的版本记录；更早的历史在 git tag 与 GitHub Releases 里可查（`v0.22.3-beta` … `v0.54.2-beta`）。

# 0.64.1-beta

修试点页的两个显示问题（与 `NavDisplay` 无关，是我漏了外壳）。

## 现象

- 试点页底下透出首页（搜索框、最近关闭列表）
- 顶部文字压到状态栏上

## 原因

试点页是**裸的 `NavDisplay`**，没有套 `ScreenScaffold`：
- 少了不透明底色 → 首页从底下透出来
- 少了 `statusBarsPadding` + 顶栏高度 → 文字顶到状态栏

这跟 0.44 那次"二级页透出一级页"是**同一类错误**（换掉外壳时丢了它隐式提供的底色与内边距）。

## 改法

`ScreenScaffold(title = "转场实验", onBack = onBack) { inner -> NavDisplay(modifier = inner, ...) }`
标题与返回交给外壳，`NavDisplay` 只负责内部转场。

## 请验

1. 试点页**不再透出首页**，顶部不再压状态栏
2. push 详情页有转场；系统返回 / 边缘右滑按预期
3. 退出试点回设置正常

---

# 0.64.0-beta

**推翻 0.63.1 的结论：`miuix-nav` 可用。** 之前是我用错了 API。

## 我错在哪

0.63.1 我调用的是 `NavDisplay(backStack, entryProvider = entryProvider { ... })`，
而 `entryProvider` 与那个重载在源码里都是 `internal`，于是判定"库未公开 API"。

查源码（`miuix-nav/src/commonMain/.../NavDisplay.kt`）后确认：**有三个重载，前两个是 public**：

```kotlin
@Composable
fun NavDisplay(backStack: NavBackStack, modifier, onBack, transition, effects,
               content: NavEntryBuilder.() -> Unit)   // ← 公共，DSL 形式
```

`entryProvider` 只是它内部的辅助函数，**外部不应调用**。改用 DSL 后编译通过。

## 第二个阻塞的解决

库以 **JVM 21** 编译，工程原来是 17。已装 JDK 21 并把
`sourceCompatibility / targetCompatibility / jvmTarget` 全部升到 **21**。

## 本版内容

- 新增 `NavPilotScreen`：`NavDisplay` + 两个试点路由，验证转场 / 系统返回 / 边缘手势
- 设置 → 诊断 →「转场实验（miuix-nav）」进入
- 依赖：`miuix-nav 0.9.4` 重新接入

**这是试点，不参与生产导航**；验证通过后再把二级页整体迁过去。

## 请验

1. 设置 → 诊断 → 转场实验：能进入
2. 点「push 一个详情页」：**有转场动画**（不是硬切）
3. 详情页按系统返回键：能回到试点首页
4. 从屏幕左缘右滑：观察是否跟手返回
5. 退出试点后，App 其余功能与 0.63.1 一致

---

# 0.63.1-beta

**miuix-nav 迁移试点：失败，已回滚。** 这版只回滚，功能与 0.63.0 一致。

## 试了什么

写了一个独立试点页（`NavPilotScreen`，两个假路由），用 `NavDisplay + NavController`
验证转场与返回，然后编译。

## 两个否决性阻塞

1. **API 是 internal**
   ```
   Cannot access 'fun entryProvider(...)': it is internal in file
   Cannot access 'fun NavDisplay(backStack, entryProvider, ...)': it is internal in file
   ```
   javap 里看着是 `public`，但 Kotlin 侧标了 `internal` —— **库方尚未公开对外 API**。
   能用的只有 `NavController` / `NavKey` 这类数据层，`NavDisplay` 这个渲染入口拿不到。

2. **JVM target 不兼容**
   ```
   Cannot inline bytecode built with JVM target 21 into bytecode built with JVM target 17
   ```
   该库用 **JVM 21** 编译，本工程是 **JVM 17**。

## 结论

`miuix-nav 0.9.4` 目前**不可用**：要么等它公开 API，要么我们升到 JDK 21 + jvmTarget 21
（仍解决不了 internal 问题，所以升级也没有意义）。

已回滚：删除试点页、移除依赖与路由入口。

## 保留的成果

- `miuix-squircle`（0.62 已生效，继续保留）
- `AllegroIcons` 单一图标入口（0.63 已生效）

## 请验

本版应与 0.63.0 **完全一致**（无功能变更）。

---

# 0.63.0-beta

图标体系收敛：**全站唯一图标入口 `AllegroIcons`**。

## 做了什么

19 个文件里的 `MiuixIcons.X` 全部改为 `AllegroIcons.X`，图标实现集中在
`ui/theme/AllegroIcons.kt` 一处，并定义三个尺寸档位：

| 档位 | 尺寸 | 用途 |
|---|---|---|
| `Chrome` | 20dp | 工具栏、圆形按钮 |
| `Row` | 24dp | 列表行、菜单行 |
| `Large` | 32dp | 空态、强调入口 |

## 为什么这样做，而不是直接换图标库

我上一版说要换 **Tabler Icons**，但这版我**没有引**：

1. 我无法在线核实 Tabler 的 Compose 构件坐标与维护状态（搜索返回的都是无关结果）
2. 更关键的是：**在不做真机目检的前提下批量换 19 个文件的图标，风险远大于收益**——这正是本会话连续出回归的模式

所以先做**结构收敛**：所有调用点统一到一处。将来要换 Tabler（或任何图标集），
只需改 `AllegroIcons.kt` 的实现，**调用点零改动**。这才是"统一"的实际含义。

## 请验

1. 全站图标外观应与 0.62.0 **完全一致**（本版只改引用路径，未换图标资源）
2. 工具栏、菜单、列表、设置页均正常显示
3. 若有某一处图标**变空/不显示**，说明该图标没有登记进 `AllegroIcons`——把页面名发我，我补一条

---

# 0.62.0-beta

外观统一第一刀：**超椭圆圆角**（用 `miuix-squircle`，不再手写圆角曲线）。

## 改动

| 项 | 之前 | 现在 |
|---|---|---|
| 圆角形状 | `RoundedCornerShape(24/20/28dp)`（标准圆弧） | **超椭圆（squircle）**：由 `LocalSquircleEnabled` 全局开启，Miuix 的 `Card` / `Surface` / `Sheet` 自动生效 |
| 行高 | 52dp（SheetRow）与 60dp（SettingRow）并存 | 统一 **60dp**（`Dimens.RowHeight`） |

超椭圆和普通圆角的差别在**拐角的曲率过渡**：普通圆弧在切点处曲率突变，看起来"方一点"；
squircle 的曲率连续，观感更接近 Luna / iOS。这是 4dp 级别的差别，但整屏一起看很明显。

## 实现方式

```kotlin
CompositionLocalProvider(LocalSquircleEnabled provides true) { BrowserScreen(...) }
```

一个组合局部量，全 App 生效；不需要在每个 `Modifier.clip()` 处改形状。

## 请验

1. 设置页卡片、菜单面板、标签卡：**拐角是否更"饱满"**（不是标准圆弧）
2. 菜单/长按面板：行高变高一点（52 → 60），点击区域更大
3. 全局无视觉错位（超椭圆可能导致 1px 级边缘差异，若某处圆角看起来"缺角"请告我具体页面）

---

# 0.62.0-beta

外观统一第一步：**全局超椭圆圆角** + 行高收敛。

## 1. 超椭圆（squircle）

引入 `miuix-squircle`，在 `MainActivity` 的根组合处：

```kotlin
CompositionLocalProvider(LocalSquircleEnabled provides true) { ... }
```

这一个局部量让 **Miuix 的 Card / Surface / Sheet / Dialog 全部改用超椭圆圆角** ——
比我们之前逐个 `RoundedCornerShape(24.dp)` 更接近 Luna 的形状手感（直角过渡更"整"）。

## 2. 行高收敛

`SheetRow` 的 52dp → **60dp**（`Dimens.RowHeight`），与设置页 `SettingRow` 一致。
此前全项目并存 52 / 60 / 64 三套行高，是"规范不统一"的直接来源之一。

## 3. 说明

- 我们自己用 `Shapes.Card/Tile/Panel` 裁切的容器（如 `GroupedCard`、标签卡）**不会自动变超椭圆**，
  下一版再逐处换成 Miuix `Surface(shape=…)` 或 `SquircleBackground`，避免一次改动过大。
- 图标集统一（Tabler）尚未做：需要 20+ 文件的映射替换，单独一版。

## 请验

1. 设置页卡片、菜单面板、对话框的圆角：**应比之前更"方中带圆"**（超椭圆特征）
2. 菜单/列表面板行高比之前略高，文字更透气
3. 其余功能与 0.61.0 一致

---

# 0.61.0-beta

**验证性版本**：接入 `miuix-nav` 依赖，不改任何界面。目的是先确认"能不能用"，再谈"怎么用"。

## 验证结论（三条都过）

| 项 | 结果 |
|---|---|
| 依赖可解析 | ✅ `top.yukonga.miuix.kmp:miuix-nav:0.9.4` |
| 与现有 Compose 冲突 | ✅ 无。它依赖 **JetBrains Compose**（`org.jetbrains.compose.foundation`），与本工程用的 `org.jetbrains.compose` 插件同族；`navigationevent` 统一到 1.1.2 |
| 编译 | ✅ `compileDebugKotlin` 通过（依赖已在 classpath，未调用） |

## 它到底提供什么（读 AAR 得到）

| 包 | 内容 |
|---|---|
| `nav.core` | `NavController`、`NavBackStack`、`NavDisplay`、`LocalNavTransitionScope` |
| `nav.gesture` | **`NavSwipeDismiss`**（边缘滑动返回）、**`NavPredictiveBackDriver`**（预测性返回驱动）、`NavSwipeArbitrator`（手势仲裁） |
| `nav.transition` | 页面转场（与 miuix 动效令牌一致） |

## 这意味着什么

它不是"零散小组件"，而是**自成一套的导航容器**：`NavController + NavDisplay`。
接入方式只有一种：**把我们现在手写的 `screen` 状态机换成 `NavDisplay`**，才能同时拿到
转场、滑动返回、预测性返回、转场期输入拦截（`blockInput`）。

本版只装了依赖，**没有替换任何页面**，所以功能与 0.60.0 完全一致。

## 请验

1. App 能正常启动、各页面可用（应当与 0.60.0 无差别）
2. 设置 → 开源许可：`miuix` 条目仍在（依赖清单未变）
3. 若启动异常，说明依赖引入影响了运行时——请把 diag.log 发我

---

# 0.60.0-beta

头部收敛 + 动画专项收尾（能做的都做了）。

## 1. 标签面板头部收敛（解决"设计规范不统一"）

之前头部是「标题 + 最近关闭胶囊 + 排序胶囊 + 圆钮」四个元素挤在一行，窄屏还会截断成「按打…」。

现在：**标题 + 一个圆形溢出按钮**，菜单里两项：

| 菜单项 | 行为 |
|---|---|
| 最近关闭的标签页 | 打开列表面板 |
| 排列方式 | 显示当前档位（按打开时间 / 按标题 / 按网站），点击循环 |

与设置页、主菜单的"少量控件 + 圆钮"规范一致。

## 2. 动画专项新增

| # | 项 | 说明 |
|---|---|---|
| **低端机降级** | 并入 `Motion.reduceMotion`：`isLowRamDevice` 时位移类动效压到 Instant |
| **C10 空态交叉淡入** | 书签页在「空态 ↔ 列表」之间 `Crossfade(Standard)` |

## 3. 仍未做的 4 项（不是遗漏，是缺前置）

| # | 卡在哪 |
|---|---|
| C2 星标弹动 | 「收藏」只有菜单项，没有可动画的行内入口 |
| C5 元素选择器高亮 | 高亮框由 JS 绘制，需改 JS 注入脚本 |
| C6 页内提示 | 需要新建 Snackbar 宿主（下版做） |
| C8 搜索建议逐项 | 建议列表功能尚未实现 |

历史页的空态交叉淡入**撤回了**：那次插入把 `grouped` 的作用域挤坏，编译不通过。
按 ADR-16，这类改动下次整段重写而不是插字符串。

## 请验

1. 标签面板头部：**标题 + 一个圆点按钮**，不再有胶囊
2. 点圆钮：出现「最近关闭的标签页 / 排列方式（当前：按打开时间）」
3. 点「排列方式」：档位循环切换，头部菜单显示当前档
4. 书签页在「有数据 ↔ 空」之间切换时有淡入淡出
5. 其余与 0.59.0 一致

---

# 0.59.0-beta

日志导出改成**三条独立路径**（你之前遇到过"日志导不出来"）。

## 问题

原来只有一条路：`ACTION_SEND` + `FileProvider` 拉起系统分享面板。
很多精简 ROM 会裁掉文件分享目标，一点就没反应——这是"无法导出"的常见原因。

## 现在（设置 → 诊断）

| 行 | 行为 |
|---|---|
| **分享日志文件** | 系统分享面板；**调不起时自动退化为复制到剪贴板**并提示 |
| **复制日志到剪贴板** | 不依赖分享面板，最可靠 |
| **保存到「下载」目录** | 生成 `allegro-diag-时间戳.log`（走 MediaStore，Android 10+ 免存储权限） |
| **清空日志** | 导出后清理 |

分享时补了 `clipData`（部分接收方只认 ClipData 才拿到读权限）。

## 请验

1. 设置 → 诊断：看到四行
2. 点「保存到下载」→ 提示已保存 → 用文件管理器能在「下载」里找到 `allegro-diag-*.log`
3. 点「复制日志」→ 粘贴到任意输入框，内容应以 `MM-dd HH:mm:ss.SSS [事件]` 开头
4. 点「清空日志」后再导出 → 提示"暂无日志"

---

# 0.58.0-beta

还债版：**把说错的地方改对，把踩过的坑写死**。无新功能，界面仅「开源许可」页分组变化。

## 1. 合规页纠错（事实错误）

`ThirdPartyRegistry` 原来用 `vendored: Boolean`，把「读过它的代码」和「复制了它的代码」混为一谈。
0.54 删掉两个 vendored 文件后，页面仍写着"直接复用了 UI Kit 的源码"——**与事实不符**。

改为三态 `EntryStatus`：

| 状态 | 含义 |
|---|---|
| `VENDORED` | 复制了源码（合规上最需要显式声明） |
| `REFERENCE` | 参考思路/设计，未复制代码 |
| `DEPENDENCY` | 依赖库 |

许可页相应分成 **复用源码 / 参考致谢 / 依赖库** 三组。当前无 `VENDORED` 条目，UI Kit 与 KernelSU 归入 `REFERENCE`。

## 2. 文档同步（此前全是过期数字）

| 位置 | 之前 | 现在 |
|---|---|---|
| README | minSdk 26 / Android 8.0+ | **minSdk 33 / Android 13+** |
| README | 67 条单测 | **107 个用例** |
| README | release 1.9 MB | **3.6 MB** |

## 3. DECISIONS 新增 5 条（并作废旧规则）

- **ADR-12** 覆盖层不得隐藏 WebView —— **作废 ADR-9**（那条正是玻璃/背景动画连坏三个版本的根源）
- **ADR-13** 动画值不得在组合期读取
- **ADR-14** 浮层组件必须"真机三验"（能打开 / 能输入 / 能关闭），且不得放进 `verticalScroll` 或 `weight` 容器
- **ADR-15** 改性能代码不得顺手删除守卫
- **ADR-16** 同一文件连续修补 >2 次，整段重写

## 4. 清理

删除已空的 `ui/components/vendor/` 目录。

## 请验

1. 设置 → 关于 → 开源许可：**三组**（复用源码 / 参考致谢 / 依赖库），"复用源码"下没有条目
2. 其余功能与 0.57.2 一致（本版未改业务逻辑）

---

# 0.57.2-beta

修「点最近关闭没有反应」——**0.57.1 里那个面板被我误删了**。

## 原因

0.57.1 把 `MiuixSheet` 从 `TabGrid` 的 Column 里移出来时，删除区间取错了尾部，
把**整个「最近关闭」面板一起删掉了**，只留下 `showRecent = true` 这个状态和一个按钮。
所以点胶囊后什么都没发生（0.57.0 里能看到列表，是因为那时面板还在）。

## 改法

把面板重新插到外层 `Box`（`BoxWithConstraints` 闭合之前），并补：

- 过滤掉 `about:blank` 这类噪音条目，最多取 5 条
- 恢复时写一行 `[restore-closed] <url>` 日志，便于下次定位

## 请验

1. 关掉 1–2 个真实网页 → 打开标签面板 → 点「最近关闭」：**应弹出列表**
2. 点其中一条：面板收起，**新标签打开该网页**
3. 列表里不应再出现 `about:blank`
4. 卡片仍正常显示（0.57.1 的修复保留）

---

# 0.57.1-beta

## 修「标签页整片消失」

**根因**：我把「最近关闭」的 `MiuixSheet` 放进了 `TabGrid` 的 `Column` 里。
`MiuixSheet` 根节点是 `fillMaxSize()` 的全屏容器，作为 Column 子项会抢走全部高度，
把带 `weight(1f)` 的网格压成 **0 高** —— 于是表头和底栏都在、**卡片全不见**。

**改法**：把它移到外层 `Box`（网格的兄弟节点），面板不再参与网格布局。

## 顺带

- 头部三个控件统一：两个胶囊 + **圆形关闭按钮**（原来是裸 `IconButton`，尺寸和基线不齐）
- 去掉卡片上的 `Modifier.animateItem()`（它给每张卡加独立动画层，与本卡自己的 `graphicsLayer` 叠加，属不必要的风险）
- 打开面板时 `scrollToItem(0)`，避免复用上次滚动位置

## 请验

1. 打开标签面板：**卡片正常显示**（不再是空白 + 模糊首页）
2. 头部：`标签（3）` + 「最近关闭」胶囊 + 排序胶囊 + 圆形关闭按钮，基线齐平
3. 点「最近关闭」：底部弹出列表，点一条在新标签打开
4. 关掉面板再打开：网格从顶部开始，不会停在中间

---

# 0.57.0-beta

标签页第二版：**最近关闭** + 复制链接反馈（动画 C3）。

## 新增

| 项 | 说明 |
|---|---|
| **最近关闭** | 标签面板头部新增「最近关闭」胶囊，点开列出最近 5 个关闭的标签（标题 + 域名），点一条即在新标签打开 |
| **C3 复制反馈** | 长按标签菜单里点「复制链接」→ 该行图标变 **✓**、文案变「已复制」，600ms 后复原；**菜单不再自动关闭**（方便连续复制） |

数据来自现有 `closed_tabs` 表（`controller.recentClosed(5)`），打开面板时读取一次。

## 说明

原计划里的「长按菜单改浮动面板」**没有做**：当前长按菜单已经是锚定在卡片上的 `AnchoredMenu`（0.53 已落地），
再改一轮只是形态微调，收益低于风险。这一版的预算放在了更有用的「最近关闭」上。

## 请验

1. 标签面板头部：出现「最近关闭」胶囊
2. 关掉 2 个标签 → 点该胶囊：能看到这两条，点一条即在新标签打开
3. 长按某个标签 → 点「复制链接」：图标变 ✓、文案变「已复制」，菜单**不关闭**，600ms 后复原
4. 排序、拖拽、开合动画仍正常

---

# 0.56.0-beta

标签页收尾（方案 A：非「按打开时间」时禁用拖拽重排）。

## 新增

| 项 | 说明 |
|---|---|
| **标签排序** | 头部新增胶囊按钮，点击循环 **按打开时间 → 按标题 → 按网站** |
| **排序与拖拽互斥** | 只有「按打开时间」时允许长按拖动重排；其余两档拖拽被禁用（`pointerInput` 直接 return），避免"拖完立刻被排序打回原位" |
| **标签卡按压反馈** | 补上 `pressScale()`（0.96 缩放 + 0.9 透明），与其它卡片一致 |

排序**只影响展示顺序**，不改 `state.tabs` 底层顺序，也不动 WebView 池索引——所以切换排序不会重载页面。

## 关于「大屏 TabsRail 性能治理」

本版**没有改**：实际读代码后确认 `TabsRail.kt` 里**没有任何动画或 `progress` 读取**，
是一张普通的 `LazyColumn`，不存在标签面板那种"每帧重组"的问题。原计划里的这一项属于误判，已撤销。

## 请验

1. 标签面板头部右侧出现胶囊：显示「按打开时间」
2. 点一下变「按标题」，卡片按标题字母序排列；再点变「按网站」
3. 在「按标题」/「按网站」下**长按卡片不会拖动**
4. 切回「按打开时间」：可正常长按拖拽
5. 按压缩放：手指按住卡片有轻微内缩

---

# 0.55.1-beta

修你反馈的两条。

## 1. 二级页「有概率硬切」→ 背景被瞬间摘掉

`overlayActive` 里含 `screen != BROWSER`，所以**打开二级页那一刻 WebView 被设成 `GONE`**，
背景瞬间消失——A1/A2 的缩放与压暗根本没机会被看见，观感就是"有时候硬切"。
（"有时候"是因为点得快时你看到的是页面入场动画，点得慢时看到的是背景消失。）

已改为：二级页**不隐藏 WebView**（二级页自身不透明，遮得住）。现在应该稳定看到
"背景后缩 6% + 压暗 8%" → 页面滑入 → 返回反向。

## 2. 「减少动画」不再依赖开发者选项

新增应用内开关：**设置 → 首页设置 → 减少动画**（说明：关闭位移类动效，只保留淡入淡出）。
判定逻辑：**应用内开关 OR 系统 `ANIMATOR_DURATION_SCALE == 0`**，
所以既不用进开发者选项，也能跟随系统无障碍设置。

## 请验

1. 首页 → 点菜单进设置：背后网页**明显后缩并变暗**，不再硬切
2. 连续快速进出 5 次：每次都有缩放过渡（不应偶发瞬切）
3. 设置 → 首页设置 → 打开「减少动画」→ 再开菜单/进二级页：**变瞬时**（只淡入）
4. 关闭该开关后动画恢复

---

# 0.55.0-beta

动画专项一次推进两批（原计划 0.59 / 0.60 / 0.61）。**本轮完成 10 项，另 7 项因依赖 WebView/JS 或需要新组件，明确留到下一轮。**

## 本轮完成（10）

| # | 项 | 实现 |
|---|---|---|
| **B3** | 下载进度插值 | `animateFloatAsState(tween(Instant))`，进度不再跳变 |
| **B9** | 隐私报告数字滚动 | `animateIntAsState(tween(Standard))` |
| **B6** | 标签拖拽让位 | 标签卡加 `Modifier.animateItem()`，重排/关闭时其余卡片平滑补位 |
| **A1** | 二级页进入 | 背景网页 `1 → 0.94` 缩放（`spring(0.9, 320)`） |
| **A2** | 二级页返回 | 同一过渡反向回弹 |
| **A1/A2 压暗** | 背景 8% 随进度压暗，`drawBehind` 内读进度（不额外重组） |
| **Reduce Motion** | 读 `ANIMATOR_DURATION_SCALE`；为 0 时面板进场与标签面板进度压到 `tween(0)` |
| B2 | 列表新增 | 由 `animateItem` 的 fadeIn 覆盖，已生效（书签/历史） |
| C1 | 按压反馈 | 0.47 已做，本轮回归验证 |
| C4 | 下拉刷新 | 已有，回归验证 |

## 本轮**未做**（7 项 + 1 项降级）

| # | 项 | 为什么留 |
|---|---|---|
| C2 | 收藏星标弹动 | 需要先决定「收藏」入口放哪（目前只有菜单项） |
| C3 | 复制链接 ✓ | 需要菜单项内联状态，等长按菜单改浮动面板时一起做 |
| C5 | 元素选择器高亮 | 高亮框由 JS 绘制，需改 JS 侧 |
| C6 | 页内提示 | 需要新建 Snackbar 宿主组件，单独一版 |
| C7 | 桌面版切换值 | 现在值是文本，交叉淡入价值低 |
| C8 | 搜索建议逐项 | 当前建议列表未做逐项动画，需重构列表 |
| C10 | 空态切换 | 需要 `Crossfade` 包裹各列表空态 |
| 横切 | 低端机降级 | 只在标签面板有 `simplify`，扩展需逐页评估 |

## 请验

1. 下载页：进度条**平滑推进**，不再一格一格跳
2. 隐私报告：数字**滚动**而不是瞬间变化
3. 标签面板拖拽重排 / 关闭：其余卡片**平滑补位**
4. 打开设置等二级页：背后网页**轻微后缩并变暗**，返回时回弹
5. 开发者选项把「动画时长缩放」设为关闭 → 面板出现变**瞬时**（只淡入）

---

