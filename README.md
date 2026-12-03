# Allegro

以浏览器为中枢的 Android 复合工具。

不是"只做一件事"的极简浏览器——浏览、阅读、净化、自动化、数据管理五个功能域并列，
但**都不牺牲本机优先**：无账号、无统计、无推送，数据留在设备上。

- **小**：release 包约 3.6 MB，无统计 SDK、无账号体系、无推送
- **一体**：浏览器为中枢，阅读模式、用户脚本、站点规则、离线页、WebDAV 同步都在同一个 App 里
- **快**：标签页 WebView 池化复用，切换不重载
- **安静**：广告过滤（内置规则 + 可订阅）、隐私报告、元素选择器
- **能读**：阅读模式、系统 TTS 朗读、离线页（自包含单文件 HTML，断网可看）
- **按站点做主**：每个域名单独控制 JavaScript / 图片 / 桌面版 / 广告过滤
- **数据是你的**：书签、文件夹、站点设置、偏好可通过任意 WebDAV 同步

## 安装

从 [Releases](https://github.com/Ravenxud/Allegro/releases) 下载最新 APK 直接安装。

- 系统要求：Android 13+（minSdk 33）
- 当前为 beta，使用 debug 或自签名包，覆盖安装会保留数据
- 包名：`com.ravenxud.allegro`

## 构建

```bash
# 环境：JDK 21 + Gradle 9.9.1 + AGP 9.5.1 + compileSdk 37
# 注意：该检出没有 gradlew wrapper，用绝对路径的 gradle
export GRADLE_USER_HOME=/opt/gradle-home
/opt/tools/gradle-9.9.1/bin/gradle :app:assembleDebug --console=plain \
  -Pandroid.aapt2FromMavenOverride=/opt/aapt2shim/aapt2
```

详见 [docs/BUILD.md](docs/BUILD.md)。

若在 aarch64 Linux 上 `aapt2` 无法执行，需要 qemu shim：

```bash
gradle -Pandroid.aapt2FromMavenOverride=/opt/aapt2shim/aapt2 assembleDebug
```

发布流程见 `scripts/release.sh`（打 tag → 建 Release → 上传 APK → 回读校验）。

## 文档

| 文档 | 内容 |
|---|---|
| [AGENTS.md](AGENTS.md) | **给接手 AI 的第一页**：铁律、目录地图、坑索引、下一步 |
| [docs/HANDOFF.md](docs/HANDOFF.md) | 当前状态：已完成 / 已知限制 / 1.0 计划 |
| [docs/BUILD.md](docs/BUILD.md) | 本环境构建、aapt2 shim、无 adb 的验证方式 |
| [docs/GOTCHAS.md](docs/GOTCHAS.md) | 15 条真实回归与正确做法 |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | 分层与模块职责 |
| [docs/DECISIONS.md](docs/DECISIONS.md) | 技术决策记录（ADR） |
| [docs/ROADMAP.md](docs/ROADMAP.md) | 迭代路线 |
| [docs/DESIGN_SYSTEM.md](docs/DESIGN_SYSTEM.md) | **设计系统收口规格**（组件/令牌/页面映射/验收） |
| [docs/DESKTOP_MODE.md](docs/DESKTOP_MODE.md) | 桌面版模式的技术方案 |
| [docs/ANIMATION.md](docs/ANIMATION.md) | 动效令牌与 26 项逐条规格 |
| [docs/GLASS_PLAN.md](docs/GLASS_PLAN.md) | 玻璃材质 + 动效完整方案（v3：Backdrop + 自研 AGSL） |
| [docs/TESTING.md](docs/TESTING.md) | 真机验证清单 |
| [RELEASE_NOTES.md](RELEASE_NOTES.md) | 逐版本变更 |

## 已知限制

- 桌面版模式受 WebView 限制（无法修改 Client Hints），方案见 `docs/DESKTOP_MODE.md`
- WebDAV 密码以明文存于本机 SharedPreferences，请使用应用专用密码
- 无账号体系，跨设备同步依赖你自己的 WebDAV

## 许可

个人项目，未附带开源许可证文件；如需引用请先开 issue 沟通。
