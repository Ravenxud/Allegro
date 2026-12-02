# 2.0.3-canary（修复标签页管理“之前打开的标签页”白卡）

## 问题

打开新网页后进入标签页管理器，**之前打开过的标签页**卡片概率性完全白屏。

## 根因

打开标签页管理器时（`BrowserScreen.kt`）会做两步兜底：

1. `primePreviewsSync()` —— 只从**内存 LRU** 回填 `tab.preview == null` 的标签
2. `fillMissingPreviews(full)` —— 把**当前页整窗截图**填给所有仍缺图的标签

当旧标签的预览被 LRU 淘汰（内存紧张/标签多时很常见），`primePreviewsSync()` 查内存 miss 就跳过；紧接着 `fillMissingPreviews()` 把**当前活动页的截图**（打开新网页时往往是白的 about:blank/加载中页）写进了这些旧标签的 `preview`。于是旧标签卡片就显示成了当前页的白图。

日志里能看到用户在 `08:23:12 open-tab about:blank` 后很快又去打开了管理器，符合这个时序。

## 修复

- [`WebViewBrowserController.fillMissingPreviews()`](allegro/SimpleBrowser/app/src/main/java/com/ravenxud/allegro/browser/WebViewBrowserController.kt)：**只兜底真正的空白标签**（`url` 为空或 `about:blank`）。有真实 URL 但缺预览的旧标签，不再用当前页截图覆盖，而是留给 `refreshPreviews()` 异步从磁盘/重抓恢复；显示占位符也比显示错误白图好。
- [`WebViewBrowserController.primePreviewsSync()`](allegro/SimpleBrowser/app/src/main/java/com/ravenxud/allegro/browser/WebViewBrowserController.kt)：内存 miss 时**同步读磁盘 WebP**（480px 预览很小，同步读可接受），解码后通过 `previewCache.put(..., persist=false)` 转 565 入内存再回填 TabState。这样被 LRU 淘汰但磁盘还在的预览能在面板显示前恢复。

## 验证

| 项 | 结果 |
|---|---|
| 构建 | ✅ BUILD SUCCESSFUL |
| 单测 | ✅ 108 / 0 失败 |

