package com.example.fupan.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BackupPathsTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var externalRoot: File
    private lateinit var p: BackupPaths

    @Before
    fun setUp() {
        // 用一个固定的根目录模拟 getExternalFilesDir()，避开 Android Context
        externalRoot = temp.newFolder("external")
        p = BackupPaths.forTest(externalRoot)
    }

    @Test
    fun `三个固定路径的相对结构正确`() {
        assertEquals("backup/fupan.db", p.dbFile.relativeTo(externalRoot).invariantSeparatorsPath)
        assertEquals("backup/images", p.imagesDir.relativeTo(externalRoot).invariantSeparatorsPath)
        assertEquals("backup/metadata.json", p.metadataFile.relativeTo(externalRoot).invariantSeparatorsPath)
    }

    @Test
    fun `构造时自动创建根目录与 images 目录`() {
        assertTrue(p.root.isDirectory)
        assertTrue(p.imagesDir.isDirectory)
    }

    @Test
    fun `多次构造是幂等的不会丢已有内容`() {
        p.imagesDir.resolve("keep.jpg").writeText("data")
        BackupPaths.forTest(externalRoot)
        assertTrue(p.imagesDir.resolve("keep.jpg").exists())
    }
}
