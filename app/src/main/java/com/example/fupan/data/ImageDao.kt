package com.example.fupan.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ImageDao {

    @Query(
        "SELECT * FROM image WHERE owner_type = :ownerType AND owner_id = :ownerId " +
            "ORDER BY sort_order ASC, id ASC"
    )
    fun observeByOwner(ownerType: String, ownerId: Long): Flow<List<Image>>

    @Query(
        "SELECT * FROM image WHERE owner_type = :ownerType AND owner_id = :ownerId " +
            "ORDER BY sort_order ASC, id ASC"
    )
    suspend fun getByOwner(ownerType: String, ownerId: Long): List<Image>

    @Query("SELECT * FROM image WHERE owner_type = :ownerType AND owner_id IN (:ownerIds)")
    fun observeByOwners(ownerType: String, ownerIds: List<Long>): Flow<List<Image>>

    @Query("SELECT * FROM image WHERE owner_type = :ownerType ORDER BY owner_id DESC, sort_order ASC")
    fun observeByType(ownerType: String): Flow<List<Image>>

    @Query("SELECT * FROM image WHERE id = :id")
    suspend fun getById(id: Long): Image?

    @Query(
        "SELECT COALESCE(MAX(sort_order), -1) FROM image " +
            "WHERE owner_type = :ownerType AND owner_id = :ownerId"
    )
    suspend fun maxSortOrder(ownerType: String, ownerId: Long): Int

    @Insert
    suspend fun insertAll(images: List<Image>): List<Long>

    @Insert
    suspend fun insert(image: Image): Long

    /**
     * 以下删除方法只删数据库行，不碰磁盘文件。
     * 单独调用必然产生孤儿文件 —— 请走 ImageRepository / TradeRepository 的级联方法（design D5）。
     */
    @Query("DELETE FROM image WHERE id = :id")
    suspend fun deleteByIdUnsafe(id: Long)

    @Query("DELETE FROM image WHERE owner_type = :ownerType AND owner_id = :ownerId")
    suspend fun deleteByOwnerUnsafe(ownerType: String, ownerId: Long)

    /** 孤儿扫描用：取出全部路径与数据库中的记录比对。 */
    @Query("SELECT relative_path FROM image")
    suspend fun allPaths(): List<String>
}
