# Luna 依赖栈分析（从许可页 + 反编译交叉核验）

> 依据：用户提供的 Luna「开放源代码许可」页截图 + `/root/workspace/luna-re/`（反编译源码与解包 APK）
> 方法：许可清单逐项对照反编译源码的 import/包名，以及 APK 里的 `lib/*.so` 与 `assets/`
> 注意：**这是 Luna 的清单，不是 Allegro 的**

---

## 0. 一句话结论

Luna 不是一个"浏览器"那么简单——它是 **浏览器 + AI 助手 + Linux 终端 + 代码编辑器** 的复合体，
技术上是「Kotlin/Compose 外壳 + 系统 WebView 渲染 + 多个 Rust 原生库」的混合架构。
它用 **13 个 .so** 把性能敏感的活（广告过滤、数学排版、二维码、加密数据库）压到原生层。

---

## 1. 四层架构（全部有证据）

### 第一层：渲染 —— 系统 WebView / Blink

| 许可项 | 证据 |
|---|---|
| Chromium（BSD-3） | 只是系统 WebView 的许可声明，**不打包** |
| `org/chromium/support_lib_boundary` | AndroidX Webkit 的兼容边界 |

→ 与我们一样：**不自带内核，用系统 WebView**。这是 Android 浏览器唯一现实的选择。

### 第二层：原生 Rust（13 个 .so，从解包 APK 取得）

```
libLunaAdblock.so         广告过滤（Brave adblock-rust）
libratex_ffi.so           数学公式排版（RaTeX）
libzxingcpp_android.so    二维码（ZXing-C++）
libsqlcipher.so           加密 SQLite（SQLCipher）
libsqliteJni.so           SQLite JNI
libmmkv.so                键值存储（腾讯 MMKV）
libBugly_Native.so        崩溃上报（腾讯 Bugly）
libproot_exec.so          ┐
libproot_loader.so        ├ proot：在 Android 里跑完整 Linux 用户态
libpty_bridge.so          ┘ PTY 终端桥接
libandroidx.graphics.path.so   AndroidX 图形
libimage_processing_util_jni.so / libsurface_util_jni.so  相机/图像
```

**这是最关键的一层**：凡是"量大会卡"的都下推到 Rust。
`adblock-rust` 我们已通过 [crates.io](https://crates.io/crates/adblock) 核实为 Brave 的库
（MPL-2.0，最新 0.13.6，约 12k 行 Rust）。

### 第三层：Kotlin 应用层

| 许可项 | 反编译证据 | 用途 |
|---|---|---|
| AndroidX / Jetpack | `androidx/*` 大量 | 基础 |
| Compose | `androidx/compose/*` | UI |
| miuix | 内嵌 + Maven | 玻璃/组件 |
| Hilt / Dagger | `dagger` 21 文件 | DI（我们手写 ServiceLocator） |
| Ktor client | `io/ktor/client` 18 文件 | HTTP（我们用 OkHttp） |
| OkHttp / Okio | 5 文件 | 部分网络 |
| Coil | 6 文件 | 图片加载 |
| Jsoup | 425 文件（含依赖） | HTML 解析 |
| SQLCipher + MMKV | 406 / 49 文件 | 加密数据库 + 快速 KV |
| Timber | 1 文件 | 日志 |
| LeakCanary | debug 依赖 | 内存泄漏检测 |
| Mezzanine | `com/anthonycr/mezzanine` 56 文件 | **编译期把文本资源生成成类** |
| Reorderable | 许可项 | 列表拖拽排序 |
| SharedView Kit | `com/androidex.animation.sharedview` 14 文件 | **传统 View 的共享元素动画**（不是 Compose） |
| Public Suffix List | `assets/PublicSuffixDatabase.list` | 正确切分 eTLD+1 |
| PDFBox-Android | `com/tom_roush` | PDF 渲染 |
| ZXing core | `zxing` 5 文件 | 二维码封装 |
| models.dev | `assets/models-dev-api.json` | **AI 模型目录** |

### 第四层：Web 前端资源（assets/，用 WebView 承载）

```
assets/code-editor/     CodeMirror（代码编辑器，editor.html）
assets/userscript/      Violentmonkey（油猴脚本引擎，vm-injected*.js）
assets/readability/     Mozilla Readability（阅读模式，Readability.js）
assets/fonts/           KaTeX 字体（数学公式）
assets/skills/          builtin + optional（AI 技能）
assets/adblock/ + blocker_resources/   过滤规则与资源替换
assets/default_mount/   proot 的 Linux 根文件系统
```

→ **Luna 把"编辑器/脚本引擎/阅读模式"做成 Web 页面**，借 WebView 的 JS 生态，
而不是在 Kotlin 里重写一遍。这是很聪明的一手。

---

## 2. 与 Allegro 的对比

| 能力 | Luna | Allegro | 差距判断 |
|---|---|---|---|
| 内核 | 系统 WebView | 系统 WebView | 持平 |
| 广告过滤 | **Rust**（adblock-rust） | Kotlin + 倒排索引 | 我们够用，量大后不如原生 |
| 阅读模式 | Mozilla Readability（JS） | 自写 `ReaderExtractor`（Kotlin） | 各有优劣 |
| 用户脚本 | **Violentmonkey**（完整引擎） | 自写 `JsInjector`（简易） | 差距大 |
| 脚本编辑 | CodeMirror | 无 | 缺 |
| 存储 | SQLCipher + MMKV | Room（**未加密**）+ SharedPreferences | **我们弱** |
| DI | Hilt | 手写 ServiceLocator | 我们够用 |
| 网络 | Ktor + OkHttp | OkHttp | 持平 |
| 图片 | Coil | 自己 Bitmap | 够用 |
| 日志 | Timber + **Bugly（上报）** | DiagLog（本地） | **Luna 会上报，我们不上报** |
| 共享元素 | SharedView Kit（View 层） | 无（Compose nav 受限） | 都不是 Compose 方案 |
| 拖拽排序 | Reorderable | 无 | 缺 |
| PDF | PDFBox | 无 | 缺 |
| 二维码 | ZXing-C++ | 无 | 缺 |
| 数学公式 | KaTeX + RaTeX | 无 | 缺 |
| AI | models.dev + skills | 无 | 无此定位 |
| 终端 | proot + PTY | 无 | 无此定位 |

---

## 3. 值得抄的 5 个点（按性价比排序）

### ① JS 模块改用「资源文件 + 代码生成」（Mezzanine 思路，不必引库）

我们现在的 JS 模块是 **Kotlin 里巨大的字符串字面量**：

```kotlin
override fun js(context: JsContext): String = """
    (function(){ ... 200 行 JS ... })()
""".trimIndent()
```

问题：没有语法高亮、转义恶心、改一行要重编译整个模块。
Luna 的做法是把 JS 放 `assets/`，用 Mezzanine 在编译期生成访问类。

**我们可以不用 Mezzanine**：Gradle 里加一个 `buildConfigField` 或简单的资源读取即可，
收益完全一样。

### ② Public Suffix List

`hostOf()` 现在只是简单取 host。正确处理 `co.uk`、`com.cn` 这类后缀需要 PSL
（Luna 直接内置 `assets/PublicSuffixDatabase.list`）。
影响：站点级设置、广告白名单的域名匹配准确性。

### ③ Reorderable 拖拽排序

书签、标签组、用户脚本都能用。**这是真功能，不只是装饰**（我上一轮就建议过）。

### ④ 数据库加密（SQLCipher）

我们的 Room 是明文。书签/历史/站点设置全裸。Luna 用 SQLCipher。
代价：需要换驱动或加密字段，改动不小；收益是隐私。

### ⑤ 空态/引导用 Web 或矢量动画

Luna 有 CodeMirror/KaTeX 这套 Web 资产，说明它**不排斥用 Web 做局部 UI**。
我们的空态是纯文字，如果要美化，可以只做一个静态 SVG/WebP，不必引 Lottie/Rive。

---

## 4. 不值得抄的

| 项 | 原因 |
|---|---|
| **Bugly（腾讯崩溃上报）** | 上传设备与崩溃数据到第三方。**我们没有它，这是优点**，不要为了"功能丰富"加回来 |
| proot + PTY 终端 | 需要自带 Linux rootfs（`default_mount/`），包体与安全风险都极大 |
| models.dev + AI 技能 | 改变产品定位，与"极简浏览器"冲突 |
| SharedView Kit | 是 **View** 层库，不是 Compose；接进来要桥接，违反我们"单引擎"的原则 |
| Hilt | 只有 24 个文件的项目，编译期成本不划算；ServiceLocator 够用 |

---

## 5. 一句话总结

Luna 用「**Rust 做重活 + Web 做富交互 + Kotlin 做壳**」三层分工，把复杂度推给成熟生态；
Allegro 走的是「**全 Kotlin、少依赖、本地优先**」的路线。

两条路都成立，差别在取舍：
Luna 功能多、包大、**有第三方上报**；Allegro 小、干净、可控。
真正值得我们从 Luna 学的只有四点：**JS 资源化、PSL、拖拽排序、数据库加密**。
