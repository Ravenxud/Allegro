package com.ravenxud.allegro.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.ravenxud.allegro.data.entity.ReadingListEntity
import kotlinx.coroutines.flow.Flow

/** 1.22.0-P1：阅读列表 DAO。 */
@Dao
interface ReadingListDao {

    @Query("SELECT * FROM reading_list ORDER BY read ASC, addedAt DESC")
    fun observeAll(): Flow<List<ReadingListEntity>>

    @Query("SELECT COUNT(*) FROM reading_list WHERE read = 0")
    fun observeUnreadCount(): Flow<Int>

    @Query("SELECT * FROM reading_list WHERE url = :url LIMIT 1")
    suspend fun find(url: String): ReadingListEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ReadingListEntity)

    @Query("UPDATE reading_list SET read = :read, readAt = :readAt WHERE url = :url")
    suspend fun setRead(url: String, read: Boolean, readAt: Long)

    @Query("UPDATE reading_list SET progress = :progress WHERE url = :url")
    suspend fun setProgress(url: String, progress: Int)

    @Query("DELETE FROM reading_list WHERE url = :url")
    suspend fun delete(url: String)

    @Query("DELETE FROM reading_list")
    suspend fun clear()
}
