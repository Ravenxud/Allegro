# Allegro UI 底座重构研究

> 状态：研究稿（未动代码）
> 用户授权：「可以重写底层」
> 结论：**现在的玻璃底座是两套引擎并存，9185 行内嵌代码只服务 2 处界面**。重写收益明确，但这是本项目最高风险改动，建议分阶段 + 双引擎对照。

---

## 0. 结论先行

| 项 | 现状 | 判断 |
|---|---|---|
| 玻璃引擎 | **两套并存**（内嵌 miuix `glass()` + kyant `appGlass()`）| 架构混乱，必须收口 |
| 内嵌代码量 | **9185 行**（blur 4527 + material 3917 + glass 741）| 只为 2 处界面（顶栏、首页卡）活着 |
| 组件层 | Maven `miuix-ui:0.9.4`（28 个文件在用）| **不是内嵌，不用动** |
| 死代码 | `DeviceTilt` / `TiltLight` 无调用者，注册 50Hz 陀螺仪 | 删 |
| lint | 1 error（内嵌 `DrawBackdropModifier.kt:985`）| 删内嵌即消失 |
| 已知冲突 | 两个同名 `Backdrop`/`rememberLayerBackdrop` 需 `as` 别名 | 删一套即消失 |
| minSdk | 33（被内嵌玻璃的 AGSL 绑住）| 若弃 AGSL 可降到 31 |

**推荐路线**：统一到**单一引擎**（Haze 2.1.0 或保留 kyant），删除 9185 行内嵌玻璃，
玻璃只允许用在**静态内容之上**（首页壁纸、顶栏），动态内容（WebView、长列表）永不离屏录制。
先做**双引擎对照屏**，真机比过再切。

---

## 1. 现状盘点（全部有代码证据）

### 1.1 两套玻璃引擎并存

| 引擎 | 来源 | 使用位置 | 代码量 |
|---|---|---|---|
| **A. 内嵌 miuix `glass()`** | 仓库内 `top/yukonga/miuix/kmp/` | `AllegroTopBar`（每个二级页顶栏）、`HomeScreen` 玻璃卡、`ShaderSmokeScreen` | **9185 行** |
| **B. kyant `appGlass()`** | Maven `libs.backdrop` | `MiuixSheet`、`HomeScreen` 部分 | 依赖 |

`ui/glass/GlassModifier.kt:20` 的注释写着「**全站唯一材质入口（U2）**」——
但实际上 `AllegroComponents.kt:90` 用的是内嵌 `Modifier.glass(...)`：

```kotlin
// AllegroComponents.kt:90（AllegroTopBar）
val glassMod = if (backdrop != null) {
    Modifier.glass(
        backdrop = backdrop,
        shape = GlassShape(cornerRadius = 0.dp),
        style = AllegroGlass.chromeStyle(),
        material = GlassMaterials.puredThinGlass(isSystemInDarkTheme()),
        ...
```

**注释与实现不一致**：说好的唯一入口，实际有两套在跑。

### 1.2 9185 行内嵌只服务 2 处界面

用内嵌引擎的真实文件（去掉调试屏）：

```
ui/design/AllegroComponents.kt   顶栏（每个二级页都用）
ui/HomeScreen.kt                 首页玻璃卡
ui/screens/ShaderSmokeScreen.kt  调试用（442 行，可不计）
```

也就是说：**为了「顶栏 + 首页卡」两块 UI，仓库里扛着 9185 行内嵌代码。**

拆开看：

| 子包 | 文件 | 行数 | 我们实际需要多少 |
|---|---|---|---|
| `blur/` | 15 | 4527 | 录制 + 模糊管线，我们需要（但可以简单很多）|
| `material/` | 20 | 3917 | 8 轴 GlassStyle、AGSL shader、边缘光、阴影、倾斜传感——**大部分是"折射/色散"这类高级效果** |
| `glass/` | 3 | 741 | `glass()` modifier 本体 |

### 1.3 死代码：50Hz 陀螺仪监听

`material/sensor/DeviceTilt.kt:111`：

```kotlin
sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
```

`SENSOR_DELAY_GAME` = 20ms 间隔 = **50Hz 持续采样**，用于"倾斜光效"。
但 `TiltLight.kt:22` 的 `rememberDeviceTilt()` 目前**没有任何调用者**（全仓库 grep 只有它自己）。

**当前无耗电**，但这是一个随时会被点亮的地雷：谁哪天在 `glass()` 里接上倾斜光，
就会静默开始 50Hz 采陀螺仪。

### 1.4 已知的技术债

| 债 | 证据 | 影响 |
|---|---|---|
| lint error | 内嵌 `DrawBackdropModifier.kt:985` SuspiciousCompositionLocalModifierRead | 每次 lint 都有 1 error |
| API 冲突 | miuix 与 kyant 都有 `Backdrop` / `rememberLayerBackdrop` | 必须 `import ... as miuixLayerBackdrop`，新人必踩 |
| 45 个 UnusedResources | lint warnings | 与内嵌 icons 有关 |
| AGSL 绑 minSdk | 内嵌 `material/agsl/MaterialAgsl.kt` 用 RuntimeShader | minSdk 卡在 33 |

### 1.5 我们为这套底座踩过的坑（实证）

| 版本 | 问题 | 根因 |
|---|---|---|
| 0.88.3 | 实时玻璃导致浏览网页闪屏 | GraphicsLayer 录制干扰 WebView 渲染 |
| 0.98.1 | 二级页转场卡顿 | 首帧整页离屏录制（~10MB）|
| 0.99.0 | 设置页反复卡顿（修 3 次）| 录制只要发生就卡，延后只是挪位置 |
| 0.99.1 | 14 个二级页统一去玻璃 | 结论：**大面积正文不适合实时玻璃** |

**核心教训**：这套底座的成本不在"画一次玻璃"，而在**持续录制内容**。
而滚动内容 + 录制 = 必然卡顿。这是架构问题，不是调参能解决的。

---

## 2. 为什么现在值得重写

### 2.1 收益（可量化）

| 收益 | 量 |
|---|---|
| 删除内嵌代码 | **−9185 行**（占全部 Kotlin 约 26.5k 行的 35%）|
| 消除 lint error | 1 → 0 |
| 消除 API 冲突 | 不再需要 `as` 别名 |
| 单一引擎 | 设计语言统一，改一处影响全站 |
| 隐患清除 | 删掉 50Hz 传感器死代码 |
| 可能解锁 minSdk | 若弃 AGSL：33 → 31（+2 个 Android 版本的用户）|

### 2.2 已经在事实上放弃了一半玻璃

0.99.0 / 0.99.1 两版把**设置页 + 14 个二级页**的玻璃全部去掉了（因为卡顿）。
现在真正还在用玻璃的只剩：

- 二级页**顶栏**（一条，面积小）
- **首页玻璃卡**（底下是静态壁纸，录制便宜）
- 菜单（用 PixelCopy 一次性快照，不是实时录制）

**既然 90% 的界面已经不录制了，为剩下的 10% 扛 9185 行就很不划算。**

### 2.3 但也要看清代价

- 视觉会变：内嵌引擎有**折射/色散/边缘光**，替代方案通常只有"模糊 + 着色"
- 转场/动画是本项目最脆弱区域，历史上 8+ 次回归
- 无 adb，视觉改动只能靠用户真机确认

---

## 3. 方案对比

### 方案 A：保持现状

- **改**：不动
- **优点**：零风险
- **缺点**：9185 行继续扛；lint error 继续存在；两套引擎继续并存
- **适用**：不打算再动 UI

### 方案 B：统一到 kyant backdrop（已有依赖）

- **做法**：删除内嵌 `glass/blur/material`，顶栏与首页卡改用现有的 `appGlass()`
- **改动**：`AllegroComponents.kt`（顶栏）、`HomeScreen.kt`（2 处 glass）、`AllegroGlass.kt`（删或改薄）
- **收益**：−9185 行，消 lint error，消冲突，不引新库
- **代价**：视觉变平（失去折射/边缘光）；kyant 只有 `blur + vibrancy`
- **风险**：低（引擎已在用，只是扩大适用范围）
- **工作量**：0.5–1 天 + 真机调参

### 方案 C：换 Haze 2.1.0（成熟第三方）

- **现状**：[Maven Central 确认](https://repo1.maven.org/maven2/dev/chrisbanes/haze/haze/maven-metadata.xml) 最新 **2.1.0**，2026-11 更新，`androidJvm` 变体齐全
- **能力**：`hazeSource()` / `hazeEffect()` 分离，渐层模糊（progressive blur）、tint、noise、按区域模糊；对 LazyColumn 有专门优化
- **做法**：删内嵌玻璃 + 删 kyant，全站统一走 Haze，我方 `GlassSpec` 作为唯一封装
- **收益**：−9185 行 −1 个依赖，换来一个**活跃维护、专为 Compose 设计**的引擎；
  渐层模糊正好替代我们手写的"栏下渐隐"
- **代价**：视觉重调（Haze 没有折射）；需验证 `hazeSource` 对滚动的开销
- **风险**：中（新库、需真机验收）
- **工作量**：2–3 天（含调参与对照）

### 方案 D：自研 AGSL 玻璃引擎

- **做法**：用 `RuntimeShader`（AGSL, API 33+）自己写折射 + 模糊 + 边缘光，约 600–900 行
- **收益**：完全可控，可以做到和现在视觉几乎一致；可精确控制录制时机
- **代价**：AGSL 调试困难（无热重载，只能真机看）；边缘光/色散数学要自己推
- **风险**：**高**（自研渲染，本项目最高风险项）
- **工作量**：1–2 周，且不保证一次成功

### 方案 E：极限轻量（去实时玻璃）

- **做法**：彻底不要实时录制。顶栏 = 半透明 surface + 渐隐；首页卡 = 半透明白 + 细描边；
  只有壁纸（静态）走一次 GPU 模糊做背景
- **收益**：−9185 行，**零录制成本**，帧率最稳，代码最少
- **代价**：失去"玻璃"标志性视觉——但这与本项目已实测的结论一致（大面积正文不适合玻璃）
- **风险**：**低**
- **工作量**：1 天

---

## 4. 推荐路线

### 建议：先做「双引擎对照屏」，用数据决定

理由：这是视觉改动 + 无 adb，直接切引擎风险太高。而我们已经有 `ShaderSmokeScreen`（调试屏，442 行）
可以改造成对照屏——**同一位置上并排/切换渲染同样的顶栏和卡片**，你在真机上直接比：

| 档位 | 引擎 |
|---|---|
| A | 现状（内嵌 miuix，含折射）|
| B | kyant `appGlass` |
| C | Haze 2.1.0 |
| D | 半透明实色（方案 E）|

比完再决定删哪套、留哪套。

### 如果不想做对照，我推荐 **方案 C（Haze）**，理由：

1. 我们是**为一个只有 2 处用途的效果，维护了 9185 行代码 + 一个 lint error + 一套 API 冲突**
2. Haze 是 Compose 生态里 blur 的事实标准，2.1.0 活跃维护，比内嵌 fork 更可能长期可用
3. 它的**渐层模糊**直接替代我们手写的 `TopBarFade` 渐变 hack
4. 若将来 miuix 官方发布 glass 到 Maven，我们只是改一个实现，`GlassSpec` 契约不变

### 分阶段

| 阶段 | 内容 | 风险 | 可回退 |
|---|---|---|---|
| **R0** | 建对照屏（4 档引擎同屏），真机选型 | 极低（只加调试屏）| 是 |
| **R1** | 按选定引擎重写 `GlassModifier`，**保留 `GlassSpec` 接口不变** | 低 | 是（改 1 个文件）|
| **R2** | 顶栏与首页卡切到新引擎，删内嵌 `glass/` `material/` `blur/` | 中 | 是（git revert）|
| **R3** | 清理：删 TiltLight/sensor、删 kyant（若已不用）、lint 归零 | 低 | 是 |
| **R4**（可选）| 若弃 AGSL → minSdk 33 → 31 | 中（要重测低版本）| 是 |

**关键约束**：R1 保持 `GlassSpec` / `appGlass()` 签名不变——
这样 R2 只是换实现，页面代码一行不改，回退成本最低。

---

## 5. 必须守住的红线（来自已有 GOTCHAS）

1. **不给 WebView 及其祖先链接入玻璃离屏**（0.88.3 闪屏）
2. **滚动内容不做实时录制**（0.99.0/0.99.1 结论）
3. **一次只改一件**，每步构建 + 真机确认
4. **不改转场/动画参数**——这次只动玻璃底层，动画一概不碰
5. `layerBackdrop`/`glassSource` 必须写在 `background` **之前**

---

## 6. 不做的事

- **不动 Maven 的 `miuix-ui`**（28 个文件在用，是组件层不是玻璃层）
- **不动导航**（miuix-nav 工作正常）
- **不换 UI 框架**（Flutter/CMP 重写 26.5k 行不现实，收益也不对）
- **不自研渲染**（方案 D）——除非将来的确需要折射，否则性价比太差

---

## 7. 一句话总结

现在的玻璃底座是**为 2 处界面扛着 9185 行内嵌代码**，还附带 lint error、API 冲突、50Hz 传感器死代码，
而 90% 的界面其实已经因为卡顿放弃实时玻璃了。
**重写是对的，但要用成熟引擎 + 保持接口不变 + 先做真机对照**，而不是一上来重写渲染。
