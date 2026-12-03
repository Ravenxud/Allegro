package com.ravenxud.allegro.di

import android.content.Context
import com.ravenxud.allegro.data.AppDatabase
import com.ravenxud.allegro.data.SettingsRepository
import com.ravenxud.allegro.data.site.SiteSettingsRepository
import com.ravenxud.allegro.data.UserScriptStore
import com.ravenxud.allegro.data.repo.BookmarkRepository
import com.ravenxud.allegro.data.repo.DownloadRepository
import com.ravenxud.allegro.download.DownloadCenter
import com.ravenxud.allegro.sync.SyncRepository
import com.ravenxud.allegro.update.UpdateRepository
import com.ravenxud.allegro.data.repo.HistoryRepository
import com.ravenxud.allegro.data.repo.TabGroupRepository
import com.ravenxud.allegro.data.repo.TabsRepository

/**
 * 手写单例容器，替代 Hilt。
 *
 * 0.84.3 起重对象改为 `by lazy`：启动期只建首帧/首控必需的那几个
 * （settings / database / 首控仓库），其余（sync / update / userScriptStore 等）
 * 推迟到第一次访问才建。
 *
 * 为什么：基线里 Application.onCreate 的 23–32ms 几乎全在一次性建 13 个对象
 * （Room builder、OkHttp 客户端等），其中 sync / update / userScriptStore
 * 首屏根本用不到。拆分后冷启动只付必需成本，其余摊到使用时。
 */
object ServiceLocator {

    @Volatile
    private var initialized = false

    lateinit var appContext: Context
        private set

    val database: AppDatabase by lazy { AppDatabase.get(appContext) }

    val settingsRepository: SettingsRepository by lazy { SettingsRepository(appContext) }

    /** 1.22.0-P1：阅读列表仓库。 */
    val readingListRepository: com.ravenxud.allegro.data.repo.ReadingListRepository by lazy {
        com.ravenxud.allegro.data.repo.ReadingListRepository(database.readingListDao())
    }

    /** 1.22.0-P2：AI 会话状态（跨页面，扛 Activity 重建）。 */
    val aiSession: com.ravenxud.allegro.ai.AiSession by lazy {
        com.ravenxud.allegro.ai.AiSession()
    }

    /** 3.1：AI 侧栏对话（带页面上下文的多轮对话）。 */
    val aiConversation: com.ravenxud.allegro.ai.AiConversation by lazy {
        com.ravenxud.allegro.ai.AiConversation()
    }

    /** 1.22.0-P2：AI 服务（可插拔，配置变更时实时生效）。 */
    val aiService: com.ravenxud.allegro.ai.AiService by lazy {
        com.ravenxud.allegro.ai.MultiProtocolAiService(
            configProvider = { settingsRepository.aiConfig() },
        )
    }

    val tabsRepository: TabsRepository by lazy {
        TabsRepository(database.tabDao(), database.closedTabDao())
    }

    val tabGroupRepository: TabGroupRepository by lazy {
        TabGroupRepository(database.tabGroupDao())
    }

    val historyRepository: HistoryRepository by lazy {
        HistoryRepository(database.historyDao())
    }

    val bookmarkRepository: BookmarkRepository by lazy {
        BookmarkRepository(database.bookmarkDao())
    }

    val downloadRepository: DownloadRepository by lazy {
        DownloadRepository(database.downloadDao())
    }

    val downloadCenter: DownloadCenter by lazy {
        DownloadCenter(appContext, downloadRepository)
    }

    /** 3.0：元素隐藏规则（原广告过滤的本地 CSS 规则部分）。 */
    val elementHidingStore: com.ravenxud.allegro.data.ElementHidingStore by lazy {
        com.ravenxud.allegro.data.ElementHidingStore(appContext)
    }

    val userScriptStore: UserScriptStore by lazy { UserScriptStore(appContext) }

    val siteSettingsRepository: SiteSettingsRepository by lazy {
        SiteSettingsRepository(appContext)
    }

    val syncRepository: SyncRepository by lazy {
        SyncRepository(
            appContext,
            bookmarkRepository,
            siteSettingsRepository,
            settingsRepository,
        )
    }

    // updateRepository 需要 rebind（设置里可改更新源）。
    // 用 backing field + 惰性 getter：绝不在属性初始化器里访问 appContext / settingsRepository，
    // 否则在 init() 之前任何一次类加载都可能触发 UninitializedPropertyAccessException → 点图标就闪退。
    @Volatile
    private var _updateRepository: UpdateRepository? = null

    val updateRepository: UpdateRepository
        get() = _updateRepository ?: synchronized(this) {
            _updateRepository ?: UpdateRepository(appContext, settingsRepository.updateRepo())
                .also { _updateRepository = it }
        }

    /** 更新源变更后重建仓库实例。 */
    @Synchronized
    fun rebindUpdateRepo(repo: String) {
        _updateRepository = UpdateRepository(appContext, repo)
    }

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            appContext = context.applicationContext
            // 只强制建首帧/首控必需的：settings（主题/引擎）、database 与首控仓库
            settingsRepository
            database
            tabsRepository
            historyRepository
            siteSettingsRepository
            tabGroupRepository
            elementHidingStore
            updateRepository  // 惰性建（此刻 appContext 已就绪）
            // 1.8.0：**不再强制建 downloadCenter**——它会新建 OkHttp 派生客户端并注册接收器，
            // 而下载只在用户主动下载时才需要。改成首次使用时再建（by lazy 已保证）。
            initialized = true
        }
    }
}
