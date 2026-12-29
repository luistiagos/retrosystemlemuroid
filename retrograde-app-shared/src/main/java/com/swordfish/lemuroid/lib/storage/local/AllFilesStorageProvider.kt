package com.swordfish.lemuroid.lib.storage.local

import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.core.net.toUri
import androidx.leanback.preference.LeanbackPreferenceFragment
import com.swordfish.lemuroid.common.kotlin.extractEntryToFile
import com.swordfish.lemuroid.common.kotlin.isZipped
import com.swordfish.lemuroid.lib.R
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.db.entity.DataFile
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.storage.BaseStorageFile
import com.swordfish.lemuroid.lib.storage.RomFiles
import com.swordfish.lemuroid.lib.storage.StorageFile
import com.swordfish.lemuroid.lib.storage.StorageProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream

class AllFilesStorageProvider(
    private val context: Context
) : StorageProvider {
    override val id: String = "all_files"

    override val name: String = context.getString(R.string.all_files_storage)

    override val uriSchemes = listOf("file")

    override val prefsFragmentClass: Class<LeanbackPreferenceFragment>? = null

    override val enabledByDefault = false

    override fun listBaseStorageFiles(): Flow<List<BaseStorageFile>> = flow {
        val supportedExtensions = GameSystem.getSupportedExtensions().map { it.removePrefix(".") }

        // Build scan roots:
        // 1. Primary external storage root (requires MANAGE_EXTERNAL_STORAGE on API 30+ for
        //    folders outside the app-specific dir, but the user explicitly enabled this provider).
        // 2. App-specific "roms" dirs on ALL external volumes — always readable without any
        //    extra permission. This ensures files on SD cards / USB drives selected by
        //    SmartStoragePicker are discovered even without MANAGE_EXTERNAL_STORAGE.
        val primary = Environment.getExternalStorageDirectory()
        val extraRoots = context.getExternalFilesDirs("roms")
            .filterNotNull()
            .filter { it.exists() && it.canRead() }
            .filter { !it.absolutePath.startsWith(primary.absolutePath) }

        val scanRoots = listOf(primary) + extraRoots
        Timber.d("AllFilesStorageProvider: scan roots = ${scanRoots.map { it.absolutePath }}")

        // Pair<File, depth>. Depth starts at 0 for root entries.
        val directories = ArrayDeque<Pair<File, Int>>().apply {
            scanRoots.forEach { addLast(it to 0) }
        }

        while (directories.isNotEmpty()) {
            val (directory, depth) = directories.removeFirst()

            // Skip problematic or slow system folders that don't usually contain ROMs
            if (directory.name.startsWith(".") || directory.name == "Android") continue

            // Cap scan depth to avoid traversing very deep trees (e.g. USB drives with many folders)
            if (depth >= MAX_SCAN_DEPTH) continue

            val groups = directory.listFiles()
                ?.filterNot { it.name.startsWith(".") }
                ?.groupBy { it.isDirectory } ?: mapOf()

            val newDirectories = groups[true] ?: listOf()
            val newFiles = groups[false] ?: listOf()

            newDirectories.forEach { directories.addLast(it to depth + 1) }
            
            val validRoms = newFiles.filter { it.extension.lowercase() in supportedExtensions }
            
            if (validRoms.isNotEmpty()) {
                Timber.d("AllFilesStorageProvider: Found ${validRoms.size} files in ${directory.absolutePath}")
                emit(validRoms.map { BaseStorageFile(it.name, it.length(), it.toUri(), it.path) })
            }
        }
    }

    override fun getStorageFile(baseStorageFile: BaseStorageFile): StorageFile? {
        return DocumentFileParser.parseDocumentFile(context, baseStorageFile)
    }

    private fun getDataFile(dataFile: DataFile): File {
        val dataFilePath = Uri.parse(dataFile.fileUri).path
            ?: throw IOException("Cannot resolve path for data file: ${dataFile.fileUri}")
        return File(dataFilePath)
    }

    private fun getGameRom(game: Game): File {
        val gamePath = Uri.parse(game.fileUri).path
            ?: throw IOException("Cannot resolve path for game: ${game.fileUri}")
        val originalFile = File(gamePath)
        if (!originalFile.isZipped()) {
            return originalFile
        }

        GameCacheUtils.getRawRomNamedAsZip(ALL_FILES_STORAGE_CACHE_SUBFOLDER, context, game, originalFile)
            ?.let { return it }

        val entryName = resolveZipEntryName(originalFile, game) ?: return originalFile
        val cacheFile = GameCacheUtils.getCacheFileForGame(
            ALL_FILES_STORAGE_CACHE_SUBFOLDER, context, game, fileName = File(entryName).name,
        )
        if (cacheFile.exists() && cacheFile.length() > 0L) {
            return cacheFile
        }

        ZipInputStream(originalFile.inputStream()).use { stream ->
            stream.extractEntryToFile(entryName, cacheFile)
        }
        return cacheFile
    }

    private fun resolveZipEntryName(originalFile: File, game: Game): String? {
        if (originalFile.name != game.fileName) return game.fileName
        val system = GameSystem.findByIdOrNull(game.systemId) ?: return null
        val innerExts = GameCacheUtils.getInnerRomExtensions(system)
        if (innerExts.isEmpty()) return null
        return GameCacheUtils.findInnerRomEntry(originalFile, innerExts)
    }

    override fun getGameRomFiles(
        game: Game,
        dataFiles: List<DataFile>,
        allowVirtualFiles: Boolean,
    ): RomFiles {
        return RomFiles.Standard(listOf(getGameRom(game)) + dataFiles.map { getDataFile(it) })
    }

    override fun getInputStream(uri: Uri): InputStream {
        val path = uri.path ?: throw IOException("Cannot resolve path for URI: $uri")
        return File(path).inputStream()
    }

    companion object {
        const val ALL_FILES_STORAGE_CACHE_SUBFOLDER = "all-files-storage-games"
        /** Maximum directory depth to scan. Prevents runaway traversal on large storage devices. */
        private const val MAX_SCAN_DEPTH = 8
    }
}
