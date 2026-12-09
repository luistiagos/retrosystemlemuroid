package com.swordfish.lemuroid.lib.storage

import android.content.Context
import java.io.File

class DirectoriesManager(private val appContext: Context) {

    private val cachedInternalStates by lazy {
        File(appContext.filesDir, "states").apply { mkdirs() }
    }

    private val cachedCores by lazy {
        File(appContext.filesDir, "cores").apply { mkdirs() }
    }

    private val cachedSystem by lazy {
        File(appContext.filesDir, "system").apply { mkdirs() }
    }

    private val externalBase by lazy { appContext.getExternalFilesDir(null) }

    private val cachedStates by lazy {
        File(externalBase, "states").apply { mkdirs() }
    }

    private val cachedStatesPreview by lazy {
        File(externalBase, "state-previews").apply { mkdirs() }
    }

    private val cachedSaves by lazy {
        File(externalBase, "saves").apply { mkdirs() }
    }

    @Deprecated("Use the external states directory")
    fun getInternalStatesDirectory(): File = cachedInternalStates

    fun getCoresDirectory(): File = cachedCores

    fun getSystemDirectory(): File = cachedSystem

    fun getStatesDirectory(): File = cachedStates

    fun getStatesPreviewDirectory(): File = cachedStatesPreview

    fun getSavesDirectory(): File = cachedSaves

    /**
     * Returns the directory where ROMs should be stored/scanned.
     * Delegates to [SmartStoragePicker.getBestRomsDirectory] (which maintains its own volatile
     * cache), so live volume switches (USB/SD hot-plug or user folder selection) take effect
     * immediately without restarting the process.
     */
    fun getInternalRomsDirectory(): File = SmartStoragePicker.getBestRomsDirectory(appContext)

    /**
     * Fragment present in the path/URI of anything under the managed ROMs dir of ANY volume
     * — see [RomsDirChoice.managedRomsMarker]. Rows can live on a volume other than
     * [getInternalRomsDirectory] (downloads kept where they were when the volume changed).
     */
    fun getManagedRomsMarker(): String = RomsDirChoice.managedRomsMarker(appContext.packageName)
}
