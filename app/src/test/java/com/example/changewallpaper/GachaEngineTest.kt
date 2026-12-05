package com.example.changewallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GachaEngineTest {
    @Test
    fun tenPullAlwaysGuaranteesAtLeastOneSrOrHigher() {
        repeat(200) { seed ->
            val rarities = GachaEngine.rollRarities(10, Random(seed))
            assertEquals(10, rarities.size)
            assertTrue(rarities.any { it == GachaRarity.SR || it == GachaRarity.SSR })
        }
    }

    @Test
    fun pickUniqueIndicesReturnsDistinctValidIndices() {
        val small = GachaEngine.pickUniqueIndices(total = 5, count = 10, random = Random(1))
        assertEquals(5, small.size)
        assertEquals(5, small.distinct().size)
        assertTrue(small.all { it in 0 until 5 })

        val large = GachaEngine.pickUniqueIndices(total = 5000, count = 10, random = Random(2))
        assertEquals(10, large.size)
        assertEquals(10, large.distinct().size)
        assertTrue(large.all { it in 0 until 5000 })
    }

    @Test
    fun drawFromLocalBuildsDistinctCardsAndDisplayTitles() {
        val images = (1..12).map { index ->
            WallpaperImage("album-1", "content://album/$index", "folder/photo_$index.webp")
        }
        val cards = GachaEngine.drawFromLocal(images, count = 10, random = Random(42))
        assertEquals(10, cards.size)
        assertEquals(10, cards.map { it.focusKey }.distinct().size)
        assertTrue(cards.all { !it.isRevealed })
        assertTrue(cards.all { !it.title.contains('/') && !it.title.endsWith(".webp") })
        assertTrue(cards.any { it.rarity == GachaRarity.SR || it.rarity == GachaRarity.SSR })
    }
}
