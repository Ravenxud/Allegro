# UI 统一性 + 动效体系研究（含 WebUI 前端评估）

> 状态：研究稿（未动代码）
> 用户授权：底层面大改、可上网查组件库、可用 WebUI 做前端
> 结论：**做「设计系统收口 + 统一动效层」；WebUI 不做前端主体**（理由见 §5）

---

## 0. 结论先行

| 方向 | 判断 |
|---|---|
| UI 一致性 | **有大问题，可量化**：8 种字号、8 种圆角、2 套行组件，26 处用了设计系统外的字号 |
| 动效 | **覆盖不均**：转场/菜单/标签页有动效，列表增删、开关、共享元素几乎空白 |
| 底层重写 | 玻璃层已在 1.0.0 完成（9185 行内嵌 → kyant 单引擎），**下一步该收口"设计令牌 + 动效层"，而不是再换渲染栈** |
| WebUI 前端 | **不建议做主体**（浏览器 App 用自己的 WebView 渲染设置页有致命耦合），仅建议用于「关于/许可/帮助」这类纯文档页 |

---

## 1. UI 一致性盘点（实测数据）

扫描 `app/src/main/java/com/ravenxud/allegro/` 全量：

### 1.1 字号：设计系统 4 档，实际用了 8 档

| 字号 | 出现次数 | 是否在 `TypeScale` |
|---|---|---|
| 13sp | 26 | ✅ Secondary |
| 12sp | 24 | ✅ Caption |
| **15sp** | **14** | ❌ **不在系统** |
| **14sp** | **9** | ❌ **不在系统** |
| 20sp | 2 | ✅ Title |
| 16sp | 2 | ✅ Body/RoW |
| **11sp** | **3** | ❌ **不在系统** |
| 34sp | 1 | ❌ 特例 |

→ **26 处**使用了系统外字号（15/14/11sp）。这正是"看起来不太统一"的直接来源。

### 1.2 圆角：`Shapes` 令牌之外还有 8 种值

```
28dp ×4   24dp ×2   22dp ×1   20dp ×1   18dp ×1   16dp ×2   8dp ×1   6dp ×1
```

### 1.3 组件重复

| 组件 | 现状 |
|---|---|
| `AllegroRow`（design/） vs `SettingRow`（components/） | 两个近似行组件，**后者 0 使用**（1.1.0 已确认） |
| `AllegroCard` vs `GroupedCard` | 两个近似卡片，`GroupedCard` **0 使用** |
| 按钮 | `CircleIconButton` / `AllegroIconButton` / miuix `Button` / `TextButton` 四套并存 |

### 1.4 颜色

- `Color.White` 10 处、`Color.Black` 9 处、`0xAARRGGBB` 字面量 10 个
- 暗色主题下 `Color.White` 直接写死会失效（应走 `MiuixTheme.colorScheme` 或玻璃预设）

### 1.5 结论

一致性问题的根因不是"设计不好"，而是**没有强制的令牌层**：
任何一次改动都可以随手写 `15.sp` / `RoundedCornerShape(22.dp)`，编译器不会拦。

---

## 2. 动效盘点与缺口

### 2.1 已有（做得好）

| 场景 | 实现 | 评价 |
|---|---|---|
| 二级页推入/返回 | `NavSettleSpec.Spring(1.0, 146)` | 真弹簧，物理阻尼 |
| 菜单进出 | `MiuixSheet` spring + 瞬时退场 | 分层清楚 |
| 标签页飞行 | 全分辨率快照 + `lerpRect` | 项目最复杂的动效 |
| 设置页折叠头部 | `tween(240, FastOutSlowIn)` | 1.2.1 刚做 |
| 底栏进度环 | `Animatable` + 条件流光 | 0.98.3 修过掉帧 |

### 2.2 缺口（用户感知明显）

| 缺口 | 现状 | 可用的 API（已确认存在） |
|---|---|---|
| **列表增删动画** | 无（书签/历史/下载删除是硬跳） | `LazyItemScope.animateItem()` ✅ |
| **共享元素** | 无（详情页是整页推入） | `SharedTransitionLayout` + `Modifier.sharedElement` ✅ |
| **内容高度变化** | 无（展开/收起是硬切） | `Modifier.animateContentSize()` ✅ |
| **开关/单选状态过渡** | miuix 自带简单过渡 | 可用 `animateColorAsState` 加强 |
| **按压反馈** | `pressScale` 有，但覆盖不全 | 统一到一处 |
| **滚动联动** | 仅设置页头部 | `LazyListState` 派生状态 |
| **可拖拽排序** | 无 | `AnchoredDraggable` ✅ / 第三方 reorderable |
| **文字溢出** | 直接省略 | `Modifier.basicMarquee()` ✅ |

### 2.3 关键机会

**`SharedTransitionLayout` 已在我们的 Compose 1.12.2 中可用**——这是 1.7 之后稳定的大特性。
用它可以让"书签列表项 → 书签详情"、"标签卡 → 网页"做真正的共享元素转场，
而不是现在的整页推入。这是**感知提升最大的一件事**。

---

## 3. 三条路线

### 路线 A：设计系统收口 + 统一动效层（推荐）

保留 Compose，做两件事：

1. **令牌强制化**：把字号/圆角/间距全部收进 `TypeScale`/`Shapes`/`Spacing`，
   用 `detekt`/lint 自定义规则禁止裸 `sp`/`dp`（或至少 CI 检查）
2. **动效层**：在 `ui/theme/Motion.kt` 之上建 `ui/motion/` 包，
   提供语义化动效：`Modifier.appear()`, `Modifier.pressFeedback()`,
   `listItemAnimation()`, `sharedBounds()` 等

- 风险：低
- 工期：3–5 天
- 收益：一致性彻底解决；动效统一可复用

### 路线 B：WebUI 做前端主体

用 WebView + HTML/CSS/JS 渲染设置页、书签等界面。

- **优点**：CSS 动效生态强、迭代快、设计师友好
- **致命问题（对浏览器 App）**：
  1. **自举悖论**：设置页要靠 WebView 渲染，而 WebView 正是被设置的对象。
     内核坏了 → 进不去设置 → 无法修复
  2. **首帧慢**：Web 初始化 100ms+，与原生转场（320ms 弹簧）节奏对不上
  3. **第三套视觉语言**：已有 Compose + miuix + kyant，再加 Web = 与"统一性"目标相反
  4. **系统集成缺口**：输入法、无障碍、长按菜单、深浅色、字体缩放都要手写
  5. **玻璃/模糊**：`backdrop-filter` 在 Android WebView 有性能代价，且拿不到我们的 kyant 引擎
  6. **包体积**：+web assets
- 结论：**不建议**

### 路线 C：混合（WebUI 只做文档类页面）

只把「关于 / 开源许可 / 帮助说明」这类**静态、低频、无交互状态**的页面做成 WebView。

- 风险：低，但与 A 相比收益很小（这些页面本来就不复杂）
- 建议：**暂不做**，除非将来要放图文帮助文档

---

## 4. 可借鉴的组件库（Maven 实测可用）

| 库 | 最新版 | 用途 | 是否建议引入 |
|---|---|---|---|
| `androidx.compose.animation`（自带） | 1.12.2 | `SharedTransitionLayout`、`animateItem`、`animateContentSize`、`LookaheadScope` | ✅ **零成本，优先用** |
| `androidx.compose.foundation`（自带） | 1.12.2 | `AnchoredDraggable`、`basicMarquee` | ✅ 零成本 |
| `sh.calvin.reorderable` | **3.1.0** | 列表拖拽排序（书签排序、标签组排序） | 需要时引入 |
| `dev.chrisbanes.haze` | 2.1.0 | 备选模糊引擎（1.0.0 评估过，最终选了 kyant） | 暂不 |
| `com.airbnb.android:lottie-compose` | 6.7.1 | 矢量动画（空态插画、引导） | 谨慎（+体积） |
| `app.rive:rive-android` | 11.17.0 | 交互式矢量动画 | 不建议（重） |

**判断**：**优先用 Compose 自带的**——它们零依赖、跟版本走、不会引入第三套语言。
第三方只在"确实做不到"时引入（如拖拽排序）。

---

## 5. 推荐路线（分阶段）

| 阶段 | 内容 | 风险 | 感知收益 |
|---|---|---|---|
| **U1 令牌收口** | 15/14/11sp → 归入 4 档；8 种圆角 → 3 档；删 `SettingRow`/`GroupedCard` 死代码；`Color.White` 走主题 | 低 | 中（"说不出的顺眼"） |
| **U2 列表动效** | 书签/历史/下载/规则源 加 `animateItem()`；增删滑入滑出 | 低 | **高** |
| **U3 共享元素** | `SharedTransitionLayout`：书签卡 → 详情；本站规则 → 站点详情 | 中 | **很高** |
| **U4 微交互** | 统一按压反馈、开关过渡、内容高度 `animateContentSize`、文字 `basicMarquee` | 低 | 中 |
| **U5 滚动联动** | 首页卡片视差、底栏随滚动微缩放 | 中 | 中（易过度，需克制） |

建议顺序：**U1 → U2 → U4 → U3 → U5**（先低成本高确定，再上共享元素）。

---

## 6. 动效设计纪律（防止"过于生硬"重演）

1. **能用弹簧就不用 tween**；必须 tween 时用曲线（`FastOutSlowIn`），不用线性
2. **时长上限**：局部微交互 ≤ 200ms；转场弹簧物理时长 ~500ms（已有规则）
3. **一致性**：同类动作必须同一个 spec（增/删/移动）
4. **不做位移的滚动联动**除非有明确功能意义（避免"花哨但无用"）
5. 每个动效都要能解释"它表达什么"：出现=从哪来，消失=到哪去

---

## 7. 风险

| 风险 | 缓解 |
|---|---|
| 令牌收口改动面广（26 处字号） | 分批按文件做，每批构建 + 真机看 |
| `SharedTransitionLayout` 与 NavDisplay 混用可能冲突 | 先在单个页面试点（书签），成功再推广 |
| `animateItem` 在长列表上有开销 | 只给"可增删"的列表加，不给纯展示列表加 |
| 无 adb，动效只能靠用户真机确认 | 每个阶段独立交付、可回退 |

---

## 8. 一句话总结

**不要再换渲染栈**（玻璃层 1.0.0 刚重写完），也**不要用 WebUI 做前端**（浏览器自举悖论）。
真正缺的是**令牌强制化 + 动效层**：把 26 处野字号收进 4 档、给列表和共享元素补动效，
用 Compose 自带能力就够，零新依赖。
