package com.swordfish.lemuroid.lib.storage.local

import android.content.Context
import com.swordfish.lemuroid.common.kotlin.extractEntryToFile
import com.swordfish.lemuroid.common.kotlin.isZipped
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.DataFile
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.storage.RomFiles
import com.swordfish.lemuroid.lib.storage.floppy.IpfToStxConverter
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.zip.ZipException
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

object GameCacheUtils {
    /**
     * Extensions that indicate a disc image entry inside a zip archive.
     * Presence of any of these in the zip's central directory means the zip
     * is a multi-file disc set (CUE+BIN, GDI+BIN) that needs full extraction,
     * rather than an arcade ROM zip that should be passed directly to the core.
     */
    val DISC_IMAGE_EXTENSIONS = setOf("cue", "gdi", "iso", "chd")

    /**
     * Floppy-disk image extensions. A zip holding two or more of these is a
     * multi-disk set (e.g. an Amiga game spread across several .adf files) that
     * must be turned into an .m3u so the core exposes in-game disk swapping
     * instead of loading only the first disk.
     */
    val FLOPPY_DISK_EXTENSIONS = setOf("adf", "adz", "dms", "ipf", "fdi")

    private val ZIP_ENTRY_SIGNATURE = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
    private val EMPTY_ZIP_SIGNATURE = byteArrayOf(0x50, 0x4B, 0x05, 0x06)
    private const val ZIP_END_RECORD_SIZE = 22
    private const val ZIP_MAX_COMMENT_SIZE = 65_535

    /** Cache of every ROM addressed by a `file` URI, whichever provider answers. */
    const val LOCAL_ROMS_CACHE_SUBFOLDER = "local-storage-games"

    /** Cache [AllFilesStorageProvider] used to keep for itself. Only read now: see [findLegacyCacheFile]. */
    const val LEGACY_ALL_FILES_CACHE_SUBFOLDER = "all-files-storage-games"

    /**
     * The file to hand to the core for a game stored as [originalFile] on local storage.
     *
     * [LocalStorageProvider] and [AllFilesStorageProvider] both answer for the `file` scheme and
     * which one wins is not fixed (Dagger builds the set as a HashSet), so both must come here:
     * docs/bugs, 2026-12-29-amiga-varios-disquetes-provedor-de-arquivo-nao-e-fixo.
     */
    fun resolveLocalRom(
        context: Context,
        game: Game,
        originalFile: File,
    ): File {
        if (!originalFile.isZipped()) return originalFile

        getRawRomNamedAsZip(LOCAL_ROMS_CACHE_SUBFOLDER, context, game, originalFile)?.let { return it }

        val system = GameSystem.findByIdOrNull(game.systemId)
        return try {
            extractLocalRom(context, game, system, originalFile) ?: originalFile
        } catch (e: ZipException) {
            // Android refuses the whole archive when an entry uses an old method such as implode.
            // A core that reads zips by itself may still open it, as long as the file is whole.
            val coreReadsZip = system != null && "zip" in system.supportedExtensions
            if (!coreReadsZip || !hasCompleteZipIndex(originalFile)) throw e
            Timber.w(e, "Archive unreadable by ZipFile, handing it to the core: ${originalFile.name}")
            originalFile
        }
    }

    /** Extracts what the core needs from a real zip, or returns null when the core takes the zip itself. */
    private fun extractLocalRom(
        context: Context,
        game: Game,
        system: GameSystem?,
        originalFile: File,
    ): File? {
        if (system != null && "m3u" in system.supportedExtensions) {
            extractMultiFloppyM3u(LOCAL_ROMS_CACHE_SUBFOLDER, context, game, originalFile)?.let { return it }
        }

        // The storage scanner may have already resolved the inner entry into Game.fileName. Catalog
        // games keep the zip name: take the first entry the system can run (none for arcade).
        val entryName =
            when {
                originalFile.name != game.fileName -> game.fileName
                system == null -> null
                else -> findInnerRomEntry(originalFile, getInnerRomExtensions(system))
            } ?: return null

        val cacheFile = getCacheFileForGame(LOCAL_ROMS_CACHE_SUBFOLDER, context, game, File(entryName).name)
        if (cacheFile.length() > 0L) return cacheFile
        findLegacyCacheFile(context, game, cacheFile.name)?.let { return it }

        ZipInputStream(originalFile.inputStream()).use { it.extractEntryToFile(entryName, cacheFile) }
        return cacheFile
    }

    /**
     * The file called [name] that an older version left in the [AllFilesStorageProvider] cache, if any.
     *
     * It must be used where it is. Extracting it again would lose data, because Amiga games may save
     * on the floppy image itself. Moving it would break older save states: PUAE records the floppy
     * path in them and, when it is gone, may resume the game with an empty drive.
     */
    private fun findLegacyCacheFile(
        context: Context,
        game: Game,
        name: String,
        expectedSize: Long? = null,
    ): File? {
        val legacyDir = File(context.cacheDir, buildPath(LEGACY_ALL_FILES_CACHE_SUBFOLDER, game.systemId))
        return File(legacyDir, name).takeIf {
            it.length() > 0L && (expectedSize == null || it.length() == expectedSize)
        }
    }

    /**
     * If [zipFile] contains two or more floppy-disk images, extracts all of them
     * into a per-game cache directory, writes a sibling `.m3u` playlist (sorted by
     * name so "Disk 1" boots first) and returns that `.m3u`. The core (PUAE) reads
     * the `.m3u`, resolves the disks relative to it, and registers every disk with
     * its disk-control interface — which is what makes Lemuroid's "Change Disk"
     * option appear. Returns null when [zipFile] is not a multi-floppy set, so the
     * caller falls back to its normal single-entry handling.
     */
    fun extractMultiFloppyM3u(
        folderName: String,
        context: Context,
        game: Game,
        zipFile: File,
    ): File? {
        val floppyEntryNames =
            ZipFile(zipFile).use { zf ->
                zf.entries().asSequence()
                    .filter {
                        !it.isDirectory &&
                            it.name.substringAfterLast('.', "").lowercase() in FLOPPY_DISK_EXTENSIONS
                    }
                    .map { it.name }
                    .toList()
            }
        if (floppyEntryNames.size < 2) return null

        val baseName = zipFile.nameWithoutExtension
        val outDir = File(getCacheDirForGame(folderName, game, context), baseName)
        outDir.mkdirs()

        val extractedDisks =
            ZipFile(zipFile).use { zf ->
                floppyEntryNames.map { entryName ->
                    // Flatten any internal directory structure.
                    val dest = File(outDir, File(entryName).name)
                    if (dest.length() > 0L) return@map dest

                    val entry = zf.getEntry(entryName)
                    findLegacyCacheFile(context, game, dest.name, entry.size)?.let { return@map it }

                    zf.getInputStream(entry).use { input ->
                        dest.outputStream().use { input.copyTo(it) }
                    }
                    dest
                }
            }

        val disks = extractedDisks.distinctBy { it.name }.sortedBy { it.name.lowercase() }
        if (disks.size < 2) return null

        // Rewritten whenever a disk changes place, e.g. after the cache cleaner deletes the old one.
        val playlist =
            disks.joinToString(separator = "\n", postfix = "\n") {
                if (it.parentFile == outDir) it.name else it.absolutePath
            }
        val m3u = File(outDir, "$baseName.m3u")
        if (!m3u.exists() || m3u.readText() != playlist) {
            m3u.writeText(playlist)
        }
        return m3u
    }

    /**
     * Priority order for selecting the main playable file inside an extracted
     * multi-disc directory.  .cue and .gdi are the preferred entry points;
     * .iso and .chd are single-file formats that work without a companion sheet.
     */
    private val MAIN_FILE_PRIORITY = listOf("cue", "gdi", "iso", "chd")

    /**
     * Returns the main playable disc-image file inside [dir] (e.g. the .cue
     * sheet), chosen by [MAIN_FILE_PRIORITY], or null if none is found.
     */
    fun findMainDiscFile(dir: File): File? {
        if (!dir.isDirectory) return null
        val files = dir.listFiles() ?: return null
        for (ext in MAIN_FILE_PRIORITY) {
            val found = files.firstOrNull { it.extension.lowercase() == ext }
            if (found != null) return found
        }
        return null
    }

    /**
     * Finds the first non-directory entry inside [zipFile] whose extension is
     * declared in the system's [GameSystem.supportedExtensions]. Returns the
     * entry name (path inside the zip), or null if no matching entry exists.
     *
     * Used to extract single-ROM zips for cores that cannot read zip archives
     * directly (e.g. PokéMini, Vectrex, C64). The matching entry is later passed
     * to [com.swordfish.lemuroid.common.kotlin.extractEntryToFile] for extraction.
     */
    fun findInnerRomEntry(
        zipFile: File,
        supportedExtensions: Collection<String>,
    ): String? {
        if (supportedExtensions.isEmpty()) return null
        val exts = supportedExtensions.map { it.lowercase() }.toSet()
        return ZipFile(zipFile).use { zf ->
            zf.entries().asSequence()
                .firstOrNull { entry ->
                    !entry.isDirectory && entry.name.substringAfterLast('.', "").lowercase() in exts
                }
                ?.name
        }
    }

    fun getInnerRomExtensions(system: GameSystem): List<String> {
        return (system.uniqueExtensions + system.supportedExtensions)
            .map { it.lowercase() }
            .filterNot { it == "zip" }
            .distinct()
    }

    /** Whether [file] starts like a zip: a local entry header, or the end record of an empty zip. */
    fun hasZipSignature(file: File): Boolean {
        val header = ByteArray(ZIP_ENTRY_SIGNATURE.size)
        file.inputStream().use { input ->
            var read = 0
            while (read < header.size) {
                val count = input.read(header, read, header.size - read)
                if (count < 0) return false
                read += count
            }
        }
        return header.contentEquals(ZIP_ENTRY_SIGNATURE) || header.contentEquals(EMPTY_ZIP_SIGNATURE)
    }

    /**
     * Whether [file] ends with a zip index that points to its entries, i.e. it was fully downloaded.
     * Tells a whole archive that `ZipFile` cannot read (old compression methods) from a broken one.
     */
    fun hasCompleteZipIndex(file: File): Boolean {
        if (file.length() < ZIP_END_RECORD_SIZE) return false
        return RandomAccessFile(file, "r").use { input ->
            val tail = ByteArray(minOf(file.length(), (ZIP_END_RECORD_SIZE + ZIP_MAX_COMMENT_SIZE).toLong()).toInt())
            val tailStart = file.length() - tail.size
            input.seek(tailStart)
            input.readFully(tail)

            val end =
                (tail.size - ZIP_END_RECORD_SIZE downTo 0).firstOrNull { position ->
                    EMPTY_ZIP_SIGNATURE.indices.all { tail[position + it] == EMPTY_ZIP_SIGNATURE[it] }
                } ?: return@use false

            fun littleEndian(
                offset: Int,
                size: Int,
            ) = (0 until size).fold(0L) { sum, i -> sum or ((tail[end + offset + i].toLong() and 0xFF) shl (8 * i)) }

            val entries = littleEndian(offset = 10, size = 2)
            val indexSize = littleEndian(offset = 12, size = 4)
            val indexStart = littleEndian(offset = 16, size = 4)
            entries > 0 && indexStart + indexSize == tailStart + end
        }
    }

    /**
     * Some catalog entries are named `.zip` but their link delivers the bare ROM (the 24 Neo Geo
     * Pocket ones: docs/bugs, 2026-12-28-neo-geo-pocket-24-jogos-baixam-e-nao-abrem-arquivo-cru-com-nome-zip).
     * When [originalFile] is one of those, returns a cached copy carrying the system's own extension,
     * ready for the core.
     *
     * Returns null when the caller must go on with its zip handling: real zips, empty files, systems
     * without an extension of their own (arcade) and DOS, whose core mounts the archive itself.
     */
    fun getRawRomNamedAsZip(
        folderName: String,
        context: Context,
        game: Game,
        originalFile: File,
    ): File? {
        val system = GameSystem.findByIdOrNull(game.systemId) ?: return null
        if (system.id == SystemID.DOS) return null
        val romExtension = system.uniqueExtensions.firstOrNull() ?: return null
        if (originalFile.length() == 0L || hasZipSignature(originalFile)) return null

        val romName = "${originalFile.nameWithoutExtension}.$romExtension"
        val cacheFile = getCacheFileForGame(folderName, context, game, romName)
        val isUpToDate =
            cacheFile.length() == originalFile.length() &&
                cacheFile.lastModified() >= originalFile.lastModified()
        return if (isUpToDate) cacheFile else originalFile.copyTo(cacheFile, overwrite = true)
    }

    /**
     * The packaged Atari ST core (Hatari) does not read IPF floppies and says nothing about it: the
     * player ends up on an empty ST desktop. Replaces each one in [romFiles] with an STX copy, which
     * the core reads: docs/bugs, 2026-12-29-atari-st-ipf-nao-abre-nucleo-sem-suporte.
     */
    fun replaceUnsupportedFloppies(
        context: Context,
        game: Game,
        romFiles: RomFiles,
    ): RomFiles {
        if (game.systemId != SystemID.ATARI_ST.dbname || romFiles !is RomFiles.Standard) return romFiles
        return RomFiles.Standard(
            romFiles.files.map { file ->
                if (file.extension.equals("ipf", ignoreCase = true)) getStxCopy(context, game, file) else file
            },
        )
    }

    private fun getStxCopy(
        context: Context,
        game: Game,
        ipfFile: File,
    ): File {
        val stxFile = getCacheFileForGame(LOCAL_ROMS_CACHE_SUBFOLDER, context, game, "${ipfFile.name}.stx")
        if (stxFile.length() > 0L && stxFile.lastModified() >= ipfFile.lastModified()) return stxFile

        // Written aside and then renamed, so that an interrupted conversion is never taken for a whole one.
        val partialFile = File(stxFile.path + ".part")
        partialFile.writeBytes(IpfToStxConverter.convert(ipfFile.readBytes()))
        stxFile.delete()
        if (!partialFile.renameTo(stxFile)) throw IOException("Cannot write ${stxFile.name}")
        return stxFile
    }

    fun getDataFileForGame(
        folderName: String,
        context: Context,
        game: Game,
        dataFile: DataFile,
    ): File {
        val gamesCacheDir = getCacheDirForGame(folderName, game, context)
        return File(gamesCacheDir, dataFile.fileName)
    }

    fun getCacheFileForGame(
        folderName: String,
        context: Context,
        game: Game,
        fileName: String = game.fileName,
    ): File {
        val gamesCacheDir = getCacheDirForGame(folderName, game, context)
        return File(gamesCacheDir, fileName)
    }

    private fun getCacheDirForGame(
        folderName: String,
        game: Game,
        context: Context,
    ): File {
        val gamesCachePath = buildPath(folderName, game.systemId)
        val gamesCacheDir = File(context.cacheDir, gamesCachePath)
        gamesCacheDir.mkdirs()
        return gamesCacheDir
    }

    private fun buildPath(vararg chunks: String): String {
        return chunks.joinToString(separator = File.separator)
    }
}
