package com.example.fupan.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate

class ImageFileStoreTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun store() = ImageFileStore(temp.root)

    private fun writeFile(s: ImageFileStore, path: String) {
        s.resolve(path).writeText("fake-jpeg")
    }

    // ---- 存储布局（design D8）----

    @Test
    fun `路径按日期分目录且为相对路径`() {
        val path = store().newRelativePath(LocalDate.of(2026, 7, 31))

        assertTrue("应以 images/日期/ 开头，实际: $path", path.startsWith("images/2026-07-31/"))
        assertTrue(path.endsWith(".jpg"))
        assertFalse("不得含有 root 绝对路径前缀", path.contains(temp.root.absolutePath))
    }

    @Test
    fun `同一天两次生成的文件名不同`() {
        val s = store()
        val a = s.newRelativePath(LocalDate.of(2026, 7, 31))
        val b = s.newRelativePath(LocalDate.of(2026, 7, 31))

        assertFalse("文件名必须唯一，否则会互相覆盖", a == b)
    }

    @Test
    fun `生成路径时父目录被创建`() {
        val s = store()
        s.newRelativePath(LocalDate.of(2026, 7, 31))

        assertTrue(java.io.File(temp.root, "images/2026-07-31").isDirectory)
    }

    // ---- 删除（design D5）----

    @Test
    fun `删除文件后磁盘上不再存在`() {
        val s = store()
        val path = s.newRelativePath(LocalDate.of(2026, 7, 31))
        writeFile(s, path)
        assertTrue(s.exists(path))

        s.delete(path)

        assertFalse(s.exists(path))
    }

    @Test
    fun `删除不存在的文件不抛异常`() {
        // 文件本来就不在是完全正常的情况，不得因此让整个删除操作失败
        // （spec trade-images「文件删除失败不阻断」）
        assertFalse(store().delete("images/2026-07-31/nonexistent.jpg"))
    }

    @Test
    fun `批量删除`() {
        val s = store()
        val paths = List(3) { s.newRelativePath(LocalDate.of(2026, 7, 31)) }
        paths.forEach { writeFile(s, it) }

        s.deleteAll(paths)

        paths.forEach { assertFalse(s.exists(it)) }
    }

    @Test
    fun `日期目录空了会被清理`() {
        val s = store()
        val path = s.newRelativePath(LocalDate.of(2026, 7, 31))
        writeFile(s, path)

        s.delete(path)

        assertFalse(
            "空的日期目录不应留下",
            java.io.File(temp.root, "images/2026-07-31").exists(),
        )
    }

    @Test
    fun `目录里还有别的文件时不清理`() {
        val s = store()
        val a = s.newRelativePath(LocalDate.of(2026, 7, 31))
        val b = s.newRelativePath(LocalDate.of(2026, 7, 31))
        writeFile(s, a); writeFile(s, b)

        s.delete(a)

        assertTrue(java.io.File(temp.root, "images/2026-07-31").isDirectory)
        assertTrue(s.exists(b))
    }

    // ---- 孤儿扫描 ----

    @Test
    fun `列出磁盘上的全部相对路径`() {
        val s = store()
        val paths = listOf(
            s.newRelativePath(LocalDate.of(2026, 7, 30)),
            s.newRelativePath(LocalDate.of(2026, 7, 31)),
        )
        paths.forEach { writeFile(s, it) }

        assertEquals(paths.toSet(), s.listAllRelativePaths().toSet())
    }

    @Test
    fun `没有任何图片时返回空列表`() {
        assertTrue(store().listAllRelativePaths().isEmpty())
    }
}
