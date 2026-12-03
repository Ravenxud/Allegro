# 踩过的坑（回归清单）

> 每条都是真实发生过的回归，按"症状 → 根因 → 正确做法"记。
> 改 UI/动效前先扫一遍，能省掉一半返工。

---

## 1. 玻璃渲染成灰板（深浅色都一样）

**症状**：顶栏是一块均匀灰板，底下内容不透。
**根因**：`Modifier` 顺序写反：

```kotlin
.background(bg).layerBackdrop(backdrop)   // ✗ 背景在录制层外面
.layerBackdrop(backdrop).background(bg)   // ✓ 背景被录进层里
```

背景没进层 → 玻璃采样到全透明 → 着色器按空 alpha 输出灰底。
**正确做法**：先 `layerBackdrop`，再 `background`。

---

## 2. 文字被上下切掉

**症状**：地址栏只显示文字中间一横；书签页筛选 Chip 同样。
**根因**：给 Miuix 组件套了固定高度（`TextField` 内部约 56dp，却被 `.height(44.dp)` 压住）。
**正确做法**：不设高度，或 `heightIn(min = …)`。**永远不要**对 `TextField` / `Button` 用 `height()`。

---

## 3. 标题偏右半个按钮宽

**症状**：设置/历史页标题看起来没居中。
**根因**：`Row { 返回钮(44dp); Text(weight(1f), textAlign=Center) }` —— 文本只在"剩余区域"里居中。
**正确做法**：标题单独铺满整行居中，按钮另起一层叠上去（`Box` + `align(Center)` + 左右留 `CircleButton + PagePadding`）。

---

## 4. 点进二级页时首页瞬间消失

**症状**：点设置的同一帧首页就没了，只剩二级页自己的动画。
**根因**：为了省重绘写了 `visible = isHome && !secondaryVisible`，以及
`drawWithContent { if (homeDraw) drawContent() }` —— `secondaryVisible` 在点击当帧就变 true，
首页立刻停止绘制，下面变空白。
**正确做法**：转场期间**首页必须一直在画**。要省成本只能改"画什么"（比如缓存成位图），
**不能改"画不画"** —— 那会破坏空间语义。

---

## 5. `NavTransitions.Modal` 不是"页内再进一层"

**症状**：换 Modal 后进入效果完全不对（像弹层）。
**根因**：Modal 的 `opaqueDepth = 2`，形状与"推入下一层"不同。
**正确做法**：用 `NavTransitions.MiuixDefault`，只覆盖 `motion`（560ms / 取消 320ms）。
要改形状必须自己写 `navGraphicsTransition { transform }`，会牵连预测性返回与边缘滑动，谨慎。

---

## 6. 标签卡"变成两张图"

**症状**：飞行结束时画面一跳，像换了张图。
**根因**：飞行用整窗 PixelCopy（480 宽 + 模糊），卡片用 `WebView.draw()` 的 preview（360 宽、清晰）。
**正确做法**：飞行**也用 `tab.preview`**，落位前后是同一张位图，只剩位置对齐。

---

## 7. 飞行图盖住标题

**症状**：落地后标题被半透明图压住。
**根因**：飞行目标矩形把"卡外标题"也算进高度（`cardWidth/0.72 + 26dp`）。
**正确做法**：目标矩形只取预览框；**网格卡片与飞行矩形必须共用同一份常量**。

---

## 8. "整机都卡"——底栏 PixelCopy 死循环

**症状**：什么都没做也觉得温热、掉帧。
**根因**：`while(true) { PixelCopy(...); delay(260) }` —— 每秒 4 次 GPU 回读，不看场景。
**正确做法**：只在**切标签 / URL 变化 / 加载中**抓（最多再补 2 次），静置时零回读。

---

## 9. 二级页/设置页转场卡顿

**根因**：`layerBackdrop` 每帧把整页重录进硬件图层；`Column + verticalScroll` 一次组合 40+ 行。
**正确做法**：
- 录制节流到 120ms（`LayerBackdropModifier.kt` 里的 `RECORD_INTERVAL_MS`）
- 长页面用 `LazyColumn`（设置页已改成 26 个 item）

---

## 10. 标签页首次打开卡顿 / 缩略图丢失

**根因**三连：
1. `refreshPreviews()` 同步连抓 N 张（首次全空，全部落在同一帧）
2. `capturePreview` 用 `view.width` 判断，后台标签为 0 → 直接 return
3. 预览是 Bitmap，不持久化；重启后必然为空

**正确做法**：每次最多补 3 张 + `postDelayed` 摊帧；用 `measuredWidth` 兜底；UI 上接受"逐步补齐"。

---

## 11. 空白帧 / 首帧闪烁

**症状**：打开标签面板时先白一下。
**根因**：面板打开后才 `captureStub`，回调里才 `setState` 开动画。
**正确做法**：**先抓、先糊、再动画**；抓不到就用预模糊底色兜底，不要让画面空着。

---

## 12. 内嵌源码 vs Maven 二进制重复

**报错**：`Overload resolution ambiguity between candidates: fun rememberLayerBackdrop(...)`
**根因**：把 `miuix-blur` 同时作为 Maven 依赖和源码引入（同包同名）。
**正确做法**：内嵌源码就**不要**再加同包 Maven 依赖。

---

## 13. expect/actual 不能用在纯 Android 工程

**报错**：`'expect' and 'actual' declarations can be used only in multiplatform projects`
**处理**：把 expect 声明删掉、把 androidMain 的 actual 实现合并进同文件（已对 4 个文件做过）。

---

## 14. 版本号"改了但没生效"

**症状**：APK 文件名是新的，装上去版本号还是旧的。
**根因**：`sed`/`python` 替换没命中（例如 revert 后 versionCode 已回退），或只跑了 `compileDebugKotlin`。
**正确做法**：改完 `grep versionName app/build.gradle.kts`，出包后跑
`aapt2 dump badging … | head -1` 核验。

---

## 15. 在 `graphicsLayer` / `drawBehind` 里调用 @Composable

**报错**：`@Composable invocations can only happen from the context of a @Composable function`
**处理**：把 `isSystemInDarkTheme()`、`LocalDensity` 之类的读取提到外层变量，再在 draw 里用。

---

## 附：改动前后自查表

- [ ] 只改了目标那一件事？
- [ ] `assembleDebug` 通过，并核验过 `versionName`？
- [ ] 涉及视觉/动效的，写清"预期看到什么"再交付？
- [ ] 回退方式写进 RELEASE_NOTES？
- [ ] 新增文件是否落在正确的包（内嵌栈在 `top/yukonga/…`，业务在 `com/ravenxud/allegro/…`）？
