package com.swordfish.lemuroid.lib.storage

import java.io.File

/**
 * Pure decision behind [SmartStoragePicker] — no Android types, so it is unit-testable.
 *
 * The ROMs directory must be stable across processes: every catalog row stores an absolute
 * `fileUri` under it, so a different answer on the next launch re-points nothing and silently
 * splits the library between volumes. See the bug doc
 * 2026-10-02-smartstoragepicker-pasta-roms-alterna-entre-volumes.md (docs/bugs).
 */
object RomsDirChoice {
    const val ROMS_DIR_NAME = "roms"

    /**
     * Path fragment shared by the app-managed ROMs dir of EVERY volume
     * (`<volume>/Android/data/<pkg>/files/roms/...`). Matches both paths and `file://` URIs,
     * so rows on a volume other than the current one are still recognised as catalog rows.
     */
    fun managedRomsMarker(packageName: String): String = "/Android/data/$packageName/files/$ROMS_DIR_NAME/"

    /** The managed ROMs root containing [pathOrUri] (no trailing slash), or null if outside any. */
    fun managedRomsRoot(
        pathOrUri: String,
        marker: String,
    ): String? {
        val at = pathOrUri.indexOf(marker)
        if (at < 0) return null
        return pathOrUri.substring(0, at + marker.length - 1)
    }

    /**
     * Extracts the volume mount root from an app-specific files directory
     * (e.g. `/storage/9230-344C/Android/data/pkg/files` -> `/storage/9230-344C`).
     */
    fun volumeRoot(appFilesDir: File): String {
        val normalized = appFilesDir.path.replace('\\', '/').trimEnd('/')
        val idx = normalized.indexOf("/Android/data/")
        return if (idx > 0) normalized.substring(0, idx) else normalized
    }

    /**
     * Human-readable volume/directory label for error messages (e.g. `/storage/emulated/0`
     * or `/storage/9230-344C` for managed ROM paths, else the file's parent directory).
     */
    fun displayVolumeLabel(file: File): String {
        val normalized = file.path.replace('\\', '/')
        val idx = normalized.indexOf("/Android/data/")
        if (idx > 0) return normalized.substring(0, idx)
        return file.parentFile?.path ?: file.path
    }

    /**
     * Finds the writable app-specific volume in [volumes] that owns [selectedPath]
     * (e.g. `/storage/9230-344C` or `/storage/9230-344C/ROMs` matches
     * `/storage/9230-344C/Android/data/<pkg>/files`).
     */
    fun matchVolumeForPath(
        selectedPath: String,
        volumes: List<File>,
    ): File? {
        val normalized = selectedPath.replace('\\', '/').trimEnd('/')
        if (normalized.isEmpty()) return null
        return volumes
            .map { vol -> vol to volumeRoot(vol) }
            .filter { (_, root) -> normalized == root || normalized.startsWith("$root/") }
            .maxByOrNull { (_, root) -> root.length }
            ?.first
    }

    /**
     * Finds the writable app-specific volume in [volumes] matching a SAF tree document ID
     * (`"primary:..."` -> primary volume; `"9230-344C:..."` -> `/storage/9230-344C/...`).
     */
    fun matchVolumeForSafTreeId(
        treeDocumentId: String,
        volumes: List<File>,
    ): File? {
        val colon = treeDocumentId.indexOf(':')
        val volumeId = (if (colon >= 0) treeDocumentId.substring(0, colon) else treeDocumentId).trim()
        if (volumeId.isEmpty()) return null
        if (volumeId.equals("primary", ignoreCase = true)) return volumes.firstOrNull()
        val exact = volumes.firstOrNull { volumeRoot(it).endsWith("/$volumeId") }
        if (exact != null) return exact
        return volumes.firstOrNull { volumeRoot(it).endsWith("/$volumeId", ignoreCase = true) }
    }

    /**
     * Decides where a catalog download should be written.
     *
     * If [initialDestFile] lives under a managed ROMs root of ANOTHER volume than [activeRomsDir]
     * and has no downloaded file on disk yet (placeholder), redirects the download to
     * `<activeRomsDir>/<systemId>/<fileName>` so downloads immediately use a newly-mounted or
     * user-selected volume even before the background catalog realign finishes.
     *
     * Unmanaged ROMs (outside any `.../Android/data/<pkg>/files/roms/` root) and files already
     * present on disk are never redirected.
     */
    fun resolveManagedDownloadTarget(
        initialDestFile: File,
        activeRomsDir: File,
        systemId: String,
        fileName: String,
        managedMarker: String,
        initialFileHasContent: Boolean,
    ): File {
        if (initialFileHasContent) return initialDestFile
        val initialPath = initialDestFile.path.replace('\\', '/')
        val initialRoot = managedRomsRoot(initialPath, managedMarker) ?: return initialDestFile
        val activeRoot = activeRomsDir.path.replace('\\', '/').trimEnd('/')
        if (initialRoot == activeRoot) return initialDestFile
        return File(File(activeRomsDir, systemId), fileName)
    }

    /**
     * @param dir the ROMs directory to use for this process.
     * @param persist true when [dir] is a new decision that must be saved; false when it is the
     *        saved one or a fallback valid only for this process.
     */
    data class Result(
        val dir: File,
        val persist: Boolean,
    )

    /**
     * @param stored the ROMs directory saved by a previous decision, or null if none.
     * @param volumes writable app-specific external files dirs, primary first.
     * @param userSelectedSaf the user picked a custom folder via SAF.
     * @param freeBytes free space of a volume.
     * @param fallback directory to use when no volume is available at all.
     * @param userPinned true when the user explicitly chose the volume in the folder picker.
     */
    fun choose(
        stored: File?,
        volumes: List<File>,
        userSelectedSaf: Boolean,
        freeBytes: (File) -> Long,
        fallback: File,
        userPinned: Boolean = false,
    ): Result {
        val primary = volumes.firstOrNull()
        val removables = if (volumes.size > 1) volumes.drop(1) else emptyList()

        if (stored != null) {
            if (stored.parentFile in volumes) {
                // One-way promotion: if the app auto-saved internal storage (e.g. first launch
                // before the user plugged in an SD/USB drive) and a larger removable volume is
                // now mounted, promote ONCE to the removable volume. Once on a removable volume,
                // it stays locked there and never flaps back to primary.
                if (!userPinned && primary != null && stored.parentFile == primary && removables.isNotEmpty()) {
                    val bestRemovable = removables.maxByOrNull(freeBytes)
                    if (bestRemovable != null && freeBytes(bestRemovable) > freeBytes(primary)) {
                        return Result(File(bestRemovable, ROMS_DIR_NAME), persist = true)
                    }
                }
                // Saved volume still mounted and writable → keep it, whatever the free space says.
                return Result(stored, persist = false)
            }
            // Saved volume missing (pendrive unplugged, swapped for another drive, or not mounted
            // yet at boot). Prefer another mounted removable volume with more free space than
            // primary when present; otherwise fall back to primary. Valid for this process only:
            // the saved choice wins again once the original volume comes back.
            val bestRemovable = removables.maxByOrNull(freeBytes)
            val fallbackVol =
                if (bestRemovable != null && (primary == null || freeBytes(bestRemovable) > freeBytes(primary))) {
                    bestRemovable
                } else {
                    primary
                }
            return Result(fallbackVol?.let { File(it, ROMS_DIR_NAME) } ?: fallback, persist = false)
        }

        if (primary == null) return Result(fallback, persist = false)

        // Upgrade from a version that re-chose on every launch: a volume that already has a
        // `roms` dir is where the library lives. Several of them means it already alternated —
        // pick among those, the downloads stay readable either way.
        val withLibrary = volumes.filter { File(it, ROMS_DIR_NAME).isDirectory }
        val candidates =
            when {
                withLibrary.size == 1 -> return Result(File(withLibrary[0], ROMS_DIR_NAME), persist = true)
                withLibrary.size > 1 -> withLibrary
                userSelectedSaf -> listOf(primary)
                else -> volumes
            }

        val best = candidates.maxByOrNull(freeBytes) ?: primary
        return Result(File(best, ROMS_DIR_NAME), persist = true)
    }
}
