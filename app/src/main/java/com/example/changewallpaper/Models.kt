package com.example.changewallpaper

enum class WallpaperSource(val storedValue: String) {
    NETWORK("network"), LOCAL("local");

    companion object {
        fun from(value: String?): WallpaperSource = entries.firstOrNull { it.storedValue == value } ?: NETWORK
    }
}

enum class NetworkMode(val storedValue: String, val endpoint: String) {
    CURRENT("current", "current"), NEXT("next", "next"), RANDOM("random", "random");

    companion object {
        fun from(value: String?): NetworkMode = entries.firstOrNull { it.storedValue == value } ?: CURRENT
    }
}

enum class WallpaperTarget(val storedValue: String) {
    HOME("home"), LOCK("lock"), BOTH("both");

    companion object {
        fun from(value: String?): WallpaperTarget = entries.firstOrNull { it.storedValue == value } ?: BOTH
    }
}

enum class RotationMode(val storedValue: String) {
    SEQUENTIAL("sequential"), RANDOM("random"), SHUFFLE("shuffle");

    companion object {
        fun from(value: String?): RotationMode = entries.firstOrNull { it.storedValue == value } ?: SEQUENTIAL
    }
}

enum class CropMode(val storedValue: String) {
    SMART("smart"), FILL("fill"), FIT("fit"), BLUR("blur");

    companion object {
        fun from(value: String?): CropMode = entries.firstOrNull { it.storedValue == value } ?: SMART
    }
}

enum class AppThemeMode(val storedValue: String) {
    SYSTEM("system"), LIGHT("light"), DARK("dark");

    companion object {
        fun from(value: String?): AppThemeMode = entries.firstOrNull { it.storedValue == value } ?: LIGHT
    }
}

enum class AccentStyle(val storedValue: String) {
    MINIMAL("minimal"), LAVENDER("lavender"), FOREST("forest"), OCEAN("ocean"), SUNSET("sunset"), DYNAMIC("dynamic");

    companion object {
        fun from(value: String?): AccentStyle = entries.firstOrNull { it.storedValue == value } ?: MINIMAL
    }
}

data class WallpaperAlbum(
    val id: String,
    val name: String,
    val treeUri: String,
    val includeSubfolders: Boolean = true
)

data class WallpaperImage(
    val albumId: String,
    val uri: String,
    val name: String
)

data class CropFocus(
    val x: Float = 0.5f,
    val y: Float = 0.5f
) {
    fun normalized(): CropFocus = CropFocus(
        x.takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: 0.5f,
        y.takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: 0.5f
    )
}

data class WallpaperCropFocus(
    val home: CropFocus = CropFocus(),
    val lock: CropFocus = CropFocus()
) {
    fun forTarget(target: WallpaperTarget): CropFocus = when (target) {
        WallpaperTarget.HOME, WallpaperTarget.BOTH -> home
        WallpaperTarget.LOCK -> lock
    }
}

data class NetworkWallpaper(
    val fileName: String,
    val thumbnailUrl: String,
    val imageUrl: String,
    val postedAt: String? = null
)

data class NetworkAlbum(
    val name: String,
    val coverFileName: String,
    val count: Int,
    val coverUrl: String,
    val hasAlbums: Boolean = false
) {
    val displayName: String
        get() = name.substringAfterLast('/').ifBlank { "未分类" }
}

data class NetworkAlbumsState(
    val isLoading: Boolean = false,
    val albums: List<NetworkAlbum> = emptyList(),
    val totalCount: Int = 0,
    val currentFolder: String? = null,
    val error: String = ""
)

data class ServerConnectionStatus(
    val isTesting: Boolean = false,
    val success: Boolean? = null,
    val latencyMs: Long = 0L,
    val wallpaperCount: Int? = null,
    val message: String = ""
)

enum class NetworkGalleryMode { ALBUM, RECENT, FAVORITES }

data class NetworkGalleryPage(
    val total: Int,
    val offset: Int,
    val limit: Int,
    val hasMore: Boolean,
    val fileNames: List<String>
)

data class NetworkGalleryState(
    val isLoading: Boolean = false,
    val wallpapers: List<NetworkWallpaper> = emptyList(),
    val totalCount: Int = 0,
    val offset: Int = 0,
    val pageSize: Int = 24,
    val hasMore: Boolean = false,
    val error: String = ""
) {
    val pageCount: Int
        get() = if (totalCount == 0) 0 else (totalCount + pageSize - 1) / pageSize

    val pageIndex: Int
        get() = if (pageSize == 0) 0 else offset / pageSize

    val hasPreviousPage: Boolean
        get() = offset > 0

    val hasNextPage: Boolean
        get() = hasMore
}

data class HistoryEntry(
    val timestamp: Long,
    val imageName: String,
    val imageUri: String,
    val target: WallpaperTarget,
    val success: Boolean,
    val message: String = "",
    val networkFileName: String? = null
)

data class AppSettings(
    val source: WallpaperSource = WallpaperSource.NETWORK,
    val wifiApiBaseUrl: String = NetworkWallpaperClient.BASE_URL,
    val mobileApiBaseUrl: String = NetworkWallpaperClient.BASE_URL,
    val wifiSsid: String? = null,
    val networkMode: NetworkMode = NetworkMode.CURRENT,
    val networkAlbumName: String? = null,
    val lockNetworkAlbumName: String? = null,
    val networkFavoritesOnly: Boolean = false,
    val favoriteNetworkNames: Set<String> = emptySet(),
    val excludedNetworkNames: Set<String> = emptySet(),
    val galleryColumns: Int = 3,
    val galleryRows: Int = 6,
    val albums: List<WallpaperAlbum> = emptyList(),
    val homeAlbumId: String? = null,
    val lockAlbumId: String? = null,
    val intervalMinutes: Long = 5,
    val target: WallpaperTarget = WallpaperTarget.BOTH,
    val rotationMode: RotationMode = RotationMode.SEQUENTIAL,
    val cropMode: CropMode = CropMode.SMART,
    val cropFocuses: Map<String, WallpaperCropFocus> = emptyMap(),
    val isEnabled: Boolean = false,
    val indexes: Map<String, Int> = emptyMap(),
    val excludedUris: Set<String> = emptySet(),
    val recentUris: List<String> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
    val activeHoursEnabled: Boolean = false,
    val activeStartHour: Int = 8,
    val activeEndHour: Int = 23,
    val desktopProtectionEnabled: Boolean = false,
    val notificationsEnabled: Boolean = false,
    val themeMode: AppThemeMode = AppThemeMode.LIGHT,
    val accentStyle: AccentStyle = AccentStyle.MINIMAL,
    val pausedUntilMillis: Long = 0L,
    val lastError: String = ""
) {
    val galleryPageSize: Int
        get() = galleryColumns.coerceIn(2, 4) * galleryRows.coerceIn(3, 8)

    fun albumFor(target: WallpaperTarget): WallpaperAlbum? {
        val id = when (target) {
            WallpaperTarget.HOME -> homeAlbumId ?: albums.firstOrNull()?.id
            WallpaperTarget.LOCK -> lockAlbumId ?: homeAlbumId ?: albums.firstOrNull()?.id
            WallpaperTarget.BOTH -> homeAlbumId ?: albums.firstOrNull()?.id
        }
        return albums.firstOrNull { it.id == id }
    }

    fun networkAlbumFor(target: WallpaperTarget): String? = when (target) {
        WallpaperTarget.HOME, WallpaperTarget.BOTH -> networkAlbumName
        WallpaperTarget.LOCK -> lockNetworkAlbumName ?: networkAlbumName
    }

    fun cropFocusFor(imageKey: String): WallpaperCropFocus =
        cropFocuses[imageKey] ?: WallpaperCropFocus()

    fun isPaused(nowMillis: Long = System.currentTimeMillis()): Boolean = pausedUntilMillis > nowMillis
}

enum class RunCommand { NEXT, PREVIOUS, RANDOM }

data class WorkStatus(
    val isRunning: Boolean = false,
    val message: String = ""
)
