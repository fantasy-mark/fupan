package com.example.fupan.ui.image

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

/**
 * 缩略图里的一项。model 交给 Coil 直接加载 —— 可以是 File（已落盘）
 * 或 Uri（新建交易时尚未落盘的待导入图）。
 */
data class DisplayImage(
    val key: String,
    val model: Any,
    /** 已落盘图片的数据库 id；待导入的为 null */
    val imageId: Long?,
)

/**
 * 图片区：横向缩略图 + 添加按钮（spec trade-images）。
 *
 * 用 [ActivityResultContracts.PickVisualMedia] 而非 GetContent：
 * 前者走系统相册选择器，Android 13+ 完全不需要声明存储权限，
 * 低版本由 AndroidX 自动回落到 ACTION_OPEN_DOCUMENT，同样免权限（design D8）。
 */
@Composable
fun ImageSection(
    images: List<DisplayImage>,
    onPick: (List<Uri>) -> Unit,
    onRemove: (DisplayImage) -> Unit,
    onOpenViewer: (Int) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "图片",
    /** 详情页等只展示的场景：不显示添加按钮与移除角标 */
    readOnly: Boolean = false,
) {
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(MAX_PICK),
    ) { uris ->
        // 用户取消时返回空列表，此时不得产生任何记录或文件（spec trade-images）
        if (uris.isNotEmpty()) onPick(uris)
    }

    Column(modifier = modifier) {
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(images, key = { it.key }) { item ->
                Thumbnail(
                    item = item,
                    onClick = { onOpenViewer(images.indexOf(item)) },
                    onRemove = { onRemove(item) },
                    showRemove = !readOnly,
                )
            }
            if (!readOnly) {
                item {
                    AddButton(onClick = {
                        launcher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    })
                }
            }
        }
    }
}

@Composable
private fun Thumbnail(
    item: DisplayImage,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    showRemove: Boolean,
) {
    Box(modifier = Modifier.size(THUMB_SIZE)) {
        AsyncImage(
            model = item.model,
            contentDescription = "复盘截图",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onClick),
        )
        if (showRemove) {
            Surface(
                shape = RoundedCornerShape(bottomStart = 8.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                modifier = Modifier.align(Alignment.TopEnd).clickable(onClick = onRemove),
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "移除",
                    modifier = Modifier.padding(2.dp).size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun AddButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(THUMB_SIZE)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.AddPhotoAlternate, contentDescription = "添加图片")
        }
    }
}

private val THUMB_SIZE = 88.dp
private const val MAX_PICK = 9
