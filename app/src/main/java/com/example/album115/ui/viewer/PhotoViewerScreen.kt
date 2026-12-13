package com.example.album115.ui.viewer

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.album115.data.model.PhotoItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

/**
 * 大图预览：
 *  - 左右滑动切换 (HorizontalPager)
 *  - 双指缩放/平移 (detectTransformGestures)
 *  - 顶部右侧"详情"按钮 -> BottomSheet 显示 名称/拍摄时间/设备
 *  - 顶部右侧"原图"按钮 -> 加载 downurl 真原图，显示原图大小
 *  - 白色背景 + 黑色 loading 动画
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoViewerScreen(
    photos: List<PhotoItem>,
    initialIndex: Int,
    onBack: () -> Unit
) {
    if (photos.isEmpty()) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, photos.lastIndex),
        pageCount = { photos.size }
    )
    var showDetail by remember { mutableStateOf(false) }
    var showRaw by remember { mutableStateOf(false) }
    val current = photos.getOrNull(pagerState.currentPage)

    Box(Modifier.fillMaxSize().background(Color.White)) {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
            val photo = photos[page]
            // 预览默认加载全分辨率原图(uo)，避免缩略图放大后模糊；
            // "原图"按钮切到 downurl 真原图(含 EXIF)。rawUrl 缺失时才降级缩略图。
            val model = if (showRaw) (photo.originalUrl ?: photo.rawUrl)
            else photo.rawUrl.ifBlank { photo.thumbUrl }
            ZoomableImage(
                model = model,
                contentDescription = photo.name,
                onTap = { /* 可切换栏，此处保留 */ }
            )
        }

        // 顶部栏
        TopAppBar(
            title = {
                Text(
                    text = "${pagerState.currentPage + 1}/${photos.size}",
                    color = Color.Black,
                    fontWeight = FontWeight.Medium
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = Color.Black)
                }
            },
            actions = {
                IconButton(onClick = { showRaw = !showRaw }) {
                    Icon(
                        Icons.Default.HighQuality,
                        contentDescription = "原图",
                        tint = if (showRaw) MaterialTheme.colorScheme.primary else Color.Black
                    )
                }
                IconButton(onClick = { showDetail = true }) {
                    Icon(Icons.Default.Info, contentDescription = "详情", tint = Color.Black)
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.White
            )
        )
    }

    if (showDetail && current != null) {
        PhotoDetailSheet(
            photo = current,
            showRaw = showRaw,
            onDismiss = { showDetail = false }
        )
    }
}

@Composable
private fun ZoomableImage(
    model: String,
    contentDescription: String?,
    onTap: () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(scale > 1f) {
                if (scale > 1f) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = max(1f, scale * zoom)
                        if (scale == 1f) { offsetX = 0f; offsetY = 0f }
                        else { offsetX += pan.x; offsetY += pan.y }
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        // 双击放大/还原
                        scale = if (scale > 1f) 1f else 2.5f
                        if (scale == 1f) { offsetX = 0f; offsetY = 0f }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        SubcomposeAsyncImage(
            model = model,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            loading = {
                Box(Modifier.fillMaxSize(), Alignment.Center) {
                    CircularProgressIndicator(color = Color.Black)
                }
            },
            error = {
                Box(Modifier.fillMaxSize(), Alignment.Center) {
                    Text("图片加载失败", color = Color.Gray)
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offsetX,
                    translationY = offsetY
                )
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhotoDetailSheet(
    photo: PhotoItem,
    showRaw: Boolean,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("图片详情", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            DetailRow("名称", photo.name)
            DetailRow("拍摄时间", formatTime(photo.captureTime))
            DetailRow("设备", photo.device ?: "未知")
            DetailRow("文件大小", formatSize(photo.file.size))
            DetailRow("当前显示", if (showRaw) "原图" else "高清图")
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            label,
            modifier = Modifier.width(80.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun formatTime(t: Long): String {
    if (t <= 0L) return "未知"
    return SimpleDateFormat("yyyy年MM月dd日 HH:mm:ss", Locale.CHINA).format(Date(t))
}

private fun formatSize(bytes: Long): String {
    if (bytes <= 0) return "未知"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1 -> String.format(Locale.CHINA, "%.2f GB", gb)
        mb >= 1 -> String.format(Locale.CHINA, "%.2f MB", mb)
        else -> String.format(Locale.CHINA, "%.1f KB", kb)
    }
}
