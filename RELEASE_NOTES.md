# 3.1.0-canary（划词工具 + AI 侧栏对话）

## 新增 ①：划词工具

在网页上**长按选中文字** → 底部弹出工具条：

| 动作 | 行为 |
|---|---|
| 翻译 | 调用已配置的 AI 翻译为中文 |
| 解释 | AI 解释术语/概念/句子 |
| 更多 | 展开：总结 / 改写 / 搜索 / 复制 / 分享 |

**隐私边界**：
- **只上报用户选中的那一小段文本**及其选区矩形
- 不上报 URL、不上报整页正文
- 无痕页不上报
- 工具条默认只有「翻译 / 解释 / 更多」，不自动请求，点击后才发

技术实现：
- 新增 `assets/js/selection-tools.js`（`selectionchange` + `mouseup` 监听）
- 新增 `SelectionToolsModule`（`JsModule` 接口）
- `bridge-prelude.js` 增加 `__sbSelection` 转发（BridgeAuth 校验）
- `TabWebView.Callbacks.onTextSelection` + `WebViewBrowserController.textSelectionFlow`
- 新增 `SelectionToolbar`（悬浮胶囊，跟随选区位置）
- 新增 `SelectionActionsSheet`（底部面板，显示结果）
- `AiService` 增加 `explain()` / `rewrite()`；`translate()` 支持传 config

## 新增 ②：AI 侧栏对话

菜单 → 「AI 对话」：

- **多轮对话**：消息历史保留，可追问
- **页面上下文**：首次发送时抓当前页正文，后续轮次复用
- **页面切换自动清空**：新页面是新对话，不串页
- **无痕页不上报**正文
- 未配置 AI 时引导去设置

技术实现：
- 新增 `AiConversation`（消息历史 + 页面上下文 + 生成状态）
- `AiService.chatTurns()`：支持 Chat / Anthropic / Responses 三协议的消息数组
- 新增 `AiSidebarSheet`（底部 Sheet，含消息气泡 + 输入框）

## 验证

| 项 | 结果 |
|---|---|
| 构建 | ✅ BUILD SUCCESSFUL |
| 单测 | ✅ 99 / 跳过 9 / 失败 0 |
| 真机 | ⚠️ 无 adb |

## 请验收

1. **划词**：在任意网页长按选中一段文字 → 底部弹出工具条
   - 点「翻译」应有结果（需先配好 AI）
   - 点「更多」展开总结/改写/搜索/复制/分享
2. **AI 对话**：菜单 → AI 对话 → 输入问题 → 应有回复；再追问 → 应记得上文
3. **切页面**：打开新网页后 AI 对话应重新开始（不带上一个页面的正文）
4. **无痕页**：划词和 AI 对话都不应发送内容

## 回退

`Allegro-3.0.0-canary-debug.apk`（同目录）

# 3.0.0-canary（移除广告过滤）

## 做了什么

**完整移除网络层广告过滤**，同时保留「元素隐藏」这个用户功能。

### 删除的部分（真正的"广告过滤"）

| 项 | 说明 |
|---|---|
| `adblock/FilterEngine.kt` | 规则解析与匹配引擎 |
| `adblock/AdBlockRepository.kt` | EasyList 订阅、下载更新、拦截统计、站点白名单 |
| 请求拦截 | `shouldBlockRequest` 恒返回 `false`（不再拦截任何请求） |
| 设置项 | 「广告拦截」开关、「规则源」订阅列表、「更新规则」「重置统计」 |
| 菜单项 | 「本站暂停过滤」 |
| 站点设置 | 「本站广告过滤」开关 |
| 统计数据 | 「已拦截 N 条请求」全部失效 |
| 同步/备份字段 | `adblock` / `adblockSites` 不再导出 |

### 保留的部分（不是广告过滤，是用户功能）

**「元素隐藏」**——页面上的「选择元素隐藏」产生的 CSS 规则：

- 纯 `display:none` 注入，**不做任何网络拦截**
- 由用户**主动点选**创建，不订阅规则、不产生统计
- 新增 `ElementHidingStore`：按 **host 归属**存储（原来只有全局规则）
- 新增 `ElementHidingScreen`：按站点分组管理，可逐条删除/整站清除/全部清空
- 首页卡片：从「拦截了 N 个广告」改为「已添加 N 条元素隐藏规则」

> 原「隐私报告」页 100% 由广告统计驱动，删掉后会是空壳，因此**直接替换**为元素隐藏管理页。

### 向后兼容

| 场景 | 行为 |
|---|---|
| 旧「站点规则」备份含 `adblock` 字段 | **忽略该字段，正常导入**（有单测覆盖） |
| 旧 WebDAV 同步包含 `adblock` 字段 | **忽略该字段，正常恢复**（有单测覆盖） |

## 验证

| 项 | 结果 |
|---|---|
| 构建 | ✅ BUILD SUCCESSFUL |
| 单测 | ✅ 99 / 跳过 9 / 失败 0（比上版少 9 个，因为删除了 `FilterEngineTest`） |
| 代码残留 | `grep -i adblock` 只剩 2 条**故意的**兼容注释 |
| 真机 | ⚠️ 无 adb |

## 回退

`Allegro-2.1.1-canary-debug.apk`（同目录）

## 请验收

1. 设置 → 隐私：不再有「广告拦截」「规则源」，只有 JavaScript/Cookie/表单/密码/DNT
2. 网页菜单：不再有「本站暂停过滤」
3. 站点设置：不再有「本站广告过滤」
4. 首页：卡片显示「已添加 N 条元素隐藏规则」，点进去是规则管理页
5. **在网页上长按 → 选择元素隐藏**：规则能创建，刷新后元素仍被隐藏
6. 网站加载不再被拦截（广告会回来，这是预期）

## 下一步

按 `docs/reviews/FEATURE_ROADMAP_3.0.md`：
**S1 扩展与脚本中心** → **S2 AI 划词 + 侧栏对话** → **S3 视频增强 + 智能下载**

# 2.1.1-canary（修复 4 个 UI 回归）

本版只修 bug，不加新功能。

## 1. 底栏地址栏文字消失

**根因**：`textStyle` 只设了 `fontSize`，没设 `color` → 继承 `LocalContentColor`。
在某些主题/壁纸组合下继承到白色，而胶囊底是 `surface`（浅色为白）→ **白底白字**，
看起来就是"字没了"。

**修复**：`textStyle.color = MiuixTheme.colorScheme.onSurface` 显式指定。

## 2. 底栏边框消失

**根因**：`CapsuleProgressRing` 在有进度之前**整段 return**，连轨道都不画。
没有加载时地址栏就是"一块没有边框的纯色"。

**修复**：先无条件画一条淡色静态轨道（`trackColor` 22% 透明度）作为胶囊边框，
再叠进度弧。同时把 `drawWithContent` 改为 `drawBehind`，避免影响子内容绘制。

## 3. 设置搜索栏文字消失、边框不贴合

**根因（两个）**：
- 给 `Box` 和 Miuix `TextField` 都套了 `height(36.dp)`。
  项目 AGENTS.md §5 明确写过：**Miuix 组件套 `height()` 会裁字**，要用 `heightIn(min=…)`。
- `TextField` 自带圆角边框（聚焦时变主色），与我在外层 Canvas 画的 18dp 胶囊半径不一致
  → "边框不贴合"。

**修复**：
- 移除所有固定 `height()`，高度交给 TextField 自身决定
- `TextField` 设透明背景 + 透明边框 + `insideMargin = DpSize(0.dp, 10.dp)`
  → 视觉完全由外层 Canvas 控制，只有一条胶囊描边
- `SearchReservedHeight` 28dp → **44dp**，与真实控件高度匹配，不再遮挡内容

## 4. 标签页当前页边框把标题也圈进去了

**根因**：高亮环画在卡片根容器上，而根容器顶部有 **20dp 的标题留白**
（标题是浮在卡片外面上方的）。

**修复**：改 `drawBehind` → `drawWithContent`（保证画在图片之上），
并把矩形整体下移 `20dp`、高度减去 `20dp` → **只环绕预览图**。

## 验证

| 项 | 结果 |
|---|---|
| 构建 | ✅ BUILD SUCCESSFUL |
| 单测 | ✅ 108 / 跳过 9 / 失败 0 |
| 真机 | ⚠️ 无 adb |

## 回退

`Allegro-2.1.0-canary-debug.apk`（同目录）

## 请验收

1. 底栏地址栏：能看清网址/提示文字，胶囊有细边框
2. 设置页搜索栏：有"搜索设置"占位文字，胶囊边框贴合，不遮挡分类卡片
3. 标签页：当前标签的蓝色边框**只包预览图**，不包上方标题

# 2.1.0-canary（Canvas 视觉改造：搜索栏 / 标签卡 / 菜单 + 三级设置）

## 已完成

### P0 全局交互动画令牌
`Motion.kt` 新增 `object Feedback`，19 个统一反馈令牌（Press / Focus / Toggle / Select /
LongPress / DragLift / DragDrop / Reveal / Dismiss / PageEnter / PageExit / SheetEnter /
SheetExit / ValueChange / Success / Error / Disabled / Loading / PulseHint），全部复用现有
`spec()`/`Duration` 工厂，未新增裸 `tween(`。

### P1 设置搜索栏 Canvas 重绘
`SettingsHeader.kt` 搜索框改为 Canvas 绘制：
- 圆角胶囊底（半径 = 高度/2）+ 竖向渐变
- 1dp 半透明描边
- 顶部 4dp 内高光
- `TextField` 仍负责输入/光标/IME/无障碍（语义未变）
- 高度 36dp，预留 28dp+4dp，不遮挡内容
- 二级分类页 `showSearch=false` 时完全不渲染

### P2 标签页卡片活跃高亮
`TabCard` 新增 Canvas 绘制：活跃标签外圈 2dp 主色描边 + 8dp 柔光，一眼区分当前页。

### P3 菜单视觉装饰
`AppMenu` 内容层新增 Canvas 绘制：顶部主色柔光渐变 + 细分隔线。Sheet 机制、滚动、
点击行为完全未变。

## 未完成（如实说明）

**P4 新手引导：本版未交付。**

原因：引导需要跨 `SettingsRepository` 状态、Canvas 聚光灯坐标采集、步骤状态机三处联动，
在当前代码结构下连续产生编译错误（`rememberCoroutineScope` 作用域、`Composable` 上下文、
重复声明）。为避免把一个无法编译的版本交付出去，已移除该模块并回退相关改动。

**后续可选方案**：把引导做成独立 Activity 或独立 Compose 入口（不侵入 BrowserScreen），
或者用静态说明页替代交互式高亮引导。

## 验证

| 项 | 结果 |
|---|---|
| 构建 | ✅ BUILD SUCCESSFUL |
| 单测 | ✅ 108 / 跳过 9 / 失败 0 |
| 真机 | ⚠️ 无 adb |

## 回退

`Allegro-1.32.2-beta-debug.apk`（同目录）

## 请验收

1. 设置页顶部搜索栏：胶囊形、更紧凑、不遮挡分类卡片
2. 点进任一分类（外观/显示/搜索/浏览/隐私/站点/数据/工具）：应正常显示二级页，无空白
3. 二级页无搜索栏
4. 标签页管理：当前标签卡片有主色描边
5. 菜单：顶部有柔光渐变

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

