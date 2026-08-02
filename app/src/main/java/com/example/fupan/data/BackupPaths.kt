package com.example.fupan.data

import android.content.Context
import java.io.File

/**
 * 备份目录布局（design D1）。
 *
 * 应用专属外部存储 `getExternalFilesDir(null)` 在 Android 10+ Scoped Storage
 * 下完全免权限，卸载时**可能**被系统保留（取决于用户是否勾「清除数据」）。
 *
 * 不要从这里 `delete()` —— 这是 Android 系统而非应用控制的资源。
 */
class BackupPaths private constructor(
    val root: File,
) {
    val dbFile: File = root.resolve("fupan.db")
    val imagesDir: File = root.resolve("images")
    val metadataFile: File = root.resolve("metadata.json")

    init {
        root.mkdirs()
        imagesDir.mkdirs()
    }

    companion object {
        const val BACKUP_DIR = "backup"

        /** 生产：使用应用专属外部存储。卸载时仍可能存在。 */
        fun create(context: Context): BackupPaths =
            BackupPaths(
                (context.getExternalFilesDir(null) ?: context.filesDir)
                    .resolve(BACKUP_DIR)
            )

        /** 测试：直接以指定根目录构造。 */
        internal fun forTest(externalRoot: File): BackupPaths =
            BackupPaths(externalRoot.resolve(BACKUP_DIR))
    }
}
