/*
 * LocalGameLibraryProvider.kt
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

package com.swordfish.lemuroid.lib.storage.local

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.leanback.preference.LeanbackPreferenceFragment
import com.swordfish.lemuroid.common.kotlin.extractEntryToFile
import com.swordfish.lemuroid.common.kotlin.isZipped
import com.swordfish.lemuroid.lib.R
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.db.entity.DataFile
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.BaseStorageFile
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.RomFiles
import com.swordfish.lemuroid.lib.storage.StorageFile
import java.io.IOException
import com.swordfish.lemuroid.lib.storage.StorageProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

class LocalStorageProvider(
    private val context: Context,
    private val directoriesManager: DirectoriesManager,
) : StorageProvider {
    override val id: String = "local"

    override val name: String = context.getString(R.string.local_storage)

    override val uriSchemes = listOf("file")

    override val prefsFragmentClass: Class<LeanbackPreferenceFragment>? = null

    override val enabledByDefault = true

    override fun listBaseStorageFiles(): Flow<List<BaseStorageFile>> =
        walkDirectory(getExternalFolder() ?: directoriesManager.getInternalRomsDirectory())

    override fun getStorageFile(baseStorageFile: BaseStorageFile): StorageFile? {
        return DocumentFileParser.parseDocumentFile(context, baseStorageFile)
    }

    private fun getExternalFolder(): File? {
        val prefString = context.getString(R.string.pref_key_legacy_external_folder)
        val preferenceManager = SharedPreferencesHelper.getLegacySharedPreferences(context)
        return preferenceManager.getString(prefString, null)?.let { File(it) }
    }

    private fun walkDirectory(rootDirectory: File): Flow<List<BaseStorageFile>> =
        flow {
            val directories = mutableListOf(rootDirectory)

            while (directories.isNotEmpty()) {
                val directory = directories.removeAt(0)
                val groups =
                    directory.listFiles()
                        ?.filterNot { it.name.startsWith(".") }
                        ?.groupBy { it.isDirectory } ?: mapOf()

                val newDirectories = groups[true] ?: listOf()
                val newFiles = groups[false] ?: listOf()

                directories.addAll(newDirectories)
                emit((newFiles.map { BaseStorageFile(it.name, it.length(), it.toUri(), it.path) }))
            }
        }

    // There is no need to handle anything. Data file have to be in the same directory for detection we expect them
    // to still be there.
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

        GameCacheUtils.getRawRomNamedAsZip(LOCAL_STORAGE_CACHE_SUBFOLDER, context, game, originalFile)
            ?.let { return it }

        // Multi-disk floppy sets (e.g. Amiga games with several .adf in one zip):
        // extract every disk and build an .m3u so the core exposes disk swapping
        // instead of loading only the first disk. No-op for single-disk / non-floppy
        // zips, which fall through to the regular single-entry extraction below.
        GameCacheUtils.extractMultiFloppyM3u(LOCAL_STORAGE_CACHE_SUBFOLDER, context, game, originalFile)
            ?.let { return it }

        val entryName = resolveZipEntryName(originalFile, game) ?: return originalFile
        val cacheFile = GameCacheUtils.getCacheFileForGame(
            LOCAL_STORAGE_CACHE_SUBFOLDER, context, game, fileName = File(entryName).name,
        )
        if (cacheFile.exists() && cacheFile.length() > 0L) {
            return cacheFile
        }

        ZipInputStream(originalFile.inputStream()).use { stream ->
            stream.extractEntryToFile(entryName, cacheFile)
        }
        return cacheFile
    }

    /**
     * Decides which entry inside a zip [originalFile] should be extracted before
     * handing the ROM to the core. Returns null when no extraction is needed
     * (arcade-style zips that the core loads natively).
     *
     * Cases:
     *  - The storage scanner already resolved the inner entry name into
     *    [Game.fileName] (e.g. "Game.min" from a "Game.zip"): extract that entry.
    *  - The game came from the manifest with [Game.fileName] still ending in .zip:
    *    find the first inner entry whose extension matches the system's ROM
    *    extensions. This covers systems whose dumps use generic .bin/.rom names.
     *  - Arcade cores (FBNeo, MAME) declare "zip" as supported: return null so the
     *    raw zip is passed through.
     */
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
        const val LOCAL_STORAGE_CACHE_SUBFOLDER = "local-storage-games"
    }
}
