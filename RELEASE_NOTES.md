# 2.0.1-canary（修复地址栏加载进度条消失）

## 根因

2.0.0-canary 把进度环抽成了 `CapsuleProgressRing`，内部用 `snapshotFlow` 监听进度变化。
但两个地方都出了问题：

1. **BrowserScreen 传入的闭包**捕获的是普通局部变量 `tab`（`val tab = state.activeTabId?.let { ... }`）；
   `snapshotFlow` 只追踪 **Snapshot State** 的读取，**追踪不到普通变量**。
   所以无论 WebView 报了多少进度，flow 永远只看到初始值。

2. **组件内部**也直接调 `progress()` 而不是通过 `rememberUpdatedState` 包装的引用，
   即使外部闭包修了，内部也需要确保 snapshotFlow 每次读到最新的 lambda。

结果：进度条看起来"消失"了——其实是根本没收到更新。

## 修复

- 闭包改为读取 `state`（`collectAsState` 得来的 Snapshot State），从 `state.tabs` 里按 `activeTabId` 查进度
- 组件内部用 `rememberUpdatedState(progress)` 包装，snapshotFlow 读 `currentProgress()`

## 验证

| 项 | 结果 |
|---|---|
| 构建 | ✅ BUILD SUCCESSFUL |
| 单测 | ✅ 108 / 0 失败 |

## 请验收

打开任意网页，地址栏周围应有**平滑追赶的环形进度**，加载完成后淡出。

