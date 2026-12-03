# 进度快照（PROGRESS）

> 保存时间：2026-11-23 23:50（Asia/Shanghai）
> 分支：`refactor/navdisplay-rewrite`（本地领先 origin 51 个提交，**未 push**）
> 最新提交：`6973b6b`（0.98.4 设置页自建外壳修复）
> 当前版本：**0.98.4-beta / versionCode 268**

---

## 1. 当前稳定状态

- **最新可交付 APK**：`/sdcard/Download/DSH-Go/Allegro-0.98.4-beta-debug.apk`
- git 工作区**干净**，无未提交改动
- 构建链：
  ```bash
  export GRADLE_USER_HOME=/opt/gradle-home \
         ANDROID_HOME=/opt/android-sdk \
         JAVA_HOME=/usr/lib/jvm/java-21-openjdk-arm64
  /opt/tools/gradle-9.9.1/bin/gradle :app:assembleDebug \
    -Pandroid.aapt2FromMavenOverride=/opt/aapt2shim/aapt2
  ```
- 单测：107 用例（98 通过 / 9 跳过）；lint：1 error（miuix vendor）+ 109 warnings

## 2. 本轮（0.96.x–0.98.x）完成内容

### 菜单重设计
| 版本 | 内容 |
|---|---|
| 0.94.0 | 消除菜单双层动画 + 抓帧模糊后台化（+latest 门控）|
| 0.94.1 | AnchoredMenu 补齐退出动画 + 去外部阴影 |
| 0.94.2 | SheetRow 统一（heightIn 防裁字 + Body 16sp）|
| 0.94.3–0.94.6 | 按钮配色与按压反馈（最终：偏白 surface 88%，去模糊）|
| 0.96.0–0.96.1 | 主菜单语义分组 → **布局错乱，已回退** |
| 0.96.2 | **回退 0.96.x 分组**，恢复原 SheetPagedGrid 样式 |

### 转场（Luna 逆向驱动）
| 版本 | 内容 | 结果 |
|---|---|---|
| 0.97.0 | 暗化 0.08→0.25 + 曲线换阻尼 easing | 曲线错（320ms 下猛冲）|
| 0.97.1 | **回退曲线**，保留暗化 0.25 | ✅ |
| 0.98.0 | **改真弹簧 `Spring(1.0, 146)`**（Luna 配方）| ✅ 阻尼感/速率解决 |
| 0.98.1 | 二级页首帧不录制 + 顶栏实色兜底 + 场景打点 | ✅ |
| 0.98.2 | 菜单快速退场（200→80ms）| ✅ 其他页顿挫消失 |
| 0.98.3 | 设置页 Binder 调用移出首帧 + 流光动画条件化 | 部分 |
| 0.98.4 | **设置页自建外壳补齐延后录制** | 待验证 |

### 性能优化
- 0.95.0：切标签去主线程 WebView.draw、进度环 Path 缓存、**广告规则索引化**（全表扫→倒排索引）
- 0.98.3：流光 `rememberInfiniteTransition` 改条件创建（**修"跑不到高帧率"**）

## 3. 关键发现（务必记住）

1. **设置页是唯一自建外壳的二级页**
   - `SettingsScreen` 自己实现 `rememberLayerBackdrop` + `AllegroTopBar`，不走 `ScreenScaffold`
   - 任何在 ScreenScaffold 做的优化**都不会自动覆盖设置页**
   - 全项目扫描确认：只有它一个例外

2. **Luna 转场真正的配方**（`gr9.java` 反编译）
   - commit/cancel = **真弹簧 `Spring(1.0, 146)`**，不是 tween
   - programmatic = `Tween(500, 阻尼曲线)`
   - `NavDisplayEffects` 默认 `dimAmount=0.5`、`enableCornerClip=true`、`blockInput=false`

3. **阻尼振荡 easing 不能乱用**
   - 实测 t=0.2 已 0.48、t=0.5 已 0.92（前 40% 走完 84% 行程）
   - 只在长时长（500ms+）可用；320ms 下是负优化

4. **常驻无限动画会锁死帧率**
   - `rememberInfiniteTransition` 无条件创建 → Compose 永不 idle → 跑不到高帧率

5. **子代理在本环境反复失败**（累计 10+ 次）
   - code-reviewer / test-engineer / motion-designer / 临时 subagent 均出现过静默失败
   - 结论：**关键研究自己动手更可靠**，子代理只做辅助

## 4. 场景打点（排查转场用）

日志里搜这些 key：
| key | 含义 |
|---|---|
| `nav-push` | 推入二级页时刻 + 页面名 |
| `nav-frame` | 二级页首次组合时刻 |
| `secondary-backdrop` | 玻璃录制开启时刻 |

`nav-frame - nav-push` = 推入到首帧耗时（真机实测 40–160ms）。

## 5. 待办

**待验证**：
- 0.98.4 设置页卡顿是否消失（需用户真机确认 + 日志看 SETTINGS 是否有配对 nav-frame）

**未实施（已写方案）**：
- `docs/reviews/MENU_REDESIGN.md`：菜单统一材质（Solid/SnapshotGlass/BackdropGlass）、
  AnchoredMenu 材质统一、溢出菜单行样式
- `docs/reviews/UI_REDESIGN.md` P6 剩余：逐页 `contentUnderBar` 确认
- `docs/reviews/perf-full-review.md` 剩余 P1/P2
- 1.0 计划阶段 3（设备分级）/ 4（发布工程）/ 5（合规 values-en、密码加密）

**需要授权**：
- 打 tag / 发 Release（需 GITHUB_TOKEN）

## 6. 关键文件索引

- 交接：`AGENTS.md`、`docs/HANDOFF.md`、`RELEASE_NOTES.md`（逐版，顶部最新）
- 设计规范：`docs/DESIGN_SYSTEM.md`、`docs/ANIMATION_RULES.md`
- 逆向研究：`docs/reviews/LUNA_DEEP_ANALYSIS.md`、`LUNA_SECONDARY_PAGES.md`
- 性能报告：`docs/reviews/perf-full-review.md`、`web-scroll-perf.md`、`search-perf.md`、
  `secondary-transition-perf.md`、`jank-investigation.md`
- 方案（未实施）：`docs/reviews/MENU_REDESIGN.md`、`UI_REDESIGN.md`
- 源码主路径：`app/src/main/java/com/ravenxud/allegro/`
- 转场：`ui/nav/BrowserNav.kt`、`ui/nav/NavDisplayEffects.kt`
- 二级页外壳：`ui/screens/ScreenScaffold.kt`、`ui/screens/SettingsScreen.kt`（自建）
- 玻璃预设：`ui/theme/AllegroGlass.kt`、`ui/design/AllegroComponents.kt`

---

## 7. 后端（已暂停，2026-11-26）

**状态**：P1 已实现并全测试通过，按用户要求暂停在此，不继续 P2–P4。

- 位置：`backend/`（15 个文件）+ `docs/backend/NODE_BACKEND_DESIGN.md`
- 提交：`e275981`
- 测试：35 个全过（17 合并单测 + 18 端到端）
- 实现：零依赖 Node 服务，WebDAV 门面 4 动词 + 同步密钥，客户端**零改动**可接入
- 已验证：PROPFIND 207 / MKCOL 201·405 / PUT 204 / GET 404·200，结构与 `SyncPayload.decode` 一致

**已实现的关键修复**：
1. 目录隐式存在（否则新建组"测试连接"必失败）
2. 读→合并→写在同一事务（防并发丢更新，有回归测试）
3. 解析失败原样透传（不毁数据）

**未开始**：P2 更新分发、P3 规则聚合、P4 墓碑删除传播（设计已在文档里）

**注意**：`backend/` 不参与 Android 构建，`app/` 的任何构建命令都不受影响。

