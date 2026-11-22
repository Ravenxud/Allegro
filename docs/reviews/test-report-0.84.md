# Allegro 0.84 测试与 Lint 报告

- 日期：2026-11-22
- 代码版本：`0.84.6-beta`（`versionCode 194`）
- 范围：`app/src/test` 静态盘点、`:app:testDebugUnitTest`、`:app:lintDebug`
- 约束：未修改任何源码
- 结果来源：两个 Gradle 任务均由 lead 代跑；测试统计来自 lead 回报，Lint 数字已对照文本报告复核；本报告同时包含对全部测试源码的静态审查

## 1. 单元测试运行结果

执行命令：

```bash
/opt/tools/gradle-9.9.1/bin/gradle :app:testDebugUnitTest --console=plain \
  -Pandroid.aapt2FromMavenOverride=/opt/aapt2shim/aapt2
```

| 指标 | 结果 |
|---|---:|
| Gradle 结果 | `BUILD SUCCESSFUL` |
| 测试类（源码静态盘点） | 20 |
| 测试总数 | 107 |
| 实际执行 | 98 |
| 通过 | 98 |
| 失败 | 0 |
| 错误 | 0 |
| 跳过 | 9 |
| 已执行用例通过率 | **100%（98/98）** |

补充口径：若把跳过用例也放入分母，通过数占总用例数为 91.6%（98/107）；通常“通过率”采用已执行用例口径，即 100%。

### 跳过与失败说明

- `DesktopFetcherIntegrationTest` 有 6 个依赖 `ALLEGRO_DESKTOP_MOCK` 的集成用例。
- `WebDavClientIntegrationTest` 有 3 个依赖 `ALLEGRO_DAV_URL` 的集成用例。
- 两类测试均通过 JUnit `assumeTrue` 在未配置外部环境时跳过，数量正好合计 9 个。因此，本次全绿代表 **98 个实际执行的 JVM 用例通过**，不代表上述真实 HTTP/WebDAV 集成路径已验证。
- 失败用例与失败堆栈：无。

## 2. 测试分布（源码静态盘点）

| 模块 | 测试类数 | `@Test` 数 | 主要覆盖 |
|---|---:|---:|---|
| `desktop` | 5 | 27 | UA/请求头、BaseHref、桌面模式优先级、重定向策略；另有 6 个默认跳过的抓取集成用例 |
| `sync` | 3 | 15 | 同步载荷、WebDAV 配置；另有 3 个默认跳过的 WebDAV 集成用例 |
| `data` | 3 | 14 | 书签 HTML 往返、站点设置、站点规则包 |
| `reader` | 1 | 12 | MHTML 解析、quoted-printable、资源内联、真实 Chromium 样本 |
| `ui` | 4 | 12 | 首页日期、布局宽度、标签分组、玻璃质量降级 |
| `adblock` | 1 | 10 | 域名/片段/例外规则、cosmetic 规则与脚本字符串 |
| `update` | 1 | 6 | 版本解析、预发布排序、更新判断 |
| `util` | 1 | 6 | MiniJson 读写、容错与类型辅助函数 |
| `browser` | 1 | 5 | URL 协议、裸域名、IP/localhost、搜索与空输入 |
| **合计** | **20** | **107** | — |

分布上，`desktop` 数量最多（27，占 25.2%），其次为 `sync`（15）和 `data`（14）。`browser` 仅 5 条，且集中在 `UrlParser`；下载、Room DAO/迁移、WebView 控制器、导航与 JS 注入等核心路径没有对应的直接单元测试类。测试数量只是投入分布，不等于代码覆盖率。

## 3. 测试质量观察

### 做得较好的部分

- **多数测试有真实行为断言，并非只调用方法或检查非空。** 例如 URL 规范化、站点设置继承、版本排序、标签分组、重定向循环与最大跳数均检查具体结果。
- **边界和负向输入较多。** 包括布局断点 599/600/839/840、非法 JSON/schema、非 MHTML 输入、LF-only 报文、非 HTTP 重定向等。
- `MhtmlArchiveTest` 质量相对突出：除合成 MIME 样本外，还使用真实 Chromium 快照，验证中文、图片、CSS、CID 和本地路径清理，能降低“合成样本通过、真实归档失败”的风险。
- `SyncPayloadTest` 覆盖 v1 备份兼容；`BookmarksHtmlTest` 除自身导出/解析往返外，也解析手写的无文件夹 HTML，避免完全依赖对称实现。

### 断言偏弱或名称超出实际验证范围的部分

1. **`FilterEngineTest.cosmetic script is idempotent and escaped` 名实不完全相符。** 输入只有 `.ad`、`#banner`，断言仅检查脚本包含 `__sb_adblock`、`display:none` 和拼接后的选择器；没有执行脚本验证幂等性，也没有引号、反斜杠、换行等特殊选择器来证明转义正确。这是最值得补强的一条。
2. **`GlassQualityTest` 只验证简单枚举映射。** 它能防止降级分支写错，但不涉及 backdrop 是否真实存在、模糊是否生效或视觉效果，不能据此宣称玻璃渲染已验证。
3. **`HomeDateTest.formats date without throwing` 断言较宽。** 只要求结果包含 `11月13日`，未核对完整格式或星期；问候语也只抽样 5 个小时，未系统覆盖所有切换点的两侧。
4. **`LayoutWidthTest` 部分断言接近常量复述。** 断点分类有实际价值，但 `panelWidthDp` 与 `isLarge` 的逐值检查主要锁定数据定义，无法发现 Compose 布局实际使用错误。
5. **往返测试存在共同实现偏差风险。** 同一套 encode/decode 同时写错仍可能往返成功；当前负向样本、旧版本样本和手写 HTML 已缓解一部分，但不能替代外部兼容性样本。
6. **集成路径未在本次运行中执行。** 9 个跳过用例对应真实桌面抓取、重定向/Cookie 与 WebDAV 上传下载/认证；配置和纯策略单测通过不等于网络链路通过。

总体判断：**没有发现大面积“形同虚设”的空测试，但少量测试名称宣称的验证强度高于实际断言；测试覆盖仍偏纯 JVM 逻辑。** `docs/TESTING.md` 也明确列出 instrumentation、UI 截图和性能基线缺失。

## 4. Lint 结果

`:app:lintDebug` 由 lead 代跑，结果为 **`BUILD FAILED`**。原文汇总为 **1 error、109 warnings、3 hints**；完整输出位于 `app/build/intermediates/lint_intermediate_text_report/debug/lintReportDebug/lint-results-debug.txt`。

### 4.1 唯一 Error

- 类型：`SuspiciousCompositionLocalModifierRead`
- 位置：`app/src/main/java/top/yukonga/miuix/kmp/blur/DrawBackdropModifier.kt:985`
- 要点：`onAttach()` 中读取 `LocalRuntimeShaderCache`，只能拿到 attach 当时的值，后续 CompositionLocal 更新不会通过该回调自动通知。
- 归因：位于 `top/yukonga/miuix` 内嵌玻璃栈，不是 `com/ravenxud/allegro` 业务代码。更像**历史 vendor 代码被当前 Compose Lint 规则暴露**，不能据此认定为 0.84 新引入的业务回归。
- 处理建议：优先做该 vendor 文件/规则的精准豁免或 baseline，并保留上游跟踪；不建议为消除 Lint 而随手改写玻璃栈。豁免不等于证明运行时行为正确。

### 4.2 Warning 分类汇总

| 类型 | 数量 | 性质 / 要点 |
|---|---:|---|
| `UnusedResources` | 45 | 未使用字符串等资源；包含 Gecko、旧菜单/导航等明显历史残留，也有较新功能相关资源，清理前需核对引用 |
| `UseKtx` | 36 | `SharedPreferences.edit`、URI/Bitmap 等 KTX 替换建议，以代码风格和一致性债务为主 |
| `ObsoleteSdkInt` | 7 | minSdk 33 后仍保留旧 API 分支、`@RequiresApi` 或 `mipmap-anydpi-v26` |
| `DefaultLocale` | 6 | 下载速度、离线页大小等 `String.format` 未显式指定 Locale |
| `ConfigurationScreenWidthHeight` | 2 | Compose 中仍读 `Configuration.screenWidthDp/screenHeightDp` |
| `AndroidGradlePluginVersion` | 2 | Gradle 与 AGP 有补丁更新；归类为维护提醒，不是功能回归证据 |
| `MonochromeLauncherIcon` | 2 | 两个 adaptive icon 缺 monochrome 层 |
| `ClickableViewAccessibility` | 2 | 自定义触摸 View 未同时实现 `performClick` |
| `CheckResult` | 1 | 忽略 `Rect.intersect` 返回值，见下方重点说明 |
| `OldTargetApi` | 1 | targetSdk 36、compileSdk 37；项目文档说明升 37 留作独立任务 |
| `NewerVersionAvailable` | 1 | OkHttp 有新版本，仅为依赖维护提醒 |
| `DataExtractionRules` | 1 | Manifest 仍使用旧备份配置方式 |
| `StaticFieldLeak` | 1 | `ServiceLocator` 静态持有带 Context 的仓库；实际使用 application Context，需人工确认而非直接当 Activity 泄漏 |
| `NotShrinkingResources` | 1 | release 明确关闭资源收缩，和路线图阶段 4 的发布工程相对应 |
| `ConstantLocale` | 1 | 历史页把 `Locale.getDefault()` 固化到静态日期格式器 |
| **Warning 合计** | **109** | — |

另有 **3 条 Hint**，均为 `AutoboxingStateCreation`（建议用 `mutableIntStateOf`）；它们不计入上述 109 条 Warning。

### 4.3 历史遗留与新引入判断

本次没有上一版 Lint 基线或逐行 Git 归因，因此只能作**基于位置与项目文档的审慎判断**，不能给出精确的新增/存量数量：

- **较明确的历史/存量债务：** vendor 玻璃栈中的唯一 Error；minSdk 33 后的 7 条 `ObsoleteSdkInt`；大部分未使用资源；跨 Repository 的 36 条 `UseKtx`；旧备份配置、targetSdk 36 和未开资源收缩等已有计划或文档说明的项。
- **更像“新规则暴露旧代码”，而非新功能回归：** `SuspiciousCompositionLocalModifierRead`、部分 Compose API/状态提示和新平台图标要求。Lint 工具升级会让旧代码首次出现新类型诊断，不能把“首次看到”直接等同“本次新写入”。
- **需要重点对照近期改动、不能简单归为可忽略旧债：** `WebViewBrowserController.kt:1204` 的 `CheckResult`，以及 `WindowSize.kt` / `MiuixSheet.kt` 的窗口尺寸 API 提示。前者在底栏磨砂截图路径，后者影响窗口尺寸判断，建议结合 0.83→0.84 diff 与真机回归确认。
- **维护噪声与功能问题应分开：** 依赖新版本、KTX 建议和资源清理占大头；它们数量多，但优先级不应高于实际截图逻辑或 CompositionLocal 生命周期问题。

### 4.4 最值得业务关注的一条 Warning

`WebViewBrowserController.kt:1204` 调用 `src.intersect(...)` 后忽略返回值。若原矩形与 DecorView 完全不相交，`Rect` 可保持原值，紧接着的 `src.isEmpty` 就不能可靠识别该情况，可能把不合适的区域交给 PixelCopy，造成底栏磨砂截图失败或异常。它只有 Warning 级别，但比大量风格建议更接近真实功能风险。

## 5. 整体构建健康度

**当前不是“全绿”状态：单元测试绿，Lint 质量门红。**

- 正面：`:app:testDebugUnitTest` 构建成功，98 个实际执行用例全部通过，无失败或错误；纯 JVM 逻辑测试整体有实质断言。
- 阻塞：`:app:lintDebug` 因内嵌 miuix vendor 代码的 1 个 Error 而 `BUILD FAILED`。业务源码没有 Lint Error，但不能把任务整体记为通过。
- 覆盖边界：9 个网络集成用例未实际执行；WebView、Compose UI、数据库迁移等关键 Android 路径仍缺自动化覆盖。
- 建议顺序：先人工确认并处理 `Rect.intersect` 的实际风险；再以精准 vendor baseline/豁免恢复 Lint 质量门；`UnusedResources` 可随阶段 4 资源收缩集中清理，`UseKtx` 等风格项不宜压过功能问题。

综合判断：**核心纯逻辑回归状态良好，但发布工程健康度尚未达标；需要解决/精准豁免 1 个 vendor Lint Error，并对截图 Warning 与未执行集成路径补验证。**
