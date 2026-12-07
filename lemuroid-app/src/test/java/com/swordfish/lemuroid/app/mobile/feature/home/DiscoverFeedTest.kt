package com.swordfish.lemuroid.app.mobile.feature.home

import com.swordfish.lemuroid.lib.library.db.dao.GameIdAndSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoverFeedTest {
    // Most popular first: 400 PSX games, then 3 of a small system outside the head pool.
    private val candidates =
        (1..400).map { GameIdAndSystem(it, "psx") } +
            (401..403).map { GameIdAndSystem(it, "ws") }

    @Test
    fun everyCandidateAppearsExactlyOnce() {
        val order = DiscoverFeed.buildOrder(candidates, seed = 1)
        assertEquals(candidates.map { it.id }, order.sorted())
    }

    @Test
    fun sameSeedGivesSameOrder() {
        assertEquals(DiscoverFeed.buildOrder(candidates, seed = 7), DiscoverFeed.buildOrder(candidates, seed = 7))
    }

    @Test
    fun systemsAlternateAfterTheFirstRound() {
        val order = DiscoverFeed.buildOrder(candidates, seed = 1)
        // Round 1: head systems only. Rounds 2 to 4: the small system shows up once in each.
        assertTrue(order.first() <= 10)
        assertEquals(3, order.take(7).count { it > 400 })
    }

    @Test
    fun popularGamesComeFirstInsideTheSystem() {
        val order = DiscoverFeed.buildOrder(candidates, seed = 1)
        val psx = order.filter { it <= 400 }
        assertEquals((1..10).toList(), psx.take(10).sorted())
    }

    @Test
    fun catalogChangeKeepsWhatIsOnScreen() {
        val previous = listOf(5, 3, 9, 1, 7)
        // 3 was removed from the catalog; 8 is new.
        val next = listOf(1, 8, 5, 7, 9)
        assertEquals(listOf(5, 9, 1, 8, 7), DiscoverFeed.keepShown(previous, shownCount = 3, next = next).take(5))
    }

    @Test
    fun firstBuildHasNothingToKeep() {
        assertEquals(listOf(2, 1), DiscoverFeed.keepShown(emptyList(), shownCount = 20, next = listOf(2, 1)))
    }
}
