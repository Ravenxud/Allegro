# 构建与验证（本环境）

## 一条命令

```bash
cd /workspace/SimpleBrowser
export GRADLE_USER_HOME=/opt/gradle-home
/opt/tools/gradle-9.9.1/bin/gradle :app:assembleDebug --console=plain \
  -Pandroid.aapt2FromMavenOverride=/opt/aapt2shim/aapt2
```

产物：`app/build/outputs/apk/debug/app-debug.apk`（约 36 MB，debug 签名）
交付：复制到 `/chat/outputs/Allegro-<version>-debug.apk`

只编译、不出包（更快，约 30–40s）：

```bash
... :app:compileDebugKotlin --console=plain -Pandroid.aapt2FromMavenOverride=/opt/aapt2shim/aapt2
```

---

## 为什么必须带 `-Pandroid.aapt2FromMavenOverride`

本机（PRoot / aarch64）上：

- `dl.google.com` 的 aapt2 依赖拉取会 TLS 握手失败
- SDK 里的 aapt2 是 x86_64，需要 `qemu-x86_64-static` 转译

仓库外的 shim：`/opt/aapt2shim/aapt2`

```sh
#!/bin/sh
exec qemu-x86_64-static /opt/android-sdk/build-tools/37.0.0/aapt2 "$@"
```

不带这个参数会卡在 `compileDebugNavigationResources`，报 `Could not resolve com.android.tools.build:aapt2`。

---

## 工具链版本（不要随意升级/降级）

| 项 | 版本 | 说明 |
|---|---|---|
| JDK | 21（`/usr/lib/jvm/java-21-openjdk-amd64`） | `jvmTarget = JVM_21` |
| Gradle | 9.9.1（`/opt/tools/gradle-9.9.1`） | 检出里**没有** `gradlew` |
| AGP | 9.5.1 | `android.builtInKotlin=false`、`android.newDsl=false` |
| Kotlin | 2.4.21 | KSP 2.3.13 |
| Compose MP | 1.12.2 | 与内嵌 miuix 栈的版本一致，**改它会破坏玻璃栈** |
| compileSdk / target / min | 37 / 36 / 33 | minSdk 33 是 AGSL 的硬要求 |

历史坑：曾因 Compose 1.10 的 JVM 21 字节码与旧 D8 冲突降到 1.9.3；
现在整套已升到 1.12.2 + AGP 9.5.1，**不要再降级**，内嵌玻璃栈依赖 1.12 的 API。

---

## 无法验证的部分（重要）

- **adb 不可用**：`/opt/android-sdk/platform-tools/adb` 在本环境直接 `Illegal instruction`
  → 不能装机、不能截图、不能跑 `gfxinfo`/`dumpsys`
- 单元测试存在但依赖 Robolectric，跑一次较慢；改 UI 时不作为门槛
- 因此：**一切视觉/动效改动只能靠用户截图反馈**，交付时要说清"预期看到什么"

---

## 常见报错

| 报错 | 原因 | 处理 |
|---|---|---|
| `Could not resolve com.android.tools.build:aapt2` | 漏了 shim 参数 | 加 `-Pandroid.aapt2FromMavenOverride=…` |
| `Repeated 'internal'` / `expect 只能用于 MPP` | 内嵌 miuix 源码用了 expect/actual | 已手工合并成 Android 实现，勿再引入 expect |
| `Overload resolution ambiguity between candidates` | 同一包内源码与 Maven 二进制重复（曾误加 `miuix-blur` 依赖） | 只保留源码，不加同名 Maven 依赖 |
| `versionCode` 没变化 | 上一版改版本号的脚本没命中 | 改完 `grep versionName app/build.gradle.kts` 核对，再看 `aapt2 dump badging` 核验产物 |
| `BUILD SUCCESSFUL` 但 APK 没更新 | 用了 `compileDebugKotlin` | 出包必须 `assembleDebug` |

核验产物版本（推荐每次都做）：

```bash
/opt/aapt2shim/aapt2 dump badging app/build/outputs/apk/debug/app-debug.apk | head -1
```

---

## 发布（需要 token，别擅自执行）

`scripts/release.sh <version> <apk>` 会：打 tag → 建 GitHub Release → 上传 APK。
要求环境变量 `GITHUB_TOKEN`，并且会**改动 tag 与 Release 资产**。
未获明确授权不要跑；推送普通提交用 `git push` 即可（remote 已配置）。
