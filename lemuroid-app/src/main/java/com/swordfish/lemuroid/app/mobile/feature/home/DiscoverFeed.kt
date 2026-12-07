package com.swordfish.lemuroid.app.mobile.feature.home

import com.swordfish.lemuroid.lib.library.db.dao.GameIdAndSystem
import kotlin.random.Random

/** Order of the games of the Home "Discover" row, which grows as the user scrolls it. */
internal object DiscoverFeed {
    /** The first round only takes the systems present among this many most popular games. */
    private const val HEAD_POOL_SIZE = 300

    /** Games of a system are shuffled inside blocks of this size: popular first, never the same. */
    private const val SHUFFLE_BLOCK = 10

    /**
     * Every candidate exactly once, in rounds of one game per system (systems shuffled in each
     * round), so no big system takes over the row. The same [seed] gives the same order.
     *
     * @param candidates most popular first.
     */
    fun buildOrder(
        candidates: List<GameIdAndSystem>,
        seed: Long,
    ): List<Int> {
        val random = Random(seed)
        val headSystems = candidates.take(HEAD_POOL_SIZE).mapTo(HashSet()) { it.systemId }
        val queues =
            candidates
                .groupBy({ it.systemId }, { it.id })
                .mapValues { (_, ids) -> ids.chunked(SHUFFLE_BLOCK).flatMap { it.shuffled(random) } }

        val order = ArrayList<Int>(candidates.size)
        var systems = queues.keys.filter { it in headSystems }
        // How many games of each system are already in [order].
        val taken = HashMap<String, Int>()
        while (order.size < candidates.size) {
            systems.shuffled(random).forEach { system ->
                val queue = queues.getValue(system)
                val next = taken[system] ?: 0
                if (next < queue.size) {
                    order.add(queue[next])
                    taken[system] = next + 1
                }
            }
            systems = queues.keys.toList()
        }
        return order
    }

    /**
     * Applies a catalog change without moving what is on screen: the first [shownCount] games of
     * [previous] that still exist stay where they are, and the rest follows [next].
     */
    fun keepShown(
        previous: List<Int>,
        shownCount: Int,
        next: List<Int>,
    ): List<Int> {
        val existing = next.toHashSet()
        val shown = previous.take(shownCount).filter { it in existing }
        val shownSet = shown.toHashSet()
        return shown + next.filterNot { it in shownSet }
    }
}
