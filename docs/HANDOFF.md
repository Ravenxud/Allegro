# 交接说明（HANDOFF）

> 最后更新：**0.88.1-beta / versionCode 218（稳定基线，已本地 commit 04c7eb7）**
> 分支：`refactor/navdisplay-rewrite`（已推送到 `origin`）
> 接手请先读 [../AGENTS.md](../AGENTS.md)，本文是"现在到哪了"。

---

## 1. 一句话状态

浏览器核心（WebView 池、标签、下载、广告过滤、书签/历史、用户脚本、离线页、阅读/朗读、
WebDAV 同步、站点设置）**功能齐备且可编译**；UI 已换成玻璃材质 + 底部合并栏 + 重做的首页与标签页。
**当前阶段：1.0 发布前的优化与合规**（阶段 0–5 见第 5 节）。

---

## 2. 最近 10 个版本做了什么

| 版本 | 内容 |
|---|---|
| 0.83.0 | 设置页加「分组关键词搜索」 |
| 0.82.0 | 标签关闭/重排过渡；进度环加流动光效 |
| 0.81.3 | 回退 Modal；修「点设置瞬间首页消失」（移除首页跳过绘制） |
| 0.81.1–0.81.2 | 转场时长 560ms；误试 Modal（已回退） |
| 0.80.4–0.80.7 | 性能返工：去常驻 PixelCopy、设置页 LazyColumn、layerBackdrop 节流 |
| 0.80.0–0.80.3 | 标签页重设计（卡外标题、0.72 比例、飞行复用 preview） |
| 0.79.x | 标签页动画：清晰缩略图、错峰入场、圆角对齐 |
| 0.77.x | 进度环（胶囊内圈描边 + 流光） |
| 0.75.x | 地址栏并入底栏、删前进键、底栏磨砂（PixelCopy） |
| 0.74.x | 首页重做：壁纸三源、玻璃卡、AI 占位、跟随壁纸明暗 |

逐条细节看 [../RELEASE_NOTES.md](../RELEASE_NOTES.md)（68 节，最新在最上面）。

---

## 3. 已完成（可视为稳定）

- 导航：`NavDisplay` + 转场 560/320ms（形状 = `MiuixDefault`）
- 底栏：地址栏 + 后退/标签数/菜单 + 胶囊内圈进度环（含流光）+ PixelCopy 磨砂（事件驱动）
- 首页：壁纸（默认/Bing 每日/自定义）、隐私/最常访问/书签/AI 占位、跟随壁纸明暗
- 二级页：13 个页面统一 `ScreenScaffold`（玻璃顶栏 + 内容从栏下穿过）
- 标签页：2 列网格、飞行缩略图、关闭与重排动画、卡片菜单、最近关闭
- 设置：`LazyColumn` 26 item + 分组关键词搜索

## 4. 已知限制（写进 1.0 说明或修掉）

| 项 | 现状 | 计划 |
|---|---|---|
| 多语言 | **只有中文** | 1.0 前补 `values-en` |
| WebDAV 密码 | 明文 `SharedPreferences` | 迁 `EncryptedSharedPreferences` |
| WebView 池 | ~~无上限~~ **已有上限**：`maxLive = 4`，超出按 LRU `saveState` 冻结 | 已完成（`WebViewPool.kt`） |
| 标签缩略图 | ~~无上限~~ **已加 LRU 8 张**（`PreviewCache`），不持久化 | 已完成（0.84.4） |
| 渲染进程崩溃 | ~~无兜底~~ **已实现**：`onRenderProcessGone` → `onRendererGone` 重建并记 `renderer-gone` | 已完成 |
| 开源许可 | ~~缺 miuix~~ **已补** Miuix 条目 | 已完成 |
| 无障碍 | `contentDescription` 不全 | 主要按钮补齐 |
| 标签页关闭当前标签 | 新页硬切 | 内容交叉淡入（可选） |

---

## 5. 下一步：1.0 计划

| 阶段 | 内容 | 状态 |
|---|---|---|
| 0 | 打点：冷启动 / 首屏 / 首开页 / 掉帧计数 → DiagLog | **✅ 0.84.0 已完成** |
| 1 | 启动优化 | **✅ 已完成**：0.84.1 DiagLog 异步化、0.84.2 WebView 预热、0.84.3 ServiceLocator 拆分 |
| 2 | 内存稳定 | **✅ 基本完成**：池上限/渲染兜底/preview LRU（0.84.4）均已完成；剩主线程 IO 审计 |
| 3 | 设备分级：低端机关折射 / 关底栏 PixelCopy / 转场缩到 320ms | 未开始 |
| 4 | 发布工程：Baseline Profile、R8 + 资源收缩、CI、1.0.0 版本与 tag | 未开始 |
| 5 | 合规：`values-en`、隐私说明、许可清单、密码加密 | 未开始 |

建议顺序即上表顺序；每阶段完成后更新本文与 `RELEASE_NOTES.md`。

### 0.85–0.87 迭代记录（2026-11-22）

- **0.85.x**：标签页转场优化（主转场强调减速曲线、进出分轨、末端交叉淡化）
- **0.85.2**：修审核发现的 3 个 P0（深链/截断丢标签、SimpleDateFormat 线程安全）
- **0.85.3**：缩略图两级缓存（内存 LRU 8 + 磁盘 WebP 30，隐身不持久化）
- **0.86.x**：标签页层级模型探索（下层缩放方案因性能/触摸回退），最终定为
  **全分辨率飞行快照**（清晰、等比不变形、管理页上层、快照绑 tabId + 抓取序号门控）
- **0.87.x**：UI 迭代四项（卡片层次 / 新建主胶囊 / 顶栏轻玻璃 / 背景渐隐），
  方案 docs/reviews/tab-ui-iteration.md
- **团队与流程**：code-reviewer / test-engineer / motion-designer 三角色；
  每版「构建+单测 → test-engineer 静态审查 → 交付」；审核报告在 docs/reviews/

### 阶段 0 基线（0.84.0 真机首测，2026-11-21）

| 指标 | 冷启 #1 | 冷启 #2 |
|---|---|---|
| 冷启动（首帧） | 205ms | 151ms |
| Application 初始化 | 32ms | 23ms |
| Activity 初始化 | 22ms | 14ms |
| 首开页 | 3ms（误采 about:blank） | 1466ms（百度；约 412ms 是 WebView 创建） |
| 10s 窗口掉帧 | janky 26 / severe 9 / worst 168ms | janky 12 / severe 0 / worst 30ms |

- 冷启动已经很快，**主要优化目标是首开页的 WebView 创建（约 412ms）** → 阶段 1 的预热对着它
- 首启掉帧集中在首页渲染 + 壁纸解码 + 面板抓帧，二次冷启好转
- 后续每版打点复测都记在这里，直接纵向对比

---

## 6. 构建与交付

见 [BUILD.md](BUILD.md)。速记：

```bash
export GRADLE_USER_HOME=/opt/gradle-home
/opt/tools/gradle-9.9.1/bin/gradle :app:assembleDebug --console=plain \
  -Pandroid.aapt2FromMavenOverride=/opt/aapt2shim/aapt2
```

- 无 adb、无截图能力 → 视觉改动必须让用户在真机确认
- 交付：`app-debug.apk` 复制到 `/chat/outputs/Allegro-<version>-debug.apk`
- 版本核验：`/opt/aapt2shim/aapt2 dump badging … | head -1`

---

## 7. 仓库状态

| 项 | 值 |
|---|---|
| remote | `github.com/Ravenxud/Allegro.git`（推送凭据已配置在 remote URL） |
| 分支 | `refactor/navdisplay-rewrite`，跟踪 origin |
| 已推送 | 截至 `0.83.0-beta`（提交 `d2892cb` 附近） |
| tag | 只到 `v0.73.0-beta`，之后 42 个版本未打 tag |
| 版本总量 | 仓库内 130 个（0.22.3 → 0.83.0）；立项至今约 170（早期 ~40 个不在仓库） |
| 代码量 | 169 个 Kotlin 文件 / ~26.5k 行（其中 38 个为内嵌 miuix 玻璃栈） |

打 tag / 发 Release 需要 `GITHUB_TOKEN` 且会动资产 —— **未获授权不要执行**。

---

## 8. 文档索引

| 文档 | 用途 |
|---|---|
| [../AGENTS.md](../AGENTS.md) | 接手第一页：铁律、目录、坑、下一步 |
| [ARCHITECTURE.md](ARCHITECTURE.md) | 分层与数据流 |
| [GOTCHAS.md](GOTCHAS.md) | 15 条真实回归 |
| [BUILD.md](BUILD.md) | 构建与排错 |
| [GLASS_VENDOR.md](GLASS_VENDOR.md) | 内嵌玻璃栈说明 |
| [LUNA_STUDY.md](LUNA_STUDY.md) | Luna 逆向结论（材质/进度条/标签页） |
| [DESIGN_SYSTEM.md](DESIGN_SYSTEM.md) | 组件与令牌 |
| [ANIMATION.md](ANIMATION.md) | 动效令牌与逐项规格 |
| [DECISIONS.md](DECISIONS.md) | ADR |
| [ROADMAP.md](ROADMAP.md) | 迭代路线（部分已被上表取代） |
| [TESTING.md](TESTING.md) | 真机验证清单 |
