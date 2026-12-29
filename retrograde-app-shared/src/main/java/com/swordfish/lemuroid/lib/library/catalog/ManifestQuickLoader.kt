package com.swordfish.lemuroid.lib.library.catalog

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import androidx.core.net.toUri
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import androidx.room.withTransaction
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Populates the game catalog directly from `assets/catalog_manifest.txt` without
 * scanning the ROM directory or touching LibretroDB.
 *
 * For every manifest entry whose systemId is a recognised Lemuroid system:
 *   1. Derives the expected ROM file path: `{romsDir}/{systemId}/{fileName}`
 *   2. Inserts a Game row via INSERT OR IGNORE so previously enriched rows
 *      (from a LibretroDB scan) are never overwritten.
 *
 * No placeholder files are created on disk. The on-demand download check in
 * MainActivity uses `File.length() == 0L`, which returns 0 for non-existent
 * files — so the download dialog triggers correctly without physical placeholders.
 *
 * The full load runs only once per app version (tracked in SharedPreferences).
 * Subsequent launches with the same versionCode set catalogReady immediately.
 *
 * The LibretroDB scan (LibraryIndexWork) is reserved for ROMs the user adds
 * manually via folder picker, SD/USB mount, or settings rescan.
 */
class ManifestQuickLoader(
    private val context: Context,
    private val directoriesManager: DirectoriesManager,
    private val catalogCoverProvider: CatalogCoverProvider,
    private val database: RetrogradeDatabase,
) {

    data class LoadResult(val inserted: Int)

    // Serializes concurrent boot/folder-change/post-download calls so realignManagedRoots
    // never races with itself on SQLite updates.
    private val loadMutex = Mutex()

    companion object {
        // Emits true once load() completes (or is skipped) for this process.
        // HomeViewModel observes this to suppress the spinner after catalog is ready.
        private val _catalogReady = MutableStateFlow(false)
        val catalogReady: StateFlow<Boolean> = _catalogReady

        private const val PREFS_NAME = "manifest_loader_prefs"
        private const val KEY_LOADED_APP_VERSION = "loaded_app_version"
        private const val KEY_LOADED_MANIFEST_SCHEMA = "loaded_manifest_schema"
        private const val KEY_FTS_OPTIMIZED = "fts_optimized_version"

        // Set by [forceReload]; makes the next load() take the full manifest pass instead of
        // either fast path. Deliberately a separate flag rather than clearing
        // KEY_LOADED_MANIFEST_SCHEMA: that would also re-run every `loadedSchema < N`
        // one-time migration below (arcade reclassification, vircon32 cleanup, ...).
        private const val KEY_FORCE_FULL_RELOAD = "force_full_reload"

        // Bump to force a one-time FTS index defragmentation (GameSearchDao.optimize) across
        // all installs. Independent of MANIFEST_SCHEMA_VERSION / app version. Needed because
        // the bulk UPDATEs below (sentinel-URI rewrite, manifest-field refresh) fire the FTS
        // delete/insert triggers on every touched row and fragment the index into many
        // segments, making search (MATCH) progressively slower. v1 — first cleanup pass for
        // installs already fragmented by the first-boot URI rewrite.
        private const val FTS_MAINTENANCE_VERSION = 1

        // Bump whenever catalog_manifest.txt gains/loses columns or changes semantics
        // so a one-time reload runs on the next launch (regardless of app version).
        //   v1 — 4 fields: path | title | coverUrl | popularityIndex
        //   v2 — 5 fields: + isRepresentative (catalog grouping flag)
        //   v3 — megacd (scd) system added to catalog
        //   v4 — sg1000/colecovision/virtualboy/c64/zxspectrum/amstradcpc/vectrex/intellivision/pokemini/supervision added
        //   v5 — title cleanup for new systems (filename-derived instead of bad IGDB fuzzy match)
        //   v6 — isRepresentative corrected for sg1000/pokemini/msx2 (all had only 1 rep due to empty titles in input)
        //          also fixed malformed fused line (Zukkoke/007 James Bond Alt); fast-skip bug fix in loader
        //   v7 — fixed malformed 3do/Dreamcast boundary line (Zhadnost/Broadband Passport)
        //   v8 — fixed vircon32 entries: double path (vircon32/vircon32/) → vircon32/ + added pipe metadata
        //   v9 — re-run v8 cleanup for devices that ran v8 before cleanup code existed
        //   v10  sega32x (456 games) added to catalog_manifest.txt
        //   v11  fds (Famicom Disk System, 268 games) added; FDS system registered in GameSystem
        //   v12  gc (Nintendo GameCube, 1086 games) added; GAMECUBE system + Dolphin core registered
        //   v13  saturn (Sega Saturn) added; SATURN system + YabaSanshiro core registered
        //   v14  jaguar (Atari Jaguar) added; JAGUAR system + Virtual Jaguar core registered
        //   v15  odyssey2 (Magnavox Odyssey2) added; ODYSSEY2 system + O2EM core registered
        //   v16  neocd (SNK Neo Geo CD) added; NEOCD system + NeoCD core registered
        //   v17  amiga (Commodore Amiga) added; AMIGA system + PUAE core registered
        //   v18  amiga1200/amigacd32/amigacdtv added (PUAE model variants of the Amiga)
        //   v19  pcfx (NEC PC-FX) added; PCFX system + Beetle PC-FX core registered
        //   v20  gw (Nintendo Game & Watch) added
        //   v21  atarist (Atari ST) added; ATARI_ST system + Hatari core registered
        //   v22  dc (Sega Dreamcast, 1425 games) re-added — see bug fix
        //          docs/bugs/done/2026-07-07-dreamcast-crash-boot-ashmem-libandroid.md
        //   v23  dc broken titles removed (GTA2, RE3, Soul Reaver, Worms Armageddon — hang at
        //          boot in the Flycast core; see bugs/open/2026-07-08-dreamcast-subset-jogos-
        //          travam-9fps.md). Manifest lines dropped + one-time DB delete below.
        //   v24  arcade reclassification: ~400 games moved from fbneo/ to dedicated sub-systems
        //          (neogeo, cps1, cps2, cps3, dataeast, galaxian, toaplan, taito, psikyo, pgm,
        //          kaneko, cave, technos, seta). One-time DB re-point below so existing installs
        //          show the new systems. See docs/bugs/2026-07-01-neogeo-bios-fbneo-kof2002.md
        //   v25  arcade reclassification fix: also reclassify from mame2003plus and force re-run
        //          by bumping version to 25.
        //   v26  cleaned up catalog_manifest.txt to fix duplicate catalog items (grouping variants properly)
        //   v27  stale catalog deletion and arcade re-run for version 27
        //   v28  snes: +493 titles from luistiagos/roms/snes .zip batch (romsrepository source_id=1);
        //          33 realigned to an existing title as isRepresentative=0 variants to avoid
        //          duplicate cards (punctuation-only differences vs. the curated .sfc set)
        //   v29  snes: +7 titles present in the retrobat catalog but missing here (the whole
        //          "Dem*" block: Demolition Man, Demons Blazon, Demons Crest).
        //          Also fixes "Super Mario World I" -> "Super Mario World" (+ boxart): the
        //          spurious "I" came from the v28 .zip batch and made the game unfindable.
        //          Boxart backfill for that same batch, which shipped with zero covers:
        //          264 scraped via IGDB (super_scrapper) + 35 reused from .sfc entries of the
        //          same title. Covers shared by >=3 distinct titles are treated as junk and
        //          never propagated. 300/493 covered; the rest stay empty on purpose.
        //   v30  snes: +66 more covers in the same v28 .zip batch via HfsDB (dev token) and
        //          HfsPlay (session cookies, retrobat credentials), 366/493 (74%) covered now.
        //   v31  catalog-wide boxart pass. +4711 covers (libretro-thumbnails by exact No-Intro
        //          name with region expansion, then IGDB/HfsDB/HfsPlay for the rest) and 3577
        //          wrong covers wiped: a single image was serving as boxart for up to 196
        //          distinct games, residue of an old scraper bug that accepted search hits
        //          without comparing titles. Wiping is the fix, not replacing: an empty cover
        //          falls back to the placeholder and lets a later scrape find the right one.
        //   v32  gc: removed 4 broken GameCube titles (NCAA Basketball truncated, LOTR 0-byte,
        //          Speed Kings & Sphinx .zip.rvz malformed) from catalog_manifest.txt.
        //   v33  zxspectrum/amstradcpc/msx/c64: 2170 titles rewritten from the filename. The v5
        //          cleanup never fully landed for these four: the display column still carried
        //          the IGDB fuzzy-match result — a modern game from ANOTHER platform sharing one
        //          word with the file ("MASK (1987)" shown as "The Legend of Zelda: Majora's
        //          Mask", "Boxing" as "Hyrule Warriors: Treasure Box"). Also restores 26 titles
        //          that an earlier title-clean pass truncated at the first dot ("17.11.1989" ->
        //          "17", "Amnesia v1.02" -> "Amnesia v1"). 73 legitimate Western/full titles kept
        //          (display_name_keep.txt). Existing installs pick the new titles up through
        //          updateManifestFieldsWithTitle on this reload. Tool: fix_mismatched_display_names.py.
        //   v34  atari800: 7 titles restored — 6 truncated at the version dot ("Atartris v1.01"
        //          -> "Atartris v1") and 1 carrying a paren fragment from a malformed filename
        //          ("Titlebout (Avalon Hill"). No cross-platform matches in this system. The
        //          .atr.zip/.xex.zip names (24) were already right; the tool needed an inner-
        //          extension whitelist to stop flagging them.
        //   v35  amiga500/ and gameandwatch/ folders had no entry in manifest_alias.json, so the
        //          full pass dropped them at findByIdOrNull and the stale-catalog cleanup deleted
        //          the prebuilt copies: 1592 Amiga + 45 Game & Watch rows missing on every install.
        //          Aliased to amiga/gw; this reload inserts them on existing installs.
        //   v36  Expansão do catálogo com 1.402 novos jogos comerciais completos a partir do
        //          repositório central em FBNeo (+401), Dreamcast (+351), CPS1/2 (+301), NeoGeo (+59),
        //          PSX (+52), ZX Spectrum (+46), GameCube (+31), Cave (+20), etc.
        //   v37  cps1: representação corrigida para os sets-pai hospedados no FBNeo (sf2ce.zip,
        //          1941.zip, forgottn.zip) com título e capa do arcadeitalia, rebaixando os clones
        //          não hospedados (sf2ceua.zip, 1941j.zip, forgott1.zip). Corrige erro "ROM not found".
        //   v38  3ds: adição de Pokemon Y (Europe) (En,Ja,Fr,De,Es,It,Ko).3ds, completando o par
        //          de 6ª geração com Pokemon X.
        //   v39  168 entradas removidas do catalog_manifest.txt (dc 66, psx 46, gc 27, psp 7, 3do 6,
        //          gbc 6, c64 4, gb 2, zxspectrum 2, snes 1, wsc 1; commit 4e276da). O bump força a
        //          passada completa, cuja limpeza de catálogo obsoleto apaga essas linhas do banco.
        //   v40  mame289 (MAME 0.289 Arcade Core on-demand): inclusão do sistema e 14.357 títulos de arcade.
        //   v41  mame289: remoção de 89 títulos 3D pesados sem core alternativo (Model 2/3, ZN-1/2, System 11/12/22/23,
        //          Midway 3D, Cave CV1000) que rodavam a 5-15 FPS no interpretador por software da CPU.
        //   v42  mame289: capas pretas (tela-título em branco) e o placeholder genérico do arcadeitalia
        //          esvaziados; a passada completa passa a sincronizar a capa das linhas existentes
        //          (GameDao.updateManifestFieldsWithTitle), que antes só era gravada no INSERT.
        //   v43  +1.184 jogos (gba 507, snes 164, megadrive 135, nes 128, sms 54, gbc 49, nds 45, gb 27,
        //          n64 21, psx 19, dc 14, psp 9, gc 8, saturn 4; commit 48d861f). O manifest mudou sem
        //          bump naquele commit; este força a passada completa que os insere em instalações existentes.
        //   v44  psp: adição de Mortal Kombat - Unchained (USA).iso.
        //   v45  gc: adição de Mario Kart - Double Dash!! (Europe) (En,Fr,De,Es,It).rvz.
        //   v46  expansão dos sistemas leves (pcenginecd +492, atarist +734, megadrive +132, wsc +91, pico8 +52, msx +15).
        //   v47  gc: +175 títulos/correções verificados no Archive.org (RVZ/ISO, source_id=1).
        //   v48  gc: +24 ROM hacks verificados no Archive.org (RVZ/ISO/GCZ, source_id=1).
        //   v49  fbneo/neogeo: +The King of Fighters 2002 Magic Plus II (kf2k2mp2.zip), que saiu na 1.17.39 e na
        //          1.17.40 sem bump e só chegava a instalação nova.
        //   v50  arcade: o arcadeitalia trocou o formato das URLs de imagem (o antigo devolve HTML); 15.943
        //          capas passam a /media/mame/machines/<rom>/title.
        //   v51  pcfx (+74) e dos (+11.966) adicionados ao catalog_manifest.txt a partir do romsrepository.
        //   v52  capas (3º campo) geradas do banco do romsrepository (D1: cover2d, senão image, senão thumbnail),
        //          só nas linhas com ROM e INFO no banco: 18.973 ganham capa, 36.389 trocam, 833 esvaziam
        //          (romsrepository docs/backlog/2026-12-12-estrategia-metadados-e-capas.md §14.58-§14.61).
        //   v53  ngc: saem as 12 linhas .zip repetidas (mesmo link do par .ngc, que fica); King of Fighters R-2 e
        //          Pocket Tennis Color passam a ter o .ngc como representante. As 12 .zip de ngp ficam: são a
        //          única versão, e abrem pelo conteúdo (GameCacheUtils.getRawRomNamedAsZip).
        private const val MANIFEST_SCHEMA_VERSION = 53

        // Arcade sub-systems split out of the generic `fbneo` system by the v24 reclassification.
        private val ARCADE_SUBSYSTEMS = setOf(
            "neogeo", "cps1", "cps2", "cps3", "dataeast", "galaxian", "toaplan",
            "taito", "psikyo", "pgm", "kaneko", "cave", "technos", "seta",
        )

        // Titles removed in v23 — deleted from existing installs' DBs (search/FTS shows any
        // row in `games`, so hiding requires actual deletion, not isRepresentative=0).
        private val DC_BROKEN_TITLES = listOf(
            "Grand Theft Auto 2",
            "Resident Evil 3: Nemesis",
            "Legacy of Kain: Soul Reaver",
            "Worms Armageddon",
        )

        // catalog_manifest.txt uses abbreviated folder names that differ from
        // Lemuroid's SystemID.dbname. The mapping (manifest folder → dbname) lives in
        // assets/manifest_alias.json — the single source of truth shared with the
        // build-time PrebuiltDbGenerator (buildSrc), which reads the same file from disk.
        // Kept as a file rather than a Kotlin constant because buildSrc cannot depend
        // on Android modules; duplicating it as a constant caused a drift bug.
        private const val MANIFEST_ALIAS_ASSET = "manifest_alias.json"

        @Volatile private var cachedManifestAlias: Map<String, String>? = null

        /**
         * Loads the manifest folder → dbname alias map from [MANIFEST_ALIAS_ASSET].
         * Cached after first read. Also consumed by `RomSystemMapper` to translate
         * dbname → manifest folder when looking up systems in mnemonico_map.json.
         */
        fun loadManifestAlias(context: Context): Map<String, String> {
            cachedManifestAlias?.let { return it }
            return synchronized(this) {
                cachedManifestAlias ?: run {
                    val parsed = try {
                        val json = context.assets.open(MANIFEST_ALIAS_ASSET)
                            .bufferedReader().use { it.readText() }
                        val obj = org.json.JSONObject(json)
                        buildMap {
                            val keys = obj.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                put(k, obj.getString(k))
                            }
                        }
                    } catch (e: Exception) {
                        Timber.e(e, "Failed to load $MANIFEST_ALIAS_ASSET")
                        emptyMap()
                    }
                    parsed.also { cachedManifestAlias = it }
                }
            }
        }

        // Sentinel prefix written by the build-time PrebuiltDbGenerator (buildSrc).
        // ManifestQuickLoader rewrites these into real file:// URIs on first launch.
        private const val PREBUILT_URI_PREFIX = "file:///lemuroid_prebuilt"

        /**
         * Makes the next [load] run the full manifest pass, skipping both fast paths.
         *
         * Used by the "restaurar catálogo" action in settings: after
         * [CatalogRemovals.clear] the games the user had removed are no longer filtered
         * out, but only a full pass actually re-inserts them.
         */
        fun forceReload(context: Context) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_FORCE_FULL_RELOAD, true)
                .apply()
        }
    }

    /**
     * Runs the manifest-first catalog load. Idempotent — safe to call on every startup.
     *
     * Skips all I/O if the catalog was already loaded for the current app version,
     * making subsequent launches instant.
     */
    suspend fun load(): LoadResult = withContext(Dispatchers.IO) {
        loadMutex.withLock {
            loadInternal()
        }
    }

    private suspend fun loadInternal(): LoadResult {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val appVersion = currentAppVersion()
        val loadedSchema = prefs.getInt(KEY_LOADED_MANIFEST_SCHEMA, -1)
        val forceFullReload = prefs.getBoolean(KEY_FORCE_FULL_RELOAD, false)

        // Rewrite sentinel URIs (no-op unless the prebuilt asset was used). Wrapped in try/catch
        // because any failure here (DAO missing, schema mismatch, etc.) must NOT crash the boot
        // sequence — the catalog can still be rebuilt by the load path below.
        try {
            val romsDir = directoriesManager.getInternalRomsDirectory()
            val realPrefix = romsDir.toUri().toString().trimEnd('/')
            val rewritten = database.gameDao().rewritePrebuiltUris(PREBUILT_URI_PREFIX, realPrefix)
            if (rewritten > 0) {
                Timber.i("ManifestQuickLoader: rewrote $rewritten prebuilt URIs to $realPrefix")
            }
        } catch (t: Throwable) {
            Timber.e(t, "ManifestQuickLoader: prebuilt URI rewrite failed (continuing)")
        }

        // Rows left on another volume's ROMs dir (the ROMs dir changed volume — older versions
        // re-chose it on every launch; now only a missing volume makes it fall back). Must run
        // before the fast paths: those never touch existing rows.
        try {
            if (realignManagedRoots() > 0) optimizeFtsIndex(prefs)
        } catch (t: Throwable) {
            Timber.e(t, "ManifestQuickLoader: ROMs root realign failed (continuing)")
        }

        // v8 one-time cleanup: vircon32 manifest had double path (vircon32/vircon32/file.zip)
        // which caused fileName = "vircon32/file.zip" in DB. Delete those stale entries so
        // the correct ones (fileName = "file.zip") can be inserted below. Also migrate any
        // already-downloaded files from the wrong nested directory to the correct flat path.
        if (loadedSchema < 9) {
            try {
                val romsDir = directoriesManager.getInternalRomsDirectory()
                val wrongEntries = database.gameDao().selectBySystemWithNestedPath("vircon32")
                for (game in wrongEntries) {
                    val oldFile = Uri.parse(game.fileUri).path?.let { File(it) } ?: continue
                    if (oldFile.exists() && oldFile.length() > 0L) {
                        val newFile = File(File(romsDir, "vircon32"), File(game.fileName).name)
                        runCatching { oldFile.renameTo(newFile) }
                    }
                }
                val deleted = database.gameDao().deleteBySystemWithNestedPath("vircon32")
                Timber.i("ManifestQuickLoader: v8 cleanup removed $deleted stale vircon32 entries")
            } catch (t: Throwable) {
                Timber.e(t, "ManifestQuickLoader: v8 cleanup failed (continuing)")
            }
        }

        // v23 one-time cleanup: remove Dreamcast titles confirmed broken in the Flycast core
        // (hang at boot). The manifest no longer carries them (fresh installs are clean); this
        // deletes the rows already present in existing installs so they vanish from the
        // catalog AND from search (FTS rows drop via the games_bd trigger).
        if (loadedSchema < 23) {
            try {
                val deleted = database.gameDao().deleteBySystemAndTitles("dc", DC_BROKEN_TITLES)
                Timber.i("ManifestQuickLoader: v23 cleanup removed $deleted broken dc games")
            } catch (t: Throwable) {
                Timber.e(t, "ManifestQuickLoader: v23 cleanup failed (continuing)")
            }
        }

        // v27 one-time migration: arcade games were reclassified from the generic `fbneo` and
        // `mame2003plus` systems into dedicated sub-systems (neogeo, cps1, ...).
        // Force re-running this migration for version 27 to ensure clean state and eliminate duplicates.
        if (loadedSchema < 27) {
            try {
                val romsDir = directoriesManager.getInternalRomsDirectory()
                val manifestAlias = loadManifestAlias(context)
                val reclassified = catalogCoverProvider.getAllEntries().keys.mapNotNull { key ->
                    val slash = key.indexOf('/')
                    if (slash < 0) return@mapNotNull null
                    val sys = manifestAlias[key.substring(0, slash)] ?: key.substring(0, slash)
                    if (sys in ARCADE_SUBSYSTEMS) key.substring(slash + 1) to sys else null
                }
                database.withTransaction {
                    for ((fileName, newSystem) in reclassified) {
                        // Preserve downloaded ROMs from fbneo and mame2003plus
                        listOf("fbneo", "mame2003plus").forEach { oldSystem ->
                            val oldFile = File(File(romsDir, oldSystem), fileName)
                            if (oldFile.exists() && oldFile.length() > 0L) {
                                val newFile = File(File(romsDir, newSystem), fileName)
                                newFile.parentFile?.mkdirs()
                                if (!newFile.exists()) runCatching { oldFile.renameTo(newFile) }
                            }
                        }
                        val newUri = File(File(romsDir, newSystem), fileName).toUri().toString()
                        database.gameDao().reassignArcadeSystem(fileName, newSystem, newUri)
                        database.gameDao().deleteFbneoByFileName(fileName)
                        database.downloadedRomDao().reassignSystem(fileName, newSystem)
                    }
                }
                Timber.i("ManifestQuickLoader: v25 reclassified ${reclassified.size} arcade games")
            } catch (t: Throwable) {
                Timber.e(t, "ManifestQuickLoader: v25 arcade reclassification failed (continuing)")
            }
        }

        // Skip only when both the app version and the manifest schema match what's already
        // loaded. Bumping MANIFEST_SCHEMA_VERSION forces a single reload across all users
        // so new manifest fields (e.g. isRepresentative in v2) flow into the DB.
        if (!forceFullReload &&
            prefs.getInt(KEY_LOADED_APP_VERSION, -1) == appVersion &&
            loadedSchema == MANIFEST_SCHEMA_VERSION
        ) {
            // Common every-boot path. Signal readiness first so Home isn't gated on the
            // (one-time) FTS defrag below, which cleans up installs fragmented by a past
            // first-boot URI rewrite from before this maintenance existed.
            _catalogReady.value = true
            maybeOptimizeFtsIndex(prefs)
            return LoadResult(0)
        }

        val manifest = catalogCoverProvider.getAllEntries()
        if (manifest.isEmpty()) {
            Timber.w("ManifestQuickLoader: empty manifest — nothing to load")
            return LoadResult(0)
        }

        // Fast path: if the DB is already fully populated (prebuilt asset path, or a prior
        // successful load) AND the manifest schema is already up-to-date, skip the
        // INSERT OR IGNORE + per-row UPDATE pass entirely. We must NOT fast-skip when the
        // schema version changed, because that means manifest fields (title, isRepresentative,
        // popularityIndex) may have been updated and existing rows need to be refreshed.
        val existingCount = try {
            database.gameDao().countAll()
        } catch (t: Throwable) {
            Timber.e(t, "ManifestQuickLoader: countAll failed; assuming empty")
            0
        }
        // Games the user removed from the catalog are never re-inserted, so they must not
        // count towards the "DB is already fully populated" threshold either.
        val removedKeys = CatalogRemovals.all(context)
        val expectedSize = (manifest.size - removedKeys.size).coerceAtLeast(1)
        if (!forceFullReload &&
            existingCount >= expectedSize - expectedSize / 50 &&
            loadedSchema == MANIFEST_SCHEMA_VERSION
        ) {
            prefs.edit()
                .putInt(KEY_LOADED_APP_VERSION, appVersion)
                .putInt(KEY_LOADED_MANIFEST_SCHEMA, MANIFEST_SCHEMA_VERSION)
                .apply()
            Timber.i(
                "ManifestQuickLoader: fast-skip (DB has $existingCount/${expectedSize} games)",
            )
            _catalogReady.value = true
            maybeOptimizeFtsIndex(prefs)
            return LoadResult(0)
        }

        val now = System.currentTimeMillis()
        val games = mutableListOf<Game>()
        val romsDir = directoriesManager.getInternalRomsDirectory()
        val manifestAlias = loadManifestAlias(context)

        for ((key, entry) in manifest) {
            val slash = key.indexOf('/')
            if (slash < 0) continue
            val rawSystemId = key.substring(0, slash)
            val systemId = manifestAlias[rawSystemId] ?: rawSystemId
            val fileName = key.substring(slash + 1)

            if (GameSystem.findByIdOrNull(systemId) == null) continue

            // Explicitly removed from the catalog by the user. Left out of `games` so it is
            // neither re-inserted nor spared by the stale-catalog cleanup below.
            if (CatalogRemovals.key(systemId, fileName) in removedKeys) continue

            val fileUri = File(File(romsDir, systemId), fileName).toUri().toString()
            val title = entry.title?.takeIf { it.isNotBlank() } ?: fileName.substringBeforeLast(".")

            games += Game(
                fileName = fileName,
                fileUri = fileUri,
                title = title,
                systemId = systemId,
                developer = null,
                coverFrontUrl = entry.coverUrl,
                lastIndexedAt = now,
                popularityIndex = entry.popularityIndex,
                isRepresentative = entry.isRepresentative,
            )
        }

        val ids = database.gameDao().insertIfNotExists(games)
        val inserted = ids.count { it != -1L }

        // For rows that already existed (INSERT OR IGNORE skipped them), refresh the
        // manifest-derived fields (title, popularityIndex, isRepresentative, cover) so changes
        // to the catalog between app versions are picked up.
        val existingGames = games.zip(ids)
            .filter { (_, id) -> id == -1L }
            .map { (game, _) -> game }
        if (existingGames.isNotEmpty()) {
            database.withTransaction {
                for (game in existingGames) {
                    database.gameDao().updateManifestFieldsWithTitle(
                        fileUri = game.fileUri,
                        title = game.title,
                        popularityIndex = game.popularityIndex,
                        isRepresentative = game.isRepresentative,
                        coverUrl = game.coverFrontUrl,
                    )
                }
            }
        }

        // Delete stale/duplicate catalog games in the database that are no longer in the manifest.
        // This handles cleaned manifest lines (where duplicates were removed) and reclassified systems
        // whose old paths (like fbneo/...) are no longer present.
        try {
            val realPrefix = romsDir.toUri().toString().trimEnd('/')
            val manifestUris = games.map { it.fileUri }.toSet()
            val manifestSentinelUris = games.map {
                it.fileUri.replace(realPrefix, PREBUILT_URI_PREFIX)
            }.toSet()
            val allManifestUris = manifestUris + manifestSentinelUris

            val dbGames = database.gameDao().selectAll()
            val toDelete = dbGames.filter { game ->
                val uri = game.fileUri
                val isCatalogGame = uri.startsWith(realPrefix) || uri.startsWith(PREBUILT_URI_PREFIX)
                isCatalogGame && uri !in allManifestUris
            }

            if (toDelete.isNotEmpty()) {
                database.withTransaction {
                    database.gameDao().delete(toDelete)
                }
                Timber.i("ManifestQuickLoader: deleted ${toDelete.size} stale catalog games not in new manifest")
            }
        } catch (t: Throwable) {
            Timber.e(t, "ManifestQuickLoader: failed to delete stale catalog games (continuing)")
        }

        // Rows the refresh above does not reach (downloads on another volume's ROMs dir, which
        // survive the fold below) would keep the dead cover URL.
        try {
            val rewritten = database.gameDao().rewriteLegacyArcadeItaliaCovers()
            if (rewritten > 0) Timber.i("ManifestQuickLoader: rewrote $rewritten legacy arcade covers")
        } catch (t: Throwable) {
            Timber.e(t, "ManifestQuickLoader: legacy arcade cover rewrite failed (continuing)")
        }

        // The pass above inserted a current-root placeholder for every download kept on another
        // volume's ROMs dir; fold those duplicates back now rather than on the next boot.
        try {
            realignManagedRoots()
        } catch (t: Throwable) {
            Timber.e(t, "ManifestQuickLoader: post-load ROMs root realign failed (continuing)")
        }

        prefs.edit()
            .putInt(KEY_LOADED_APP_VERSION, appVersion)
            .putInt(KEY_LOADED_MANIFEST_SCHEMA, MANIFEST_SCHEMA_VERSION)
            .remove(KEY_FORCE_FULL_RELOAD)
            .apply()
        Timber.i("ManifestQuickLoader: inserted=$inserted total=${games.size}")
        _catalogReady.value = true
        // This path just ran the sentinel-URI rewrite and/or the manifest-field refresh, both
        // of which fragment the FTS index — defrag unconditionally to keep search fast. After
        // _catalogReady so Home isn't gated on it.
        optimizeFtsIndex(prefs)
        return LoadResult(inserted)
    }

    /**
     * Re-points catalog rows living under the managed ROMs dir of another volume to the current
     * one; rows whose file is on disk stay put (see [RomsRootRealigner]). Returns rows touched.
     */
    private suspend fun realignManagedRoots(): Int {
        val dao = database.gameDao()
        val marker = directoriesManager.getManagedRomsMarker()
        val currentRoot = directoriesManager.getInternalRomsDirectory().toUri().toString().trimEnd('/')
        val foreignRoots = dao.selectForeignManagedRoots(marker, currentRoot)
        if (foreignRoots.isEmpty()) return 0

        val foreignRows = foreignRoots.flatMap { dao.selectByUriPrefix("$it/") }
        val currentRows = dao.selectByUriPrefix("$currentRoot/")

        // Downloads are few; walking each root once beats one stat per catalog row.
        val onDisk = HashSet<String>()
        for (root in foreignRoots + currentRoot) {
            val dir = Uri.parse(root).path?.let { File(it) } ?: continue
            dir.walkTopDown()
                .filter { it.isFile && it.length() > 0L }
                .forEach { onDisk += it.absolutePath }
        }

        val plan =
            RomsRootRealigner.plan(
                foreignRows = foreignRows,
                foreignRoots = foreignRoots,
                currentRows = currentRows,
                currentRoot = currentRoot,
                isOnDisk = { uri -> Uri.parse(uri).path in onDisk },
            )
        if (plan.isEmpty) return 0

        database.withTransaction {
            if (plan.delete.isNotEmpty()) dao.delete(plan.delete)
            plan.repoint.forEach { (id, uri) -> dao.updateFileUri(id, uri) }
            if (plan.update.isNotEmpty()) dao.update(plan.update)
        }
        Timber.i(
            "ManifestQuickLoader: realigned ROMs root $foreignRoots -> $currentRoot " +
                "(repointed=${plan.repoint.size} merged=${plan.update.size} deleted=${plan.delete.size})",
        )
        return plan.repoint.size + plan.update.size + plan.delete.size
    }

    /**
     * Runs the FTS defrag only if it hasn't been done for the current FTS_MAINTENANCE_VERSION.
     * Used on the fast-return / fast-skip paths so already-fragmented installs get cleaned up
     * exactly once without paying the (small) optimize cost on every boot.
     */
    private fun maybeOptimizeFtsIndex(prefs: SharedPreferences) {
        if (prefs.getInt(KEY_FTS_OPTIMIZED, -1) == FTS_MAINTENANCE_VERSION) return
        optimizeFtsIndex(prefs)
    }

    /** Merges the FTS4 index segments into one (see GameSearchDao.optimize) and records it. */
    private fun optimizeFtsIndex(prefs: SharedPreferences) {
        try {
            database.gameSearchDao().optimize(database.openHelper.writableDatabase)
            prefs.edit().putInt(KEY_FTS_OPTIMIZED, FTS_MAINTENANCE_VERSION).apply()
            Timber.i("ManifestQuickLoader: FTS index optimized (defragmented)")
        } catch (t: Throwable) {
            Timber.e(t, "ManifestQuickLoader: FTS optimize failed (continuing)")
        }
    }

    @Suppress("DEPRECATION")
    private fun currentAppVersion(): Int = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode.toInt()
        } else {
            context.packageManager.getPackageInfo(context.packageName, 0).versionCode
        }
    } catch (_: Exception) {
        -2 // never matches the stored default of -1, so forces a re-run on error
    }
}
