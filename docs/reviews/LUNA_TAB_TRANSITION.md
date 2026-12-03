# Luna 标签页转场实现（逆向取证）

> 依据：`/root/workspace/luna-re/src/sources/defpackage/` 反编译源码
> 方法：按「TabSpringSpec 类名 → 使用者 → 计算函数」取证，不猜类名

---

## 1. 核心发现：自研弹簧物理引擎

`defpackage/xm8.java` 不是调用 Compose 的 `spring()`，而是**自己实现了完整的阻尼振荡解析解**：

```java
public final double a(double d) {   // d = 时间（秒）
    double d2 = gpeVar.a;           // dampingRatio
    double d3 = gpeVar.b;           // stiffness
    double sqrt = Math.sqrt(d3);
    
    // 临界阻尼（dampingRatio = 1）
    if (Math.abs(d2 - 1.0d) < 1.0E-6d) {
        return Math.exp((-sqrt) * d) * sqrt * sqrt * d;
    }
    
    // 过阻尼（dampingRatio > 1）
    if (d2 > 1.0d) {
        double d4 = -sqrt;
        double d5 = (d2 * d2) - 1.0d;
        double sqrt2 = (d2 - Math.sqrt(d5)) * d4;
        double sqrt3 = (Math.sqrt(d5) + d2) * d4;
        ...
    }
    
    // 欠阻尼（dampingRatio < 1）
    double d7 = (-d2) * sqrt;
    double sqrt4 = Math.sqrt(1.0d - (d2 * d2)) * sqrt;
    ...
}
```

**为什么自己写**：Compose 的 `spring()` 是**黑盒**——你给它 dampingRatio/stiffness，
它自己决定"什么时候算收束"。Luna 把弹簧写成**纯数学函数**，然后：

```java
public final float b(float f) {   // f = 当前时间（ms）
    if (xk7.h(f / this.e, 0.0f, 1.0f) < 1.0f) {
        double d = this.f;
        if (d > 0.0d) {
            float c = (float) (c((r8 * r0) / 1000.0f) / d);
            ...
        }
    }
    return 1.0f;
}
```

**用时间采样驱动动画**，速率完全可控。

---

## 2. 转场参数（从 zm8.java 提取）

`zm8.java` 是标签页转场的**参数中心**：

```java
static {
    zke zkeVar = nne.a;
    a = zkeVar;
    b = true;
    e = new xm8(zkeVar.b, 8.0E-4f);   // 主转场弹簧
    f = new xm8(a.a, 0.004f);          // 另一个弹簧
    g = new xm8(a.c, 5.0E-4f);
    h = new xm8(a.d, 5.0E-4f);
    l = 1.0f;
}
```

`nne.a` 是 `zke` 的实例，包含 4 个 `gpe`（TabSpringSpec）：
- `zkeVar.b` —— 主转场（标签页打开/关闭）
- `a.a` —— 另一个（可能是卡片进入）
- `a.c` / `a.d` —— 其他

每个 `gpe` 包含 `dampingRatio` 和 `stiffness`（具体数值在 `nne.a` 里，被混淆）。

---

## 3. 转场结构（从 voa.java 推断）

`voa.java` 是**标签页转场的入口**（协程实现）：

```java
// 转场开始
gpe gpeVar = zm8.a.b;                    // 取主转场弹簧
lvd lvdVar = new lvd(gpeVar.a, gpeVar.b, new Float(8.0E-4f));
Float f8 = new Float(an8Var.i);          // 目标值
this.f = (byte) 2;                       // 进入下一阶段
```

它用**协程 + 状态机**驱动转场（`this.f` 是阶段标记），
每帧计算弹簧位置，更新 UI。

---

## 4. 与 Allegro 的对比

| 维度 | Luna | Allegro |
|---|---|---|
| **弹簧实现** | **自研解析解**（`xm8.java`） | Compose `spring()`（黑盒） |
| **速率控制** | **时间采样**（完全可控） | Compose 决定（不可控） |
| **转场驱动** | **协程 + 状态机** | `updateTransition` + `animateFloat` |
| **参数中心** | `zm8.java`（4 个弹簧规格） | `Motion.kt`（3 个弹簧规格） |
| **截图** | 有（`PixelCopy` 在 `defpackage/` 里） | 有（同样用） |
| **暂停** | 有（`onPause`/`pauseTimers`） | 1.12.3 刚加 |

**关键差距**：Luna 的弹簧是**纯数学函数 + 时间采样**，所以它能精确控制"第 100ms 时缩放多少"。
Allegro 用 Compose 的 `spring()`，速率由 Compose 决定，我们只能调 dampingRatio/stiffness。

---

## 5. 可借鉴的点

### ① 把弹簧写成纯函数（不用 Compose 的 spring）

Luna 的 `xm8.a(d)` 就是**标准阻尼振荡解析解**：

```kotlin
// 临界阻尼（dampingRatio = 1）
fun springPosition(t: Float, stiffness: Float): Float {
    val w = sqrt(stiffness)
    return 1f - (1f + w * t) * exp(-w * t)
}

// 欠阻尼（dampingRatio < 1）
fun springPosition(t: Float, dampingRatio: Float, stiffness: Float): Float {
    val w = sqrt(stiffness)
    val decay = exp(-dampingRatio * w * t)
    val freq = w * sqrt(1f - dampingRatio * dampingRatio)
    return 1f - decay * (cos(freq * t) + (dampingRatio * w / freq) * sin(freq * t))
}
```

然后**用 `withFrameNanos` 自己采样**：

```kotlin
suspend fun animateSpring(
    from: Float, to: Float,
    dampingRatio: Float, stiffness: Float,
    onUpdate: (Float) -> Unit,
) {
    val start = SystemClock.uptimeMillis()
    var frameTime = start
    while (true) {
        withFrameNanos { frameTime = it / 1_000_000 }
        val t = (frameTime - start) / 1000f
        val progress = springPosition(t, dampingRatio, stiffness)
        onUpdate(from + (to - from) * progress)
        if (progress >= 0.999f) break
    }
}
```

**好处**：速率完全可控（你知道第 100ms 时缩放多少），不依赖 Compose 的收束逻辑。

### ② 转场用协程状态机（不用 updateTransition）

Luna 的 `voa.java` 用协程 + 状态机驱动转场，每帧计算位置。
这比 `updateTransition` 更灵活（可以精确控制每帧做什么）。

### ③ 参数集中管理

Luna 的 `zm8.java` 把 4 个弹簧规格集中在一个对象里（`zke`），
转场时直接取，不用到处找参数。

---

## 6. 落地建议

**不要照搬 Luna 的自研引擎**——那是给"需要精确控制每一帧"的场景用的，
我们的转场用 Compose 的 `spring()` 就够了（1.12.1 已调快到 371ms）。

**真正值得抄的是**：
1. **把弹簧写成纯函数**（`Motion.kt` 里加 `springPosition(t, ...)`），
   这样**调试时能看到第 100ms 的值**（现在只能靠感觉）
2. **转场参数集中**（已有 `NavDisplayEffects` / `Motion`，继续收紧）

如果将来需要"精确控制转场的每一帧"（比如共享元素转场），再考虑自研引擎。

---

## 7. 一句话总结

Luna 的标签页转场是**自研弹簧物理引擎 + 时间采样 + 协程状态机**，
把 Compose 的 `spring()` 黑盒打开，自己控制每一帧。
**我们不需要这么做**——Compose 的 spring 已经够用，但可以把弹簧写成纯函数方便调试。
