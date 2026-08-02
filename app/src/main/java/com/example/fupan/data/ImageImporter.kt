package com.example.fupan.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 图片导入：解码 → 修正方向 → 压缩 → 落盘（design D9）。
 *
 * 尺寸与质量的取舍：K 线截图典型是 1080×2400、2~4MB。
 * 长边压到 1080 在手机上肉眼无损，体积降到约 1/15。
 * 按每天 2 张、每年 250 交易日算，一年约 100MB —— 可接受；
 * 不压缩则一年 1.5GB，不可接受。
 */
class ImageImporter(
    private val context: Context,
    private val fileStore: ImageFileStore,
) {

    /**
     * 导入一张图片，返回相对路径；失败返回 null。
     *
     * 失败不抛异常：用户一次选十张，其中一张是坏文件不该让整批导入失败。
     */
    suspend fun import(uri: Uri, date: LocalDate): String? = withContext(Dispatchers.IO) {
        val bitmap = runCatching { decodeScaled(uri) }.getOrNull() ?: return@withContext null
        val relativePath = fileStore.newRelativePath(date)
        val ok = runCatching {
            FileOutputStream(fileStore.resolve(relativePath)).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            }
        }.getOrDefault(false)
        bitmap.recycle()

        if (ok) relativePath else {
            fileStore.delete(relativePath)   // 写了一半的残file不能留下
            null
        }
    }

    private fun decodeScaled(uri: Uri): Bitmap? {
        // 第一遍只读尺寸，避免把 4MB 原图整个解进内存
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(max(bounds.outWidth, bounds.outHeight))
        }
        var bitmap = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null

        bitmap = applyExifRotation(uri, bitmap)
        return scaleToMaxEdge(bitmap)
    }

    /** inSampleSize 只能是 2 的幂，先粗采样到接近目标，再精确缩放。 */
    private fun sampleSizeFor(longEdge: Int): Int {
        var sample = 1
        while (longEdge / (sample * 2) >= MAX_LONG_EDGE) sample *= 2
        return sample
    }

    private fun scaleToMaxEdge(src: Bitmap): Bitmap {
        val longEdge = max(src.width, src.height)
        if (longEdge <= MAX_LONG_EDGE) return src
        val scale = MAX_LONG_EDGE.toFloat() / longEdge
        val scaled = Bitmap.createScaledBitmap(
            src,
            (src.width * scale).roundToInt().coerceAtLeast(1),
            (src.height * scale).roundToInt().coerceAtLeast(1),
            true,
        )
        if (scaled != src) src.recycle()
        return scaled
    }

    /**
     * 相机拍的照片方向信息在 EXIF 里而不在像素里，不处理的话图会横着。
     * 截图通常没有 EXIF 方向，但用户完全可能拍一张显示器上的 K 线。
     */
    private fun applyExifRotation(uri: Uri, src: Bitmap): Bitmap {
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return src
        }
        val rotated = Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
        if (rotated != src) src.recycle()
        return rotated
    }

    companion object {
        const val MAX_LONG_EDGE = 1080
        const val JPEG_QUALITY = 80
    }
}
