package com.example.album115.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.album115.AppContainer
import com.example.album115.data.backend.BackendFactory
import com.example.album115.data.model.PhotoItem
import com.example.album115.data.prefs.AuthSession
import com.example.album115.ui.gallery.FolderPickerScreen
import com.example.album115.ui.gallery.FolderScreen
import com.example.album115.ui.gallery.GalleryScreen
import com.example.album115.ui.gallery.GalleryViewModel
import com.example.album115.ui.login.LoginScreen
import com.example.album115.ui.login.LoginViewModel
import com.example.album115.ui.theme.Album115Theme
import com.example.album115.ui.viewer.PhotoViewerScreen
import kotlinx.coroutines.launch

@Composable
fun AppRoot(container: AppContainer) {
    var session by remember { mutableStateOf<AuthSession?>(null) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        container.tokenStore.session.collect {
            session = it
            loaded = true
        }
    }

    Album115Theme {
        when {
            !loaded -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(32.dp), color = Color.Black)
            }
            session == null -> LoginHost(container)
            else -> GalleryHost(container, session!!)
        }
    }
}

@Composable
private fun LoginHost(container: AppContainer) {
    val vm: LoginViewModel = viewModel(
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                LoginViewModel(container.tokenStore) as T
        }
    )
    LoginScreen(vm, onLoggedIn = { })
}

/** 页面栈条目 */
private sealed class GalleryPage {
    object Main : GalleryPage()
    object FolderPicker : GalleryPage()
    data class Folder(val label: String, val photos: List<PhotoItem>) : GalleryPage()
    data class Viewer(val photos: List<PhotoItem>, val index: Int) : GalleryPage()
}

@Composable
private fun GalleryHost(container: AppContainer, session: AuthSession) {

    val backend = remember(session) {
        BackendFactory.create(session) { access, refresh, expiresAt ->
            container.appScope.launch {
                container.tokenStore.updateTokens(access, refresh, expiresAt)
            }
        }
    }
    val vm: GalleryViewModel = viewModel(
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                GalleryViewModel(container.repository, backend, container.photoCache, container.tokenStore) as T
        }
    )

    var stack by remember { mutableStateOf(listOf<GalleryPage>(GalleryPage.Main)) }
    var pushing by remember { mutableStateOf(true) }

    fun push(p: GalleryPage) { pushing = true; stack = stack + p }
    fun pop() { pushing = false; if (stack.size > 1) stack = stack.dropLast(1) }

    BackHandler(enabled = stack.size > 1) { pop() }

    AnimatedContent(
        targetState = stack.last(),
        transitionSpec = {
            val dir = if (pushing) 1 else -1
            (slideInHorizontally(tween(220)) { full -> dir * full } + fadeIn(tween(220)))
                .togetherWith(slideOutHorizontally(tween(220)) { full -> -dir * full } + fadeOut(tween(220)))
        },
        label = "pageStack"
    ) { page ->
        when (page) {
            GalleryPage.Main -> GalleryScreen(
                vm = vm,
                onOpenPhoto = { photos, index -> push(GalleryPage.Viewer(photos, index)) },
                onOpenFolder = { label, photos -> push(GalleryPage.Folder(label, photos)) },
                onOpenFolderPicker = { push(GalleryPage.FolderPicker) },
                onLogout = {
                    stack = listOf(GalleryPage.Main)
                    vm.logout()
                }
            )
            GalleryPage.FolderPicker -> FolderPickerScreen(
                vm = vm,
                onBack = { pop() },
                onApplied = { pop() }
            )
            is GalleryPage.Folder -> FolderScreen(
                label = page.label,
                photos = page.photos,
                onOpenPhoto = { index -> push(GalleryPage.Viewer(page.photos, index)) },
                onBack = { pop() }
            )
            is GalleryPage.Viewer -> PhotoViewerScreen(
                photos = page.photos,
                initialIndex = page.index,
                onBack = { pop() }
            )
        }
    }
}
