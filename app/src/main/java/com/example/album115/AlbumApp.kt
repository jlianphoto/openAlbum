package com.example.album115

import android.app.Application
import com.example.album115.data.cache.PhotoCache
import com.example.album115.data.prefs.TokenStore
import com.example.album115.data.repo.PhotoRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** 轻量手动依赖容器（避免引入 Hilt 增加构建复杂度） */
class AppContainer(app: Application) {
    val tokenStore: TokenStore = TokenStore(app)
    val repository: PhotoRepository = PhotoRepository(app)
    val photoCache: PhotoCache = PhotoCache(app)

    /**
     * App 级作用域：用于 Token 刷新后写回 DataStore。
     * 不能用 rememberCoroutineScope（随界面销毁被取消，导致轮换后的新 token 丢失，
     * 下次冷启动用已作废的 refresh token → 刷新失败 → 数据丢失）。
     */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
}

class AlbumApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
