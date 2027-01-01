/*
 * ApkFootprintVerifier.kt
 *
 * Build-time guard for the storage the 32-bit APK needs to install.
 *
 * TVs and TV boxes with 8 GB of flash answer "App not installed" when the APK does not fit, and nothing in the
 * build, the tests or a phone shows it. It came back three times (2026-07, 2026-11, 2026-12) because cores kept
 * being added. See docs/bugs/<state>/2026-11-17-apk-nao-instala-fire-stick-e-tv-tcl/.
 *
 * Installing a downloaded APK needs, besides the reserve Android keeps (5% of the partition, at most 500 MiB):
 *   - the APK four times: the download, the installer's staging copy (deleted only after the result), the session
 *     copy, and one more that the final check asks for on top of them;
 *   - the native libraries twice: extracted in the session, and asked for again by that same check.
 * Read in the Android 12 sources and confirmed on an emulator with the installer screen (see the bug doc).
 */

package com.swordfish.lemuroid.builder

import java.io.File
import java.util.zip.ZipFile

object ApkFootprintVerifier {
    private const val TV_ABI = "armeabi-v7a"
    private const val APK_COPIES = 4
    private const val LIBRARY_COPIES = 2
    private const val BYTES_PER_MB = 1_000_000L

    /** 1.17.55 needed 795 MB; without its five largest cores it needs about 370 MB. */
    private const val MAX_FOOTPRINT_MB = 420L

    /** Fails when a [TV_ABI] APK in [apkDir] needs more than [MAX_FOOTPRINT_MB] to install. */
    fun verify(apkDir: File) {
        val footprints =
            apkDir.walkTopDown()
                .filter { it.extension == "apk" }
                .mapNotNull { apk -> footprintMb(apk)?.let { apk.name to it } }
                .toList()
        check(footprints.isNotEmpty()) { "ApkFootprintVerifier found no $TV_ABI APK in ${apkDir.path}" }

        val tooLarge = footprints.filter { it.second > MAX_FOOTPRINT_MB }
        check(tooLarge.isEmpty()) {
            "The $TV_ABI APK is too large for TVs with 8 GB of storage, which would answer \"App not installed\":\n" +
                tooLarge.joinToString("\n") { (name, mb) -> "  - $name needs $mb MB, limit $MAX_FOOTPRINT_MB MB" } +
                "\nLeave the largest cores out of this ABI (see coresSobDemanda32 in lemuroid-app/build.gradle.kts)."
        }
    }

    /** Null when [apk] has no native library for [TV_ABI]. */
    private fun footprintMb(apk: File): Long? =
        ZipFile(apk).use { zip ->
            val libraries = zip.entries().asSequence().filter { it.name.startsWith("lib/$TV_ABI/") }.toList()
            if (libraries.isEmpty()) return null
            (APK_COPIES * apk.length() + LIBRARY_COPIES * libraries.sumOf { it.size }) / BYTES_PER_MB
        }
}
