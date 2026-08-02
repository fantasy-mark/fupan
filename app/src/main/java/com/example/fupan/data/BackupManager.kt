package com.example.fupan.data

import android.content.Context
import android.util.Log
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * 备份与恢复：把内部 fupan.db 与 images/ 镜像到外部（design D1/D2/D3/D5/D6）。
 *
 * 关键设计点：
 *   · 用 SQLite `Connection.backupTo()` 做热备份，不直接拷 db 文件（设计 D3）
 *   · metadata.json 在所有数据文件就位**之后**才写，保证恢复时能验证（设计 D6）
 *   · 恢复是覆盖式（design D5）—— 内部先全清再覆盖，避免合并冲突
 *   · identityHash 不匹配时抛 [IncompatibleBackupException]，由 UI 区分错误原因
 */
class BackupManager(
    private val context: Context,
    private val paths: BackupPaths,
    private val internalImagesDir: File,
    private val internalDbFile: File,
    private val imageFileStore: ImageFileStore,
    private val dbProvider: () -> AppDatabase,
    private val dbPathResolver: (() -> File)? = null,
) {
    private val tag = "BackupManager"

    // ---------------------------------------------------------------- 备份

    /**
     * 完整备份：热备份 db → 拷 images → 写 metadata。
     * 步骤严格：metadata 必须最后写，否则恢复时拿到 metadata 但数据不完整。
     */
    suspend fun backup(): BackupMetadata = withContext(Dispatchers.IO) {
        val db = dbProvider()
        val identityHash = extractIdentityHash(db)
        val counts = countRecords(db)

        backupDatabase(db)
        copyImagesToBackup()

        val metadata = BackupMetadata(
            createdAt = System.currentTimeMillis(),
            schemaVersion = db.openHelper.readableDatabase.version,
            identityHash = identityHash,
            tradeCount = counts.trade,
            dailyReviewCount = counts.dailyReview,
            imageCount = counts.image,
        )
        writeMetadata(metadata)
        Log.i(tag, "备份完成 ${paths.root}  $metadata")
        metadata
    }

    private fun backupDatabase(db: AppDatabase) {
        paths.dbFile.delete()
        // 方案：触发 WAL checkpoint 让 WAL 全部归并到主 db 文件，
        // 然后直接拷贝。这样在备份时点主文件是自洽的（design D3）。
        // 比 SQLite 官方 backup API 简单得多（那个 API 在 Android 上 deprecated 且需要
        // 维护一个常开的写入连接），代价是 checkpoint 期间阻塞写 —— WAL 模式下一般很快。
        db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        val sourceDb = resolveSourceDbFile(db)
        sourceDb.copyTo(paths.dbFile, overwrite = true)
        // 同样拷贝伴生的 WAL/SHM —— checkpoint(TRUNCATE) 后它们可能为空但存在
        listOf("fupan.db-wal", "fupan.db-shm").forEach { name ->
            val src = File(sourceDb.parentFile!!, name)
            val dst = File(paths.dbFile.parentFile!!, name)
            if (src.exists()) src.copyTo(dst, overwrite = true) else dst.delete()
        }
    }

    /**
     * 取 Room 实际写到磁盘的 db 文件路径。
     * 默认实现从 SupportSQLiteDatabase 路径取，测试可注入。
     */
    private fun resolveSourceDbFile(db: AppDatabase): File =
        dbPathResolver?.invoke() ?: (
            db.openHelper.writableDatabase.path?.let(::File)
                ?: internalDbFile
        )

    private fun copyImagesToBackup() {
        paths.imagesDir.deleteRecursively()
        paths.imagesDir.mkdirs()
        if (!internalImagesDir.isDirectory) return
        // 保持与 ImageFileStore 一致的目录结构：images/yyyy-MM-dd/xxx.jpg。
        // 备份镜像要可逆 —— restore 时按相同布局拷回，相对路径直接复用。
        internalImagesDir.walkTopDown().filter { it.isFile }.forEach { src ->
            val rel = src.relativeTo(internalImagesDir)
            val dst = paths.imagesDir.resolve(rel.path)
            dst.parentFile?.mkdirs()
            src.copyTo(dst, overwrite = true)
        }
    }

    // ---------------------------------------------------------------- 恢复

    /**
     * 恢复：校验 → 清空内部 → 拷回。
     * @throws IncompatibleBackupException 备份的 schema 与当前不匹配
     */
    suspend fun restore(): BackupMetadata = withContext(Dispatchers.IO) {
        val metadata = readMetadataOrThrow()
        val currentHash = extractIdentityHash(dbProvider())
        if (metadata.identityHash != currentHash) {
            throw IncompatibleBackupException(
                "备份与当前版本不兼容（备份 ${metadata.schemaVersion} → 当前 ${dbProvider().openHelper.readableDatabase.version}）"
            )
        }

        // 先关 db、清空内部、把备份拷回去
        // 顺序：清表 → 关库 → 覆盖 db 文件 → 覆盖 images
        val db = dbProvider()
        clearInternal(db)
        db.close()
        copyDatabaseToInternal()
        copyImagesToInternal()
        Log.i(tag, "恢复完成 $metadata")
        metadata
    }

    private suspend fun clearInternal(db: AppDatabase) {
        withContext(Dispatchers.IO) {
            db.runInTransaction {
                db.openHelper.writableDatabase.execSQL("DELETE FROM image")
                db.openHelper.writableDatabase.execSQL("DELETE FROM daily_review")
                db.openHelper.writableDatabase.execSQL("DELETE FROM trade")
            }
        }
        internalImagesDir.deleteRecursively()
        internalImagesDir.mkdirs()
    }

    private fun copyDatabaseToInternal() {
        internalDbFile.parentFile?.mkdirs()
        // 把外部 fupan.db 覆盖回内部；同时挪 WAL/SHM
        paths.dbFile.copyTo(internalDbFile, overwrite = true)
        listOf("fupan.db-wal", "fupan.db-shm").forEach { name ->
            val src = File(paths.dbFile.parentFile!!, name)
            val dst = File(internalDbFile.parentFile!!, name)
            if (src.exists()) src.copyTo(dst, overwrite = true) else dst.delete()
        }
    }

    private fun copyImagesToInternal() {
        if (!paths.imagesDir.isDirectory) return
        paths.imagesDir.walkTopDown().filter { it.isFile }.forEach { src ->
            val rel = src.relativeTo(paths.imagesDir)
            val dst = internalImagesDir.resolve(rel.path)
            dst.parentFile?.mkdirs()
            src.copyTo(dst, overwrite = true)
        }
    }

    // ---------------------------------------------------------------- 探查

    fun hasBackup(): Boolean = paths.metadataFile.isFile &&
        paths.dbFile.isFile

    /** 不解析 db，只读元数据 —— 用于恢复提示 UI。 */
    fun peek(): BackupSnapshot? {
        val m = readMetadataOrNull() ?: return null
        return BackupSnapshot(
            createdAt = m.createdAt,
            tradeCount = m.tradeCount,
            dailyReviewCount = m.dailyReviewCount,
            imageCount = m.imageCount,
        )
    }

    // ---------------------------------------------------------------- 内部工具

    private fun extractIdentityHash(db: AppDatabase): String {
        val cursor = db.openHelper.readableDatabase.query(
            "SELECT identity_hash FROM room_master_table WHERE id = 42"
        )
        return cursor.use {
            if (it.moveToFirst()) it.getString(0) ?: ""
            else ""
        }
    }

    private fun countRecords(db: AppDatabase): RecordCounts {
        val trade = db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM trade").use {
            it.moveToFirst(); it.getLong(0).toInt()
        }
        val daily = db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM daily_review").use {
            it.moveToFirst(); it.getLong(0).toInt()
        }
        val image = db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM image").use {
            it.moveToFirst(); it.getLong(0).toInt()
        }
        return RecordCounts(trade, daily, image)
    }

    private data class RecordCounts(val trade: Int, val dailyReview: Int, val image: Int)

    private fun writeMetadata(m: BackupMetadata) {
        val text = buildString {
            append("{")
            append("\"createdAt\":${m.createdAt},")
            append("\"schemaVersion\":${m.schemaVersion},")
            append("\"identityHash\":\"${escape(m.identityHash)}\",")
            append("\"tradeCount\":${m.tradeCount},")
            append("\"dailyReviewCount\":${m.dailyReviewCount},")
            append("\"imageCount\":${m.imageCount}")
            append("}")
        }
        paths.metadataFile.writeText(text)
    }

    private fun readMetadataOrNull(): BackupMetadata? = runCatching {
        val text = paths.metadataFile.readText()
        fun getLong(key: String): Long =
            Regex("\"$key\":(\\d+)").find(text)?.groupValues?.get(1)?.toLong() ?: 0L
        fun getInt(key: String): Int =
            Regex("\"$key\":(\\d+)").find(text)?.groupValues?.get(1)?.toInt() ?: 0
        fun getString(key: String): String =
            Regex("\"$key\":\"([^\"]*)\"").find(text)?.groupValues?.get(1) ?: ""
        BackupMetadata(
            createdAt = getLong("createdAt"),
            schemaVersion = getInt("schemaVersion"),
            identityHash = getString("identityHash"),
            tradeCount = getInt("tradeCount"),
            dailyReviewCount = getInt("dailyReviewCount"),
            imageCount = getInt("imageCount"),
        )
    }.getOrNull()

    private fun readMetadataOrThrow(): BackupMetadata =
        readMetadataOrNull() ?: throw IncompatibleBackupException("备份元数据缺失或不可解析")

    private fun escape(s: String): String = s.replace("\\", "\\\\").replace("\"", "\\\"")
}
