package com.example.changewallpaper

import android.app.Application
import android.content.Intent
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class WallpaperUiState(
    val settings: AppSettings = AppSettings(),
    val imagesByAlbum: Map<String, List<WallpaperImage>> = emptyMap(),
    val networkAlbums: NetworkAlbumsState = NetworkAlbumsState(),
    val rootNetworkAlbums: List<NetworkAlbum> = emptyList(),
    val selectedNetworkAlbum: NetworkAlbum? = null,
    val networkGalleryMode: NetworkGalleryMode? = null,
    val networkGallery: NetworkGalleryState = NetworkGalleryState(),
    val networkConnection: NetworkConnection = NetworkConnection.OTHER,
    val currentWifiSsid: String? = null,
    val connectionStatus: ServerConnectionStatus = ServerConnectionStatus(),
    val isAdminLoggedIn: Boolean = false,
    val isAdminBusy: Boolean = false,
    val downloadingFileNames: Set<String> = emptySet(),
    val downloadMessages: Map<String, String> = emptyMap(),
    val isScanning: Boolean = false,
    val workStatus: WorkStatus = WorkStatus(),
    val userMessage: String = "",
    val gacha: GachaUiState = GachaUiState()
)

class WallpaperViewModel(application: Application) : AndroidViewModel(application) {
    private val store = SettingsStore.get(application)
    private val workManager = WorkManager.getInstance(application)
    private val connectivityManager = application.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val _settings = MutableStateFlow(AppSettings())
    private val _images = MutableStateFlow<Map<String, List<WallpaperImage>>>(emptyMap())
    private val _networkAlbums = MutableStateFlow(NetworkAlbumsState())
    private val _rootNetworkAlbums = MutableStateFlow<List<NetworkAlbum>>(emptyList())
    private val _selectedNetworkAlbum = MutableStateFlow<NetworkAlbum?>(null)
    private val _networkGalleryMode = MutableStateFlow<NetworkGalleryMode?>(null)
    private val _networkGallery = MutableStateFlow(NetworkGalleryState())
    private val _networkConnection = MutableStateFlow(NetworkEndpointResolver.currentConnection(application))
    private val _currentWifiSsid = MutableStateFlow(NetworkEndpointResolver.currentSsid(application))
    private val _connectionStatus = MutableStateFlow(ServerConnectionStatus())
    private val _isAdminLoggedIn = MutableStateFlow(false)
    private val _isAdminBusy = MutableStateFlow(false)
    private val _downloadingFileNames = MutableStateFlow<Set<String>>(emptySet())
    private val _downloadMessages = MutableStateFlow<Map<String, String>>(emptyMap())
    private val _scanning = MutableStateFlow(false)
    private val _workStatus = MutableStateFlow(WorkStatus())
    private val _message = MutableStateFlow("")
    private val _gacha = MutableStateFlow(GachaUiState())
    private val gachaPageCache = java.util.concurrent.ConcurrentHashMap<String, List<String>>()
    private val _uiState = MutableStateFlow(WallpaperUiState())
    private var settingsLoaded = false
    val uiState: StateFlow<WallpaperUiState> = _uiState.asStateFlow()
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = onNetworkChanged()
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) = onNetworkChanged()
        override fun onLost(network: Network) = onNetworkChanged()
    }

    init {
        connectivityManager.registerDefaultNetworkCallback(networkCallback)
        viewModelScope.launch {
            store.ensureMigrated()
            store.settingsFlow.collect { settings ->
                val firstLoad = !settingsLoaded
                settingsLoaded = true
                val albumsChanged = settings.albums != _settings.value.albums
                val endpointChanged = currentApiBaseUrl() !=
                    NetworkEndpointResolver.currentBaseUrl(getApplication(), settings)
                _settings.value = settings
                publish()
                if (albumsChanged) refreshImages()
                if (endpointChanged) {
                    clearNetworkGallery()
                    refreshNetworkAlbums()
                }
                if (firstLoad && settings.isEnabled) {
                    WallpaperScheduler.start(getApplication(), settings.intervalMinutes, settings.source)
                    if (settings.source == WallpaperSource.NETWORK && !settings.isPaused()) {
                        WallpaperScheduler.changeNow(getApplication(), source = settings.source)
                    }
                }
            }
        }
        viewModelScope.launch {
            workManager.getWorkInfosForUniqueWorkFlow(WallpaperScheduler.IMMEDIATE_WORK_NAME)
                .catch { emit(emptyList()) }
                .collect { infos ->
                    val latest = infos.maxByOrNull { it.runAttemptCount }
                    _workStatus.value = when (latest?.state) {
                        WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> WorkStatus(true, "等待执行")
                        WorkInfo.State.RUNNING -> WorkStatus(true, "正在处理图片")
                        WorkInfo.State.SUCCEEDED -> WorkStatus(false, latest.outputData.getString(WallpaperWorker.KEY_MESSAGE).orEmpty())
                        WorkInfo.State.FAILED -> WorkStatus(false, latest.outputData.getString(WallpaperWorker.KEY_MESSAGE) ?: "更换失败")
                        else -> WorkStatus()
                    }
                    publish()
                }
        }
    }

    fun addAlbum(uri: Uri) {
        viewModelScope.launch {
            try {
                getApplication<Application>().contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
                val name = DocumentFile.fromTreeUri(getApplication(), uri)?.name ?: "壁纸相册"
                store.update { current ->
                    val existing = current.albums.firstOrNull { it.treeUri == uri.toString() }
                    val album = existing ?: WallpaperAlbum(UUID.randomUUID().toString(), name, uri.toString())
                    val albums = if (existing == null) current.albums + album else current.albums
                    current.copy(
                        albums = albums,
                        homeAlbumId = current.homeAlbumId ?: album.id,
                        lockAlbumId = current.lockAlbumId ?: album.id,
                        lastError = ""
                    )
                }
                message("已添加相册“$name”")
            } catch (_: SecurityException) {
                message("无法保存文件夹访问权限")
            }
        }
    }

    fun removeAlbum(album: WallpaperAlbum) = update { current ->
        val albums = current.albums.filterNot { it.id == album.id }
        current.copy(
            albums = albums,
            homeAlbumId = current.homeAlbumId.takeUnless { it == album.id } ?: albums.firstOrNull()?.id,
            lockAlbumId = current.lockAlbumId.takeUnless { it == album.id } ?: albums.firstOrNull()?.id,
            indexes = current.indexes - album.id,
            excludedUris = current.excludedUris.filterNot { uri ->
                _images.value[album.id].orEmpty().any { it.uri == uri }
            }.toSet()
        )
    }

    fun setHomeAlbum(id: String) = update { it.copy(homeAlbumId = id) }
    fun setLockAlbum(id: String) = update { it.copy(lockAlbumId = id) }
    fun setIncludeSubfolders(album: WallpaperAlbum, enabled: Boolean) = update { current ->
        current.copy(albums = current.albums.map { if (it.id == album.id) it.copy(includeSubfolders = enabled) else it })
    }
    fun setTarget(value: WallpaperTarget) = update { it.copy(target = value) }
    fun setSource(value: WallpaperSource) = update(reschedule = true) { it.copy(source = value, lastError = "") }
    fun setNetworkMode(value: NetworkMode) = update { it.copy(networkMode = value) }
    fun setNetworkAlbum(name: String?) = update { it.copy(networkAlbumName = name) }
    fun setLockNetworkAlbum(name: String?) = update { it.copy(lockNetworkAlbumName = name) }
    fun setNetworkFavoritesOnly(enabled: Boolean) = update { it.copy(networkFavoritesOnly = enabled) }

    fun toggleFavoriteNetwork(fileName: String) {
        viewModelScope.launch {
            var added = false
            val updated = store.update { current ->
                val favorites = current.favoriteNetworkNames.toMutableSet()
                added = favorites.add(fileName)
                if (!added) favorites.remove(fileName)
                current.copy(
                    favoriteNetworkNames = favorites,
                    networkFavoritesOnly = if (favorites.isEmpty()) false else current.networkFavoritesOnly
                )
            }
            message(if (added) "已加入我的收藏" else "已取消收藏")
            if (_networkGalleryMode.value == NetworkGalleryMode.FAVORITES) {
                loadFavoritesGalleryPage(_networkGallery.value.offset, updated.favoriteNetworkNames)
            }
        }
    }

    fun toggleExcludedNetwork(fileName: String) {
        viewModelScope.launch {
            var excluded = false
            store.update { current ->
                val set = current.excludedNetworkNames.toMutableSet()
                excluded = set.add(fileName)
                if (!excluded) set.remove(fileName)
                current.copy(excludedNetworkNames = set)
            }
            message(if (excluded) "已排除，自动轮换将尽量跳过该壁纸" else "已恢复参与轮换")
        }
    }

    fun testServerConnection(url: String) {
        if (_connectionStatus.value.isTesting) return
        _connectionStatus.value = ServerConnectionStatus(isTesting = true, message = "正在测试连接…")
        publish()
        viewModelScope.launch {
            _connectionStatus.value = NetworkWallpaperClient.testConnection(url)
            publish()
        }
    }

    fun adminLogin(password: String) {
        if (_isAdminBusy.value) return
        val apiBaseUrl = currentApiBaseUrl()
        _isAdminBusy.value = true
        publish()
        viewModelScope.launch {
            val ok = runCatching { NetworkWallpaperClient.adminLogin(apiBaseUrl, password) }.getOrDefault(false)
            _isAdminLoggedIn.value = ok && NetworkWallpaperClient.isAdminLoggedIn(apiBaseUrl)
            _isAdminBusy.value = false
            message(if (_isAdminLoggedIn.value) "管理员登录成功" else "管理员密码错误或无法连接服务端")
        }
    }

    fun adminLogout() {
        val apiBaseUrl = currentApiBaseUrl()
        viewModelScope.launch {
            NetworkWallpaperClient.adminLogout(apiBaseUrl)
            _isAdminLoggedIn.value = false
            message("已退出管理员登录")
        }
    }

    fun adminUploadImage(uri: Uri, folder: String) {
        if (_isAdminBusy.value) return
        val apiBaseUrl = currentApiBaseUrl()
        _isAdminBusy.value = true
        publish()
        viewModelScope.launch {
            runCatching {
                val app = getApplication<Application>()
                val doc = DocumentFile.fromSingleUri(app, uri)
                val fileName = doc?.name?.takeIf(String::isNotBlank) ?: "upload_${System.currentTimeMillis()}.jpg"
                val mimeType = doc?.type?.takeIf(String::isNotBlank) ?: "image/jpeg"
                val bytes = withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("无法读取所选图片")
                }
                NetworkWallpaperClient.adminUpload(apiBaseUrl, folder, fileName, mimeType, bytes)
            }.onSuccess {
                _isAdminBusy.value = false
                message("图片上传成功")
                refreshNetworkGallery()
            }.onFailure { err ->
                _isAdminBusy.value = false
                _isAdminLoggedIn.value = NetworkWallpaperClient.isAdminLoggedIn(apiBaseUrl)
                message("上传失败：${err.message ?: "未知错误"}")
            }
        }
    }

    fun adminDeleteWallpaper(fileName: String) {
        if (_isAdminBusy.value) return
        val apiBaseUrl = currentApiBaseUrl()
        _isAdminBusy.value = true
        publish()
        viewModelScope.launch {
            runCatching {
                NetworkWallpaperClient.adminDelete(apiBaseUrl, fileName)
            }.onSuccess {
                _isAdminBusy.value = false
                store.update { current ->
                    current.copy(
                        favoriteNetworkNames = current.favoriteNetworkNames - fileName,
                        excludedNetworkNames = current.excludedNetworkNames - fileName
                    )
                }
                message("已从服务端删除壁纸")
                refreshNetworkGallery()
            }.onFailure { err ->
                _isAdminBusy.value = false
                _isAdminLoggedIn.value = NetworkWallpaperClient.isAdminLoggedIn(apiBaseUrl)
                message("删除失败：${err.message ?: "未知错误"}")
            }
        }
    }
    fun setApiBaseUrls(wifiUrl: String, mobileUrl: String, wifiSsid: String) {
        val wifi = NetworkWallpaperClient.normalizeBaseUrl(wifiUrl)
        val mobile = NetworkWallpaperClient.normalizeBaseUrl(mobileUrl)
        if (wifi == null || mobile == null) {
            message("请输入有效的 Wi-Fi 和移动数据接口网址")
            return
        }
        viewModelScope.launch {
            val updated = store.update {
                it.copy(
                    wifiApiBaseUrl = wifi,
                    mobileApiBaseUrl = mobile,
                    wifiSsid = wifiSsid.trim().ifBlank { null },
                    lastError = ""
                )
            }
            _settings.value = updated
            clearNetworkGallery()
            message("接口网址已保存")
            refreshNetworkAlbums()
        }
    }
    fun setRotationMode(value: RotationMode) = update { it.copy(rotationMode = value, recentUris = emptyList()) }
    fun setCropMode(value: CropMode) = update { it.copy(cropMode = value) }
    fun setInterval(minutes: Long) = update(reschedule = true) { it.copy(intervalMinutes = minutes.coerceAtLeast(5)) }
    fun setActiveHours(enabled: Boolean, start: Int, end: Int) = update {
        it.copy(activeHoursEnabled = enabled, activeStartHour = start.coerceIn(0, 23), activeEndHour = end.coerceIn(0, 23))
    }
    fun setDesktopProtection(enabled: Boolean) = update { it.copy(desktopProtectionEnabled = enabled) }
    fun setNotifications(enabled: Boolean) = update { it.copy(notificationsEnabled = enabled) }
    fun setTheme(mode: AppThemeMode) = update { it.copy(themeMode = mode) }
    fun setAccent(style: AccentStyle) = update { it.copy(accentStyle = style) }
    fun setGalleryColumns(value: Int) = updateGalleryLayout {
        it.copy(galleryColumns = value.coerceIn(2, 4))
    }

    fun setGalleryRows(value: Int) = updateGalleryLayout {
        it.copy(galleryRows = value.coerceIn(3, 8))
    }

    private fun updateGalleryLayout(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            val updated = store.update(transform)
            _networkGallery.value = NetworkGalleryState(pageSize = updated.galleryPageSize)
            publish()
            if (_networkGalleryMode.value != null) loadNetworkGalleryPage(offset = 0)
        }
    }

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val current = _settings.value
            if (enabled && current.source == WallpaperSource.LOCAL && current.albums.isEmpty()) {
                message("请先添加壁纸相册")
                return@launch
            }
            store.update {
                it.copy(
                    isEnabled = enabled,
                    pausedUntilMillis = 0L,
                    lastError = ""
                )
            }
            if (enabled) {
                WallpaperScheduler.start(
                    getApplication(),
                    current.intervalMinutes,
                    current.source
                )
                if (current.source == WallpaperSource.NETWORK) {
                    WallpaperScheduler.changeNow(getApplication(), source = current.source)
                }
            } else WallpaperScheduler.stop(getApplication())
            message(if (enabled) "自动更换已开启" else "自动更换已停止")
        }
    }

    fun toggleExcluded(image: WallpaperImage) = update { current ->
        val excluded = current.excludedUris.toMutableSet()
        if (!excluded.add(image.uri)) excluded.remove(image.uri)
        current.copy(excludedUris = excluded)
    }

    fun setExcluded(image: WallpaperImage, excluded: Boolean) = update { current ->
        current.copy(excludedUris = if (excluded) current.excludedUris + image.uri else current.excludedUris - image.uri)
    }

    fun changeNow(command: RunCommand = RunCommand.NEXT) {
        if (_workStatus.value.isRunning) return
        val settings = _settings.value
        if (settings.source == WallpaperSource.LOCAL && settings.albums.isEmpty()) {
            message("请先添加壁纸相册")
            return
        }
        _workStatus.value = WorkStatus(true, "正在提交任务")
        publish()
        WallpaperScheduler.changeNow(
            getApplication(),
            command,
            settings.source
        )
    }

    fun setNetworkWallpaper(
        fileName: String,
        target: WallpaperTarget = _settings.value.target,
        cropMode: CropMode = _settings.value.cropMode,
        cropFocus: WallpaperCropFocus = _settings.value.cropFocusFor(fileName)
    ) {
        if (_workStatus.value.isRunning) return
        _workStatus.value = WorkStatus(true, "正在下载网络图片")
        publish()
        viewModelScope.launch {
            storeCropFocus(fileName, cropFocus)
            WallpaperScheduler.changeNow(
                context = getApplication(),
                source = WallpaperSource.NETWORK,
                networkFileName = fileName,
                target = target,
                cropMode = cropMode
            )
        }
    }

    fun setLocalWallpaper(
        image: WallpaperImage,
        target: WallpaperTarget,
        cropMode: CropMode,
        cropFocus: WallpaperCropFocus = _settings.value.cropFocusFor(image.uri)
    ) {
        if (_workStatus.value.isRunning) return
        _workStatus.value = WorkStatus(true, "正在应用所选图片")
        publish()
        viewModelScope.launch {
            storeCropFocus(image.uri, cropFocus)
            WallpaperScheduler.changeNow(
                context = getApplication(),
                source = WallpaperSource.LOCAL,
                localImage = image,
                target = target,
                cropMode = cropMode
            )
        }
    }

    fun resumeAutomation() {
        viewModelScope.launch {
            val updated = store.update { it.copy(pausedUntilMillis = 0L, lastError = "") }
            if (updated.isEnabled) {
                WallpaperScheduler.start(getApplication(), updated.intervalMinutes, updated.source)
            }
            message("自动更换已恢复")
        }
    }

    fun downloadNetworkWallpaper(fileName: String) {
        if (fileName in _downloadingFileNames.value) return
        val apiBaseUrl = currentApiBaseUrl()
        _downloadingFileNames.value += fileName
        _downloadMessages.value -= fileName
        publish()
        viewModelScope.launch {
            runCatching {
                WallpaperFileSaver.saveNetworkWallpaper(
                    getApplication(),
                    fileName,
                    apiBaseUrl
                )
            }.onSuccess { location ->
                val result = "壁纸已保存到$location"
                _downloadMessages.value += fileName to result
                message(result)
            }.onFailure { exception ->
                val result = "下载失败：${exception.message ?: "无法保存壁纸"}"
                _downloadMessages.value += fileName to result
                message(result)
            }
            _downloadingFileNames.value -= fileName
            publish()
        }
    }

    fun onStoragePermissionDenied(fileName: String) {
        val result = "需要存储权限才能下载壁纸"
        _downloadMessages.value += fileName to result
        message(result)
    }

    fun clearHistory() {
        viewModelScope.launch {
            store.update { it.copy(history = emptyList()) }
            store.pruneNetworkHistory()
        }
    }

    fun refreshImages() {
        viewModelScope.launch {
            _scanning.value = true
            publish()
            val result = withContext(Dispatchers.IO) {
                _settings.value.albums.associate { album ->
                    album.id to runCatching { WallpaperScanner.scan(getApplication(), album) }.getOrDefault(emptyList())
                }
            }
            _images.value = result
            _scanning.value = false
            publish()
        }
    }

    fun refreshNetworkAlbums(folder: String? = _networkAlbums.value.currentFolder) {
        if (_networkAlbums.value.isLoading) return
        val apiBaseUrl = currentApiBaseUrl()
        _isAdminLoggedIn.value = NetworkWallpaperClient.isAdminLoggedIn(apiBaseUrl)
        _networkAlbums.value = _networkAlbums.value.copy(isLoading = true, currentFolder = folder, error = "")
        publish()
        viewModelScope.launch {
            runCatching { NetworkWallpaperClient.fetchAlbums(apiBaseUrl, folder) }
                .onSuccess { result ->
                    if (apiBaseUrl != currentApiBaseUrl()) return@onSuccess
                    _networkAlbums.value = result
                    if (folder == null) _rootNetworkAlbums.value = result.albums
                    val selectedName = _selectedNetworkAlbum.value?.name
                    if (selectedName != null && _networkGalleryMode.value == NetworkGalleryMode.ALBUM) {
                        val updated = result.albums.firstOrNull { it.name == selectedName }
                        if (updated != null) _selectedNetworkAlbum.value = updated
                    }
                }
                .onFailure { exception ->
                    if (apiBaseUrl != currentApiBaseUrl()) return@onFailure
                    _networkAlbums.value = _networkAlbums.value.copy(
                        isLoading = false,
                        error = exception.message ?: "无法加载网络相册"
                    )
                }
            publish()
        }
    }

    fun openNetworkAlbum(album: NetworkAlbum, forcePhotos: Boolean = false) {
        if (album.hasAlbums && !forcePhotos) {
            _selectedNetworkAlbum.value = null
            _networkGalleryMode.value = null
            _networkGallery.value = NetworkGalleryState(pageSize = _settings.value.galleryPageSize)
            publish()
            refreshNetworkAlbums(album.name)
            return
        }
        _selectedNetworkAlbum.value = album
        _networkGalleryMode.value = NetworkGalleryMode.ALBUM
        _networkGallery.value = NetworkGalleryState(pageSize = _settings.value.galleryPageSize)
        publish()
        loadNetworkGalleryPage(offset = 0)
    }

    fun openRecentGallery() {
        _selectedNetworkAlbum.value = null
        _networkGalleryMode.value = NetworkGalleryMode.RECENT
        _networkGallery.value = NetworkGalleryState(pageSize = _settings.value.galleryPageSize)
        publish()
        loadNetworkGalleryPage(offset = 0)
    }

    fun openFavoritesGallery() {
        _selectedNetworkAlbum.value = null
        _networkGalleryMode.value = NetworkGalleryMode.FAVORITES
        _networkGallery.value = NetworkGalleryState(pageSize = _settings.value.galleryPageSize)
        publish()
        loadFavoritesGalleryPage(offset = 0)
    }

    fun closeNetworkAlbum() {
        if (_networkGalleryMode.value != null) {
            _selectedNetworkAlbum.value = null
            _networkGalleryMode.value = null
            _networkGallery.value = NetworkGalleryState(pageSize = _settings.value.galleryPageSize)
            publish()
            return
        }
        val currentFolder = _networkAlbums.value.currentFolder ?: return
        val parent = currentFolder.substringBeforeLast('/', "").ifBlank { null }
        refreshNetworkAlbums(parent)
    }

    fun refreshNetworkGallery() {
        if (_networkGalleryMode.value == null) refreshNetworkAlbums(_networkAlbums.value.currentFolder)
        else loadNetworkGalleryPage(offset = 0)
    }

    fun previousNetworkGalleryPage() {
        val state = _networkGallery.value
        if (!state.hasPreviousPage) return
        loadNetworkGalleryPage((state.offset - state.pageSize).coerceAtLeast(0))
    }

    fun nextNetworkGalleryPage() {
        val state = _networkGallery.value
        if (!state.hasNextPage) return
        loadNetworkGalleryPage(state.offset + state.wallpapers.size)
    }

    private fun loadFavoritesGalleryPage(
        offset: Int,
        favorites: Set<String> = _settings.value.favoriteNetworkNames
    ) {
        val pageSize = _settings.value.galleryPageSize
        val apiBaseUrl = currentApiBaseUrl()
        val sorted = favorites.sorted()
        val safeOffset = if (offset >= sorted.size) 0 else offset
        val slice = sorted.drop(safeOffset).take(pageSize)
        _networkGallery.value = NetworkGalleryState(
            isLoading = false,
            wallpapers = slice.map { NetworkWallpaperClient.galleryItem(it, apiBaseUrl) },
            totalCount = sorted.size,
            offset = safeOffset,
            pageSize = pageSize,
            hasMore = safeOffset + slice.size < sorted.size
        )
        publish()
    }

    private fun loadNetworkGalleryPage(offset: Int) {
        val mode = _networkGalleryMode.value ?: return
        if (mode == NetworkGalleryMode.FAVORITES) {
            loadFavoritesGalleryPage(offset)
            return
        }
        if (_networkGallery.value.isLoading) return
        val pageSize = _networkGallery.value.pageSize
        val apiBaseUrl = currentApiBaseUrl()
        if (mode == NetworkGalleryMode.RECENT) {
            _networkGallery.value = _networkGallery.value.copy(isLoading = true, error = "")
            publish()
            viewModelScope.launch {
                runCatching { NetworkWallpaperClient.fetchRecentPage(offset, pageSize, apiBaseUrl) }
                    .onSuccess { page ->
                        if (apiBaseUrl != currentApiBaseUrl() || _networkGalleryMode.value != NetworkGalleryMode.RECENT ||
                            _networkGallery.value.pageSize != pageSize
                        ) return@onSuccess
                        _networkGallery.value = NetworkGalleryState(
                            wallpapers = page.items,
                            totalCount = page.total,
                            offset = page.offset,
                            pageSize = page.limit,
                            hasMore = page.hasMore
                        )
                    }
                    .onFailure { exception ->
                        if (apiBaseUrl != currentApiBaseUrl() || _networkGalleryMode.value != NetworkGalleryMode.RECENT ||
                            _networkGallery.value.pageSize != pageSize
                        ) return@onFailure
                        _networkGallery.value = _networkGallery.value.copy(
                            isLoading = false,
                            error = exception.message ?: "无法加载近 30 天壁纸"
                        )
                    }
                publish()
            }
            return
        }
        val album = _selectedNetworkAlbum.value ?: return
        _networkGallery.value = _networkGallery.value.copy(isLoading = true, error = "")
        publish()
        viewModelScope.launch {
            runCatching { NetworkWallpaperClient.fetchGalleryPage(offset, pageSize, album.name, apiBaseUrl) }
                .onSuccess { page ->
                    if (apiBaseUrl != currentApiBaseUrl() || _selectedNetworkAlbum.value?.name != album.name ||
                        _networkGallery.value.pageSize != pageSize
                    ) return@onSuccess
                    _networkGallery.value = NetworkGalleryState(
                        wallpapers = page.fileNames.map { fileName ->
                            NetworkWallpaperClient.galleryItem(fileName, apiBaseUrl)
                        },
                        totalCount = page.total,
                        offset = page.offset,
                        pageSize = page.limit,
                        hasMore = page.hasMore
                    )
                }
                .onFailure { exception ->
                    if (apiBaseUrl != currentApiBaseUrl() || _selectedNetworkAlbum.value?.name != album.name ||
                        _networkGallery.value.pageSize != pageSize
                    ) return@onFailure
                    _networkGallery.value = _networkGallery.value.copy(
                        isLoading = false,
                        error = exception.message ?: "无法加载网络图库"
                    )
                }
            publish()
        }
    }

    fun exportSettings(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val json = store.exportJson()
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openOutputStream(uri, "wt").use { stream ->
                        checkNotNull(stream).writer().use { it.write(json) }
                    }
                }
            }.onSuccess { message("设置已导出") }
                .onFailure { message("导出失败：${it.message}") }
        }
    }

    fun importSettings(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val json = withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openInputStream(uri).use { stream ->
                        checkNotNull(stream).reader().use { it.readText() }
                    }
                }
                store.importJson(json)
                WallpaperScheduler.stop(getApplication())
            }.onSuccess {
                message("设置已导入，请确认相册访问权限后重新开启")
                refreshImages()
            }.onFailure { message("导入失败：${it.message}") }
        }
    }

    fun consumeMessage() {
        _message.value = ""
        publish()
    }

    private fun update(reschedule: Boolean = false, transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            val updated = store.update(transform)
            if (reschedule && updated.isEnabled) {
                WallpaperScheduler.start(
                    getApplication(),
                    updated.intervalMinutes,
                    updated.source
                )
            }
        }
    }

    private suspend fun storeCropFocus(imageKey: String, cropFocus: WallpaperCropFocus) {
        store.update { current ->
            val normalized = WallpaperCropFocus(
                home = cropFocus.home.normalized(),
                lock = cropFocus.lock.normalized()
            )
            current.copy(cropFocuses = (current.cropFocuses + (imageKey to normalized)).entries.toList()
                .takeLast(MAX_CROP_FOCUSES)
                .associate { it.toPair() })
        }
    }

    private fun message(value: String) {
        _message.value = value
        publish()
    }

    private fun currentApiBaseUrl(): String =
        NetworkEndpointResolver.currentBaseUrl(getApplication(), _settings.value)

    fun refreshNetworkConnection() = onNetworkChanged()

    private fun onNetworkChanged() {
        viewModelScope.launch {
            val connection = NetworkEndpointResolver.currentConnection(getApplication())
            val ssid = NetworkEndpointResolver.currentSsid(getApplication())
            if (connection == _networkConnection.value && ssid == _currentWifiSsid.value) return@launch
            _networkConnection.value = connection
            _currentWifiSsid.value = ssid
            clearNetworkGallery()
            refreshNetworkAlbums()
        }
    }

    private fun clearNetworkGallery() {
        _selectedNetworkAlbum.value = null
        _networkGalleryMode.value = null
        _networkGallery.value = NetworkGalleryState(pageSize = _settings.value.galleryPageSize)
        _networkAlbums.value = NetworkAlbumsState()
        _rootNetworkAlbums.value = emptyList()
        _isAdminLoggedIn.value = NetworkWallpaperClient.isAdminLoggedIn(currentApiBaseUrl())
        gachaPageCache.clear()
        publish()
    }

    fun setGachaSource(source: WallpaperSource) {
        if (_gacha.value.source == source) return
        _gacha.value = _gacha.value.copy(
            source = source,
            error = ""
        )
        publish()
        if (source == WallpaperSource.NETWORK && _networkAlbums.value.albums.isEmpty()) {
            refreshNetworkAlbums()
        }
    }

    fun setGachaNetworkFolder(folder: String?) {
        if (_gacha.value.selectedNetworkFolder == folder) return
        _gacha.value = _gacha.value.copy(
            selectedNetworkFolder = folder,
            error = ""
        )
        publish()
    }

    fun setGachaLocalAlbum(albumId: String?) {
        if (_gacha.value.selectedLocalAlbumId == albumId) return
        _gacha.value = _gacha.value.copy(
            selectedLocalAlbumId = albumId,
            error = ""
        )
        publish()
    }

    fun drawGacha(count: Int) {
        val safeCount = count.coerceIn(1, 10)
        val current = _gacha.value
        if (current.isDrawing) return
        val nextSerial = current.drawSerial + 1

        if (current.source == WallpaperSource.LOCAL) {
            val allImages = if (current.selectedLocalAlbumId == null) {
                _images.value.values.flatten()
            } else {
                _images.value[current.selectedLocalAlbumId].orEmpty()
            }
            val excluded = _settings.value.excludedUris
            val pool = allImages.filterNot { it.uri in excluded }.ifEmpty { allImages }
            if (pool.isEmpty()) {
                _gacha.value = current.copy(error = "当前本地卡池暂无可用图片，请先在图库添加相册")
                publish()
                return
            }
            val cards = GachaEngine.drawFromLocal(pool, safeCount)
            _gacha.value = current.copy(
                isDrawing = false,
                cards = cards,
                drawSerial = nextSerial,
                error = ""
            )
            publish()
            return
        }

        val apiBaseUrl = currentApiBaseUrl()
        val folder = current.selectedNetworkFolder
        val knownTotal = if (folder == null) {
            _networkAlbums.value.totalCount.takeIf { it > 0 }
        } else {
            _networkAlbums.value.albums.firstOrNull { it.name == folder }?.count?.takeIf { it > 0 }
        }

        _gacha.value = current.copy(isDrawing = true, error = "")
        publish()
        viewModelScope.launch {
            runCatching {
                GachaEngine.drawFromNetwork(
                    apiBaseUrl = apiBaseUrl,
                    folder = folder,
                    knownTotal = knownTotal,
                    count = safeCount,
                    pageCache = gachaPageCache
                )
            }.onSuccess { cards ->
                if (_gacha.value.source != WallpaperSource.NETWORK ||
                    _gacha.value.selectedNetworkFolder != folder ||
                    apiBaseUrl != currentApiBaseUrl()
                ) {
                    _gacha.value = _gacha.value.copy(isDrawing = false)
                    publish()
                    return@onSuccess
                }
                if (cards.isEmpty()) {
                    _gacha.value = _gacha.value.copy(
                        isDrawing = false,
                        error = "当前网络卡池暂无壁纸"
                    )
                } else {
                    _gacha.value = _gacha.value.copy(
                        isDrawing = false,
                        cards = cards,
                        drawSerial = nextSerial,
                        error = ""
                    )
                }
                publish()
            }.onFailure { exception ->
                _gacha.value = _gacha.value.copy(
                    isDrawing = false,
                    error = exception.message ?: "抽卡失败，请检查网络连接"
                )
                publish()
            }
        }
    }

    fun revealGachaCard(cardId: String) {
        val current = _gacha.value
        val updated = current.cards.map { card ->
            if (card.id == cardId && !card.isRevealed) card.copy(isRevealed = true) else card
        }
        if (updated != current.cards) {
            _gacha.value = current.copy(cards = updated)
            publish()
        }
    }

    fun revealAllGachaCards() {
        val current = _gacha.value
        if (!current.hasUnrevealed) return
        _gacha.value = current.copy(cards = current.cards.map { it.copy(isRevealed = true) })
        publish()
    }

    fun resetGachaStage() {
        val current = _gacha.value
        if (current.cards.isEmpty() && current.error.isBlank()) return
        _gacha.value = current.copy(cards = emptyList(), error = "")
        publish()
    }

    override fun onCleared() {
        connectivityManager.unregisterNetworkCallback(networkCallback)
        super.onCleared()
    }

    private fun publish() {
        _uiState.value = WallpaperUiState(
            settings = _settings.value,
            imagesByAlbum = _images.value,
            networkAlbums = _networkAlbums.value,
            rootNetworkAlbums = _rootNetworkAlbums.value,
            selectedNetworkAlbum = _selectedNetworkAlbum.value,
            networkGalleryMode = _networkGalleryMode.value,
            networkGallery = _networkGallery.value,
            networkConnection = _networkConnection.value,
            currentWifiSsid = _currentWifiSsid.value,
            connectionStatus = _connectionStatus.value,
            isAdminLoggedIn = _isAdminLoggedIn.value,
            isAdminBusy = _isAdminBusy.value,
            downloadingFileNames = _downloadingFileNames.value,
            downloadMessages = _downloadMessages.value,
            isScanning = _scanning.value,
            workStatus = _workStatus.value,
            userMessage = _message.value,
            gacha = _gacha.value
        )
    }

    companion object {
        private const val MAX_CROP_FOCUSES = 500
    }
}
