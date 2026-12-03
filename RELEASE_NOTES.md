# 2.0.3-canary（进一步修复标签页管理卡片白屏）

## 问题

打开网页后进入标签页管理，部分卡片仍有概率出现白屏/接近纯白的占位。

## 修复

1. **Image 绘制兜底**：在 `TabSwitcherOverlay.kt` 中，`preview.asImageBitmap()` 后增加尺寸校验（宽/高 <= 0 视为无效），捕获异常并回落到占位。
2. **占位更可见**：无预览兜底不再使用接近白色的 `surfaceVariant` 渐变，改为明显的主题色渐变（primary 0.14f → 0.06f → surfaceContainerHigh 0.9f）+ 更清晰的图标，确保即使兜底也不会被误认为“白屏”。
3. **保留 2.0.2 的兜底链**：`activeShot ?: tab.preview`（活跃卡）/ `tab.preview ?: activeShot`（非活跃卡）+ `fillMissingPreviews` 独立 bitmap 副本。

## 验证

| 项 | 结果 |
|---|---|
| 构建 | ✅ BUILD SUCCESSFUL |
| 单测 | ✅ 108 / 0 失败 |

