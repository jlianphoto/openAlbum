
# 115相册 (Album115)

连接 115 网盘 / OpenList(Alist) 的 Android 相册 App。UI 参考阿里云盘相册，支持标准/年/月/日四种归档视图、大图缩放预览、原图加载与 EXIF 详情。

- 包名：`com.example.album115`
- minSdk 24 / targetSdk 34
- 技术栈：Kotlin + Jetpack Compose + Coil + Retrofit + DataStore + ExifInterface
- 构建产物：`app/build/outputs/apk/debug/app-debug.apk`

---

## 一、安装

```bash
adb install app/build/outputs/apk/debug/app-debug.apk
```
或将 APK 传到手机直接安装（需允许"安装未知来源应用"）。

---

## 二、登录（两种方式）

登录页顶部可切换 **后端类型**：

### 方式 A：115 开放平台
1. 填写 **Access Token** 与 **Refresh Token**（115 开放平台应用授权后获取）。
2. App 使用 OAuth2 `grant_type=refresh_token` 自动刷新过期的 Access Token。
3. 点击"登录"，App 调用 `verify()` 校验 Token 有效性，成功后持久化会话。

### 方式 B：OpenList / Alist
1. 填写 **服务器地址**（如 `https://your-alist-host`）、**访问令牌 Token**。
2. 走 Alist 稳定接口 `/api/fs/list`、`/api/fs/raw`、`/api/fs/thumb`，可直接跑通演示。

> 会话通过 DataStore 本地安全存储，下次启动自动恢复，无需重复登录。

---

## 三、四种视图（严格对齐阿里云盘）

进入相册后，顶部胶囊按钮切换视图：

| 视图 | 归档维度 | 列数 | 交互 |
|------|----------|------|------|
| **标准** | 按月份整理成文件夹（显示月份 + 文件数量） | 文件夹 3 列 | 点击文件夹 → 图片列表 3 列 → 点击大图预览 |
| **年** | 按年（如 2026、2025） | 6 列 | 点击 → 大图预览，支持缩放 |
| **月** | 按年月（如 2026年5月） | 4 列 | 点击 → 大图预览，支持缩放 |
| **日** | 按日（如 2026年5月1日） | 3 列 | 点击 → 大图预览，支持缩放 |

列表支持**按拍摄时间排序**（EXIF DateTimeOriginal，缺失时回退到文件更新时间）。

---

## 四、大图预览

- **左右滑动**切换照片（HorizontalPager）。
- **双指缩放 / 平移 / 双击放大**查看细节。
- 顶部右侧 **原图按钮**：切换加载 `rawUrl` 原图，详情中显示原图大小。
- 顶部右侧 **详情按钮**：BottomSheet 展示
  - 图片名称
  - 拍摄时间（EXIF）
  - 拍摄设备信息（Make / Model）
  - 文件大小

---

## 五、实现说明与已知限制

1. **图片全量读取**：`PhotoRepository` 递归分页遍历网盘目录，收集所有图片文件；为提取拍摄时间，下载每个文件头部约 2MB 交给 `ExifInterface` 解析（网络密集，首次加载较慢，已做进度回调）。
2. **缩略图加载**：Coil `ImageLoader` 统一注入 `Authorization` / `Cookie` 鉴权头，直链加载缩略图。
3. **115 端点微调**：因开发沙箱无外网，115 开放平台的具体端点（`proapi.115.com` / `openapi.115.com`）与响应字段集中封装在 `Ali115Backend.kt` 常量区，若与最新官方文档有出入，只需修改该文件的 URL 常量与字段映射即可，无需改动 UI 层。
4. **HEIF/HEIC**：当前 Coil 核心解码器覆盖 JPEG/PNG/WebP/GIF/BMP；如需 API 28+ 的 HEIF 支持，可追加 `coil-kt:coil-video` 或系统 ImageDecoder 解码器。

---

## 六、目录结构

```
app/src/main/java/com/example/album115/
├── AlbumApp.kt              # Application + AppContainer(手动DI)
├── MainActivity.kt          # Compose 入口
├── data/
│   ├── model/               # CloudFile / PhotoItem
│   ├── backend/             # CloudBackend 接口 + OpenList/Ali115 实现 + Factory
│   ├── net/Http.kt          # OkHttp 单例
│   ├── prefs/TokenStore.kt  # DataStore 会话存储
│   └── repo/PhotoRepository.kt  # 全量拉图 + EXIF + 排序
├── domain/PhotoGrouper.kt   # 标准/年/月/日 分组
└── ui/
    ├── login/               # 登录页 + VM
    ├── gallery/             # 相册四视图 + VM
    ├── viewer/              # 大图预览(缩放/原图/详情)
    ├── image/ImageLoaders.kt# Coil 鉴权 ImageLoader
    ├── theme/               # Material3 主题
    └── AppRoot.kt           # 状态驱动导航
```
