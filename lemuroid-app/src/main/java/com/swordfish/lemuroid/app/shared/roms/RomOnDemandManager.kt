package com.swordfish.lemuroid.app.shared.roms

import android.content.Context
import android.database.sqlite.SQLiteException
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.swordfish.lemuroid.BuildConfig
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.common.displayToast
import com.swordfish.lemuroid.lib.library.ArcadeCloneParents
import com.swordfish.lemuroid.lib.library.ArcadeSubSystemRoms
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.catalog.CatalogRemovals
import com.swordfish.lemuroid.lib.library.db.dao.DownloadedRomDao
import com.swordfish.lemuroid.lib.library.db.dao.GameDao
import com.swordfish.lemuroid.lib.library.db.entity.DownloadedRom
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.ssl.ConscryptOkHttpHelper.applyConscryptTls
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.RomsDirChoice
import com.swordfish.lemuroid.lib.storage.SmartStoragePicker
import com.swordfish.lemuroid.lib.storage.local.GameCacheUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile

/** Thrown for HTTP 4xx errors that should not be retried (permanent client errors). */
open class PermanentHttpException(message: String) : IOException(message)

/** No space left: no other source will help, so the source chain stops here. */
class InsufficientSpaceException(message: String) : PermanentHttpException(message)

/**
 * Handles on-demand downloading of a single ROM.
 *
 * Flow:
 * 1. Map the game's systemId to the pythonanywhere endpoint system name.
 * 2. Call the find_by_file endpoint to get the actual ROM download URL.
 * 3. Download the ROM file, replacing the 0-byte placeholder on disk.
 * 4. Verify the downloaded file is non-empty.
 * 5. Record the download in [DownloadedRomDao].
 * 6. Schedule a library sync so the game is re-indexed immediately.
 */
class RomOnDemandManager(
    private val context: Context,
    private val downloadedRomDao: DownloadedRomDao,
    private val gameDao: GameDao,
    private val directoriesManager: DirectoriesManager,
) {
    sealed class DownloadResult {
        /** The download (and any post-download extraction) succeeded.
         *  [game] is the final Game record — its [Game.fileUri] and [Game.fileName]
         *  may differ from the original if the zip was extracted to a disc-image. */
        data class Success(val game: Game) : DownloadResult()

        data class NotFound(val fileName: String) : DownloadResult()

        data class Failure(val message: String) : DownloadResult()
    }

    companion object {
        private const val FIND_BY_FILE_ENDPOINT =
            "https://emuladores.pythonanywhere.com/find_by_file"
        private const val DOWNLOAD_SOURCES_ENDPOINT =
            "https://emuladores.pythonanywhere.com/api/roms/download_sources"
    }

    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val archiveCookieJar = ArchiveCookieJar()

    @Volatile private var archiveSessionReady = false

    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

    @Volatile private var activeCall: Call? = null

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .applyConscryptTls()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .cookieJar(archiveCookieJar)
            .build()
    }

    /**
     * Logs in to archive.org via the account login endpoint and stores session cookies
     * in [archiveCookieJar]. The CDN (dn*.archive.org) validates these same cookies
     * on redirect, so Basic auth is not needed.
     */
    private suspend fun ensureArchiveSession() {
        if (archiveSessionReady) return
        val email = BuildConfig.ARCHIVE_EMAIL
        val password = BuildConfig.ARCHIVE_PASSWORD
        if (email.isBlank() || password.isBlank()) return
        try {
            val body =
                FormBody.Builder()
                    .add("username", email)
                    .add("password", password)
                    .add("remember", "CHECKED")
                    .add("referer", "https://archive.org/")
                    .add("login", "Log in")
                    .add("submit_by_js", "true")
                    .build()
            val request =
                Request.Builder()
                    .url("https://archive.org/account/login")
                    .post(body)
                    .header("User-Agent", "Mozilla/5.0 (Android) RetroGameSystem/1.0")
                    .header("Referer", "https://archive.org/")
                    .build()
            httpClient.newCall(request).execute().use { response ->
                Timber.d("Archive.org login: HTTP ${response.code}")
                if (response.code in 200..399) {
                    archiveSessionReady = true
                    Timber.d("Archive.org session ready")
                } else {
                    Timber.w("Archive.org login failed: ${response.code}")
                }
            }
        } catch (e: IOException) {
            Timber.w("Archive.org login error: ${e.message}")
        }
    }

    private fun isArchiveHost(host: String): Boolean = host == "archive.org" || host.endsWith(".archive.org")

    fun pauseDownload() {
        _isPaused.value = true
    }

    fun resumeDownload() {
        _isPaused.value = false
    }

    /** Cancels the active OkHttp call so blocking IO is interrupted immediately. */
    fun cancelActiveDownload() {
        activeCall?.cancel()
        activeCall = null
        _isPaused.value = false
    }

    /**
     * Downloads the ROM for [game] and reports byte-level progress via [onProgress] (0.0–1.0).
     * Supports pause/resume via [pauseDownload]/[resumeDownload] and cancellation via
     * [cancelActiveDownload] or coroutine cancellation.
     */
    suspend fun downloadRom(
        game: Game,
        onProgress: (Float) -> Unit = {},
    ): DownloadResult =
        withContext(Dispatchers.IO) {
            // Reset pause for each new download.
            _isPaused.value = false

            val endpointSystem = RomSystemMapper.toEndpointSystem(context, game.systemId)
            if (endpointSystem == null) {
                Timber.w("No endpoint mapping for systemId=${game.systemId}")
                return@withContext DownloadResult.NotFound(game.fileName)
            }

            val urls =
                try {
                    resolveDownloadUrls(game.fileName, endpointSystem)
                } catch (e: IOException) {
                    Timber.e(e, "Lookup failed for ${game.fileName}: ${e.message}")
                    return@withContext DownloadResult.Failure(e.message ?: "Lookup network error")
                }

            if (urls.isEmpty()) {
                Timber.w("Endpoint returned no URL for ${game.fileName} (system=$endpointSystem)")
                return@withContext DownloadResult.NotFound(game.fileName)
            }
            Timber.d("On-demand download URLs for ${game.fileName}: $urls")

            val activeRomsDir = SmartStoragePicker.refreshBestRomsDirectory(context)
            val initialDestFile = resolveDestFile(game)
            val destFile =
                RomsDirChoice.resolveManagedDownloadTarget(
                    initialDestFile = initialDestFile,
                    activeRomsDir = activeRomsDir,
                    systemId = game.systemId,
                    fileName = game.fileName,
                    managedMarker = directoriesManager.getManagedRomsMarker(),
                    initialFileHasContent = initialDestFile.exists() && initialDestFile.length() > 0L,
                )
            if (destFile.absolutePath != initialDestFile.absolutePath) {
                Timber.i(
                    "Redirecting download for ${game.fileName} from ${initialDestFile.parent} to ${destFile.parent}",
                )
            }
            try {
                downloadFromAnySource(urls, destFile, onProgress)
            } catch (e: CancellationException) {
                // Restore 0-byte placeholder on cancellation so the game remains in the catalog.
                runCatching { FileOutputStream(destFile, false).close() }
                throw e
            } catch (e: IOException) {
                Timber.e(e, "Failed to download ROM: ${game.fileName}")
                return@withContext DownloadResult.Failure(e.message ?: "Unknown IO error")
            }

            val downloadedSize = destFile.length()
            if (downloadedSize == 0L) {
                Timber.w("Download completed but file is empty: ${game.fileName}")
                runCatching { FileOutputStream(destFile, false).close() }
                return@withContext DownloadResult.Failure(
                    "Arquivo vazio recebido do servidor. O arquivo pode não estar disponível na hospedagem.",
                )
            }

            val targetGame =
                if (destFile.absolutePath != initialDestFile.absolutePath) {
                    repointGameAfterVolumeRedirect(game, destFile)
                } else {
                    game
                }

            // For multi-file disc-image zips (Dreamcast CUE+BIN, etc.): extract all
            // entries to a sibling directory, update the game record to point at the
            // .cue/.gdi entry, and delete the zip to reclaim space.
            val (finalGame, finalFile) = extractMultiDiscZipIfNeeded(targetGame, destFile)

            try {
                downloadedRomDao.insert(
                    DownloadedRom(
                        systemId = finalGame.systemId,
                        fileName = finalGame.fileName,
                        fileSize = finalFile.length(),
                    ),
                )
            } catch (e: SQLiteException) {
                Timber.e(e, "Failed to record downloaded ROM in DB for ${finalGame.fileName}")
                context.displayToast(R.string.home_download_roms_out_of_space)
                return@withContext DownloadResult.Failure(
                    context.getString(R.string.home_download_roms_out_of_space),
                )
            }

            // Ensure split arcade dependencies (parents, BIOS, hardware devices) are present.
            if (ArcadeCloneParents.appliesToSystem(finalGame.systemId)) {
                ensureArcadeDependencies(finalGame)
            }

            // Fire-and-forget: catalog refresh doesn't need to complete before the
            // "play now?" dialog appears — launching it async avoids blocking the result.
            backgroundScope.launch { LibraryIndexScheduler.triggerCatalogQuickLoad(context) }

            Timber.d("ROM downloaded successfully: ${finalGame.fileName} (${finalFile.length()} bytes)")
            DownloadResult.Success(finalGame)
        }

    /**
     * Lists every download URL for [fileName], across all repository sources (not only source_id=1),
     * in the order the server returns them (Hugging Face first, then source_id ascending), without
     * repeated links. Same scheme as RetroBatNew's `ResolveRepositorySources`.
     *
     * If `download_sources` is empty or fails, falls back to the legacy `find_by_file` (source_id=1),
     * which is the pre-fix behavior; that is also where a network error surfaces as [IOException].
     */
    private suspend fun resolveDownloadUrls(
        fileName: String,
        endpointSystem: String,
    ): List<String> {
        val urls = LinkedHashSet<String>()
        try {
            val request =
                Request.Builder()
                    .url("$DOWNLOAD_SOURCES_ENDPOINT?path=${Uri.encode(fileName)}&system=${Uri.encode(endpointSystem)}")
                    .header("User-Agent", "Mozilla/5.0 (Android) RetroGameSystem/1.0")
                    .build()
            val body =
                httpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) response.body?.string() else null
                }
            if (!body.isNullOrBlank()) {
                val sources = JSONObject(body).optJSONArray("sources")
                for (i in 0 until (sources?.length() ?: 0)) {
                    val link = sources?.optJSONObject(i)?.optString("link").orEmpty().trim()
                    if (link.isNotEmpty()) urls.add(link)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w("download_sources lookup failed for $fileName: ${e.message}")
        }
        if (urls.isEmpty()) {
            val legacyUrl =
                "$FIND_BY_FILE_ENDPOINT?path=${Uri.encode(fileName)}&source_id=1&system=${Uri.encode(endpointSystem)}"
            Timber.d("On-demand lookup (legacy): $legacyUrl")
            resolveDownloadUrl(legacyUrl)?.takeIf { it.isNotBlank() }?.let { urls.add(it) }
        }
        return urls.toList()
    }

    /**
     * Tries [urls] in order until one downloads into [destFile]. A permanent HTTP error (4xx) or a
     * network failure moves on to the next link; no space and cancellation stop the chain.
     * Throws the last error if none worked.
     */
    private suspend fun downloadFromAnySource(
        urls: List<String>,
        destFile: File,
        onProgress: (Float) -> Unit,
    ) {
        var lastError: IOException? = null
        for (url in urls) {
            try {
                downloadToFile(url, destFile, onProgress)
                return
            } catch (e: InsufficientSpaceException) {
                throw e
            } catch (e: IOException) {
                Timber.w("Source failed ($url): ${e.message}")
                lastError = e
            }
        }
        throw lastError ?: IOException("No download source available")
    }

    /**
     * Calls the find_by_file endpoint and returns the ROM download URL as plain text,
     * or null if the ROM is not found (HTTP 404 or empty body).
     * Retries up to 3 times on 429 (rate limit), respecting the Retry-After header.
     * Throws [IOException] for other HTTP errors or network failures.
     */
    private suspend fun resolveDownloadUrl(findUrl: String): String? {
        for (attempt in 1..3) {
            val request =
                Request.Builder()
                    .url(findUrl)
                    .header("User-Agent", "Mozilla/5.0 (Android) RetroGameSystem/1.0")
                    .build()
            var retryAfterMs: Long? = null
            try {
                httpClient.newCall(request).execute().use { response ->
                    when {
                        response.code == 404 -> return null
                        response.code == 429 -> {
                            val retryAfterSec = response.header("Retry-After")?.toLongOrNull() ?: 60L
                            retryAfterMs = minOf(retryAfterSec * 1000L, 5 * 60_000L)
                            Timber.w("Lookup rate limited (429), attempt $attempt, retry after ${retryAfterSec}s")
                        }
                        !response.isSuccessful -> throw IOException("Lookup HTTP ${response.code}: ${response.message}")
                        else -> {
                            val url = response.body?.string()?.trim()
                            return if (url.isNullOrEmpty()) null else url
                        }
                    }
                }
            } catch (e: IOException) {
                // Retry on transient network errors or non-success HTTP responses.
                // Without this catch, any UnknownHostException / SocketTimeoutException
                // propagates immediately instead of being retried.
                Timber.w("Lookup attempt $attempt failed: ${e.message}")
                if (attempt >= 3) throw IOException("Lookup failed after 3 attempts: ${e.message}", e)
                // Use a short backoff for network errors (not 429), unless retryAfterMs is already set.
                retryAfterMs = retryAfterMs ?: minOf(3_000L * attempt, 15_000L)
            }
            if (attempt < 3) delay(retryAfterMs ?: 60_000L)
        }
        throw IOException("Rate limited (429): please try again later")
    }

    /**
     * Deletes the downloaded ROM and removes the [DownloadedRom] record from the database.
     *
     * For single-file ROMs the file is truncated to a 0-byte placeholder so it
     * remains visible in the catalog.  For multi-disc extractions (CUE+BIN sets
     * stored in a per-game subdirectory) the entire directory is deleted; the
     * game's [Game.fileUri] points to the non-existent .cue file, which
     * [com.swordfish.lemuroid.lib.library.GameInteractor.isGamePlaceholder] treats
     * as a placeholder (File.length() returns 0 for missing files on the JVM).
     */
    suspend fun deleteRom(game: Game): Unit =
        withContext(Dispatchers.IO) {
            val uri = Uri.parse(game.fileUri)
            if (uri.scheme == "content") {
                runCatching {
                    DocumentFile.fromSingleUri(context, uri)?.delete()
                }.onFailure {
                    Timber.e(it, "deleteRom: failed to delete SAF document for ${game.fileName}")
                }
            } else {
                val destFile = resolveDestFile(game)
                if (destFile.exists()) {
                    if (isManagedRom(game)) {
                        val systemDir = systemDirOf(destFile, game.systemId)
                        val parentDir = destFile.parentFile
                        if (parentDir != null && parentDir.canonicalPath != systemDir.canonicalPath) {
                            // Multi-disc extraction directory — delete the whole folder so all
                            // track files are removed and not just the .cue sheet.
                            parentDir.deleteRecursively()
                            Timber.d("deleteRom: removed extraction dir ${parentDir.name}")
                        } else {
                            // Single-file ROM — truncate to 0-byte placeholder.
                            FileOutputStream(destFile, false).use { }
                        }
                    } else {
                        // ROM local fora da pasta gerenciada: apaga APENAS o arquivo da ROM
                        // NUNCA deleta recursivamente o parentDir para não apagar a pasta de ROMs do usuário!
                        destFile.delete()
                        Timber.d("deleteRom: removed unmanaged local ROM file ${destFile.name}")
                    }
                }
            }
            try {
                downloadedRomDao.delete(game.systemId, game.fileName)
            } catch (e: SQLiteException) {
                Timber.e(e, "deleteRom: failed to delete DownloadedRom record for ${game.fileName}")
            }
            LibraryIndexScheduler.triggerCatalogQuickLoad(context)
        }

    /**
     * Removes the game from the catalog entirely: deletes the ROM from disk (no 0-byte
     * placeholder left behind, unlike [deleteRom]), drops the `games` rows and records the
     * removal in [CatalogRemovals] so a later manifest reload does not bring it back.
     *
     * The catalog groups ROMs by `(systemId, title)` and shows only the representative, so
     * every variant of the title goes too — leaving them would keep the game in search
     * while its card vanished from the catalog.
     *
     * Undone in bulk by the "restaurar catálogo" action in settings.
     */
    suspend fun deleteFromCatalog(game: Game): Unit =
        withContext(Dispatchers.IO) {
            val variants =
                runCatching {
                    gameDao.selectVariantsByTitleOnce(game.systemId, game.title)
                }.getOrNull()?.takeIf { it.isNotEmpty() } ?: listOf(game)

            for (variant in variants) {
                val uri = Uri.parse(variant.fileUri)
                if (uri.scheme == "content") {
                    runCatching {
                        DocumentFile.fromSingleUri(context, uri)?.delete()
                    }
                } else {
                    val destFile = resolveDestFile(variant)
                    if (destFile.exists()) {
                        if (isManagedRom(variant)) {
                            val systemDir = systemDirOf(destFile, variant.systemId)
                            val parentDir = destFile.parentFile
                            if (parentDir != null && parentDir.canonicalPath != systemDir.canonicalPath) {
                                // Multi-disc extraction directory — take the whole folder.
                                parentDir.deleteRecursively()
                            } else {
                                destFile.delete()
                            }
                        } else {
                            destFile.delete()
                        }
                    }
                }
                downloadedRomDao.delete(variant.systemId, variant.fileName)
            }

            try {
                CatalogRemovals.add(context, variants.map { it.downloadKey })
                gameDao.delete(variants)
                Timber.i("deleteFromCatalog: removed ${variants.size} row(s) for ${game.systemId}/${game.title}")
            } catch (e: SQLiteException) {
                Timber.e(e, "deleteFromCatalog: failed to delete rows for ${game.systemId}/${game.title}")
                context.displayToast(R.string.home_download_roms_out_of_space)
            }
        }

    fun isManagedRom(game: Game): Boolean {
        return runCatching {
            val destFile = resolveDestFile(game)
            // Managed ROMs dir of another volume counts too: downloads stay where they were when
            // the ROMs dir changed volume.
            val marker = directoriesManager.getManagedRomsMarker()
            if (RomsDirChoice.managedRomsRoot(destFile.absolutePath, marker) != null) return@runCatching true
            val romsDir = directoriesManager.getInternalRomsDirectory().canonicalFile
            val canonical = destFile.canonicalFile
            canonical.path == romsDir.path || canonical.path.startsWith(romsDir.path + File.separator)
        }.getOrDefault(false)
    }

    /**
     * `<roms root>/<systemId>` of the root [destFile] actually lives in — not necessarily the
     * current ROMs dir. Comparing against the current one for a file on another volume made
     * every single-file ROM look like a multi-disc extraction dir, and deleting it took the
     * whole system folder with it.
     */
    private fun systemDirOf(
        destFile: File,
        systemId: String,
    ): File {
        val marker = directoriesManager.getManagedRomsMarker()
        val root = RomsDirChoice.managedRomsRoot(destFile.absolutePath, marker)?.let { File(it) }
        return File(root ?: directoriesManager.getInternalRomsDirectory(), systemId)
    }

    /**
     * Ensures managed catalog ZIPs that contain disc images are converted to their
     * playable entry point before launch. This covers ROMs downloaded by the bulk
     * downloader, which writes the ZIP directly and therefore bypasses the normal
     * on-demand extraction path.
     */
    suspend fun prepareGameForLaunch(game: Game): Game =
        withContext(Dispatchers.IO) {
            // Re-route 3D arcade games from generic arcade systems (mame289, fbneo, mame2003plus)
            // to their dedicated accelerated system (e.g. Naomi, Atomiswave -> Flycast).
            val dedicatedSys = ArcadeSubSystemRoms.dedicatedSystemIdForRom(game.fileName)
            val effectiveGame =
                if (dedicatedSys != null && dedicatedSys != game.systemId &&
                    (
                        game.systemId == SystemID.MAME289.dbname ||
                            game.systemId == SystemID.FBNEO.dbname ||
                            game.systemId == SystemID.MAME2003PLUS.dbname
                    )
                ) {
                    Timber.i(
                        "Routing arcade ROM ${game.fileName} from ${game.systemId} to dedicated system $dedicatedSys",
                    )
                    runCatching {
                        gameDao.updateSystemId(game.id, dedicatedSys)
                    }
                    game.copy(systemId = dedicatedSys)
                } else {
                    game
                }

            // Ensure split arcade dependencies (parents, BIOS, hardware devices) are present before launch.
            if (
                ArcadeCloneParents.appliesToSystem(effectiveGame.systemId) ||
                ArcadeCloneParents.appliesToSystem(game.systemId)
            ) {
                ensureArcadeDependencies(effectiveGame)
            }

            val destFile = resolveDestFile(effectiveGame)
            if (!destFile.exists() ||
                destFile.length() == 0L ||
                destFile.extension.lowercase() != "zip" ||
                !isManagedRom(effectiveGame)
            ) {
                return@withContext effectiveGame
            }

            val (finalGame, finalFile) = extractMultiDiscZipIfNeeded(effectiveGame, destFile)
            if (finalGame != game) {
                try {
                    downloadedRomDao.insert(
                        DownloadedRom(
                            systemId = finalGame.systemId,
                            fileName = finalGame.fileName,
                            fileSize = finalFile.length(),
                        ),
                    )
                } catch (e: SQLiteException) {
                    Timber.e(e, "prepareGameForLaunch: failed to insert DownloadedRom for ${finalGame.fileName}")
                }
            }
            finalGame
        }

    /**
     * If [zipFile] is a zip containing a disc-image entry (.cue / .gdi / .iso / .chd),
     * extracts all its entries into a sibling directory named after the zip stem,
     * deletes the zip, and updates the [Game] record in the database so that
     * [Game.fileUri] and [Game.fileName] point to the main disc-image file.
     *
     * Returns `(updatedGame, mainFile)` on successful extraction, or
     * `(originalGame, zipFile)` unchanged when the zip is not a multi-disc set
     * (e.g. arcade ROMs that have no .cue/.gdi entry) or on any I/O error.
     */
    private suspend fun extractMultiDiscZipIfNeeded(
        game: Game,
        zipFile: File,
    ): Pair<Game, File> {
        if (zipFile.extension.lowercase() != "zip") return game to zipFile
        // DosBox Pure mounts .zip archives directly (even when they contain .iso/.cue inside).
        if (game.systemId == SystemID.DOS.dbname) return game to zipFile

        return withContext(Dispatchers.IO) {
            try {
                ZipFile(zipFile).use { zf ->
                    val entries = zf.entries().toList()

                    // Check if the zip contains a disc-image entry — if not, return as-is
                    // (arcade ROMs should be passed directly to the core as a zip).
                    val hasDiscEntry =
                        entries.any {
                            it.name.substringAfterLast('.').lowercase() in
                                GameCacheUtils.DISC_IMAGE_EXTENSIONS
                        }
                    if (!hasDiscEntry) return@withContext game to zipFile

                    // Extract all files into dc/GameTitle/ (sibling of the zip).
                    val extractDir = File(zipFile.parentFile, zipFile.nameWithoutExtension)
                    extractDir.mkdirs()

                    entries.filter { !it.isDirectory }.forEach { entry ->
                        // Flatten any subdirectory structure inside the zip.
                        val destEntry = File(extractDir, File(entry.name).name)
                        if (!destEntry.exists() || destEntry.length() == 0L) {
                            destEntry.outputStream().use { out ->
                                zf.getInputStream(entry).use { it.copyTo(out) }
                            }
                        }
                    }

                    val mainFile =
                        GameCacheUtils.findMainDiscFile(extractDir)
                            ?: return@withContext game to zipFile // shouldn't happen, but be safe

                    // Delete the zip to reclaim space — the extracted files are permanent.
                    zipFile.delete()

                    // Update the DB record so the game's fileUri points to the .cue/.gdi.
                    val newFileUri = Uri.fromFile(mainFile).toString()
                    val updatedGame =
                        game.copy(
                            fileUri = newFileUri,
                            fileName = mainFile.name,
                        )
                    gameDao.update(updatedGame)

                    Timber.d(
                        "extractMultiDiscZip: ${zipFile.name} -> ${mainFile.name} " +
                            "(${entries.size} entries in ${extractDir.name}/)",
                    )
                    updatedGame to mainFile
                }
            } catch (e: Exception) {
                Timber.e(e, "extractMultiDiscZip: failed for ${zipFile.name}, keeping zip as-is")
                game to zipFile
            }
        }
    }

    private fun resolveDestFile(game: Game): File {
        val uri = Uri.parse(game.fileUri)
        val path =
            uri.path ?: run {
                val systemDir = File(directoriesManager.getInternalRomsDirectory(), game.systemId)
                return File(systemDir, game.fileName)
            }
        return File(path)
    }

    /**
     * Updates the DB row's `fileUri` after a placeholder download was redirected to the active
     * volume (e.g. a newly-mounted or user-selected USB/SD drive). If a row with [newUri] already
     * exists (because background catalog realignment already ran), reuses that row instead of
     * violating the `fileUri` unique constraint.
     */
    private suspend fun repointGameAfterVolumeRedirect(
        game: Game,
        destFile: File,
    ): Game {
        val newUri = Uri.fromFile(destFile).toString()
        val existing = runCatching { gameDao.selectByFileUri(newUri) }.getOrNull()
        if (existing != null) return existing
        return runCatching {
            gameDao.updateFileUri(game.id, newUri)
            game.copy(fileUri = newUri)
        }.getOrElse { e ->
            Timber.w(e, "repointGameAfterVolumeRedirect: updateFileUri collided for ${game.fileName}, re-querying")
            runCatching { gameDao.selectByFileUri(newUri) }.getOrNull() ?: game.copy(fileUri = newUri)
        }
    }

    /**
     * Resolves and downloads any missing split arcade ROM set dependencies (clone parents,
     * BIOS files, hardware device sets) mapped in `arcade-clone-parents.json`.
     *
     * Ported from RetroBatNew (Program.cs / ArcadeCloneParents.cs).
     *
     * Checks both the game's directory and the system/ directory. Missing sets are fetched
     * from the dedicated BIOS dataset (HuggingFace mame289bios) first, falling back to
     * the generic find_by_file catalog endpoint.
     */
    suspend fun ensureArcadeDependencies(
        game: Game,
        onProgress: (name: String, progress: Float) -> Unit = { _, _ -> },
    ): List<String> =
        withContext(Dispatchers.IO) {
            if (!ArcadeCloneParents.appliesToSystem(game.systemId)) return@withContext emptyList()

            val ancestors = ArcadeCloneParents.resolveAncestors(context, game.systemId, game.fileName)
            if (ancestors.isEmpty()) return@withContext emptyList()

            val destFile = resolveDestFile(game)
            val romDir = destFile.parentFile ?: return@withContext emptyList()
            val systemDir = directoriesManager.getSystemDirectory()
            systemDir.mkdirs()

            val downloadedList = mutableListOf<String>()

            for (dep in ancestors) {
                val depFileName = "$dep.zip"
                val depRomFile = File(romDir, depFileName)
                val depBiosFile = File(systemDir, depFileName)

                val inRoms = depRomFile.exists() && depRomFile.length() > 0L
                val inBios = depBiosFile.exists() && depBiosFile.length() > 0L

                if (inRoms && inBios) {
                    syncToDcFolderIfNeeded(systemDir, depRomFile, depFileName)
                    continue
                }
                if (inRoms && !inBios) {
                    runCatching { depRomFile.copyTo(depBiosFile, overwrite = true) }
                    syncToDcFolderIfNeeded(systemDir, depRomFile, depFileName)
                    continue
                }
                if (!inRoms && inBios) {
                    runCatching { depBiosFile.copyTo(depRomFile, overwrite = true) }
                    syncToDcFolderIfNeeded(systemDir, depBiosFile, depFileName)
                    continue
                }

                Timber.i("Arcade dependency missing for ${game.fileName}: $depFileName. Resolving download...")

                var downloaded = false

                // 1. Try dedicated BIOS dataset first if configured
                val dedicatedBase = ArcadeCloneParents.biosDatasetBaseUrl(game.systemId)
                if (!dedicatedBase.isNullOrBlank()) {
                    val dedicatedUrl = "$dedicatedBase/$depFileName"
                    try {
                        downloadToFile(dedicatedUrl, depRomFile) { p ->
                            onProgress(depFileName, p)
                        }
                        if (depRomFile.exists() && depRomFile.length() > 0L) {
                            downloaded = true
                            runCatching { depRomFile.copyTo(depBiosFile, overwrite = true) }
                            syncToDcFolderIfNeeded(systemDir, depRomFile, depFileName)
                            Timber.i("Downloaded arcade dependency $depFileName from dedicated dataset")
                        }
                    } catch (e: Exception) {
                        Timber.d(
                            "Arcade dependency $depFileName not in dedicated dataset (${e.message}); " +
                                "trying catalog endpoint",
                        )
                    }
                }

                // 2. Fall back to generic find_by_file catalog endpoint
                if (!downloaded) {
                    val endpointSystem = RomSystemMapper.toEndpointSystem(context, game.systemId) ?: game.systemId
                    try {
                        val urls = resolveDownloadUrls(depFileName, endpointSystem)
                        if (urls.isNotEmpty()) {
                            downloadFromAnySource(urls, depRomFile) { p ->
                                onProgress(depFileName, p)
                            }
                            if (depRomFile.exists() && depRomFile.length() > 0L) {
                                downloaded = true
                                runCatching { depRomFile.copyTo(depBiosFile, overwrite = true) }
                                syncToDcFolderIfNeeded(systemDir, depRomFile, depFileName)
                                Timber.i("Downloaded arcade dependency $depFileName from catalog endpoint")
                            }
                        }
                    } catch (e: Exception) {
                        Timber.w("Failed to download arcade dependency $depFileName via catalog: ${e.message}")
                    }
                }

                if (downloaded) {
                    downloadedList.add(depFileName)
                    try {
                        val matchingGame = gameDao.selectByFileNameOnce(game.systemId, depFileName)
                        if (matchingGame != null) {
                            downloadedRomDao.insert(
                                DownloadedRom(
                                    systemId = matchingGame.systemId,
                                    fileName = matchingGame.fileName,
                                    fileSize = depRomFile.length(),
                                ),
                            )
                        }
                    } catch (e: Exception) {
                        Timber.d("No catalog entry for dependency $depFileName (pure BIOS/device set)")
                    }
                } else {
                    Timber.w("Could not download arcade dependency $depFileName for ${game.fileName}")
                }
            }

            downloadedList
        }

    /**
     * Checks if any arcade dependency (clone parent, BIOS, device) is missing on disk.
     */
    fun getMissingArcadeDependencies(game: Game): List<String> {
        if (!ArcadeCloneParents.appliesToSystem(game.systemId)) return emptyList()
        val ancestors = ArcadeCloneParents.resolveAncestors(context, game.systemId, game.fileName)
        if (ancestors.isEmpty()) return emptyList()

        val destFile = resolveDestFile(game)
        val romDir = destFile.parentFile ?: return emptyList()
        val systemDir = directoriesManager.getSystemDirectory()

        val missing = mutableListOf<String>()
        for (dep in ancestors) {
            val depFileName = "$dep.zip"
            val inRoms = File(romDir, depFileName).let { it.exists() && it.length() > 0L }
            val inBios = File(systemDir, depFileName).let { it.exists() && it.length() > 0L }
            if (!inRoms && !inBios) {
                missing.add(depFileName)
            }
        }
        return missing
    }

    private suspend fun downloadToFile(
        url: String,
        destFile: File,
        onProgress: (Float) -> Unit,
    ) {
        val maxAttempts = 5
        val parsedUrl = Uri.parse(url)
        val isArchive = isArchiveHost(parsedUrl.host ?: "")
        val partialFile = File(destFile.parentFile, "${destFile.name}.download")
        if (isArchive) ensureArchiveSession()
        for (attempt in 1..maxAttempts) {
            val request =
                Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (Android) RetroGameSystem/1.0")
                    .build()

            val call = httpClient.newCall(request)
            activeCall = call

            var retryAfterMs: Long? = null
            try {
                call.execute().use { response ->
                    when {
                        response.code == 429 -> {
                            val retryAfterSec = response.header("Retry-After")?.toLongOrNull() ?: 60L
                            retryAfterMs = minOf(retryAfterSec * 1000L, 5 * 60_000L)
                            Timber.w("downloadToFile 429, attempt $attempt/$maxAttempts, retry after ${retryAfterSec}s")
                        }
                        response.code in 401..403 -> {
                            // 401/403 from CDN after auth attempt = permanently inaccessible
                            // (the archive.org collection may be access-restricted for this account).
                            // Reset session so next download attempt re-auths, then fail immediately
                            // without retrying — retries won't help for access-denied responses.
                            archiveSessionReady = false
                            throw PermanentHttpException(
                                "HTTP ${response.code}: ROM source inaccessível (coleção restrita)",
                            )
                        }
                        response.code in 400..499 ->
                            throw PermanentHttpException("HTTP ${response.code}: ${response.message}")
                        !response.isSuccessful -> throw IOException("HTTP ${response.code}: ${response.message}")
                        else -> {
                            val body = response.body ?: throw IOException("Empty response body")
                            val contentLength = body.contentLength()
                            Timber.d("downloadToFile HTTP ${response.code} contentLength=$contentLength url=$url")

                            val parentDir = destFile.parentFile
                            if (parentDir != null && !parentDir.exists() && !parentDir.mkdirs()) {
                                val volumeLabel = RomsDirChoice.displayVolumeLabel(destFile)
                                throw IOException("Não foi possível criar pasta de destino em $volumeLabel.")
                            }
                            if (partialFile.exists() && !partialFile.delete()) {
                                throw IOException("Cannot clear previous partial download: ${partialFile.name}")
                            }

                            // Pre-check: if server reports file size, verify available space now
                            // to fail fast with a clear message rather than erroring mid-write.
                            if (contentLength > 0) {
                                val available = parentDir?.usableSpace ?: Long.MAX_VALUE
                                if (available < contentLength) {
                                    val needMb = contentLength / (1024 * 1024)
                                    val freeMb = available / (1024 * 1024)
                                    val volumeLabel = RomsDirChoice.displayVolumeLabel(destFile)
                                    throw InsufficientSpaceException(
                                        "Espaço insuficiente em $volumeLabel. " +
                                            "Necessário: $needMb MB, disponível: $freeMb MB.",
                                    )
                                }
                            }

                            var bytesWritten = 0L

                            FileOutputStream(partialFile, false).use { out ->
                                body.byteStream().use { input ->
                                    val buffer = ByteArray(256 * 1024)
                                    var n: Int
                                    while (input.read(buffer).also { n = it } != -1) {
                                        out.write(buffer, 0, n)
                                        bytesWritten += n
                                        if (contentLength > 0) {
                                            onProgress(bytesWritten.toFloat() / contentLength.toFloat())
                                        }
                                        // Cancellation checkpoint (each buffer chunk).
                                        currentCoroutineContext().ensureActive()
                                        // Pause checkpoint: suspends the coroutine until resumed.
                                        if (_isPaused.value) _isPaused.first { !it }
                                    }
                                }
                            }
                            if (contentLength > 0 && bytesWritten != contentLength) {
                                throw IOException(
                                    "Download incompleto: esperado $contentLength bytes, recebido $bytesWritten bytes",
                                )
                            }
                            if (destFile.exists() && !destFile.delete()) {
                                throw IOException("Cannot replace existing ROM: ${destFile.name}")
                            }
                            if (!partialFile.renameTo(destFile)) {
                                throw IOException("Cannot finalize download: ${destFile.name}")
                            }
                            Timber.d("downloadToFile complete: bytesWritten=$bytesWritten contentLength=$contentLength")
                            onProgress(1f)
                            return // success
                        }
                    }
                }
            } catch (e: CancellationException) {
                partialFile.delete()
                throw e
            } catch (e: PermanentHttpException) {
                partialFile.delete()
                Timber.e("downloadToFile permanent error (not retrying): ${e.message}")
                throw e
            } catch (e: IOException) {
                partialFile.delete()
                // OkHttp throws IOException when call.cancel() is called — treat it as cancellation
                // so the retry loop does not restart a download the user explicitly stopped.
                if (call.isCanceled()) throw CancellationException("Download cancelled by user", e)
                // Disk full (ENOSPC) is a permanent condition — retrying will not help.
                if (isNoSpaceError(e)) {
                    val volumeLabel = RomsDirChoice.displayVolumeLabel(destFile)
                    throw InsufficientSpaceException(
                        "Espaço insuficiente em $volumeLabel para salvar a ROM.",
                    )
                }
                Timber.w("downloadToFile attempt $attempt/$maxAttempts failed: ${e.message}")
                if (attempt >= maxAttempts) {
                    throw IOException(
                        "Download failed after $maxAttempts attempts: ${e.message}",
                        e,
                    )
                }
                // Re-login before the next attempt if session was invalidated by a 401
                if (isArchive && !archiveSessionReady) ensureArchiveSession()
                val ioDelayMs = minOf(5_000L * attempt, 30_000L)
                Timber.d("Retrying downloadToFile in ${ioDelayMs}ms")
                delay(ioDelayMs)
                continue
            } finally {
                activeCall = null
            }

            // Reached here only on 429 (IOException path uses `continue` above) — delay then retry.
            if (attempt >= maxAttempts) throw IOException("Rate limited (429). Aguarde e tente novamente.")
            delay(retryAfterMs ?: 60_000L)
        }
        throw IOException("Rate limited (429). Aguarde e tente novamente.")
    }

    private fun isNoSpaceError(e: IOException): Boolean {
        var t: Throwable? = e
        while (t != null) {
            val msg = t.message ?: ""
            if (msg.contains("ENOSPC", ignoreCase = true) ||
                msg.contains("No space left", ignoreCase = true)
            ) {
                return true
            }
            t = t.cause
        }
        return false
    }

    private fun syncToDcFolderIfNeeded(
        systemDir: File,
        sourceFile: File,
        depFileName: String,
    ) {
        val dcDir = File(systemDir, "dc")
        dcDir.mkdirs()
        val dcFile = File(dcDir, depFileName)
        if (!dcFile.exists() || dcFile.length() != sourceFile.length()) {
            runCatching { sourceFile.copyTo(dcFile, overwrite = true) }
        }
    }

    /** Minimal in-memory cookie jar that stores cookies keyed by "domain|name". */
    private class ArchiveCookieJar : CookieJar {
        private val lock = Any()
        private val store = LinkedHashMap<String, Cookie>()

        override fun saveFromResponse(
            url: HttpUrl,
            cookies: List<Cookie>,
        ) {
            synchronized(lock) {
                cookies.forEach { store["${it.domain}|${it.name}"] = it }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            synchronized(lock) {
                return store.values.filter { it.matches(url) }
            }
        }
    }
}
