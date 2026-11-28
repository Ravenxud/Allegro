package com.ravenxud.allegro.util

import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/**
 * 全应用共享的 HTTP 客户端（1.8.0）。
 *
 * 改之前项目里有 **4 个独立的 OkHttpClient**：
 * `BingWallpaper` / `DownloadCenter` / `WebDavClient` / `DesktopDocumentFetcher`。
 * 每个都会创建自己的 **Dispatcher（线程池）+ ConnectionPool**，空闲时也占着线程与内存，
 * 而且冷启动时 `DownloadCenter` 会被 `ServiceLocator.init` 强制构造 —— 启动路径上白建一套线程池。
 *
 * 现在的做法（OkHttp 官方推荐）：
 * - **一个基础 client**，共享连接池与调度器；
 * - 需要不同超时/重定向策略时用 `newBuilder()` 派生——派生实例仍然**共用**池与线程。
 *
 * 注意：不要在这里做任何 IO 或读配置，`by lazy` 的首次访问可能在主线程。
 */
object Http {

    /** 基础客户端：保守超时，够所有场景用。 */
    val shared: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    /**
     * 派生出带自定义策略的客户端。
     *
     * 派生实例**共享**连接池与线程池，所以多派生几个不会重复建线程。
     */
    fun derive(
        connectSeconds: Long,
        readSeconds: Long,
        writeSeconds: Long = 30,
        followRedirects: Boolean = true,
        followSslRedirects: Boolean = true,
    ): OkHttpClient = shared.newBuilder()
        .connectTimeout(connectSeconds, TimeUnit.SECONDS)
        .readTimeout(readSeconds, TimeUnit.SECONDS)
        .writeTimeout(writeSeconds, TimeUnit.SECONDS)
        .followRedirects(followRedirects)
        .followSslRedirects(followSslRedirects)
        .build()
}
