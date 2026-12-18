package com.swordfish.lemuroid.app.shared.game

import com.swordfish.lemuroid.lib.core.CoreDownloader
import com.swordfish.lemuroid.lib.library.CoreID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreDownloaderUrlTest {
    @Test
    fun mamearcadeUrlUsesGithubRawEndpointThatResolvesGitLfs() {
        val armv7Url = CoreDownloader.buildCoreDownloadUrl(CoreID.MAMEARCADE, "armeabi-v7a", "1.24.0")
        val arm64Url = CoreDownloader.buildCoreDownloadUrl(CoreID.MAMEARCADE, "arm64-v8a", "1.24.0")

        assertEquals(
            "https://github.com/luistiagos/libretrocores/raw/1.24.0/" +
                "lemuroid_core_mamearcade/src/main/jniLibs/armeabi-v7a/libmamearcade_libretro_android.so",
            armv7Url,
        )
        assertEquals(
            "https://github.com/luistiagos/libretrocores/raw/1.24.0/" +
                "lemuroid_core_mamearcade/src/main/jniLibs/arm64-v8a/libmamearcade_libretro_android.so",
            arm64Url,
        )
        assertFalse(
            "raw.githubusercontent.com devolve o ponteiro LFS de 134 bytes em vez do binario",
            armv7Url.startsWith("https://raw.githubusercontent.com/"),
        )
    }

    @Test
    fun standardCoreUsesSameRawRedirectBase() {
        val snesUrl = CoreDownloader.buildCoreDownloadUrl(CoreID.SNES9X, "armeabi-v7a")
        val rawBase = "https://github.com/luistiagos/libretrocores/raw/${CoreDownloader.CORES_VERSION}/"
        assertTrue(snesUrl.startsWith(rawBase))
        assertTrue(snesUrl.endsWith("/lemuroid_core_snes9x/src/main/jniLibs/armeabi-v7a/libsnes9x_libretro_android.so"))
    }
}
