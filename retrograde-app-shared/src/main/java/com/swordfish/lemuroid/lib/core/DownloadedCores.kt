package com.swordfish.lemuroid.lib.core

import java.io.File

/** Layout of the downloaded cores: `<filesDir>/cores/<cores version>/<library>`. */
object DownloadedCores {
    /** True when [file] is under [coresDir] but in the folder of a version other than [version]. */
    fun isFromAnotherVersion(
        file: File,
        coresDir: File,
        version: String,
    ): Boolean = file.startsWith(coresDir) && !file.startsWith(File(coresDir, version))

    /** Frees the space taken by cores of previous versions, which [isFromAnotherVersion] no longer lets load. */
    fun deleteOtherVersions(
        coresDir: File,
        version: String,
    ) {
        coresDir.listFiles()
            ?.filter { it.name != version }
            ?.forEach { it.deleteRecursively() }
    }

    /**
     * True when the APK was installed with its own cores. The ones it lacks were left out to fit in the storage of a
     * TV, so they are only downloaded when a game asks for them, never in bulk.
     */
    fun isShippedWithApk(nativeLibraryDir: File): Boolean =
        nativeLibraryDir.list()?.any { it.endsWith("_libretro_android.so") } == true
}
