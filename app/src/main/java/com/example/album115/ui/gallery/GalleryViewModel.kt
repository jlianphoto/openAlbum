package com.example.album115.ui.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.album115.data.backend.CloudBackend
import com.example.album115.data.cache.PhotoCache
import com.example.album115.data.model.PhotoItem
import com.example.album115.data.prefs.TokenStore
import com.example.album115.data.repo.LoadState
import com.example.album115.data.repo.PhotoRepository
import com.example.album115.domain.PhotoGrouper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class GalleryView { STANDARD, YEAR, MONTH, DAY }

data class GalleryUiState(
    val loading: Boolean = true,
    val progressMsg: String = "正在加载…",
    val allPhotos: List<PhotoItem> = emptyList(),   // 全量（未过滤）
    val photos: List<PhotoItem> = emptyList(),       // 过滤+排序后展示
    val selectedFolders: Set<String>? = null,        // null=全选；否则仅这些月份
    val error: String? = null,
    val view: GalleryView = GalleryView.STANDARD,
    val sortDesc: Boolean = true,
    val fromCache: Boolean = false,
    val authExpired: Boolean = false
)

class GalleryViewModel(
    private val repo: PhotoRepository,
    private val backend: CloudBackend,
    private val cache: PhotoCache,
    private val tokenStore: TokenStore
) : ViewModel() {

    private val _state = MutableStateFlow(GalleryUiState())
    val state: StateFlow<GalleryUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val cached = cache.load()
            if (cached.isNotEmpty()) {
                val sel = _state.value.selectedFolders
                _state.value = _state.value.copy(
                    loading = false,
                    allPhotos = cached,
                    photos = filterAndSort(cached, sel, _state.value.sortDesc),
                    fromCache = true,
                    error = null
                )
            }
            refresh()
        }
    }

    fun refresh() {
        viewModelScope.launch {
            val hasCache = _state.value.allPhotos.isNotEmpty()
            _state.value = _state.value.copy(loading = !hasCache, authExpired = false, error = null)
            try {
                repo.loadPhotos(backend).collect { s ->
                    when (s) {
                        is LoadState.Progress ->
                            _state.value = _state.value.copy(progressMsg = s.message)
                        is LoadState.Done -> {
                            if (s.photos.isEmpty() && _state.value.allPhotos.isNotEmpty()) {
                                _state.value = _state.value.copy(
                                    loading = false, authExpired = true, error = null, fromCache = true
                                )
                            } else {
                                cache.save(s.photos)
                                val sel = _state.value.selectedFolders
                                _state.value = _state.value.copy(
                                    loading = false,
                                    allPhotos = s.photos,
                                    photos = filterAndSort(s.photos, sel, _state.value.sortDesc),
                                    error = null, fromCache = false, authExpired = false
                                )
                            }
                        }
                        is LoadState.Error -> handleError(s.message)
                    }
                }
            } catch (e: Exception) {
                handleError(e.message ?: "加载失败(${e::class.simpleName})")
            }
        }
    }

    private fun handleError(msg: String) {
        val hasCache = _state.value.photos.isNotEmpty()
        _state.value = if (hasCache) _state.value.copy(loading = false, authExpired = true, error = null)
        else _state.value.copy(loading = false, error = msg, fromCache = false)
    }

    /** 所有含图片的月份文件夹 (label, count)，供选择页使用 */
    fun folderOptions(): List<Pair<String, Int>> =
        PhotoGrouper.byMonthFolder(_state.value.allPhotos).map { it.label to it.photos.size }

    /** 应用文件夹选择：labels 为选中的月份 label 集合 */
    fun applyFolderSelection(labels: Set<String>) {
        _state.value = _state.value.copy(
            selectedFolders = labels,
            photos = filterAndSort(_state.value.allPhotos, labels, _state.value.sortDesc)
        )
    }

    /** 全选（清除过滤） */
    fun selectAllFolders() {
        _state.value = _state.value.copy(
            selectedFolders = null,
            photos = filterAndSort(_state.value.allPhotos, null, _state.value.sortDesc)
        )
    }

    fun setView(v: GalleryView) { _state.value = _state.value.copy(view = v) }

    fun toggleSort() {
        val desc = !_state.value.sortDesc
        _state.value = _state.value.copy(
            sortDesc = desc,
            photos = filterAndSort(_state.value.allPhotos, _state.value.selectedFolders, desc)
        )
    }

    fun logout() {
        viewModelScope.launch {
            cache.clear()
            tokenStore.clear()
        }
    }

    private fun filterAndSort(all: List<PhotoItem>, selected: Set<String>?, desc: Boolean): List<PhotoItem> {
        val filtered = if (selected == null) all else all.filter { PhotoGrouper.monthLabelOf(it) in selected }
        return if (desc) filtered.sortedByDescending { it.captureTime } else filtered.sortedBy { it.captureTime }
    }
}
