package com.example.album115.ui.gallery

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.album115.data.model.PhotoItem
import com.example.album115.domain.PhotoGrouper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val PlaceholderGray = Color(0xFFEEEEEE)
private val DividerGray = Color(0xFFF0F0F0)

/**
 * 相册主界面：顶部视图切换器(标准/年/月/日) + 文件夹选择 + 刷新 + 退出。
 * 列数严格遵循需求：标准(文件夹3列)、年6、月4、日3。
 * 滚动优化：滚动中所有图片显示浅灰占位，停止后才加载真实缩略图。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    vm: GalleryViewModel,
    onOpenPhoto: (photos: List<PhotoItem>, index: Int) -> Unit,
    onOpenFolder: (label: String, photos: List<PhotoItem>) -> Unit,
    onOpenFolderPicker: () -> Unit,
    onLogout: () -> Unit
) {
    val state by vm.state.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("相册", fontWeight = FontWeight.Bold, color = Color.Black) },
                actions = {
                    IconButton(onClick = onOpenFolderPicker) {
                        Icon(Icons.Default.Folder, contentDescription = "选择文件夹", tint = Color.Black)
                    }
                    IconButton(onClick = vm::refresh) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新", tint = Color.Black)
                    }
                    IconButton(onClick = onLogout) {
                        Icon(Icons.Default.Logout, contentDescription = "退出登录", tint = Color.Black)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            ViewSwitcher(current = state.view, onSelect = vm::setView)

            if (state.authExpired) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Text(
                        "登录已过期，当前展示的是缓存内容。点击右上刷新或重新登录以更新。",
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            when {
                state.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color.Black)
                        Spacer(Modifier.height(12.dp))
                        Text(state.progressMsg, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                state.error != null -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("加载失败: ${state.error}", color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = vm::refresh) { Text("重试") }
                    }
                }
                state.photos.isEmpty() -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("暂无图片", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (state.selectedFolders != null) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "已按所选文件夹过滤，点击顶部文件夹图标可调整",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                else -> RenderView(state, onOpenPhoto, onOpenFolder)
            }
        }
    }
}

/** 文件夹选择页：列出所有含图片的月份文件夹，可多选，全选/取消全选，载入。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderPickerScreen(
    vm: GalleryViewModel,
    onBack: () -> Unit,
    onApplied: () -> Unit
) {
    val state by vm.state.collectAsState()
    val options = remember(state.allPhotos) { vm.folderOptions() }
    val allLabels = remember(options) { options.map { it.first } }

    // selectedFolders == null 表示全选；否则为已选集合
    var selected by remember {
        mutableStateOf(state.selectedFolders ?: allLabels.toSet())
    }
    // 数据后到时，若仍是"全选"语义则同步为全部标签
    LaunchedEffect(allLabels, state.selectedFolders) {
        if (state.selectedFolders == null) selected = allLabels.toSet()
    }

    val allSelected = allLabels.isNotEmpty() && selected.size == allLabels.size

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("选择文件夹", fontWeight = FontWeight.Bold, color = Color.Black) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = Color.Black)
                    }
                },
                actions = {
                    TextButton(onClick = {
                        selected = if (allSelected) emptySet() else allLabels.toSet()
                    }) {
                        Text(if (allSelected) "取消全选" else "全选", color = Color.Black)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Button(
                    onClick = { vm.applyFolderSelection(selected); onApplied() },
                    enabled = options.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Black,
                        contentColor = Color.White
                    )
                ) { Text("载入 (${selected.size}/${allLabels.size})") }
            }
        }
    ) { padding ->
        if (options.isEmpty()) {
            Box(Modifier.padding(padding).fillMaxSize(), Alignment.Center) {
                Text("暂无图片", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                state = rememberLazyListState(),
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                itemsIndexed(options, key = { _, it -> it.first }) { _, (label, count) ->
                    val checked = label in selected
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable { selected = if (checked) selected - label else selected + label }
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { c ->
                                selected = if (c) selected + label else selected - label
                            },
                            colors = CheckboxDefaults.colors(
                                checkedColor = Color.Black,
                                checkmarkColor = Color.White,
                                uncheckedColor = Color.Gray
                            )
                        )
                        Icon(Icons.Default.Folder, null, tint = Color.Black, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(label, fontWeight = FontWeight.Medium, color = Color.Black)
                        Spacer(Modifier.width(8.dp))
                        Text("$count 张", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(DividerGray))
                }
            }
        }
    }
}

@Composable
private fun ViewSwitcher(current: GalleryView, onSelect: (GalleryView) -> Unit) {
    val items = listOf(
        GalleryView.STANDARD to "标准",
        GalleryView.YEAR to "年",
        GalleryView.MONTH to "月",
        GalleryView.DAY to "日"
    )
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items.forEach { (view, label) ->
            val selected = current == view
            Surface(
                onClick = { onSelect(view) },
                shape = RoundedCornerShape(20.dp),
                color = if (selected) Color.Black else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (selected) Color.White else Color.Black
            ) {
                Text(
                    label,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
private fun RenderView(
    state: GalleryUiState,
    onOpenPhoto: (List<PhotoItem>, Int) -> Unit,
    onOpenFolder: (String, List<PhotoItem>) -> Unit
) {
    val photos = state.photos
    when (state.view) {
        GalleryView.STANDARD -> StandardView(photos, onOpenFolder)
        GalleryView.YEAR -> SectionedPhotoGrid(
            sections = PhotoGrouper.byYear(photos).map { Section(it.label, it.photos.size, it.photos) },
            columns = 6, onOpenPhoto = onOpenPhoto
        )
        GalleryView.MONTH -> SectionedPhotoGrid(
            sections = PhotoGrouper.byMonth(photos).map { Section(it.label, it.photos.size, it.photos) },
            columns = 4, onOpenPhoto = onOpenPhoto
        )
        GalleryView.DAY -> SectionedPhotoGrid(
            sections = PhotoGrouper.byDay(photos).map { Section(it.label, it.photos.size, it.photos) },
            columns = 3, onOpenPhoto = onOpenPhoto
        )
    }
}

private data class Section(val title: String, val count: Int, val photos: List<PhotoItem>)

@Composable
private fun SectionedPhotoGrid(
    sections: List<Section>,
    columns: Int,
    onOpenPhoto: (List<PhotoItem>, Int) -> Unit
) {
    val listState = rememberLazyListState()
    val isScrolling by remember { derivedStateOf { listState.isScrollInProgress } }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            sections.forEachIndexed { si, sec ->
                item(key = "sec_$si") { SectionHeader(sec.title, sec.count) }
                val rows = sec.photos.chunked(columns)
                itemsIndexed(rows, key = { ri, _ -> "sec_${si}_r$ri" }) { ri, row ->
                    val base = ri * columns
                    PhotoRow(row, columns, isScrolling) { local -> onOpenPhoto(sec.photos, base + local) }
                }
            }
        }
        ListScrollbar(listState, isScrolling, Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 4.dp))
    }
}

@Composable
private fun SectionHeader(title: String, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 28.dp, top = 18.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.width(8.dp))
        Text("$count", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PhotoRow(photos: List<PhotoItem>, columns: Int, scrolling: Boolean, onClick: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        photos.forEachIndexed { i, p ->
            AsyncImage(
                model = if (scrolling) null else p.thumbUrl,
                contentDescription = p.name,
                contentScale = ContentScale.Crop,
                placeholder = ColorPainter(PlaceholderGray),
                error = ColorPainter(PlaceholderGray),
                modifier = Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(4.dp)).clickable { onClick(i) }
            )
        }
        repeat(columns - photos.size) { Spacer(Modifier.weight(1f)) }
    }
}

// ===== 标准视图：按年分组，月份文件夹每行 3 个，点击进入独立图片页面 =====
@Composable
private fun StandardView(
    photos: List<PhotoItem>,
    onOpenFolder: (String, List<PhotoItem>) -> Unit
) {
    val folders = remember(photos) { PhotoGrouper.byMonthFolder(photos) }
    val byYear = remember(folders) {
        folders.groupBy { it.year }.toList().sortedByDescending { it.first }
    }
    val listState = rememberLazyListState()
    val isScrolling by remember { derivedStateOf { listState.isScrollInProgress } }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            byYear.forEach { (year, monthFolders) ->
                item(key = "sy_$year") { SectionHeader("${year}年", monthFolders.sumOf { it.photos.size }) }
                val rows = monthFolders.chunked(3)
                itemsIndexed(rows, key = { ri, _ -> "syf_${year}_$ri" }) { _, row ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { f ->
                            Box(Modifier.weight(1f)) {
                                MonthFolderCard(f, isScrolling) { onOpenFolder(f.label, f.photos) }
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        ListScrollbar(listState, isScrolling, Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 4.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderScreen(
    label: String,
    photos: List<PhotoItem>,
    onOpenPhoto: (index: Int) -> Unit,
    onBack: () -> Unit
) {
    val gridState = rememberLazyGridState()
    val isScrolling by remember { derivedStateOf { gridState.isScrollInProgress } }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(label, fontWeight = FontWeight.Bold, color = Color.Black) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = Color.Black)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(4.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(photos) { p ->
                    PhotoThumb(p, isScrolling) { onOpenPhoto(photos.indexOf(p)) }
                }
            }
            GridScrollbar(gridState, isScrolling, Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 4.dp))
        }
    }
}

@Composable
private fun MonthFolderCard(folder: PhotoGrouper.MonthFolder, scrolling: Boolean, onClick: () -> Unit) {
    val cover = folder.photos.firstOrNull()
    Card(
        modifier = Modifier.fillMaxWidth().aspectRatio(1f).clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Box(Modifier.fillMaxSize()) {
            if (cover != null) {
                AsyncImage(
                    model = if (scrolling) null else cover.thumbUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    placeholder = ColorPainter(PlaceholderGray),
                    error = ColorPainter(PlaceholderGray),
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    Modifier.fillMaxWidth().align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f))))
                        .padding(8.dp)
                ) {
                    Column {
                        Text(folder.label, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${folder.photos.size} 张", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else {
                Box(Modifier.fillMaxSize(), Alignment.Center) { Text(folder.label) }
            }
        }
    }
}

@Composable
private fun PhotoThumb(photo: PhotoItem, scrolling: Boolean, onClick: () -> Unit) {
    AsyncImage(
        model = if (scrolling) null else photo.thumbUrl,
        contentDescription = photo.name,
        contentScale = ContentScale.Crop,
        placeholder = ColorPainter(PlaceholderGray),
        error = ColorPainter(PlaceholderGray),
        modifier = Modifier.aspectRatio(1f).clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick)
    )
}

// ===== 滚动条：滚动/拖动时显示，停止后淡出；加粗可拖动 =====
@Composable
private fun ListScrollbar(
    listState: LazyListState,
    scrolling: Boolean,
    modifier: Modifier = Modifier
) {
    ScrollbarOverlay(
        scrolling = scrolling,
        firstVisible = { listState.firstVisibleItemIndex },
        totalItems = { listState.layoutInfo.totalItemsCount },
        visibleItems = { listState.layoutInfo.visibleItemsInfo.size },
        scrollByPx = { dy -> listState.scrollBy(dy) },
        modifier = modifier
    )
}

@Composable
private fun GridScrollbar(
    gridState: LazyGridState,
    scrolling: Boolean,
    modifier: Modifier = Modifier
) {
    ScrollbarOverlay(
        scrolling = scrolling,
        firstVisible = { gridState.firstVisibleItemIndex },
        totalItems = { gridState.layoutInfo.totalItemsCount },
        visibleItems = { gridState.layoutInfo.visibleItemsInfo.size },
        scrollByPx = { dy -> gridState.scrollBy(dy) },
        modifier = modifier
    )
}

@Composable
private fun ScrollbarOverlay(
    scrolling: Boolean,
    firstVisible: () -> Int,
    totalItems: () -> Int,
    visibleItems: () -> Int,
    scrollByPx: suspend (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(false) }

    LaunchedEffect(scrolling, dragging) {
        if (scrolling || dragging) {
            visible = true
        } else {
            delay(1200)
            visible = false
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(400)),
        modifier = modifier
    ) {
        val density = LocalDensity.current
        var trackHPx by remember { mutableFloatStateOf(0f) }
        val fv = firstVisible()
        val total = totalItems()
        val vis = visibleItems()
        Box(
            Modifier
                .width(22.dp)
                .fillMaxHeight()
                .onSizeChanged { trackHPx = it.height.toFloat() }
                .pointerInput(total, trackHPx) {
                    detectVerticalDragGestures(
                        onDragStart = { dragging = true },
                        onDragEnd = { dragging = false },
                        onDragCancel = { dragging = false }
                    ) { _, dy ->
                        scope.launch { scrollByPx(dy) }
                    }
                }
        ) {
            if (trackHPx <= 0f || total <= 1 || vis <= 0 || vis >= total) return@Box
            val ratio = (vis.toFloat() / total.toFloat()).coerceIn(0.08f, 1f)
            val thumbHPx = (trackHPx * ratio).coerceAtLeast(90f)
            val maxScroll = (total - vis).coerceAtLeast(1)
            val frac = (fv.toFloat() / maxScroll.toFloat()).coerceIn(0f, 1f)
            val thumbTopPx = frac * (trackHPx - thumbHPx)
            Box(
                Modifier
                    .offset(y = with(density) { thumbTopPx.toDp() })
                    .padding(horizontal = 7.dp)
                    .width(8.dp)
                    .height(with(density) { thumbHPx.toDp() })
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.40f))
            )
        }
    }
}
