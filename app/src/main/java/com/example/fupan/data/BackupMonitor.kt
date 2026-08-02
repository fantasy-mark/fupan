package com.example.fupan.data

import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * 进程内备份脏标志（design D2）。
 *
 * 进程级即可 ——「上次备份以来有无写入」是会话级信息，没必要跨进程持久化。
 * Room 表会带来 schema 变化与升级问题。
 *
 * 不在 [TradeRepository] / [DailyReviewRepository] / [ImageRepository] 各自写
 * `monitor.markDirty()` —— 改成在 [AppContainer] 装配 Repository 时注入，编译期保证。
 */
class BackupMonitor {
    private val dirty = AtomicBoolean(false)
    private val lastBackupAt = AtomicLong(0L)

    fun markDirty() { dirty.set(true) }
    fun markClean(at: Long = System.currentTimeMillis()) {
        dirty.set(false)
        lastBackupAt.set(at)
    }
    fun isDirty(): Boolean = dirty.get()
    fun lastBackupAt(): Long = lastBackupAt.get()
}
