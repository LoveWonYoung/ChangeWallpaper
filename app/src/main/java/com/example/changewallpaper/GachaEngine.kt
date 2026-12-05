package com.example.changewallpaper

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.util.UUID
import kotlin.random.Random

enum class GachaRarity(
    val badge: String,
    val label: String,
    val stars: Int
) {
    R("R", "精选", 3),
    SR("SR", "珍藏", 4),
    SSR("SSR", "典藏", 5)
}

data class GachaCard(
    val id: String,
    val rarity: GachaRarity,
    val title: String,
    val thumbnailModel: String,
    val previewModel: String,
    val focusKey: String,
    val networkFileName: String? = null,
    val localImage: WallpaperImage? = null,
    val isRevealed: Boolean = false
)

data class GachaUiState(
    val source: WallpaperSource = WallpaperSource.NETWORK,
    val selectedNetworkFolder: String? = null,
    val selectedLocalAlbumId: String? = null,
    val isDrawing: Boolean = false,
    val cards: List<GachaCard> = emptyList(),
    val drawSerial: Int = 0,
    val error: String = ""
) {
    val hasUnrevealed: Boolean
        get() = cards.any { !it.isRevealed }

    val highestRarity: GachaRarity?
        get() = cards.maxByOrNull { it.rarity.stars }?.rarity
}

internal object GachaEngine {
    const val PAGE_SIZE = 100
    private const val SSR_RATE = 0.06
    private const val SR_RATE = 0.24

    fun rollRarities(count: Int, random: Random = Random.Default): List<GachaRarity> {
        if (count <= 0) return emptyList()
        val rolled = MutableList(count) { rollSingleRarity(random) }
        if (count >= 10 && rolled.none { it == GachaRarity.SR || it == GachaRarity.SSR }) {
            rolled[random.nextInt(count)] = GachaRarity.SR
        }
        return rolled
    }

    fun rollSingleRarity(random: Random = Random.Default): GachaRarity {
        val value = random.nextDouble()
        return when {
            value < SSR_RATE -> GachaRarity.SSR
            value < SSR_RATE + SR_RATE -> GachaRarity.SR
            else -> GachaRarity.R
        }
    }

    fun pickUniqueIndices(total: Int, count: Int, random: Random = Random.Default): List<Int> {
        if (total <= 0 || count <= 0) return emptyList()
        val target = minOf(total, count)
        if (total <= 256) {
            return (0 until total).shuffled(random).take(target)
        }
        val selected = LinkedHashSet<Int>(target)
        while (selected.size < target) {
            selected.add(random.nextInt(total))
        }
        return selected.toList()
    }

    fun drawFromLocal(
        images: List<WallpaperImage>,
        count: Int,
        random: Random = Random.Default
    ): List<GachaCard> {
        val picked = images.shuffled(random).take(minOf(count, images.size))
        if (picked.isEmpty()) return emptyList()
        val rarities = rollRarities(picked.size, random)
        return picked.zip(rarities) { image, rarity ->
            GachaCard(
                id = UUID.randomUUID().toString(),
                rarity = rarity,
                title = displayTitle(image.name),
                thumbnailModel = image.uri,
                previewModel = image.uri,
                focusKey = image.uri,
                localImage = image
            )
        }
    }

    suspend fun drawFromNetwork(
        apiBaseUrl: String,
        folder: String?,
        knownTotal: Int?,
        count: Int,
        pageCache: MutableMap<String, List<String>>,
        random: Random = Random.Default
    ): List<GachaCard> = coroutineScope {
        val batchPicked = runCatching {
            NetworkWallpaperClient.fetchRandomBatch(
                count = count,
                folder = folder,
                apiBaseUrl = apiBaseUrl
            )
        }.getOrNull()
        val pickedNames = if (batchPicked != null) {
            batchPicked.distinct()
        } else {
            val total = knownTotal?.takeIf { it > 0 } ?: run {
                val probe = NetworkWallpaperClient.fetchGalleryPage(
                    offset = 0,
                    limit = PAGE_SIZE,
                    folder = folder,
                    apiBaseUrl = apiBaseUrl
                )
                pageCache[cacheKey(apiBaseUrl, folder, 0)] = probe.fileNames
                probe.total
            }
            if (total <= 0) return@coroutineScope emptyList()

            val indices = pickUniqueIndices(total, count, random)
            val neededPages = indices.map { it / PAGE_SIZE }.distinct()
                .filter { pageIndex -> cacheKey(apiBaseUrl, folder, pageIndex) !in pageCache }

            if (neededPages.isNotEmpty()) {
                val fetched = neededPages.map { pageIndex ->
                    async {
                        val page = NetworkWallpaperClient.fetchGalleryPage(
                            offset = pageIndex * PAGE_SIZE,
                            limit = PAGE_SIZE,
                            folder = folder,
                            apiBaseUrl = apiBaseUrl
                        )
                        pageIndex to page.fileNames
                    }
                }.awaitAll()
                fetched.forEach { (pageIndex, fileNames) ->
                    pageCache[cacheKey(apiBaseUrl, folder, pageIndex)] = fileNames
                }
            }

            indices.mapNotNull { index ->
                val pageIndex = index / PAGE_SIZE
                val itemOffset = index % PAGE_SIZE
                pageCache[cacheKey(apiBaseUrl, folder, pageIndex)]?.getOrNull(itemOffset)
            }.distinct()
        }

        if (pickedNames.isEmpty()) return@coroutineScope emptyList()
        val rarities = rollRarities(pickedNames.size, random)
        pickedNames.zip(rarities) { fileName, rarity ->
            val item = NetworkWallpaperClient.galleryItem(fileName, apiBaseUrl)
            GachaCard(
                id = UUID.randomUUID().toString(),
                rarity = rarity,
                title = displayTitle(fileName),
                thumbnailModel = item.thumbnailUrl,
                previewModel = item.imageUrl,
                focusKey = item.fileName,
                networkFileName = item.fileName
            )
        }
    }

    private fun cacheKey(apiBaseUrl: String, folder: String?, pageIndex: Int): String =
        "$apiBaseUrl|${folder.orEmpty()}|$pageIndex"

    internal fun displayTitle(rawName: String): String =
        rawName.substringAfterLast('/').substringBeforeLast('.').ifBlank { rawName }
}
