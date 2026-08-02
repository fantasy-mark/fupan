package com.example.fupan.data

import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

/**
 * 图片文件的落盘布局（design D8）。
 *
 * 刻意做成不依赖任何 Android API 的纯文件操作类，只吃一个 root 目录：
 *   · 生产环境传 context.filesDir
 *   · 单元测试传临时目录，级联删除的行为因此可以在 JVM 上验证
 * 压缩、Bitmap 解码这些真正需要 Android 的部分放在 ImageImporter 里。
 *
 * 布局：<root>/images/<yyyy-MM-dd>/<uuid>.jpg
 * 按日期分子目录是为了避免单目录堆积数千文件拖慢文件系统，
 * 同时让排障时能肉眼定位。
 *
 * 数据库里只存相对路径（images/2026-07-31/xxx.jpg），不含 root 前缀 ——
 * 绝对路径在应用数据迁移或备份恢复后可能变化。
 */
class ImageFileStore(private val root: File) {

    /** 为某一天生成一个新的相对路径，并确保父目录存在。 */
    fun newRelativePath(date: LocalDate): String {
        val dir = date.format(DATE_FORMAT)
        File(root, "$IMAGES_DIR/$dir").mkdirs()
        return "$IMAGES_DIR/$dir/${UUID.randomUUID().toString().replace("-", "")}.jpg"
    }

    /** 相对路径 -> 绝对文件。 */
    fun resolve(relativePath: String): File = File(root, relativePath)

    fun exists(relativePath: String): Boolean = resolve(relativePath).exists()

    /**
     * 删除单个文件。
     *
     * 返回值仅供日志参考 —— 调用方不得因删除失败而中断数据库删除：
     * 文件本来就不存在的情况完全正常，为此让整个删除操作失败只会留下更糟的状态
     * （spec trade-images「文件删除失败不阻断」）。
     */
    fun delete(relativePath: String): Boolean =
        runCatching {
            val file = resolve(relativePath)
            val deleted = file.delete()
            pruneEmptyDir(file.parentFile)
            deleted
        }.getOrDefault(false)

    fun deleteAll(relativePaths: Collection<String>) {
        relativePaths.forEach { delete(it) }
    }

    /**
     * 日期目录空了就删掉。
     * 不清理的话，长期使用后会攒下一堆空目录 —— 单个无害，但没有理由留着。
     */
    private fun pruneEmptyDir(dir: File?) {
        if (dir == null || !dir.isDirectory) return
        if (dir.name == IMAGES_DIR) return          // 根目录保留
        if (dir.listFiles()?.isEmpty() == true) dir.delete()
    }

    /** 磁盘上实际存在的全部图片相对路径，供孤儿扫描使用。 */
    fun listAllRelativePaths(): List<String> {
        val imagesRoot = File(root, IMAGES_DIR)
        if (!imagesRoot.isDirectory) return emptyList()
        return imagesRoot.walkTopDown()
            .filter { it.isFile }
            .map { it.relativeTo(root).invariantSeparatorsPath }
            .toList()
    }

    companion object {
        const val IMAGES_DIR = "images"
        private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    }
}
