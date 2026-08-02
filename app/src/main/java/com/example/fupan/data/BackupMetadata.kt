package com.example.fupan.data

/**
 * 备份元数据（spec data-backup「备份元数据」）。
 *
 * 必须在备份**完成时**与 db/ 镜像一起写入。恢复时是判断「能否恢复」
 * 的唯一依据，不依赖 Room 或应用进程。
 */
data class BackupMetadata(
    val createdAt: Long,
    val schemaVersion: Int,
    val identityHash: String,
    val tradeCount: Int,
    val dailyReviewCount: Int,
    val imageCount: Int,
)

/** schema 不兼容时抛出，恢复流程据此区分错误原因。 */
class IncompatibleBackupException(message: String) : Exception(message)

/** 给 UI 展示用的轻量快照，不含 db 字节。 */
data class BackupSnapshot(
    val createdAt: Long,
    val tradeCount: Int,
    val dailyReviewCount: Int,
    val imageCount: Int,
) {
    val isEmpty: Boolean
        get() = tradeCount == 0 && dailyReviewCount == 0 && imageCount == 0
}
