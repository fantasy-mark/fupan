package com.example.fupan.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class BackupManagerTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var db: AppDatabase
    private lateinit var paths: BackupPaths
    private lateinit var internalImagesDir: File
    private lateinit var internalDbFile: File
    private lateinit var imageFileStore: ImageFileStore
    private lateinit var manager: BackupManager

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        // 必须用**文件型** Room —— inMemory 没有磁盘文件，BackupManager 拷不到源。
        val internalDir = temp.newFolder("internal_app")
        internalImagesDir = File(internalDir, "images").also { it.mkdirs() }
        internalDbFile = File(internalDir, "fupan.db")

        db = Room.databaseBuilder(ctx, AppDatabase::class.java, internalDbFile.absolutePath)
            .allowMainThreadQueries()
            .build()
        // ImageFileStore 的 root 是不含「images/」这一层的；它自己拼前缀。
        imageFileStore = ImageFileStore(internalDir)
        paths = BackupPaths.forTest(temp.newFolder("external_app"))

        manager = BackupManager(
            context = ctx,
            paths = paths,
            internalImagesDir = internalImagesDir,
            internalDbFile = internalDbFile,
            imageFileStore = imageFileStore,
            dbProvider = { db },
            dbPathResolver = { internalDbFile },
        )
    }

    @After
    fun tearDown() { db.close() }

    @Test
    fun `备份后 metadata 与 db 文件都存在`() = runBlocking {
        val m = manager.backup()
        assertTrue(paths.dbFile.isFile)
        assertTrue(paths.metadataFile.isFile)
        assertNotNull(m.identityHash)
        assertTrue(m.identityHash.isNotEmpty())
    }

    @Test
    fun `空库备份后 hasBackup 为 true`() = runBlocking {
        manager.backup()
        assertTrue(manager.hasBackup())
    }

    @Test
    fun `备份与恢复数据一致`() = runBlocking {
        // 写一笔交易 + 一段复盘 + 一张图
        val trade = Trade(
            code = "600519", name = "贵州茅台",
            openDate = 20000, openPrice = 100.0, quantity = 100,
            closeDate = 20010, closePrice = 110.0,
            createdAt = 0, updatedAt = 0,
        )
        val tradeId = db.tradeDao().insert(trade)
        val review = DailyReview(
            date = 20010, marketNote = "缩量", createdAt = 0, updatedAt = 0,
        )
        db.dailyReviewDao().upsert(review)
        // 写一张图
        val img = imageFileStore.newRelativePath(java.time.LocalDate.ofEpochDay(20010))
        imageFileStore.resolve(img).writeText("fake-jpeg")
        // ImageFileStore(root=internalDir) 生成的是 images/yyyy-MM-dd/xxx.jpg，
        // 实际写到 internalApp/images/yyyy-MM-dd/xxx.jpg；
        // relativeTo(internalImagesDir) 正确为 yyyy-MM-dd/xxx.jpg。
        db.imageDao().insert(
            Image(
                relativePath = img, ownerType = ImageOwnerType.TRADE,
                ownerId = tradeId, sortOrder = 0, createdAt = 0,
            )
        )

        // 关掉当前 db 让出文件
        manager.backup()
        db.close()

        // 模拟「被清空」：删 internal db 与 images，重新从备份恢复
        internalDbFile.delete()
        internalImagesDir.deleteRecursively()
        internalImagesDir.mkdirs()
        // 重新打开**文件型** db 指向 internalDbFile（restore 会把 backup 拷回来）
        db = Room.databaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
            internalDbFile.absolutePath,
        ).allowMainThreadQueries().build()
        manager.restore()

        // 验证：images 文件回来了
        assertTrue(File(internalImagesDir, img.removePrefix("images/")).exists())

        // 验证：trade / daily_review 行数对得上
        val tradeRows = db.tradeDao().observeClosedTrades()
        // 由于不能直接 collect，我们用 raw query
        val tradeCount = db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM trade").use {
            it.moveToFirst(); it.getLong(0).toInt()
        }
        assertEquals(1, tradeCount)
        val reviewCount = db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM daily_review").use {
            it.moveToFirst(); it.getLong(0).toInt()
        }
        assertEquals(1, reviewCount)
    }

    @Test
    fun `identityHash 不匹配时抛 IncompatibleBackupException`() = runBlocking {
        // 写一笔
        db.tradeDao().insert(
            Trade(code = "X", name = "x", openDate = 20000,
                openPrice = 1.0, quantity = 1, createdAt = 0, updatedAt = 0)
        )
        manager.backup()

        // 篡改 metadata.json 的 identityHash
        val text = paths.metadataFile.readText()
        paths.metadataFile.writeText(text.replace("\"identityHash\":\"", "\"identityHash\":\"corrupted"))

        try {
            manager.restore()
            fail("应该抛 IncompatibleBackupException")
        } catch (e: IncompatibleBackupException) {
            // expected
        }
    }

    @Test
    fun `peek 在无备份时返回 null`() = runBlocking {
        assertEquals(null, manager.peek())
    }

    @Test
    fun `peek 在有备份时返回记录数快照`() = runBlocking {
        db.tradeDao().insert(
            Trade(code = "X", name = "x", openDate = 20000,
                openPrice = 1.0, quantity = 1, createdAt = 0, updatedAt = 0)
        )
        val meta = manager.backup()
        val snap = manager.peek()!!
        assertEquals(meta.tradeCount, snap.tradeCount)
    }
}
