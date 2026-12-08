/*
 * GameDao.kt
 *
 * Copyright (C) 2017 Retrograde Project
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.swordfish.lemuroid.lib.library.db.dao

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RewriteQueriesToDropUnusedColumns
import androidx.room.Update
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.library.db.entity.InstalledGameGroup
import kotlinx.coroutines.flow.Flow

@Dao
interface GameDao {
    @Query("SELECT * FROM games WHERE id = :id")
    suspend fun selectById(id: Int): Game?

    @Query("SELECT * FROM games WHERE fileUri = :fileUri")
    suspend fun selectByFileUri(fileUri: String): Game?

    @Query("SELECT * FROM games WHERE lastIndexedAt < :lastIndexedAt")
    suspend fun selectByLastIndexedAtLessThan(lastIndexedAt: Long): List<Game>

    /**
     * Cleanup after a filesystem scan: removes games whose `lastIndexedAt` was not refreshed by
     * the current scan (i.e. their file is no longer on disk).
     *
     * CRITICAL: catalog games are DB-only placeholders with no file on disk, so a filesystem scan
     * never refreshes their `lastIndexedAt`. Without the guards below the scan would delete the
     * entire browsable catalog, leaving only downloaded ROMs. We therefore NEVER delete:
     *   - games under the app-managed ROMs directory ([romsPrefix]) — the whole catalog + downloads;
     *   - games under the managed ROMs dir of ANY volume ([managedMarker] in the URI) — after a
     *     volume change, downloads stay on the old volume and must not lose this protection;
     *   - games still carrying the prebuilt sentinel prefix ([sentinelPrefix]) — not yet URI-rewritten;
     *   - games registered in `downloaded_roms`.
     * Only genuinely user-imported ROMs living outside the ROMs dir (external folder / SAF) that
     * disappeared from disk are pruned — preserving the legacy folder-scan cleanup.
     *
     * Prefix matching uses SUBSTR (not LIKE) so `_`/`%` in the path can't cause mismatches. If a
     * prefix is empty the corresponding guard protects every row (safe: nothing gets deleted).
     */
    @Query(
        """
        DELETE FROM games
        WHERE lastIndexedAt < :lastIndexedAt
        AND SUBSTR(fileUri, 1, LENGTH(:romsPrefix)) <> :romsPrefix
        AND INSTR(fileUri, :managedMarker) = 0
        AND SUBSTR(fileUri, 1, LENGTH(:sentinelPrefix)) <> :sentinelPrefix
        AND NOT EXISTS (
            SELECT 1 FROM downloaded_roms dr
            WHERE dr.systemId = games.systemId AND dr.fileName = games.fileName
        )
    """,
    )
    suspend fun deleteByLastIndexedAtLessThan(
        lastIndexedAt: Long,
        romsPrefix: String,
        sentinelPrefix: String,
        managedMarker: String,
    )

    @Query("SELECT * FROM games WHERE isFavorite = 1 ORDER BY title ASC")
    fun selectFavorites(): PagingSource<Int, Game>

    @Query(
        """
        SELECT * FROM games WHERE lastPlayedAt IS NOT NULL AND isFavorite = 0 ORDER BY lastPlayedAt DESC LIMIT :limit
        """,
    )
    fun selectFirstUnfavoriteRecents(limit: Int): Flow<List<Game>>

    @Query("SELECT * FROM games WHERE isFavorite = 1 ORDER BY lastPlayedAt DESC LIMIT :limit")
    fun selectFirstFavoritesRecents(limit: Int): Flow<List<Game>>

    @Query("SELECT * FROM games WHERE lastPlayedAt IS NOT NULL ORDER BY lastPlayedAt DESC LIMIT :limit")
    suspend fun asyncSelectFirstRecents(limit: Int): List<Game>

    @Query("SELECT * FROM games WHERE isFavorite = 1 ORDER BY lastPlayedAt DESC LIMIT :limit")
    fun selectFirstFavorites(limit: Int): Flow<List<Game>>

    @Query("SELECT * FROM games WHERE lastPlayedAt IS NULL LIMIT :limit")
    fun selectFirstNotPlayed(limit: Int): Flow<List<Game>>

    @Query("SELECT * FROM games WHERE lastPlayedAt IS NULL AND systemId NOT IN (:excludedSystemIds) LIMIT :limit")
    fun selectFirstNotPlayedExcluding(
        limit: Int,
        excludedSystemIds: Set<String>,
    ): Flow<List<Game>>

    @Query(
        """
        SELECT * FROM games WHERE lastPlayedAt IS NOT NULL AND isFavorite = 0 AND systemId NOT IN (:excludedSystemIds)
        ORDER BY lastPlayedAt DESC LIMIT :limit
        """,
    )
    fun selectFirstUnfavoriteRecentsExcluding(
        limit: Int,
        excludedSystemIds: Set<String>,
    ): Flow<List<Game>>

    @Query(
        "SELECT * FROM games WHERE isFavorite = 1 AND systemId NOT IN (:excludedSystemIds) ORDER BY lastPlayedAt DESC LIMIT :limit",
    )
    fun selectFirstFavoritesExcluding(
        limit: Int,
        excludedSystemIds: Set<String>,
    ): Flow<List<Game>>

    @Query(
        """
        SELECT games.* FROM games
        LEFT JOIN downloaded_roms ON games.systemId = downloaded_roms.systemId AND games.fileName = downloaded_roms.fileName
        WHERE games.systemId = :systemId
        ORDER BY (downloaded_roms.fileName IS NOT NULL) DESC, games.title ASC, games.id DESC
    """,
    )
    fun selectBySystem(systemId: String): PagingSource<Int, Game>

    @Query(
        """
        SELECT games.* FROM games
        LEFT JOIN downloaded_roms ON games.systemId = downloaded_roms.systemId AND games.fileName = downloaded_roms.fileName
        WHERE games.systemId IN (:systemIds)
        ORDER BY (downloaded_roms.fileName IS NOT NULL) DESC, games.title ASC, games.id DESC
    """,
    )
    fun selectBySystems(systemIds: List<String>): PagingSource<Int, Game>

    @Query(
        """
        SELECT games.* FROM games
        LEFT JOIN downloaded_roms ON games.systemId = downloaded_roms.systemId AND games.fileName = downloaded_roms.fileName
        WHERE games.systemId = :systemId
        ORDER BY (downloaded_roms.fileName IS NOT NULL) DESC, games.popularityIndex DESC, games.title ASC, games.id ASC
    """,
    )
    fun selectBySystemSortedByPopularity(systemId: String): PagingSource<Int, Game>

    @Query(
        """
        SELECT games.* FROM games
        LEFT JOIN downloaded_roms ON games.systemId = downloaded_roms.systemId AND games.fileName = downloaded_roms.fileName
        WHERE games.systemId IN (:systemIds)
        ORDER BY (downloaded_roms.fileName IS NOT NULL) DESC, games.popularityIndex DESC, games.title ASC, games.id ASC
    """,
    )
    fun selectBySystemsSortedByPopularity(systemIds: List<String>): PagingSource<Int, Game>

    // ── Grouped queries (one representative per title) ────────────────────────
    // The representative is pre-computed in catalog_manifest.txt (5th field) and persisted
    // as Game.isRepresentative. Filter is now a trivial WHERE clause; the
    // (systemId, isRepresentative, popularityIndex) composite index makes these queries
    // O(log n) instead of the previous correlated-subquery scan.

    @Query(
        """
        SELECT g.* FROM games g
        LEFT JOIN downloaded_roms dr ON g.systemId = dr.systemId AND g.fileName = dr.fileName
        WHERE g.systemId = :systemId AND g.isRepresentative = 1
        ORDER BY (dr.fileName IS NOT NULL) DESC, g.popularityIndex DESC, g.title ASC, g.id ASC
    """,
    )
    fun selectGroupedBySystemSortedByPopularity(systemId: String): PagingSource<Int, Game>

    @Query(
        """
        SELECT g.* FROM games g
        LEFT JOIN downloaded_roms dr ON g.systemId = dr.systemId AND g.fileName = dr.fileName
        WHERE g.systemId IN (:systemIds) AND g.isRepresentative = 1
        ORDER BY (dr.fileName IS NOT NULL) DESC, g.popularityIndex DESC, g.title ASC, g.id ASC
    """,
    )
    fun selectGroupedBySystemsSortedByPopularity(systemIds: List<String>): PagingSource<Int, Game>

    @Query(
        """
        SELECT g.* FROM games g
        LEFT JOIN downloaded_roms dr ON g.systemId = dr.systemId AND g.fileName = dr.fileName
        WHERE g.systemId = :systemId AND g.isRepresentative = 1
        ORDER BY (dr.fileName IS NOT NULL) DESC, g.title ASC, g.id ASC
    """,
    )
    fun selectGroupedBySystem(systemId: String): PagingSource<Int, Game>

    @Query(
        """
        SELECT g.* FROM games g
        LEFT JOIN downloaded_roms dr ON g.systemId = dr.systemId AND g.fileName = dr.fileName
        WHERE g.systemId IN (:systemIds) AND g.isRepresentative = 1
        ORDER BY (dr.fileName IS NOT NULL) DESC, g.title ASC, g.id ASC
    """,
    )
    fun selectGroupedBySystems(systemIds: List<String>): PagingSource<Int, Game>

    // All variants (same title + systemId) — used by GameVariantsModal
    @Query("SELECT * FROM games WHERE systemId = :systemId AND title = :title ORDER BY fileName ASC")
    fun selectVariantsByTitle(
        systemId: String,
        title: String,
    ): Flow<List<Game>>

    // One-shot version of the query above. The catalog shows a single card per title, so
    // "remove from catalog" has to take the whole group with it — otherwise the hidden
    // variants would survive in search while the card disappears.
    @Query("SELECT * FROM games WHERE systemId = :systemId AND title = :title ORDER BY fileName ASC")
    suspend fun selectVariantsByTitleOnce(
        systemId: String,
        title: String,
    ): List<Game>

    // Composite keys "systemId/title" for all titles that have more than one ROM variant.
    // Used to decide whether tapping a game should open the variants modal.
    @Query(
        """
        SELECT systemId || '/' || title
        FROM games
        GROUP BY systemId, title
        HAVING COUNT(*) > 1
    """,
    )
    fun selectAllCompositeKeysWithVariants(): Flow<List<String>>

    @Query(
        """
        SELECT * FROM games
        WHERE coverFrontUrl IS NOT NULL AND popularityIndex > 0
        AND systemId NOT IN (:excludedSystemIds)
        ORDER BY popularityIndex DESC
        LIMIT :limit
    """,
    )
    fun selectTopPopularWithCoversExcluding(
        limit: Int,
        excludedSystemIds: Set<String>,
    ): Flow<List<Game>>

    @Query(
        """
        SELECT * FROM games
        WHERE coverFrontUrl IS NOT NULL AND popularityIndex > 0
        ORDER BY popularityIndex DESC
        LIMIT :limit
    """,
    )
    fun selectTopPopularWithCovers(limit: Int): Flow<List<Game>>

    /**
     * Refreshes the catalog-derived fields for an already-existing row. Called by
     * [ManifestQuickLoader] after an app update so that changes to `popularityIndex`
     * or `isRepresentative` in `catalog_manifest.txt` are picked up without re-inserting.
     */
    @Query(
        """
        UPDATE games SET popularityIndex = :popularityIndex, isRepresentative = :isRepresentative
        WHERE fileUri = :fileUri
    """,
    )
    suspend fun updateManifestFields(
        fileUri: String,
        popularityIndex: Int,
        isRepresentative: Boolean,
    )

    /**
     * Updates manifest-derived fields including [title]. Called on manifest schema bumps
     * (MANIFEST_SCHEMA_VERSION) when titles need to be re-synced — e.g., to wipe bad
     * fuzzy-match enrichments and replace with clean filename-derived titles.
     *
     * Also syncs the cover: a manifest cover always wins; an empty manifest cover only clears
     * an arcadeitalia URL (a source only the manifest uses), so a cover found by the LibretroDB
     * scan for a downloaded ROM survives. Without this, manifest cover fixes never reached
     * existing installs (docs/bugs/open/2026-10-17-mame289-capas-pretas-arcadeitalia.md).
     */
    @Query(
        """
        UPDATE games SET
            title = :title,
            popularityIndex = :popularityIndex,
            isRepresentative = :isRepresentative,
            coverFrontUrl = CASE
                WHEN :coverUrl IS NOT NULL THEN :coverUrl
                WHEN coverFrontUrl LIKE 'https://adb.arcadeitalia.net/%' THEN NULL
                ELSE coverFrontUrl
            END
        WHERE fileUri = :fileUri
    """,
    )
    suspend fun updateManifestFieldsWithTitle(
        fileUri: String,
        title: String,
        popularityIndex: Int,
        isRepresentative: Boolean,
        coverUrl: String?,
    )

    /**
     * arcadeitalia dropped `/?mame=<rom>&type=title&resize=0` (it now answers with an HTML page).
     * Rewrites it to the current format in any row, including downloads kept on another volume,
     * which [updateManifestFieldsWithTitle] never reaches. Returns the number of rows changed.
     */
    @Query(
        """
        UPDATE games SET coverFrontUrl =
            'https://adb.arcadeitalia.net/media/mame/machines/' ||
            SUBSTR(
                coverFrontUrl,
                LENGTH('https://adb.arcadeitalia.net/?mame=') + 1,
                LENGTH(coverFrontUrl) -
                    LENGTH('https://adb.arcadeitalia.net/?mame=') -
                    LENGTH('&type=title&resize=0')
            ) ||
            '/title'
        WHERE coverFrontUrl LIKE 'https://adb.arcadeitalia.net/?mame=%&type=title&resize=0'
    """,
    )
    suspend fun rewriteLegacyArcadeItaliaCovers(): Int

    @Query("SELECT * FROM games WHERE systemId = :systemId AND fileName = :fileName LIMIT 1")
    suspend fun selectByFileNameOnce(
        systemId: String,
        fileName: String,
    ): Game?

    @Query("SELECT * FROM games ORDER BY title ASC")
    suspend fun selectAll(): List<Game>

    /**
     * Managed ROMs roots (`.../Android/data/<pkg>/files/roms`, no trailing slash) of OTHER
     * volumes that still hold rows. Almost always empty — it only returns something after the
     * ROMs dir changed volume. Full scan of `games`, cheap enough for every boot.
     */
    @Query(
        """
        SELECT DISTINCT SUBSTR(fileUri, 1, INSTR(fileUri, :marker) + LENGTH(:marker) - 2)
        FROM games
        WHERE INSTR(fileUri, :marker) > 0
        AND SUBSTR(fileUri, 1, LENGTH(:currentRoot) + 1) <> :currentRoot || '/'
        """,
    )
    suspend fun selectForeignManagedRoots(
        marker: String,
        currentRoot: String,
    ): List<String>

    /** Rows whose `fileUri` starts with [prefix] (SUBSTR, so `_`/`%` in paths are literal). */
    @Query("SELECT * FROM games WHERE SUBSTR(fileUri, 1, LENGTH(:prefix)) = :prefix")
    suspend fun selectByUriPrefix(prefix: String): List<Game>

    @Query("UPDATE games SET fileUri = :fileUri WHERE id = :id")
    suspend fun updateFileUri(
        id: Int,
        fileUri: String,
    )

    @Query("UPDATE games SET systemId = :systemId WHERE id = :id")
    suspend fun updateSystemId(
        id: Int,
        systemId: String,
    ): Int

    /** Total row count — used by [ManifestQuickLoader] to detect a fully populated catalog. */
    @Query("SELECT COUNT(*) FROM games")
    suspend fun countAll(): Int

    /**
     * One-shot rewrite of the sentinel `fileUri` values that the build-time PrebuiltDbGenerator
     * wrote into the prebuilt asset. Replaces `file:///lemuroid_prebuilt/<...>` with the actual
     * `<romsDirUri>/<...>` so the rest of the app (downloads, indexing, etc.) sees a normal
     * file:// URI. Runs on first launch after the prebuilt DB is copied into place.
     */
    @Query(
        """
        UPDATE games
        SET fileUri = :realPrefix || SUBSTR(fileUri, LENGTH(:sentinelPrefix) + 1)
        WHERE fileUri LIKE :sentinelPrefix || '%'
    """,
    )
    suspend fun rewritePrebuiltUris(
        sentinelPrefix: String,
        realPrefix: String,
    ): Int

    /**
     * v24 arcade reclassification: re-points a game that moved out of the generic `fbneo` or
     * `mame2003plus` system into a dedicated sub-system (neogeo, cps1, ...). OR IGNORE guards the UNIQUE(systemId,
     * fileName) index in case a row already exists under [newSystem] (then this is a no-op and
     * [deleteFbneoByFileName] removes the stale fbneo/mame2003plus row).
     */
    @Query(
        "UPDATE OR IGNORE games SET systemId = :newSystem, fileUri = :newUri WHERE systemId IN ('fbneo', 'mame2003plus', 'mame289') AND fileName = :fileName",
    )
    suspend fun reassignArcadeSystem(
        fileName: String,
        newSystem: String,
        newUri: String,
    ): Int

    @Query("DELETE FROM games WHERE systemId IN ('fbneo', 'mame2003plus', 'mame289') AND fileName = :fileName")
    suspend fun deleteFbneoByFileName(fileName: String): Int

    @Query("SELECT DISTINCT systemId FROM games ORDER BY systemId ASC")
    suspend fun selectSystems(): List<String>

    @Query("SELECT count(*) count, systemId systemId FROM games GROUP BY systemId")
    fun selectSystemsWithCount(): Flow<List<SystemCount>>

    @Insert
    suspend fun insert(games: List<Game>): List<Long>

    /**
     * Inserts only games whose [Game.fileUri] is not already present in the DB.
     * Used by [ManifestQuickLoader] so the fast manifest-based load does NOT overwrite
     * games that were previously enriched by the LibretroDB scan (manual import path).
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfNotExists(games: List<Game>): List<Long>

    @Delete
    suspend fun delete(games: List<Game>)

    /**
     * One-time removal of catalog titles confirmed broken on a given system (e.g. Dreamcast
     * games that hang at boot in the Flycast core). Called by [ManifestQuickLoader] on a
     * schema bump; the same titles are removed from catalog_manifest.txt so fresh installs
     * never see them. FTS rows are cleaned up by the games_bd trigger.
     */
    @Query("DELETE FROM games WHERE systemId = :systemId AND title IN (:titles)")
    suspend fun deleteBySystemAndTitles(
        systemId: String,
        titles: List<String>,
    ): Int

    @Query("SELECT * FROM games WHERE systemId = :systemId AND fileName LIKE '%/%'")
    suspend fun selectBySystemWithNestedPath(systemId: String): List<Game>

    @Query("DELETE FROM games WHERE systemId = :systemId AND fileName LIKE '%/%'")
    suspend fun deleteBySystemWithNestedPath(systemId: String): Int

    @Update
    suspend fun update(game: Game)

    @Update
    suspend fun update(games: List<Game>)

    @Query("UPDATE games SET lastPlayedAt = :timestamp WHERE id = :gameId")
    suspend fun updateLastPlayedAt(
        gameId: Int,
        timestamp: Long,
    )

    @Query("UPDATE games SET lastIndexedAt = :timestamp WHERE id = :gameId")
    suspend fun updateLastIndexedAt(
        gameId: Int,
        timestamp: Long,
    )

    @Query(
        """
        WITH InstalledRoms AS (
            SELECT g.*, COALESCE(dr.downloadedAt, 0) AS downloadedAt
            FROM games g
            LEFT JOIN downloaded_roms dr ON g.systemId = dr.systemId AND g.fileName = dr.fileName
            WHERE (
                dr.fileName IS NOT NULL 
                OR (
                    g.fileUri NOT LIKE 'file:///lemuroid_prebuilt/%' 
                    AND INSTR(g.fileUri, :managedMarker) = 0 
                    AND SUBSTR(g.fileUri, 1, LENGTH(:romsDirPrefix)) <> :romsDirPrefix
                )
            )
        ),
        DistinctGroups AS (
            SELECT DISTINCT systemId, title FROM InstalledRoms
        )
        SELECT 
            rep.*,
            COUNT(DISTINCT all_v.fileName) AS installedVariantsCount,
            MAX(MAX(COALESCE(all_v.lastPlayedAt, 0), all_v.downloadedAt)) AS lastActionAt
        FROM DistinctGroups dg
        INNER JOIN InstalledRoms all_v 
            ON all_v.systemId = dg.systemId AND all_v.title = dg.title
        INNER JOIN InstalledRoms rep 
            ON rep.id = (
                SELECT r.id FROM InstalledRoms r
                WHERE r.systemId = dg.systemId AND r.title = dg.title
                ORDER BY MAX(COALESCE(r.lastPlayedAt, 0), r.downloadedAt) DESC, r.isRepresentative DESC, r.fileName ASC, r.id ASC
                LIMIT 1
            )
        GROUP BY dg.systemId, dg.title
        ORDER BY lastActionAt DESC, rep.title ASC, rep.id ASC
        """,
    )
    @RewriteQueriesToDropUnusedColumns
    fun observeInstalledGameGroups(
        romsDirPrefix: String,
        managedMarker: String,
    ): Flow<List<InstalledGameGroup>>

    @Query(
        """
        WITH InstalledRoms AS (
            SELECT g.*, COALESCE(dr.downloadedAt, 0) AS downloadedAt
            FROM games g
            LEFT JOIN downloaded_roms dr ON g.systemId = dr.systemId AND g.fileName = dr.fileName
            WHERE (
                dr.fileName IS NOT NULL 
                OR (
                    g.fileUri NOT LIKE 'file:///lemuroid_prebuilt/%' 
                    AND INSTR(g.fileUri, :managedMarker) = 0 
                    AND SUBSTR(g.fileUri, 1, LENGTH(:romsDirPrefix)) <> :romsDirPrefix
                )
            )
        ),
        MatchingGroups AS (
            SELECT DISTINCT systemId, title
            FROM InstalledRoms
            WHERE (
                :query = '' 
                OR title LIKE '%' || :query || '%' 
                OR fileName LIKE '%' || :query || '%'
                OR systemId IN (:matchedSystemIds)
            )
        )
        SELECT 
            rep.*,
            COUNT(DISTINCT all_v.fileName) AS installedVariantsCount,
            MAX(MAX(COALESCE(all_v.lastPlayedAt, 0), all_v.downloadedAt)) AS lastActionAt
        FROM MatchingGroups mg
        INNER JOIN InstalledRoms all_v 
            ON all_v.systemId = mg.systemId AND all_v.title = mg.title
        INNER JOIN InstalledRoms rep 
            ON rep.id = (
                SELECT r.id FROM InstalledRoms r
                WHERE r.systemId = mg.systemId AND r.title = mg.title
                ORDER BY MAX(COALESCE(r.lastPlayedAt, 0), r.downloadedAt) DESC, r.isRepresentative DESC, r.fileName ASC, r.id ASC
                LIMIT 1
            )
        GROUP BY mg.systemId, mg.title
        ORDER BY lastActionAt DESC, rep.title ASC, rep.id ASC
        """,
    )
    @RewriteQueriesToDropUnusedColumns
    fun searchInstalledGameGroups(
        query: String,
        matchedSystemIds: List<String>,
        romsDirPrefix: String,
        managedMarker: String,
    ): Flow<List<InstalledGameGroup>>

    @Query(
        """
        SELECT g.* 
        FROM games g
        LEFT JOIN downloaded_roms dr ON g.systemId = dr.systemId AND g.fileName = dr.fileName
        WHERE g.systemId = :systemId 
          AND g.title = :title
          AND (
              dr.fileName IS NOT NULL 
              OR (
                  g.fileUri NOT LIKE 'file:///lemuroid_prebuilt/%' 
                  AND INSTR(g.fileUri, :managedMarker) = 0 
                  AND SUBSTR(g.fileUri, 1, LENGTH(:romsDirPrefix)) <> :romsDirPrefix
              )
          )
        ORDER BY MAX(COALESCE(g.lastPlayedAt, 0), COALESCE(dr.downloadedAt, 0)) DESC, g.fileName ASC, g.id ASC
        """,
    )
    suspend fun getInstalledVariantsForGroup(
        systemId: String,
        title: String,
        romsDirPrefix: String,
        managedMarker: String,
    ): List<Game>

    /** Every game the Home "Discover" row may show, most popular first. Only ids: thousands of rows. */
    @Query(
        """
        SELECT id, systemId FROM games
        WHERE coverFrontUrl IS NOT NULL AND popularityIndex > 0 AND isRepresentative = 1
        ORDER BY popularityIndex DESC, id ASC
    """,
    )
    fun selectDiscoverCandidates(): Flow<List<GameIdAndSystem>>

    /** In no particular order. Keep [ids] under 999, the limit of SQL variables of old Android. */
    @Query("SELECT * FROM games WHERE id IN (:ids)")
    fun observeByIds(ids: List<Int>): Flow<List<Game>>
}

data class SystemCount(val systemId: String, val count: Int)

data class GameIdAndSystem(val id: Int, val systemId: String)
