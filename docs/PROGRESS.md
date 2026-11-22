# 进度快照（PROGRESS）

> 保存时间：2026-11-22 23:35（Asia/Shanghai）
> 分支：`refactor/navdisplay-rewrite`（本地领先 origin 若干提交，**未 push**）
> 最新提交：`3fe4ec6`（菜单重设计方案文档）
> 当前版本：**0.93.0-beta / versionCode 250**

---

## 1. 当前稳定状态

- **最新可交付 APK**：`/sdcard/Download/DSH-Go/Allegro-0.93.0-beta-debug.apk`
- 构建链：`/opt/tools/gradle-9.9.1` + JDK21 + Android SDK 37 + aapt2 qemu shim
  命令：`GRADLE_USER_HOME=/opt/gradle-home JAVA_HOME=/usr/lib/jvm/java-21-openjdk-arm64 ANDROID_HOME=/opt/android-sdk /opt/tools/gradle-9.9.1/bin/gradle :app:assembleDebug -Pandroid.aapt2FromMavenOverride=/opt/aapt2shim/aapt2`
- 单测：107 用例（98 通过 / 9 跳过），lint：1 error（miuix vendor）+ 109 warnings
- git 工作区干净；本地 commit 全部保存，无未提交改动

## 2. 已完成里程碑

| 阶段 | 版本 | 内容 |
|---|---|---|
| 性能打点 | 0.84.0 | PerfTrace（冷启动/首帧/首开页/掉帧）|
| 启动优化 | 0.84.1–0.84.3 | DiagLog 异步、WebView 预热、ServiceLocator 拆分 |
| 内存稳定 | 0.84.4–0.85.3 | preview LRU+磁盘 WebP、3 个 P0（丢标签/崩溃源）修复 |
| 标签页转场 | 0.85.x–0.88.x | 多次尝试后定为**全分辨率飞行快照**、统一 spring、交叉淡化、快照 tabId 归属+序号门控 |
| UI 大改 | 0.91.2–0.92.3 | P0 玻璃预设 → P1 组件 → P2/P3 首页 → P4 悬浮 Dock → P5 连续曲率 → P6 顶栏统一 |
| 性能优化 | 0.90.x–0.91.0 | 转场 320ms、进度节流、脚本缓存、下载去阻塞、磨砂 GPU 化 |
| Luna 借鉴 | 0.93.0 | 阻尼振荡 easing、sealed Spring 断言、NavDisplayEffects 数据化 |
| 应用图标 | 0.91.1 | 玻璃 A + 浏览器窗口 + 清新渐变（adaptive icon）|

## 3. 关键决策与教训

- **真实 WebView 缩放方案失败**（0.88.0）：挖洞+原生 View 变换导致截图证实不工作，已回退；无 adb 不做复杂转场重构
- **实时玻璃模糊失败**（0.88.3）：GraphicsLayer 录制干扰 WebView 渲染 → 闪屏；对 WebView 用 PixelCopy 是正确取舍
- **磨砂最终决定**（0.88.5）：去掉底栏模糊，改半透明纯色（用户决定）
- **动画规则**：见 `docs/ANIMATION_RULES.md`（HyperOS 风格，全站统一）
- **流程**：每版「构建+单测 → test-engineer 静态审查 → 交付」

## 4. 团队状态（已暂停）

- `code-reviewer`：核心代码审核（报告 docs/reviews/ 下多份）
- `test-engineer`：交付前审查 + 测试健康
- `motion-designer`：动画/UI 方案（菜单方案已完成）
- 全部待命；暂停前 motion-designer 报告 `MENU_REDESIGN.md` 已产出并 commit

## 5. 未完成 / 待办

**用户暂停的工作**：菜单 UI/动画/性能重设计（方案已在 `docs/reviews/MENU_REDESIGN.md`，未实施）
推荐顺序（方案里）：统一动画状态源 → 抓帧后台化/合并 → 即时反馈与绘制态优化 → 视觉 → AnchoredMenu → 溢出菜单

**其他候选**：
- 1.0 计划阶段 3（设备分级）/ 阶段 4（发布工程）/ 阶段 5（合规 values-en、密码加密）
- 报告待办：`docs/reviews/perf-full-review.md` 里 P0×3（主线程 WebView.draw 移除等，部分已做）、
  `web-scroll-perf.md` 的规则索引化、`search-perf.md` 的进度环路径缓存
- tag 只到 v0.73.0-beta；打 tag/Release 需用户授权

## 6. 关键文件索引

- 交接：`AGENTS.md`、`docs/HANDOFF.md`、`RELEASE_NOTES.md`（逐版记录，顶部最新）
- 设计：`docs/DESIGN_SYSTEM.md`、`docs/ANIMATION_RULES.md`、`docs/reviews/UI_REDESIGN.md`
- 逆向：`docs/reviews/LUNA_DEEP_ANALYSIS.md`（565 行取证）
- 性能：`docs/reviews/perf-full-review.md`、`web-scroll-perf.md`、`search-perf.md`、`secondary-transition-perf.md`、`jank-investigation.md`
- 菜单：`docs/reviews/MENU_REDESIGN.md`（待实施）
- 源码主路径：`app/src/main/java/com/ravenxud/allegro/`
