package com.ravenxud.allegro.data

import android.content.Context
import com.ravenxud.allegro.data.model.SearchEngine
import com.ravenxud.allegro.data.model.SearchEngines
import com.ravenxud.allegro.data.model.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.ravenxud.allegro.ai.AiProtocol
import com.ravenxud.allegro.ai.AiEndpoint

/**
 * 轻量设置仓库：主题、搜索引擎。
 * 目前用 SharedPreferences（同步读取、零额外依赖），
 * 若后续需要跨进程/加密再迁 DataStore 或 SQLCipher。
 */
class SettingsRepository(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(readTheme())
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _searchEngineId = MutableStateFlow(
        prefs.getString(KEY_ENGINE, null) ?: SearchEngines.default.id
    )
    val searchEngineId: StateFlow<String> = _searchEngineId.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.name).apply()
        _themeMode.value = mode
    }

    fun cycleTheme(): ThemeMode {
        val next = _themeMode.value.next()
        setThemeMode(next)
        return next
    }

    fun setSearchEngine(id: String) {
        prefs.edit().putString(KEY_ENGINE, id).apply()
        _searchEngineId.value = id
    }

    private val _desktopUa = MutableStateFlow(
        com.ravenxud.allegro.data.model.DesktopUa.fromKey(prefs.getString(KEY_DESKTOP_UA, null)),
    )
    /** 桌面版使用的 UA 平台（macOS / Windows）。 */
    val desktopUa: StateFlow<com.ravenxud.allegro.data.model.DesktopUa> = _desktopUa.asStateFlow()

    fun setDesktopUa(value: com.ravenxud.allegro.data.model.DesktopUa) {
        prefs.edit().putString(KEY_DESKTOP_UA, value.key).apply()
        _desktopUa.value = value
    }

    private val _alwaysDesktop = MutableStateFlow(prefs.getBoolean(KEY_ALWAYS_DESKTOP, false))
    /** 全局「始终请求桌面版」。站点设置可覆盖它。 */
    val alwaysDesktop: StateFlow<Boolean> = _alwaysDesktop.asStateFlow()

    fun setAlwaysDesktop(value: Boolean) {
        prefs.edit().putBoolean(KEY_ALWAYS_DESKTOP, value).apply()
        _alwaysDesktop.value = value
    }

    private val _reduceMotion = MutableStateFlow(prefs.getBoolean(KEY_REDUCE_MOTION, false))
    /** 应用内「减少动画」：与系统设置取或。 */
    val reduceMotion: StateFlow<Boolean> = _reduceMotion.asStateFlow()

    fun setReduceMotion(value: Boolean) {
        prefs.edit().putBoolean(KEY_REDUCE_MOTION, value).apply()
        _reduceMotion.value = value
    }

    private val _textZoom = MutableStateFlow(prefs.getInt(KEY_TEXT_ZOOM, 100))
    /** 页面缩放（百分比，80–140）。 */
    val textZoom: StateFlow<Int> = _textZoom.asStateFlow()

    fun setTextZoom(percent: Int) {
        val clamped = percent.coerceIn(80, 140)
        prefs.edit().putInt(KEY_TEXT_ZOOM, clamped).apply()
        _textZoom.value = clamped
    }

    private val _wallpaperSource = MutableStateFlow(
        com.ravenxud.allegro.data.model.WallpaperSource.fromKey(prefs.getString(KEY_WALLPAPER_SOURCE, null)),
    )
    /** 壁纸来源：默认光斑 / Bing 每日 / 自定义图片。 */
    val wallpaperSource: StateFlow<com.ravenxud.allegro.data.model.WallpaperSource> = _wallpaperSource.asStateFlow()

    fun setWallpaperSource(source: com.ravenxud.allegro.data.model.WallpaperSource) {
        prefs.edit().putString(KEY_WALLPAPER_SOURCE, source.key).apply()
        _wallpaperSource.value = source
    }

    private val _wallpaperUri = MutableStateFlow(prefs.getString(KEY_WALLPAPER, null))
    /** 首页自定义壁纸（content:// URI，空表示用默认光斑）。 */
    val wallpaperUri: StateFlow<String?> = _wallpaperUri.asStateFlow()

    fun setWallpaperUri(uri: String?) {
        prefs.edit().apply {
            if (uri == null) remove(KEY_WALLPAPER) else putString(KEY_WALLPAPER, uri)
        }.apply()
        _wallpaperUri.value = uri
    }

    private val _homeBookmarks = MutableStateFlow(prefs.getBoolean(KEY_HOME_BOOKMARKS, true))
    val homeBookmarksEnabled: StateFlow<Boolean> = _homeBookmarks.asStateFlow()

    fun setHomeBookmarksEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_HOME_BOOKMARKS, value).apply()
        _homeBookmarks.value = value
    }



    /** 更新源：GitHub 仓库 "owner/repo"，留空表示不检查更新。默认指向本项目。 */
    fun updateRepo(): String = prefs.getString(KEY_UPDATE_REPO, DEFAULT_UPDATE_REPO).orEmpty()


    fun setUpdateRepo(value: String) {
        prefs.edit().putString(KEY_UPDATE_REPO, value.trim()).apply()
    }

    fun searchEngine(): SearchEngine =
        SearchEngines.builtIn.firstOrNull { it.id == _searchEngineId.value } ?: SearchEngines.default

    // ------------------------------------------------------------ AI（1.22.0-P2）
    //
    // 隐私说明：API Key 存在 SharedPreferences（明文）。后续应迁到 Keystore 加密。
    // 这是已知技术债，先在设置页明确提示用户。

    private val _aiEnabled = MutableStateFlow(prefs.getBoolean(KEY_AI_ENABLED, false))
    val aiEnabled: StateFlow<Boolean> = _aiEnabled.asStateFlow()

    /** 1.31.0：接口协议（OpenAI 兼容 / Anthropic / Gemini / Ollama）。 */
    private val _aiProtocol = MutableStateFlow(
        AiProtocol.fromName(prefs.getString(KEY_AI_PROTOCOL, null)),
    )
    val aiProtocol: StateFlow<AiProtocol> = _aiProtocol.asStateFlow()

    fun setAiProtocol(value: AiProtocol) {
        _aiProtocol.value = value
        prefs.edit().putString(KEY_AI_PROTOCOL, value.name).apply()
        // 切协议时如果地址还是**上一家的默认值**，自动换成新协议的默认值
        // （用户手动改过的不动）
        val cur = _aiEndpoint.value
        val isDefaultOfSomeProtocol = AiProtocol.entries.any {
            it.defaultBaseUrl == AiEndpoint.normalizeBase(cur)
        }
        if (isDefaultOfSomeProtocol || cur.isBlank()) {
            setAiEndpoint(value.defaultBaseUrl)
        }
    }

    /**
     * 1.31.0：**base 地址**。
     *
     * 老版本存的是完整路径（`…/v1/chat/completions`），读取时归一化成 base，
     * 否则新逻辑会拼成 `…/chat/completions/chat/completions`。
     */
    private val _aiEndpoint = MutableStateFlow(
        AiEndpoint.normalizeBase(
            prefs.getString(KEY_AI_ENDPOINT, null) ?: AiProtocol.CHAT.defaultBaseUrl,
        ),
    )
    val aiEndpoint: StateFlow<String> = _aiEndpoint.asStateFlow()

    private val _aiModel = MutableStateFlow(
        prefs.getString(KEY_AI_MODEL, "gpt-4o-mini") ?: "gpt-4o-mini",
    )
    val aiModel: StateFlow<String> = _aiModel.asStateFlow()

    private val _aiKey = MutableStateFlow(prefs.getString(KEY_AI_KEY, "").orEmpty())
    val aiKey: StateFlow<String> = _aiKey.asStateFlow()

    /** 1.22.0：翻译目标语言。 */
    private val _aiTargetLang = MutableStateFlow(prefs.getString(KEY_AI_LANG, "zh") ?: "zh")
    val aiTargetLang: StateFlow<String> = _aiTargetLang.asStateFlow()

    fun setAiTargetLang(value: String) {
        _aiTargetLang.value = value
        prefs.edit().putString(KEY_AI_LANG, value).apply()
    }

    fun setAiEnabled(value: Boolean) {
        _aiEnabled.value = value
        prefs.edit().putBoolean(KEY_AI_ENABLED, value).apply()
    }

    fun setAiEndpoint(value: String) {
        _aiEndpoint.value = value
        prefs.edit().putString(KEY_AI_ENDPOINT, value).apply()
    }

    fun setAiModel(value: String) {
        _aiModel.value = value
        prefs.edit().putString(KEY_AI_MODEL, value).apply()
    }

    fun setAiKey(value: String) {
        _aiKey.value = value
        prefs.edit().putString(KEY_AI_KEY, value).apply()
    }

    fun aiConfig(): com.ravenxud.allegro.ai.AiConfig = com.ravenxud.allegro.ai.AiConfig(
        enabled = _aiEnabled.value,
        protocol = _aiProtocol.value,
        endpoint = _aiEndpoint.value,
        model = _aiModel.value,
        apiKey = _aiKey.value,
        targetLang = _aiTargetLang.value,
    )

    private fun readTheme(): ThemeMode {
        val raw = prefs.getString(KEY_THEME, null) ?: return ThemeMode.SYSTEM
        return runCatching { ThemeMode.valueOf(raw) }.getOrDefault(ThemeMode.SYSTEM)
    }

    // ---- 隐私 / WebView 行为（2.0.6）----
    private val _javaScriptEnabled = MutableStateFlow(prefs.getBoolean(KEY_JS, true))
    val javaScriptEnabled: StateFlow<Boolean> = _javaScriptEnabled.asStateFlow()
    fun setJavaScriptEnabled(v: Boolean) {
        prefs.edit().putBoolean(KEY_JS, v).apply(); _javaScriptEnabled.value = v
    }

    private val _acceptThirdPartyCookies = MutableStateFlow(prefs.getBoolean(KEY_3P_COOKIES, false))
    val acceptThirdPartyCookies: StateFlow<Boolean> = _acceptThirdPartyCookies.asStateFlow()
    fun setAcceptThirdPartyCookies(v: Boolean) {
        prefs.edit().putBoolean(KEY_3P_COOKIES, v).apply(); _acceptThirdPartyCookies.value = v
    }

    private val _saveFormData = MutableStateFlow(prefs.getBoolean(KEY_SAVE_FORM, true))
    val saveFormData: StateFlow<Boolean> = _saveFormData.asStateFlow()
    fun setSaveFormData(v: Boolean) {
        prefs.edit().putBoolean(KEY_SAVE_FORM, v).apply(); _saveFormData.value = v
    }

    @Suppress("DEPRECATION")
    private val _savePassword = MutableStateFlow(prefs.getBoolean(KEY_SAVE_PWD, true))
    @Suppress("DEPRECATION")
    val savePassword: StateFlow<Boolean> = _savePassword.asStateFlow()
    @Suppress("DEPRECATION")
    fun setSavePassword(v: Boolean) {
        prefs.edit().putBoolean(KEY_SAVE_PWD, v).apply(); _savePassword.value = v
    }

    private val _doNotTrack = MutableStateFlow(prefs.getBoolean(KEY_DNT, false))
    val doNotTrack: StateFlow<Boolean> = _doNotTrack.asStateFlow()
    fun setDoNotTrack(v: Boolean) {
        prefs.edit().putBoolean(KEY_DNT, v).apply(); _doNotTrack.value = v
    }

    /** 新手引导是否已看过（仅首次启动弹一次）。 */
    private val _hasSeenOnboardingV1 = MutableStateFlow(prefs.getBoolean(KEY_ONBOARDING_V1, false))
    val hasSeenOnboardingV1: StateFlow<Boolean> = _hasSeenOnboardingV1.asStateFlow()
    fun setHasSeenOnboardingV1(v: Boolean) {
        prefs.edit().putBoolean(KEY_ONBOARDING_V1, v).apply(); _hasSeenOnboardingV1.value = v
    }

    private companion object {
        const val PREFS = "simple_browser_settings"
        const val KEY_THEME = "theme_mode"
        const val KEY_ENGINE = "search_engine"
        const val KEY_HOME_BOOKMARKS = "home_bookmarks"
        const val KEY_WALLPAPER = "home_wallpaper"
        const val KEY_WALLPAPER_SOURCE = "home_wallpaper_source"
        const val KEY_TEXT_ZOOM = "text_zoom"
        const val KEY_REDUCE_MOTION = "reduce_motion"
        const val KEY_UPDATE_REPO = "update_repo"
        const val DEFAULT_UPDATE_REPO = "Ravenxud/Allegro"
        const val KEY_ALWAYS_DESKTOP = "always_desktop"
        const val KEY_DESKTOP_UA = "desktop_ua"
        const val KEY_AI_ENABLED = "ai_enabled"
        const val KEY_AI_ENDPOINT = "ai_endpoint"
        const val KEY_AI_MODEL = "ai_model"
        const val KEY_AI_PROTOCOL = "ai_protocol"
        const val KEY_AI_KEY = "ai_key"
        const val KEY_AI_LANG = "ai_target_lang"
        const val KEY_JS = "js_enabled"
        const val KEY_3P_COOKIES = "third_party_cookies"
        const val KEY_SAVE_FORM = "save_form_data"
        const val KEY_SAVE_PWD = "save_password"
        const val KEY_DNT = "do_not_track"
        const val KEY_ONBOARDING_V1 = "has_seen_onboarding_v1"
    }
}
