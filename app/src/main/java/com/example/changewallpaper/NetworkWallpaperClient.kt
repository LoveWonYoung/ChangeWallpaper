package com.example.changewallpaper

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.OutputStream
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class DownloadedWallpaper(
    val image: WallpaperImage,
    val historyUrl: String,
    val networkFileName: String? = null
)

data class NetworkRecentPage(
    val days: Int,
    val total: Int,
    val offset: Int,
    val limit: Int,
    val hasMore: Boolean,
    val items: List<NetworkWallpaper>
)

class WallpaperHttpException(
    val statusCode: Int,
    message: String
) : IOException(message) {
    val retryable: Boolean get() = statusCode >= 500
}

object NetworkWallpaperClient {
    const val BASE_URL = "https://wallpaper.wonyoung.top"
    const val NETWORK_ALBUM_ID = "network"

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val adminCookies = ConcurrentHashMap<String, String>()

    suspend fun downloadCurrent(
        context: Context,
        mode: NetworkMode,
        apiBaseUrl: String = BASE_URL,
        folder: String? = null
    ): DownloadedWallpaper =
        download(
            context = context,
            url = endpointUrl(mode, apiBaseUrl, folder),
            displayName = folder?.let { "$it 相册壁纸" } ?: when (mode) {
                NetworkMode.CURRENT -> "同步壁纸"
                NetworkMode.NEXT -> "独立轮换壁纸"
                NetworkMode.RANDOM -> "随机壁纸"
            }
        )

    suspend fun downloadGalleryImage(
        context: Context,
        fileName: String,
        apiBaseUrl: String = BASE_URL
    ): DownloadedWallpaper = download(context, imageUrl(fileName, apiBaseUrl), fileName, knownFileName = fileName)

    fun previousDownload(context: Context, folder: String? = null, apiBaseUrl: String = BASE_URL): DownloadedWallpaper? {
        val previous = NetworkWallpaperHistoryStore(context.noBackupFilesDir).previous() ?: return null
        if (!isPreviousUrlAllowed(previous.sourceUrl, apiBaseUrl, folder)) return null
        return DownloadedWallpaper(
            image = WallpaperImage(NETWORK_ALBUM_ID, previous.historyUri, previous.name),
            historyUrl = previous.historyUri
        )
    }

    internal fun isLegacyMutableHistoryUri(value: String): Boolean {
        val url = value.toHttpUrlOrNull()
        if (url != null) {
            return url.pathSegments.lastOrNull() in setOf("current", "next", "random") &&
                url.pathSegments.dropLast(1).lastOrNull() !in setOf("image", "thumb")
        }
        return value.startsWith("file:") &&
            value.substringAfterLast('/') in setOf("wallpaper-latest", "wallpaper-previous")
    }

    internal fun normalizeHistoryEntry(entry: HistoryEntry): HistoryEntry =
        if (isLegacyMutableHistoryUri(entry.imageUri)) {
            entry.copy(
                imageUri = "",
                message = listOf(entry.message, "旧记录未保存固定图片，无法还原预览").filter(String::isNotBlank).joinToString("；")
            )
        } else entry

    suspend fun copyGalleryImageTo(
        fileName: String,
        apiBaseUrl: String = BASE_URL,
        output: OutputStream
    ): String = withContext(Dispatchers.IO) {
        client.newCall(noCacheRequest(imageUrl(fileName, apiBaseUrl))).execute().use { response ->
            if (!response.isSuccessful) throw httpException(response.code)
            val contentType = response.header("Content-Type").orEmpty().substringBefore(';').trim()
            if (!contentType.startsWith("image/", ignoreCase = true)) {
                throw IOException("服务端返回的不是图片")
            }
            val body = response.body ?: throw IOException("服务端返回了空图片")
            body.byteStream().use { input -> input.copyTo(output) }
            output.flush()
            contentType.lowercase()
        }
    }

    suspend fun fetchAlbums(
        apiBaseUrl: String = BASE_URL,
        folder: String? = null
    ): NetworkAlbumsState = withContext(Dispatchers.IO) {
        val urlBuilder = apiBaseUrl.toHttpUrl().newBuilder().addPathSegment("albums")
        if (!folder.isNullOrBlank()) urlBuilder.addQueryParameter("folder", folder)
        val request = noCacheRequest(urlBuilder.build().toString())
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw httpException(response.code)
            val body = response.body?.string() ?: throw IOException("服务端返回了空响应")
            val json = JSONObject(body)
            val total = json.optInt("wallpaper_count", -1)
            if (total < 0) throw IOException("服务端返回的相册统计无效")
            val items = json.optJSONArray("albums") ?: JSONArray()
            val albums = buildList {
                for (index in 0 until items.length()) {
                    val item = items.optJSONObject(index) ?: continue
                    val cover = item.optString("cover")
                    val count = item.optInt("count", -1)
                    if (cover.isBlank() || count < 0) continue
                    add(
                        NetworkAlbum(
                            name = item.optString("name"),
                            coverFileName = cover,
                            count = count,
                            coverUrl = thumbnailUrl(cover, apiBaseUrl, cover = true),
                            hasAlbums = item.optBoolean("has_albums", false)
                        )
                    )
                }
            }
            NetworkAlbumsState(albums = albums, totalCount = total, currentFolder = folder)
        }
    }

    suspend fun fetchRecentPage(
        offset: Int,
        limit: Int,
        apiBaseUrl: String = BASE_URL
    ): NetworkRecentPage = withContext(Dispatchers.IO) {
        require(offset >= 0) { "offset must not be negative" }
        require(limit in 1..100) { "limit must be between 1 and 100" }
        val url = apiBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("recent")
            .addQueryParameter("offset", offset.toString())
            .addQueryParameter("limit", limit.toString())
            .build()
            .toString()
        client.newCall(noCacheRequest(url)).execute().use { response ->
            if (!response.isSuccessful) throw httpException(response.code)
            val body = response.body?.string() ?: throw IOException("服务端返回了空响应")
            val json = JSONObject(body)
            val total = json.optInt("total", -1)
            val actualOffset = json.optInt("offset", -1)
            val actualLimit = json.optInt("limit", -1)
            if (total < 0 || actualOffset < 0 || actualLimit !in 1..100) {
                throw IOException("服务端返回的近期分页信息无效")
            }
            val arr = json.optJSONArray("wallpapers") ?: throw IOException("服务端未返回近期壁纸列表")
            val items = buildList {
                for (index in 0 until arr.length()) {
                    val obj = arr.optJSONObject(index) ?: continue
                    val name = obj.optString("name")
                    if (name.isBlank()) continue
                    val postedAt = obj.optString("posted_at").takeIf(String::isNotBlank)
                    add(galleryItem(name, apiBaseUrl, postedAt))
                }
            }
            NetworkRecentPage(
                days = json.optInt("days", 30),
                total = total,
                offset = actualOffset,
                limit = actualLimit,
                hasMore = json.optBoolean("has_more", false),
                items = items
            )
        }
    }

    suspend fun fetchRandomBatch(
        count: Int,
        folder: String? = null,
        apiBaseUrl: String = BASE_URL
    ): List<String> = withContext(Dispatchers.IO) {
        val safeCount = count.coerceIn(1, 50)
        val urlBuilder = apiBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("random-batch")
            .addQueryParameter("count", safeCount.toString())
        if (folder != null) urlBuilder.addQueryParameter("folder", folder)
        client.newCall(noCacheRequest(urlBuilder.build().toString())).execute().use { response ->
            if (!response.isSuccessful) throw httpException(response.code)
            val body = response.body?.string() ?: throw IOException("服务端返回了空响应")
            val json = JSONObject(body)
            val arr = json.optJSONArray("wallpapers") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf(String::isNotBlank)?.let(::add)
                }
            }
        }
    }

    suspend fun testConnection(apiBaseUrl: String): ServerConnectionStatus = withContext(Dispatchers.IO) {
        val normalized = normalizeBaseUrl(apiBaseUrl)
            ?: return@withContext ServerConnectionStatus(success = false, message = "网址格式无效")
        val start = System.nanoTime()
        try {
            val healthUrl = normalized.toHttpUrl().newBuilder().addPathSegment("health").build().toString()
            client.newCall(noCacheRequest(healthUrl)).execute().use { response ->
                if (!response.isSuccessful) throw httpException(response.code)
            }
            val infoUrl = normalized.toHttpUrl().newBuilder().addPathSegment("info").build().toString()
            var count: Int? = null
            client.newCall(noCacheRequest(infoUrl)).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string()
                    if (!body.isNullOrBlank()) {
                        count = JSONObject(body).optInt("wallpaper_count", -1).takeIf { it >= 0 }
                    }
                }
            }
            val elapsedMs = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
            ServerConnectionStatus(
                isTesting = false,
                success = true,
                latencyMs = elapsedMs,
                wallpaperCount = count,
                message = buildString {
                    append("连接正常 · ${elapsedMs}ms")
                    if (count != null) append(" · 共 $count 张壁纸")
                }
            )
        } catch (e: Exception) {
            val elapsedMs = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
            ServerConnectionStatus(
                isTesting = false,
                success = false,
                latencyMs = elapsedMs,
                message = "连接失败：${e.message ?: "无法访问服务端"}"
            )
        }
    }

    fun isAdminLoggedIn(apiBaseUrl: String): Boolean = adminCookies.containsKey(adminKey(apiBaseUrl))

    suspend fun adminLogin(apiBaseUrl: String, password: String): Boolean = withContext(Dispatchers.IO) {
        val url = apiBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("admin")
            .addPathSegment("login")
            .build()
        val body = FormBody.Builder().add("password", password).build()
        val request = Request.Builder().url(url).post(body).cacheControl(CacheControl.FORCE_NETWORK).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@withContext false
            val setCookies = response.headers("Set-Cookie")
            val cookieHeader = setCookies.mapNotNull { it.substringBefore(';').trim().takeIf(String::isNotBlank) }
                .joinToString("; ")
            if (cookieHeader.isBlank()) return@withContext false
            adminCookies[adminKey(apiBaseUrl)] = cookieHeader
            true
        }
    }

    suspend fun adminLogout(apiBaseUrl: String) = withContext(Dispatchers.IO) {
        val cookie = adminCookies.remove(adminKey(apiBaseUrl))
        val url = apiBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("admin")
            .addPathSegment("logout")
            .build()
        val reqBuilder = Request.Builder()
            .url(url)
            .post(FormBody.Builder().build())
            .cacheControl(CacheControl.FORCE_NETWORK)
        if (!cookie.isNullOrBlank()) reqBuilder.header("Cookie", cookie)
        runCatching { client.newCall(reqBuilder.build()).execute().close() }
    }

    suspend fun adminUpload(
        apiBaseUrl: String,
        folder: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ) = withContext(Dispatchers.IO) {
        val cookie = adminCookies[adminKey(apiBaseUrl)] ?: throw IOException("请先登录管理员账号")
        val url = apiBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("admin")
            .addPathSegment("upload")
            .build()
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("folder", folder.trim())
            .addFormDataPart("file", fileName, bytes.toRequestBody(mimeType.toMediaTypeOrNull()))
            .build()
        val request = Request.Builder()
            .url(url)
            .header("Cookie", cookie)
            .post(multipart)
            .cacheControl(CacheControl.FORCE_NETWORK)
            .build()
        client.newCall(request).execute().use { response ->
            if (response.code == 401) {
                adminCookies.remove(adminKey(apiBaseUrl))
                throw IOException("管理员登录已过期，请重新登录")
            }
            if (!response.isSuccessful) throw httpException(response.code)
        }
    }

    suspend fun adminDelete(apiBaseUrl: String, fileName: String) = withContext(Dispatchers.IO) {
        val cookie = adminCookies[adminKey(apiBaseUrl)] ?: throw IOException("请先登录管理员账号")
        val url = apiBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("admin")
            .addPathSegment("delete")
            .build()
        val body = FormBody.Builder().add("name", fileName).build()
        val request = Request.Builder()
            .url(url)
            .header("Cookie", cookie)
            .post(body)
            .cacheControl(CacheControl.FORCE_NETWORK)
            .build()
        client.newCall(request).execute().use { response ->
            if (response.code == 401) {
                adminCookies.remove(adminKey(apiBaseUrl))
                throw IOException("管理员登录已过期，请重新登录")
            }
            if (!response.isSuccessful) throw httpException(response.code)
        }
    }

    private fun adminKey(apiBaseUrl: String): String = normalizeBaseUrl(apiBaseUrl) ?: apiBaseUrl.trim()

    suspend fun fetchGalleryPage(
        offset: Int,
        limit: Int,
        folder: String? = null,
        apiBaseUrl: String = BASE_URL
    ): NetworkGalleryPage = withContext(Dispatchers.IO) {
        require(offset >= 0) { "offset must not be negative" }
        require(limit in 1..100) { "limit must be between 1 and 100" }
        val urlBuilder = apiBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("gallery")
            .addQueryParameter("offset", offset.toString())
            .addQueryParameter("limit", limit.toString())
        if (folder != null) urlBuilder.addQueryParameter("folder", folder)
        val url = urlBuilder.build()
            .toString()
        val request = noCacheRequest(url)
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw httpException(response.code)
            val body = response.body?.string() ?: throw IOException("服务端返回了空响应")
            val json = JSONObject(body)
            val total = json.optInt("total", -1)
            val actualOffset = json.optInt("offset", -1)
            val actualLimit = json.optInt("limit", -1)
            if (total < 0 || actualOffset < 0 || actualLimit !in 1..100) {
                throw IOException("服务端返回的分页信息无效")
            }
            val names = json.optJSONArray("wallpapers") ?: throw IOException("服务端未返回壁纸列表")
            val fileNames = buildList {
                for (index in 0 until names.length()) {
                    names.optString(index).takeIf(String::isNotBlank)?.let(::add)
                }
            }
            NetworkGalleryPage(
                total = total,
                offset = actualOffset,
                limit = actualLimit,
                hasMore = json.optBoolean("has_more", false),
                fileNames = fileNames
            )
        }
    }

    fun galleryItem(
        fileName: String,
        apiBaseUrl: String = BASE_URL,
        postedAt: String? = null
    ): NetworkWallpaper = NetworkWallpaper(
        fileName = fileName,
        thumbnailUrl = thumbnailUrl(fileName, apiBaseUrl),
        imageUrl = imageUrl(fileName, apiBaseUrl),
        postedAt = postedAt
    )

    fun endpointUrl(mode: NetworkMode, apiBaseUrl: String = BASE_URL, folder: String? = null): String {
        val builder = apiBaseUrl.toHttpUrl().newBuilder().addPathSegment(mode.endpoint)
        if (folder != null) builder.addQueryParameter("folder", folder)
        return builder.build().toString()
    }

    internal fun isPreviousUrlAllowed(previousUrl: String?, apiBaseUrl: String, folder: String?): Boolean {
        val previous = previousUrl?.toHttpUrlOrNull() ?: return false
        val base = apiBaseUrl.toHttpUrl()
        if (previous.scheme != base.scheme || previous.host != base.host || previous.port != base.port ||
            previous.username != base.username || previous.password != base.password ||
            !previous.encodedPath.startsWith("${base.encodedPath.trimEnd('/')}/")) return false
        return folder == null || previous.queryParameter("folder") == folder
    }

    fun thumbnailUrl(fileName: String, apiBaseUrl: String = BASE_URL, cover: Boolean = false): String {
        val builder = apiBaseUrl.toHttpUrl().newBuilder().addPathSegment("thumb")
        fileName.split('/').forEach { segment ->
            builder.addPathSegment(segment)
        }
        if (cover) builder.addQueryParameter("size", "cover")
        return builder.build().toString()
    }

    internal fun decodeWallpaperNameHeader(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            URLDecoder.decode(raw.trim().replace("+", "%2B"), "UTF-8")
        }.getOrNull()?.takeIf(String::isNotBlank)
    }

    fun imageUrl(fileName: String, apiBaseUrl: String = BASE_URL): String =
        galleryFileUrl("image", fileName, apiBaseUrl)

    fun normalizeBaseUrl(value: String): String? {
        val url = value.trim().toHttpUrlOrNull() ?: return null
        if (url.scheme != "http" && url.scheme != "https") return null
        return url.newBuilder()
            .query(null)
            .fragment(null)
            .build()
            .toString()
            .removeSuffix("/")
    }

    private fun galleryFileUrl(endpoint: String, fileName: String, apiBaseUrl: String): String {
        val builder = apiBaseUrl.toHttpUrl().newBuilder().addPathSegment(endpoint)
        fileName.split('/').forEach { segment ->
            builder.addPathSegment(segment)
        }
        return builder.build().toString()
    }

    private suspend fun download(
        context: Context,
        url: String,
        displayName: String,
        knownFileName: String? = null
    ): DownloadedWallpaper = withContext(Dispatchers.IO) {
        client.newCall(noCacheRequest(url)).execute().use { response ->
            if (!response.isSuccessful) throw httpException(response.code)
            val contentType = response.header("Content-Type").orEmpty()
            if (!contentType.startsWith("image/", ignoreCase = true)) {
                throw IOException("服务端返回的不是图片")
            }
            val body = response.body ?: throw IOException("服务端返回了空图片")
            val resolvedFileName = knownFileName ?: decodeWallpaperNameHeader(response.header("X-Wallpaper-Name"))
            val effectiveDisplayName = resolvedFileName?.let { name ->
                val folder = name.substringBeforeLast('/', "").substringAfterLast('/')
                val base = name.substringAfterLast('/')
                if (folder.isNotBlank()) "$folder · $base" else base
            } ?: displayName
            val snapshot = NetworkWallpaperHistoryStore(context.noBackupFilesDir)
                .save(body.byteStream(), url, effectiveDisplayName)
            DownloadedWallpaper(
                image = WallpaperImage(NETWORK_ALBUM_ID, snapshot.historyUri, snapshot.name),
                historyUrl = snapshot.historyUri,
                networkFileName = resolvedFileName
            )
        }
    }

    private fun noCacheRequest(url: String): Request = Request.Builder()
        .url(url)
        .cacheControl(CacheControl.FORCE_NETWORK)
        .header("Cache-Control", "no-cache")
        .build()

    private fun httpException(statusCode: Int): WallpaperHttpException {
        val message = when (statusCode) {
            404 -> "服务端没有找到壁纸"
            in 500..599 -> "壁纸服务暂时不可用（HTTP $statusCode）"
            else -> "壁纸请求失败（HTTP $statusCode）"
        }
        return WallpaperHttpException(statusCode, message)
    }

}
