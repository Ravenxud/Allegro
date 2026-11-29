# Allegro 功能补全方案（含 AI 与无痕模式）

> 状态：**仅方案，未落地**
> 方法：全量静态审计 + 子代理辅助审查
> 数据均来自 `grep` 实测

---

## 一、现有功能盘点（审计结果）

### 已实现（按模块）

| 模块 | 已实现功能 |
|---|---|
| **browser/** | WebView 池化、标签页（增删/排序/分组）、广告过滤、站点设置、窗口打开（target=_blank）|
| **data/** | Room（书签/历史/下载/离线页/标签组/最近关闭）、SettingsRepository（SharedPreferences）|
| **adblock/** | 规则引擎（多订阅）、隐私统计、站点白名单 |
| **sync/** | WebDAV 同步（书签/文件夹/站点设置）|
| **download/** | 下载管理（Blob/普通）、离线页保存 |
| **reader/** | 阅读模式（提取正文）、朗读（TTS）|
| **js/** | 用户脚本（Tampermonkey 风格）、JS 模块化 |
| **desktop/** | 桌面模式（UA 切换）、大屏侧栏 |
| **update/** | 更新检查/下载 |
| **ui/** | 首页（壁纸/隐私报告/最常访问/书签）、标签页管理、设置页（数据驱动）、各二级页 |

### 无痕模式现状

| 项 | 现状 |
|---|---|
| 不写历史 | ✅ `recordHistory` 里 `if (incognito) return` |
| 不持久化预览 | ✅ `previewCache.put(persist = !incognito)` |
| 不写最近关闭 | ✅ 同上 |
| **不写磁盘缓存** | ❌ WebView 默认会写 |
| **不记录 Cookie** | ❌ 默认会存 |
| **不保存表单数据** | ❌ 默认会存 |
| **不记录下载** | ❌ 会写进 Room |

**结论**：无痕模式**只做了"不写历史"**，离真正的无痕（不写任何持久化数据）还有差距。

---

## 二、功能缺口（与主流浏览器对比）

### 高频缺失（用户日常会用到）

| 功能 | 现状 | 可行性 |
|---|---|---|
| **页面内查找** | ❌ 无 | 高（WebView.findAll）|
| **翻译** | ❌ 无 | 中（需网络 API 或本地模型）|
| **截图/长截图** | ❌ 无 | 高（View.draw / PixelCopy）|
| **分享** | ⚠️ 只有日志分享 | 高（系统 Share）|
| **打印** | ❌ 无 | 高（PrintManager）|
| **密码管理** | ❌ 无 | 中（需加密存储）|
| **自动填充** | ❌ 无 | 中（AutofillService）|
| **阅读列表** | ❌ 无（有离线页）| 高（Room 加标记）|
| **桌面快捷方式** | ❌ 无 | 高（ShortcutManager）|
| **夜间模式自动切换** | ⚠️ 手动 | 高（时间/亮度传感器）|

### AI 可接入场景

| 场景 | 技术可行性 | 说明 |
|---|---|---|
| **阅读摘要** | 高 | 阅读模式已提取正文，调 LLM API 生成摘要 |
| **页面翻译** | 高 | 同上，调翻译 API |
| **智能问答** | 中 | 基于当前页内容的问答 |
| **智能填充** | 中 | 表单自动填充（需学习用户习惯）|
| **语音输入** | 高 | 语音识别（Android SpeechRecognizer）|

**注意**：AI 功能需要网络 API 或本地模型，**不能离线**。

---

## 三、无痕模式补全方案

### 目标：真正的无痕（不写任何持久化数据）

| 数据类型 | 当前 | 目标 |
|---|---|---|
| 历史记录 | ✅ 不写 | ✅ 不写 |
| 预览图磁盘 | ✅ 不写 | ✅ 不写 |
| **WebView 磁盘缓存** | ❌ 写 | **禁用** |
| **Cookie** | ❌ 存 | **不存**（或会话结束清除）|
| **表单数据** | ❌ 存 | **不存** |
| **下载记录** | ❌ 写 | **不写**（或标记为无痕）|
| **搜索历史** | ❌ 存 | **不存** |

### 实现路径

```kotlin
// TabWebView.kt
if (incognito) {
    settings.cacheMode = WebSettings.LOAD_NO_CACHE
    CookieManager.getInstance().setAcceptCookie(false)  // 或会话结束清除
    settings.saveFormData = false
    settings.savePassword = false
    // 禁用 DOM Storage（可选，会影响部分网站）
    // settings.domStorageEnabled = false
}
```

**注意**：完全禁用 Cookie 会导致很多网站无法登录。建议：
- **会话 Cookie**：内存中，会话结束清除
- **持久化 Cookie**：不写盘

---

## 四、AI 功能接入方案

### 推荐场景（按价值排序）

| 优先级 | 场景 | 实现方式 |
|---|---|---|
| **P0** | 阅读摘要 | 阅读模式已提取正文 → 调 LLM API → 显示摘要卡 |
| **P0** | 页面翻译 | 同上 → 调翻译 API → 替换正文 |
| **P1** | 智能问答 | 基于当前页内容的问答（需上下文管理）|
| **P1** | 语音输入 | Android SpeechRecognizer → 地址栏语音输入 |
| **P2** | 智能填充 | 表单自动填充（需学习，隐私敏感）|

### 技术架构

```
阅读模式（ReaderExtractor）→ 提取正文
    ↓
AI 服务接口（可插拔）：
    - OpenAI API（需 API Key）
    - 本地模型（可选，需下载模型文件）
    - 其他兼容接口
    ↓
显示结果（Compose 卡片）
```

### 隐私考虑

- **不强制账号**：API Key 由用户自己提供
- **不收集数据**：只发送当前页正文，不发送历史/书签
- **可关闭**：设置页可关闭 AI 功能

---

## 五、分阶段执行方案

### P0：无痕模式补全（零风险）

| # | 项 | 工作量 |
|---|---|---|
| P0-1 | WebView 无痕配置（缓存/Cookie/表单）| 小 |
| P0-2 | 下载记录标记为无痕 | 小 |
| P0-3 | 搜索历史不写 | 小 |

### P1：高频功能补全

| # | 项 | 可行性 |
|---|---|---|
| P1-1 | 页面内查找 | 高（WebView.findAll）|
| P1-2 | 截图/长截图 | 高（View.draw）|
| P1-3 | 分享（网页/图片）| 高（系统 Share）|
| P1-4 | 打印 | 高（PrintManager）|
| P1-5 | 阅读列表 | 高（Room 加标记）|

### P2：AI 功能接入

| # | 项 | 说明 |
|---|---|---|
| P2-1 | AI 服务接口（可插拔）| 定义接口，支持 OpenAI/本地模型 |
| P2-2 | 阅读摘要 | 阅读模式 → AI → 摘要卡 |
| P2-3 | 页面翻译 | 同上 → 翻译 |
| P2-4 | 语音输入 | Android SpeechRecognizer |

### P3：高级功能

| # | 项 | 说明 |
|---|---|---|
| P3-1 | 密码管理 | 需加密存储 |
| P3-2 | 自动填充 | AutofillService |
| P3-3 | 桌面快捷方式 | ShortcutManager |
| P3-4 | 夜间模式自动切换 | 时间/亮度传感器 |

---

## 六、验收标准

| 项 | 验收方法 |
|---|---|
| 无痕模式 | 新建无痕标签 → 浏览 → 关闭 → 检查无历史/缓存/Cookie 残留 |
| 页面内查找 | 打开网页 → 查找 → 高亮匹配项 |
| 截图 | 打开网页 → 截图 → 保存到相册 |
| 分享 | 打开网页 → 分享 → 系统分享面板 |
| 打印 | 打开网页 → 打印 → 系统打印预览 |
| 阅读列表 | 添加网页 → 阅读列表 → 离线可读 |
| AI 摘要 | 阅读模式 → 摘要 → 显示 AI 生成的摘要 |
| AI 翻译 | 阅读模式 → 翻译 → 显示翻译后的正文 |
| 语音输入 | 地址栏 → 语音输入 → 识别为文字 |

---

## 七、风险与不做的事

**不做**：
- 不引入新的统计/崩溃上报 SDK
- 不加强制账号（AI 功能由用户自己提供 API Key）
- 不收集用户数据（AI 只发送当前页正文）

**风险**：
- AI 功能需要网络，**不能离线**
- 密码管理需要**加密存储**（Room 现在是明文）
- 自动填充需要 **AutofillService**（系统级权限）

---

## 八、技术实现细节

### 1. 无痕模式的具体改法

#### TabWebView.kt（无痕配置）

```kotlin
// 在 init 里加：
if (incognito) {
    // 不写磁盘缓存
    settings.cacheMode = WebSettings.LOAD_NO_CACHE
    // 不保存表单数据
    settings.saveFormData = false
    @Suppress("DEPRECATION")
    settings.savePassword = false
    // Cookie：会话 Cookie 内存中，不写盘
    CookieManager.getInstance().apply {
        setAcceptCookie(true)
        setAcceptThirdPartyCookies(this@TabWebView, false)  // 禁第三方
        // 会话结束清除所有 Cookie
        removeAllCookies(null)
        flush()
    }
}
```

#### 下载记录标记

```kotlin
// DownloadEntity 加字段
val incognito: Boolean = false

// 无痕标签的下载不持久化（或标记后定期清理）
if (!incognito) {
    repository.insert(entity)
}
```

### 2. 页面内查找（WebView.findAll）

```kotlin
// BrowserController.kt
fun findInPage(query: String) {
    activeView()?.findAll(query)
}

// BrowserScreen.kt 加查找栏
var findQuery by remember { mutableStateOf("") }
if (findQuery.isNotEmpty()) {
    controller.findInPage(findQuery)
}
```

### 3. 截图（View.draw / PixelCopy）

```kotlin
// 长截图：滚动到底部，逐屏拼接
fun captureFullPage(view: WebView, onDone: (Bitmap) -> Unit) {
    val fullHeight = view.contentHeight * view.scale
    val bitmap = Bitmap.createBitmap(view.width, fullHeight.toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    view.draw(canvas)  // 注意：只画可见部分，长截图需要滚动拼接
}
```

### 4. 分享（系统 Share）

```kotlin
fun sharePage(url: String, title: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, "$title\n$url")
    }
    context.startActivity(Intent.createChooser(intent, "分享网页"))
}
```

### 5. 打印（PrintManager）

```kotlin
fun printPage(view: WebView) {
    val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
    val adapter = view.createPrintDocumentAdapter("document")
    printManager.print("Allegro", adapter, null)
}
```

### 6. AI 服务接口（可插拔）

```kotlin
interface AiService {
    suspend fun summarize(text: String): String
    suspend fun translate(text: String, targetLang: String): String
}

// OpenAI 实现（示例）
class OpenAiService(private val apiKey: String) : AiService {
    override suspend fun summarize(text: String): String {
        // 调 OpenAI API
    }
}
```

---

## 九、子代理审计补充
## 八、子代理审计补充

待子代理报告补充：
- 现有功能的详细盘点
- 无痕模式的具体缺口
- AI 可接入点的技术细节
