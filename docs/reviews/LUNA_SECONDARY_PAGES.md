# Luna 二级页面实现与性能优化（逆向研究）

> 对象：Luna v1.2.2（com.mt.luna，R8 全量混淆，无 mapping.txt）
> 方法：jadx 反编译后按「公开符号 + 字符串常量 + 数值字面量」取证；标注 **实锤** / **推测**
> 局限：Compose UI 业务实现被混淆进 `defpackage.*`，无法按名检索；微信/tencent 等第三方代码混入同一包

---

## 1. 导航与转场（实锤）

### 1.1 NavDisplayEffects —— 转场效果数据化

`defpackage/iq9.java`：

```
NavDisplayEffects(
  enableCornerClip,        // 默认 true
  cornerClipRadius,        // 默认 0dp
  cornerClipMode,          // 默认 hq9.a
  dimAmount,               // 默认 0.5f  ← 50%
  blockInputDuringTransition, // 默认 false
  backdropColor,           // 默认 透明
)
```

**要点**：
- Luna 把转场的**裁角 / 暗化 / 吞输入 / 背板色**全部数据化成一个参数对象，交给导航层
- **dimAmount 默认 0.5（50% 暗化）**——比我们当前的 0.08 强得多，推入二级页时背景明显压暗
- 裁角默认开启（radius 0 表示由库按形状决定）
- **不吞输入**（blockInputDuringTransition = false）——转场中仍可操作，保持跟手

### 1.2 NavMotion —— 三个 settle spec

`defpackage/gr9.java`：

```
NavMotion(commit, cancel, programmatic)
默认 programmatic = Tween(500ms, 阻尼振荡 easing)
```

- **默认 500ms**（我们当前 320ms）
- 曲线用 `rr9.a`（见下节：阻尼振荡解析解）
- commit / cancel 用 `tr9()`（默认 Spring(1.0, 146, clampOvershoot=true)）

### 1.3 阻尼振荡 easing（实锤，已落地到 Allegro）

`defpackage/qr9.java` + `rr9.java`：

```
g(t) = (sin(b·t)·c − cos(b·t)) · e^(a·t) + 1
a = -7.4612823, b = √24.057/2 ≈ 2.452, c = a/b
```

→ 500ms tween 用这个 easing，得到"弹簧式收尾"的物理感。
**这条已在 Allegro 0.93.0 落地（DampedSpringEasing）**。

### 1.4 Spring 构造期断言（实锤，已落地）

`defpackage/tr9.java`：`Spring(dampingRatio, stiffness, clampOvershoot)`
- 默认 `Spring(1.0f, 146.0f, true)`
- 欠阻尼（dampingRatio<1）却 clampOvershoot=true → 构造期抛异常
- **已在 Allegro 0.93.0 落地（SpringSpec）**

### 1.5 miuix-nav 集成（实锤）

`defpackage/l68.java` 等通过字符串 key 访问导航作用域：
```
"top.yukonga.miuix.kmp.nav.transition"
"top.yukonga.miuix.kmp.nav.swipeDismiss"
"top.yukonga.miuix.kmp.nav.blockInput"
"top.yukonga.miuix.kmp.nav.opaqueInput"
```
→ **Luna 和我们一样用 miuix-nav**（NavDisplay + NavTransition），转场形状走库默认，
只是把参数（时长/曲线/暗化/裁角）数据化后传入。这印证了我们"用 MiuixDefault + 只覆盖 motion"的路线是对的。

---

## 2. 与 Allegro 现状对比

| 维度 | Luna | Allegro 当前 | 差距/结论 |
|---|---|---|---|
| 转场库 | miuix-nav（NavDisplay） | miuix-nav（NavDisplay） | **一致** |
| 转场时长 | 500ms（programmatic） | 320ms | Luna 更慢更柔；我们按 ANIMATION_RULES 限 320ms |
| 转场曲线 | 阻尼振荡 easing（500ms tween） | tween FastOutSlowIn | 我们已有 DampedSpringEasing，**但转场还没用上** |
| 背景暗化 | **dimAmount = 0.5** | 0.08 | **差距最大**：我们的推入几乎不压暗 |
| 裁角 | enableCornerClip=true | 跟随库默认 | 接近 |
| 吞输入 | false（保持可操作） | false | 一致 |
| 效果数据化 | NavDisplayEffects 参数对象 | NavDisplayEffects（0.93.0 已建） | **一致**，但我们只集中了时长，未接裁角/暗化到 UI |

---

## 3. 可借鉴清单（按收益排序）

### ① 转场暗化从 0.08 提到接近 Luna 的强度（最推荐）

**现状**：`BrowserScreen` 里 `NavDisplayEffects.dimAmount = 0.08f`，推入二级页时背景只压暗 8%，几乎看不出层次。
**Luna**：默认 0.5（50%）。
**建议**：先提到 **0.25–0.3**（Allegro 玻璃 UI 偏轻，直接 0.5 可能太重），真机看效果再调。
**改动**：`BrowserScreen.kt` 压暗 alpha 表达式里的 0.08f；`NavDisplayEffects.dimAmount` 同步。
**难度**：极低（1 行）。**预期**：推入二级页时背景明显后退，层次清楚。

### ② 转场曲线换用 DampedSpringEasing

**现状**：`BrowserNav` 用 `FastOutSlowInEasing`。
**Luna**：tween(500) + 阻尼振荡 easing。
**建议**：保持 320ms，但把 easing 换成我们已落地的 `DampedSpringEasing`——得到"弹簧式收尾"而不改时长。
**改动**：`BrowserNav.kt` 两处 easing。
**难度**：极低（2 行）。**预期**：推入/返回尾段有柔和收敛感，不是匀速刹停。

### ③ 转场时长分级（一次性的 vs 手势取消）

**Luna**：commit/cancel/programmatic 三分（gr9 里 a/b/c 三个 spec）。
**Allegro**：commit 和 programmatic 都是 320ms，cancel 也是 320ms。
**建议**：cancel（返回）可略快（如 260ms），推入保持 320ms；手势取消再快些。
**难度**：低。**预期**：返回比进入更利落，符合"退出快于进入"的通用动效原则。

### ④ 二级页内容穿透玻璃栏（结构对齐 Luna）

**现状**：`ScreenScaffold` 支持 `contentUnderBar`，但并非所有二级页都用。
**建议**：逐页确认 `contentUnderBar=true` + 首项 padding，让内容滚到玻璃栏下柔化消失（Luna 做法）。
**难度**：中（逐页改+截图）。**预期**：滚动时内容在栏下自然消隐，不是被硬切。

### ⑤ 长列表用 LazyColumn + 状态粒度（我们已做，Luna 无法取证）

**现状**：设置页已 LazyColumn（26 item），进度节流已做。
**Luna**：无法从混淆代码取证（业务 UI 不可检索）。
**结论**：这条我们**已经领先或持平**，无需改。

---

## 4. 明确的取证边界

以下内容**无法从反编译代码确认**（业务 Compose UI 被混淆且无符号）：
- Luna 二级页顶栏是否玻璃、玻璃参数
- 二级页列表用 LazyColumn 还是 Column
- 是否有共享元素转场
- 录制节流的具体间隔数值
- 设置页分组/行的具体 dp 与字号

这些只能通过**运行时抓帧/布局检查**（需要 adb，本环境不可用）或**UI 截图比对**确认。
本报告不对上述项做推测性结论。

---

## 5. 一句话总结

Luna 的可借鉴点集中在**转场参数**：转场效果数据化（我们已建）、阻尼振荡 easing（我们已落地）、
**50% 背景暗化**（我们 8%，差距最大）、500ms 阻尼曲线（我们 320ms 匀速）。前两项已对齐，
**下一步最值得做的是把转场暗化提到 0.25–0.3，并换用 DampedSpringEasing**——两处改动、收益直接可见。
