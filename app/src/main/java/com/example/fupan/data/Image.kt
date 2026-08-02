package com.example.fupan.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** 图片的归属对象类型。 */
object ImageOwnerType {
    const val TRADE = "TRADE"
    const val DAILY = "DAILY"
}

/**
 * 图片附件 —— 多态归属，刻意不建外键（design D5）。
 *
 * 这是本项目最反直觉的一处设计。直觉会想给它加 onDelete = CASCADE，
 * 但那恰恰是错的：
 *
 *     DELETE Trade
 *          ├─► DB 自动删掉 Image 行     ✓
 *          └─► 磁盘上的 jpg 文件？       ✗ 还在，而且行没了再也追溯不到
 *
 * 图片文件的删除必然发生在 Kotlin 代码里（数据库管不到文件系统）。
 * 既然删除路径无论如何都得走 Repository，外键级联不但没有价值，
 * 反而制造了一条「悄悄删行、留下孤儿文件」的旁路。
 *
 * 因此：所有删除必须经由 Repository 的级联方法，
 * 按「查路径 → 删文件 → 事务内删记录」的顺序执行。
 *
 * [relativePath] 只存相对路径（如 images/2026-07-31/<uuid>.jpg），
 * 不含 filesDir 前缀 —— 绝对路径在应用数据迁移或备份恢复后可能变化。
 */
@Entity(
    tableName = "image",
    indices = [Index(value = ["owner_type", "owner_id"])],
)
data class Image(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,

    @ColumnInfo(name = "relative_path")
    val relativePath: String,

    /** [ImageOwnerType] 之一 */
    @ColumnInfo(name = "owner_type")
    val ownerType: String,

    /** TRADE 时为 trade.id；DAILY 时为 daily_review.date（epochDay） */
    @ColumnInfo(name = "owner_id")
    val ownerId: Long,

    @ColumnInfo(name = "sort_order")
    val sortOrder: Int = 0,

    @ColumnInfo(name = "created_at")
    val createdAt: Long,
)
