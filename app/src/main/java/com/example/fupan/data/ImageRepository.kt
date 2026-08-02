package com.example.fupan.data

import android.net.Uri
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.time.LocalDate

/**
 * 图片记录与磁盘文件的唯一管理入口。
 *
 * 所有删除都必须走这里 —— ImageDao 上那些 `Unsafe` 后缀的方法只删数据库行，
 * 单独调用必然留下孤儿文件（design D5）。
 */
class ImageRepository(
    private val imageDao: ImageDao,
    private val fileStore: ImageFileStore,
    private val importer: ImageImporter,
    private val backupMonitor: BackupMonitor,
) {

    fun observe(ownerType: String, ownerId: Long): Flow<List<Image>> =
        imageDao.observeByOwner(ownerType, ownerId)

    fun observeForOwners(ownerType: String, ownerIds: List<Long>): Flow<List<Image>> =
        imageDao.observeByOwners(ownerType, ownerIds)

    /** 首页时间轴用：日复盘图片的 ownerId 就是日期，无法预先枚举，只能整体取。 */
    fun observeAllDailyImages(): Flow<List<Image>> =
        imageDao.observeByType(ImageOwnerType.DAILY)

    /** 相对路径 -> 绝对文件，供 Coil 加载。 */
    fun resolve(relativePath: String): File = fileStore.resolve(relativePath)

    /**
     * 批量导入。按选择顺序追加 sortOrder，接在已有图片之后。
     * 解码失败的单张会被跳过而不影响其余（spec trade-images）。
     */
    suspend fun importAll(
        uris: List<Uri>,
        ownerType: String,
        ownerId: Long,
        date: LocalDate = LocalDate.now(),
    ): Int {
        if (uris.isEmpty()) return 0
        var order = imageDao.maxSortOrder(ownerType, ownerId)
        val now = System.currentTimeMillis()

        val records = uris.mapNotNull { uri ->
            val path = importer.import(uri, date) ?: return@mapNotNull null
            order += 1
            Image(
                relativePath = path,
                ownerType = ownerType,
                ownerId = ownerId,
                sortOrder = order,
                createdAt = now,
            )
        }
        if (records.isNotEmpty()) {
            imageDao.insertAll(records)
            backupMonitor.markDirty()
        }
        return records.size
    }

    /** 单张删除：先删文件再删记录，顺序不可颠倒（design D5）。 */
    suspend fun delete(id: Long) {
        val image = imageDao.getById(id) ?: return
        fileStore.delete(image.relativePath)
        imageDao.deleteByIdUnsafe(id)
        backupMonitor.markDirty()
    }

    /**
     * 孤儿文件扫描：磁盘上有、数据库里没有的文件。
     * 正常路径下不该出现，留作排障与将来的清理入口。
     */
    suspend fun findOrphanFiles(): List<String> {
        val known = imageDao.allPaths().toSet()
        return fileStore.listAllRelativePaths().filterNot { it in known }
    }
}
