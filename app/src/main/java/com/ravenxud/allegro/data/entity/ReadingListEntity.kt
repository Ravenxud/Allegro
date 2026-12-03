package com.ravenxud.allegro.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 1.22.0-P1：**阅读列表**（收起来待读的网页）。
 *
 * 与"离线页"的区别：
 *   - 离线页 = 已保存的可离线内容（占磁盘）
 *   - 阅读列表 = 只存链接和元数据（不占磁盘，需要网络才能读）
 */
@Entity(tableName = "reading_list")
data class ReadingListEntity(
    @PrimaryKey val url: String,
    val title: String,
    val siteName: String = "",
    /** 已读/未读。 */
    val read: Boolean = false,
    /** 阅读进度（0..100），-1 表示未开始。 */
    val progress: Int = -1,
    val addedAt: Long = System.currentTimeMillis(),
    val readAt: Long = 0L,
)
