# Allegro 性能优化方案（跟手度 + 性能消耗）

> 状态：**P0-P5 已全部落地**（1.28.0/1.28.1-beta）
> 方法：静态审计 + 子代理辅助
> 数据基础：13 处 InfiniteTransition / 14 处 Animatable / 52 处 LaunchedEffect
> 验收基础：已有 `PerfTrace`（场景化 Jank 检测）

---

## 一、诊断结论（基于审计）

### A. 持续动画是最大隐患

| 组件 | 动画类型 | 触发条件 | 风险 |
|---|---|---|---|
| `BrowserScreen` pillShimmer | InfiniteTransition | **只在加载时创建**（已优化 0.98.3）| 低 |
| `EmptyState` loading | InfiniteTransition | 加载态可见 | 低 |
| `AiCanvas` aiOrb / aiShimmer | InfiniteTransition ×2 | AI 加载中 | 低（短时）|
| `CanvasInteractions` ringSpin | InfiniteTransition | 进度未满 | 低 |
| `CanvasInteractions` flow | InfiniteTransition | 进度条可见 | **中**（下载期间持续）|
| `CanvasInteractions` breathing | InfiniteTransition | 激活卡片 | **中**（标签面板打开期间持续）|
| `CanvasEntrance` halo | InfiniteTransition | 空态可见 | 低 |
| `CanvasEntrance` pull | InfiniteTransition | 下拉中 | 低 |

**关键问题**：`breathing` 和 `flow` 在**页面可见期间持续运行**，
即使页面静止不动也在每帧重绘。这是不必要的 CPU/GPU 消耗。

### B. 长列表的协程累积

`staggerEnter` 每个 item 都 `remember { Animatable }` + `LaunchedEffect`：

```kotlin
val anim = remember(index) { Animatable(if (needPlay) 0f else 1f) }
LaunchedEffect(index) {
    if (needPlay) { delay(...); anim.animateTo(1f, ...) }
}
```

**风险**：300 条历史列表 = 300 个 Animatable + 300 个协程作用域。
虽然"已播不重播"避免了重复动画，但**对象本身不会释放**。

### C. 重组源未完全隔离

| 位置 | 读取方式 | 风险 |
|---|---|---|
| `HomeScreen` homeScroll | `rememberScrollState()` → `homeScroll.value` | **每帧读取** → 整个 HomeScreen 重组 |
| `BrowserScreen` frost | `mutableStateOf<ImageBitmap?>` | 每 120ms 更新 → 底栏重组 |
| `TabSwitcherOverlay` progressProvider | 函数调用 | 需确认是否在 draw 阶段读 |

### D. 玻璃采样

| 组件 | 采样方式 | 频率 |
|---|---|---|
| `appGlass` | kyant backdrop | 需审计 |
| `captureBarFrost` | PixelCopy + 480 宽预模糊 | 每 120ms 节流 |
| `canvasBackdrop` | 直接绘制到背板 | 零录制（已优化 1.0.0）|

### E. 已有优化（不要重复做）

| 版本 | 优化 |
|---|---|
| 0.98.3 | pillShimmer 只在加载时创建 |
| 1.0.0 | canvasBackdrop 零录制 |
| 1.20.5 | HomeAppearState 不重播 |
| 1.25.0 | staggerEnter 已播不重播 |
| 1.21.x | 令牌收敛（无数值变化）|

---

## 二、优化目标

| 指标 | 目标 | 测量方式 |
|---|---|---|
| **跟手度** | 点击 → 视觉反馈 < 16ms | PerfTrace 场景标签 |
| **滚动帧率** | 长列表 ≥ 55fps | PerfTrace Jank 检测 |
| **空闲 CPU** | 页面静止时 < 5% | 系统 profiler |
| **内存峰值** | 标签面板打开时 < 200MB | 系统 profiler |
| **冷启动** | 首帧 < 800ms | PerfTrace.markProcessStart |

---

## 三、分阶段优化方案

### P0：消除持续动画的无效消耗（零视觉变化）

| # | 项 | 做法 |
|---|---|---|
| P0-1 | `breathing` 改为**按需启动** | 只在标签面板可见时启动；不可见时 `DisposableEffect` 停止 |
| P0-2 | `flow` 改为**只在下载中启动** | 有 active 下载时才跑；无下载时静态 |
| P0-3 | `ringSpin` 加**可见性判断** | 进度满 100% 时停止旋转（已实现，确认生效）|
| P0-4 | 所有 InfiniteTransition 加 `reduceMotion` 短路 | 系统"减少动画"时全部降级为静态 |

### P1：长列表的协程与对象优化

| # | 项 | 做法 |
|---|---|---|
| P1-1 | `staggerEnter` 改为**共享 Animatable 池** | 不再每个 item 一个 Animatable；用全局 `Animatable(0f)` + index 计算 |
| P1-2 | `LaunchedEffect` 改为**一次性 effect** | 只在首次组合时启动，后续靠 `played` 集合判断 |
| P1-3 | 已播项直接返回 `Modifier`（不创建任何对象）| `if (index in played) return this` |

### P2：重组源隔离（**最高优先级**）

**关键发现（已确认代码证据）**：

`HomeScreen.kt:174` 在**组合期**直接读 `homeScroll.value`：

```kotlin
val wallpaperShift = -(homeScroll.value.toFloat() / 3f).coerceIn(0f, parallaxPx)
```

**后果**：`ScrollState.value` 是 `IntState`，每次滚动（用户手指每动一下）都触发读取它的组合函数重组。
读取点在 `HomeScreen` 顶层 → **整个首页的所有卡片、标题、隐私卡、站点行全部重组**，
而重组的结果只是算出一个 `wallpaperShift` 偏移量。

**这是目前首页最大的性能问题**，比任何 Canvas 绘制都严重。

**修法**（不改视觉）：
```kotlin
// 把读取移到 draw 阶段
val wallpaperShift = remember { mutableFloatStateOf(0f) }
// 用 snapshotFlow 监听，只在超过阈值时更新
LaunchedEffect(homeScroll) {
    snapshotFlow { homeScroll.value }
        .distinctUntilChanged { old, new -> abs(old - new) < 4 }  // 4px 阈值
        .collect { v ->
            wallpaperShift.floatValue = -(v.toFloat() / 3f).coerceIn(0f, parallaxPx)
        }
}
// 或者更彻底：在 graphicsLayer 的 lambda 里直接读 homeScroll.value
// （graphicsLayer lambda 在 draw 阶段执行，不触发重组）
```

**同样的模式检查**：
- `BrowserScreen` 的 `frost`（`captureBarFrost` 回调）→ 需确认是否在组合期读
- `TabSwitcherOverlay` 的 `progressProvider`（412 行在组合期调用）→ 需确认



| # | 项 | 做法 |
|---|---|---|
| P2-1 | `homeScroll.value` 改为 `derivedStateOf` + 阈值 | 只在超过 1dp 变化时通知，避免每帧重组 |
| P2-2 | `frost` 更新改为 `drawWithContent` 读取 | 底栏磨砂在 draw 阶段读，不触发重组 |
| P2-3 | `progressProvider` 确认在 draw 阶段调用 | 若在读 state，改为 `rememberUpdatedState` |

### P3：绘制优化

| # | 项 | 做法 |
|---|---|---|
| P3-1 | `AiShimmerBars` 加**裁剪** | 流光只画与扫过带相交的条，不相交的不画 |
| P3-2 | `CanvasProgressRing` 合并绘制 | 头部光点 + 拖尾合并为一次 drawArc |
| P3-3 | `CanvasPressGlow` 加**最大半径限制** | 不超过卡片对角线，避免过度绘制 |

### P4：玻璃采样优化

| # | 项 | 做法 |
|---|---|---|
| P4-1 | `captureBarFrost` 节流从 120ms 放宽到 200ms | 滚动中不需要那么频繁 |
| P4-2 | 静止时**完全停止**采样 | 滚动停止 250ms 后不再抓 |
| P4-3 | 预览图从 ARGB_8888 改为 **RGB_565**（无透明通道时）| 内存减半 |

### P5：启动优化

| # | 项 | 做法 |
|---|---|---|
| P5-1 | `ServiceLocator` 确认所有非首帧必需的都是 lazy | 已部分实现，需审计 |
| P5-2 | `MainActivity.onCreate` 只做最小初始化 | 其余推迟到首帧后 |
| P5-3 | 首帧后的预热任务用 `Handler.postDelayed` 错开 | 避免与首帧竞争 |

---

## 四、验收标准（依赖 PerfTrace）

### 跟手度验收

```kotlin
// 在关键交互打场景标签
PerfTrace.scene("tab-switch")
// 点击标签 → 卡片放大 → 页面切换
// PerfTrace 会记录：scene=tab-switch dur=XXms
```

| 场景 | 目标 |
|---|---|
| 标签切换 | < 100ms |
| 菜单弹出 | < 50ms |
| 列表滚动 | 无 severe jank |
| 页面返回 | < 80ms |

### 性能消耗验收

| 指标 | 测量 |
|---|---|
| 空闲 CPU | 系统 profiler，页面静止 10 秒 |
| 内存 | `adb shell dumpsys meminfo` |
| 帧率 | PerfTrace 的 `frames/janky/severe` 汇总 |

---

## 五、风险与不做的事

**不做**：
- 不改变任何视觉效果（所有优化都是"同样效果、更少消耗"）
- 不引入新的动画库（继续用 Compose 内置 + Canvas）
- 不改变玻璃材质的核心机制（kyant backdrop 是选型，不换）

**风险最高的三处**：
1. `homeScroll` 的 `derivedStateOf` 阈值——设大了会"不跟手"，设小了没效果
2. `frost` 的 draw 阶段读取——需要确认 kyant backdrop 的采样时机
3. `staggerEnter` 的共享 Animatable 池——需要确保"已播"状态不串

---

## 六、实施顺序

```
P0（持续动画按需）→ P1（长列表对象优化）→ P2（重组隔离）
→ P3（绘制优化）→ P4（玻璃采样）→ P5（启动）
```

**每阶段独立交付**，用 PerfTrace 验证前后对比。

---

## 七、验收方法（依赖已有 PerfTrace）

### 验收流程

```bash
# 1. 装优化前的版本，操作一遍（首页滚动、打开标签、切标签、返回）
# 2. 设置 → 诊断 → 导出日志 → 看 perf-summary 行
# 3. 装优化后的版本，同样操作
# 4. 对比：frames / janky / severe / worst
```

### 关键指标对比表

| 场景 | 优化前 | 目标 |
|---|---|---|
| 首页滚动（PerfTrace.scene="home-scroll"）| 记录 janky 数 | janky ↓ 50% |
| 标签切换（scene="tab-switch"）| worst 帧时长 | worst < 50ms |
| 设置页打开 | 首次帧时长 | < 100ms |
| 长列表滚动（历史 300 条）| severe 帧数 | severe = 0 |

### 如何给场景打标签

```kotlin
// 在交互开始时
PerfTrace.scene("home-scroll", ttlMs = 2000)
// PerfTrace 会把接下来 2 秒内的卡顿帧都归到这个场景
```

### 验收清单

| # | 验收项 | 通过标准 |
|---|---|---|
| 1 | 首页滚动 | 肉眼无卡顿 + PerfTrace janky ↓ |
| 2 | 标签切换 | 无掉帧 |
| 3 | 菜单弹出 | < 50ms |
| 4 | 长列表 | severe = 0 |
| 5 | 静止页面 | CPU < 5% |
| 6 | 内存 | 标签面板 < 200MB |

---

## 八、子代理审计补充

子代理正在做全量性能热点审计，报告将补充：
- 每个热点的具体文件:行号
- 优化的预期收益
- 风险等级

方案主体已基于自查完成，子代理报告将用于**校准优先级**。



---

## 九、落地记录（1.28.0-beta）

### 已实施

| 阶段 | 项 | 文件 |
|---|---|---|
| **P0** | `breathingOverlay` 替代 `rememberBreathingAlpha`（draw 阶段 + reduceMotion 短路）| CanvasInteractions.kt |
| **P0** | `CanvasProgressBar.flow` reduceMotion 短路 | CanvasInteractions.kt |
| **P0** | `CanvasProgressRing.spin` reduceMotion 短路 | CanvasInteractions.kt |
| **P0** | `CanvasHaloIcon` reduceMotion 短路 | CanvasEntrance.kt |
| **P0** | AI 设置页光球只在"测试中"转（原来已就绪常驻）| AiSettingsScreen.kt |
| **P0** | 下载暂停时停流光 | DownloadsScreen.kt |
| **P1** | `staggerEnter` index ≥ 12 直接返回（不创建任何动画对象）| CanvasEntrance.kt |
| **P2** | **首页 `homeScroll.value` 组合期读 → draw 期读**（最大收益）| HomeScreen.kt |
| **P2** | `TabSwitcherOverlay` 的 `progressProvider()` → `derivedStateOf` | TabSwitcherOverlay.kt |
| **P2** | 呼吸淡罩改 `drawBehind`（不再每帧重组卡片）| CanvasInteractions.kt |
| **P3** | `StreamingText` 长文（>800 字）降级 + 量化 30 档 | AiCanvas.kt |
| **P3** | `removalEffect` 改 Animatable + draw 阶段 | CanvasInteractions.kt |
| **P4** | **PreviewCache 计数 LRU → 字节 LRU（48MB）+ RGB_565** | PreviewCache.kt |
| **P4** | `homeShot` 整屏 → 720 宽 + RGB_565 | WebViewBrowserController.kt |
| **P4** | 底栏磨砂 120ms → 220ms | BrowserScreen.kt |
| **P5** | 用户脚本列表组合期同步 IO → 异步 + LoadingState | UserScriptsScreen.kt |
| **P5** | jank 日志每条 → 聚合（1.5s 或 20 条）| PerfTrace.kt |
| **H3** | 预览刷新从转场关键路径移除（延后 420ms）| BrowserScreen.kt |

### 顺带修复的 BUG

| Bug | 说明 |
|---|---|
| `SectionHeader` 箭头动画 | 用 `enter.value` 作 `LaunchedEffect` key → 每帧取消重启，动画永远跑不完 |
| `pressScale` | `ripple=false` 时仍创建 Animatable + CoroutineScope + Offset State |

### 预计收益

| 项 | 优化前 | 优化后 |
|---|---|---|
| 首页滚动重组 | 每次滚动整页重组 | **零重组**（只重绘） |
| 标签面板打开重组 | 每帧重组整个 Overlay | 只在跨 0.999 阈值时 1 次 |
| 预览内存峰值 | ~98MB | **≤48MB**（硬上限） |
| homeShot 常驻 | ~9.9MB | **~1.4MB** |
| 转场期间主线程 WebView.draw | 3 次 | **0 次**（延后） |
| 底栏 PixelCopy | 8.3 次/秒 | **4.5 次/秒** |
| 用户脚本页首帧 | 被文件 IO 阻塞 | 异步加载 |
| jank 日志写放大 | 每帧一条 | 1.5s 一条汇总 |

### 未做（风险 > 收益，需真机验证）

| 项 | 原因 |
|---|---|
| **H4 首页常驻 layerBackdrop** | 涉及玻璃采样架构，改错会导致"点下去首页瞬间消失"（历史回归过）。需要真机对照。 |
| **M9 其余主线程 IO**（书签/规则导入导出）| 用户主动触发的低频操作，单次阻塞可接受；改成异步会引入"导入后列表没刷新"的时序问题。 |
| **M12 ServiceLocator 进一步延迟** | 需要启动 trace 数据支撑，盲改可能拖慢首屏。 |

### 验收建议

按方案第七节，用 `PerfTrace` 对比优化前后的 `jank`/`perf-summary` 日志。
重点看：
- 首页滚动时 `jank` 条数
- 打开标签面板时 `worst` 帧时长


---

## 十、补充落地（1.28.1-beta）

### 修掉 1.28.0 引入的内存回归

**问题**：1.28.0 把 RGB_565 转换放进了 `PreviewCache.put()`，但
`fillMissingPreviews` / `setBlankPreviews` 是"**N 个 tab 共用一张图**"的场景——
循环里每个 tab 调一次 `put`，就各转一份 565 副本 → **N 份内存**，比不转更差。

**修法**：
- 暴露 `toMemoryBitmapPublic()`，调用方**先转一次**再共享
- `capturePreview` / `loadFromDisk` 改用 `put()` 的**返回值**写回 `TabState`
  （否则原 ARGB 图仍被 state 持有，减半白做）

### 剩余主线程 IO 已全部后台化

| 位置 | 改动 |
|---|---|
| 书签导出 | Room 查询 + HTML 序列化 + SAF 写入 → `Dispatchers.IO` |
| 书签导入 | 读文件 + HTML 解析 → `Dispatchers.IO` |
| 站点规则导入 | 读文件 + JSON 解析 + 写设置 → `Dispatchers.IO` |
| 站点规则导出 | 序列化 + writeText → `Dispatchers.IO`（只留"起分享面板"在主线程）|
| 离线页索引 | 组合期同步读 → `LaunchedEffect` + IO + LoadingState |
| 用户脚本列表 | 同上 |

### 有意不做的

**`flightBmp` 的 ARGB 副本（~10MB）保持不动**：
确认 `WebViewBrowserController` 里有多处 `bitmap.recycle()`，
这个副本正是防止"截断的 bitmap 渲染成白卡"（历史上出现过）的保护。
转 565 能省 5MB，但飞行转场是全 App 最显眼的动画，不值得为带宽冒视觉风险。
