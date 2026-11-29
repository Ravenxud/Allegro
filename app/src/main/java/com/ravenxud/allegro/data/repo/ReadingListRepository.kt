package com.ravenxud.allegro.data.repo

import com.ravenxud.allegro.data.dao.ReadingListDao
import com.ravenxud.allegro.data.entity.ReadingListEntity
import kotlinx.coroutines.flow.Flow

/** 1.22.0-P1：阅读列表仓库。 */
class ReadingListRepository(private val dao: ReadingListDao) {

    fun observeAll(): Flow<List<ReadingListEntity>> = dao.observeAll()

    fun observeUnreadCount(): Flow<Int> = dao.observeUnreadCount()

    suspend fun isSaved(url: String): Boolean = dao.find(url) != null

    suspend fun add(url: String, title: String, siteName: String = "") {
        dao.upsert(
            ReadingListEntity(
                url = url,
                title = title.ifBlank { url },
                siteName = siteName,
            ),
        )
    }

    suspend fun remove(url: String) = dao.delete(url)

    suspend fun setRead(url: String, read: Boolean) =
        dao.setRead(url, read, if (read) System.currentTimeMillis() else 0L)

    suspend fun setProgress(url: String, progress: Int) =
        dao.setProgress(url, progress.coerceIn(0, 100))

    suspend fun clear() = dao.clear()
}
