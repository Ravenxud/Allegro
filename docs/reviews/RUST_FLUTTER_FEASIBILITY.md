# Allegro 可行性评估：Rust + Flutter 新架构

> 状态：**仅评估，未改动代码**
> 方法：只读盘点代码规模、平台耦合点、现有架构投入
> 结论提前说：**对"WebView 型 Android 浏览器"这个形态，Rust + Flutter 不建议采用**。理由在 §2，替代方案在 §6。

---

## 1. 现状量化（实测数据）

| 指标 | 数值 |
|---|---|
| Kotlin 文件数 | 165 |
| 总行数 | **26,985** |
| 其中 `ui/` | **16,797 行（62%）** |
| `browser/` | 2,928 行 |
| 其余业务逻辑（ai/data/download/reader/sync/js/util/action/desktop） | ≈ 5,984 行（22%） |
| 动效系统（`ui/motion/`） | **1,841 行**（Canvas 手绘，30+ 版本调校） |
| 玻璃系统（`ui/glass/`） | 242 行 + 10 个文件依赖 kyant backdrop |
| WebView 直接耦合点 | **32 处**（`android.webkit.WebView` / `AndroidView` / `evaluateJavascript`） |
| 目标平台 | **仅 Android**（单 `app` 模块，无 iOS/desktop 目标） |

### 一句话概括现状
**这是一个 62% 是 UI、核心是 WebView 的 Android 原生应用**，而不是"逻辑厚重、界面轻薄"的应用。

---

## 2. 三个决定性技术障碍

### 障碍 ①（最致命）Flutter 没有自己的浏览器内核，WebView 只能变成 PlatformView

这是**浏览器**这个形态特有的问题。

| 平台视图合成模式 | 代价 |
|---|---|
| Virtual Display（旧） | 每帧**纹理拷贝**，滚动严重掉帧 |
| Texture Layer Hybrid Composition | 减少拷贝，但仍有合成开销与帧同步延迟 |
| Hybrid Composition | 原生 View 插入 Flutter 树，帧调度不同步 |

**为什么这对浏览器是致命的**：

- 浏览器的核心交互就是**滚动网页**。Flutter 里每一次滚动、每一次双指缩放、每一次文本选择，
  都要穿过 PlatformView 边界。
- 已知问题：触摸输入延迟、滚动 jank、捏合缩放不跟手、**中文输入法候选框定位错乱**、视频播放异常。
- 讽刺的是：**当前 Compose 版本的 WebView 是原生直接合成**，没有任何额外拷贝。
  改用 Flutter 会在"最重要的那件事"上**变差**。

> 业界参照：Chrome / Safari / Firefox 移动版全是原生。没有一个严肃的移动浏览器用 Flutter 做 WebView 宿主。

### 障碍 ② 玻璃材质系统全部作废

- 现有 `appGlass()` 背后是 **kyant backdrop**，用 **AGSL RuntimeShader**（Android 12+/API 33+）实现
  模糊、折射（lens）、边缘高光、内阴影。
- Flutter 的对应物是 `FragmentProgram`（自写 GLSL shader）。
- **两者的 shader 不能复用**：整套 `blur / lens / highlight / innerShadow` 参数体系要重写重调。
- 视觉目标"接近 Luna/HyperOS 的玻璃"是靠真机反复对照调出来的，**换引擎等于清零**。

### 障碍 ③ 动效系统（1,841 行）全部作废

- 飞行转场、Canvas 卡片、涟漪、呼吸罩、进度环、错峰入场、粘性指示器……
  全部基于 Compose 的 `graphicsLayer` / `drawBehind` / `Canvas` **绘制阶段读状态**的优化手法。
- Flutter 侧 `CustomPainter` + `AnimationController` 能实现类似效果，
  但**每一处都要重写 + 重新调参 + 重新真机验收**。
- 这套系统是 30 多个版本、多轮性能返工的沉淀（见 `ANIMATION_RULES.md`、`PERFORMANCE_PLAN.md`）。

---

## 3. Rust 能帮上多少？——算一笔账

Rust 的价值在**纯逻辑、CPU 密集、跨平台复用**。逐模块看：

| 模块 | 行数 | 适合 Rust？ | 说明 |
|---|---:|---|---|
| `ui/` | 16,797 | ❌ | UI 不可能用 Rust 写，Dart 重写 |
| `browser/` | 2,928 | ❌ | 深度绑定 `android.webkit.WebView`，32 处耦合 |
| `data/` | 1,653 | ⚠️ 部分 | Room/SharedPreferences 是 Android API，Rust 侧要重造 |
| `reader/` | 861 | ✅ | 正文抽取/RSS 解析类，适合 |
| `js/` | 457 | ⚠️ | 字符串模板为主，Rust 收益低 |
| `sync/` | 476 | ✅ | WebDAV/加密/冲突合并，适合 |
| `download/` | 449 | ✅ | 分段下载/校验，适合 |
| `util/` | 960 | ⚠️ | 混杂 Android API |
| `ai/` | 599 | ⚠️ | 主要是 HTTP + JSON，Rust 无明显优势（已有 OkHttp） |
| `desktop/` | 392 | ❌ | UA 适配，纯字符串处理 |

**真正适合迁到 Rust 的：约 2,300–3,500 行（9%–13%）**，且每处都要付 **JNI/FFI 边界开销**
（字符串跨语言拷贝、异常映射、生命周期管理）。

> 结论：**为了 10% 的代码上 Rust，付出 100% 的重写成本**，投入产出严重倒挂。

---

## 4. 成本估算（诚实版）

| 项 | 估算 |
|---|---|
| Dart 重写 UI（1.67 万行 Compose → Flutter） | 4–6 个月 |
| 动效系统重写 + 重新调参 | +1.5–2 个月 |
| 玻璃系统换 Flutter shader 重调 | +1–1.5 个月 |
| Rust 核心层 + FFI 桥 | +1–2 个月 |
| **回归修复**（浏览器兼容性、IME、手势、权限、下载） | +2 个月 |
| **合计** | **约 9–13 个月**（单人等效） |

**且交付后很可能更差**：WebView 滚动/缩放/IME 的 PlatformView 代价是结构性的，
不是靠优化能消掉的。

---

## 5. 什么情况下 Rust + Flutter 才成立？

不是绝对不行，要看**目标是否变化**：

| 如果目标是 | Rust+Flutter 是否合理 |
|---|---|
| 继续做 Android 浏览器（现状） | ❌ 不合理，§2 三障碍 |
| 要做 **iOS + Android 双端** | ⚠️ 可考虑，但 WebView 性能代价仍在 |
| 要脱离 WebView、做**自研内核**（Servo）| 🔬 研究项目级，非产品路径 |
| 要做**跨端工具**（笔记/阅读为主，浏览器为辅）| ✅ 合理 |

**关于 Servo（Rust 浏览器引擎）**：技术上"Rust + 浏览器"最正统的答案，
但 Servo 的 Android 集成为实验状态，站点兼容性与 WebView 差距巨大，
会丢掉"绝大多数网站能正常用"这个浏览器的底线。**不建议作为产品路线**。

---

## 6. 替代方案（拿到你想要的好处，不背重写成本）

按你的**真实动机**选：

### 动机 A：「想要更好的性能」
→ **不需要换架构**。当前是"原生 WebView + Compose 绘制阶段优化"，已接近该形态上限。
继续推 `PERFORMANCE_PLAN.md` 剩余项即可。

### 动机 B：「想要跨平台（iOS / 桌面）」
→ **Kotlin Multiplatform（逻辑共享）+ 各平台原生 UI**。
- 逻辑层（约 22% 代码）复用
- **WebView 保持各平台原生** → 避开 PlatformView 陷阱
- 相比 Flutter：UI 要写两遍，但**浏览器该有的手感都在**

### 动机 C：「想把重活交给 Rust」
→ **渐进式**：保留现有 Kotlin/Compose，把 2–3 个模块用 JNI 接 Rust。
- 优先候选：正文抽取（`reader/`）、分段下载（`download/`）、同步加密（`sync/`）
- 零重写、可单独回退、收益可测
- 风险：NDK 构建链、包体积、崩溃栈可读性

### 动机 D：「想换掉 Compose 的写法」
→ 可以先尝试 **Compose Multiplatform**（桌面端），而不是换到 Flutter。
现有 Compose 代码约 70% 可复用，玻璃/动效层需要平台适配。

---

## 7. 建议

| 优先级 | 建议 | 理由 |
|---|---|---|
| **不建议** | 全量 Rust + Flutter 重写 | 9–13 个月，浏览器核心体验反而变差 |
| **推荐** | 继续当前架构 + 完成性能计划 | 零风险，收益确定 |
| **可评估** | Rust 渐进接入 2–3 个模块 | 风险可控、可回退、可测收益 |
| **看目标** | 若确定要 iOS → 走 KMP，不是 Flutter | 保留原生 WebView |

### 如果你确实想推进，我建议的最小验证

不做全量重写，先做 **2 周技术验证（Spike）**：

1. 用 Flutter 做一个**最小 WebView demo**：加载同一页面，测
   - 滚动帧率（对比 Compose 版）
   - 双指缩放跟手度
   - 中文输入法候选框位置
   - 前后台切换恢复
2. 用 Rust 接一个模块（建议 `reader/` 正文抽取），跑 JNI，测
   - 构建链是否通
   - 包体积增量
   - 崩溃栈可读性

**只有 demo 数据证明 PlatformView 不掉帧，才有继续讨论的前提。** 否则方案在第一步就该被否掉。

---

## 8. 一句话结论

> **Rust + Flutter 不是"更新更好的架构"，它在这个项目上会同时损失 62% 已调校的 UI、
> 丢掉 AGSL 玻璃能力、并在浏览器最核心的滚动/输入上引入 PlatformView 开销。
> 若目标是跨平台，选 KMP；若目标是性能，继续优化现状；若目标是 Rust 能力，渐进接入而非重写。**
