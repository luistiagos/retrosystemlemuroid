package com.swordfish.lemuroid.app.shared.game

import com.swordfish.lemuroid.lib.core.DownloadedCores
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DownloadedCoresTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var coresDir: File

    @Before
    fun setUp() {
        coresDir = folder.newFolder("files", "cores")
    }

    @Test
    fun onlyCoresOfTheCurrentVersionCanBeLoaded() {
        assertTrue(isFromAnotherVersion(core("1.23.0")))
        assertFalse(isFromAnotherVersion(core("1.24.0")))
    }

    @Test
    fun versionThatSharesThePrefixIsAnotherVersion() {
        assertTrue(isFromAnotherVersion(core("1.24.0-beta")))
    }

    @Test
    fun coreOutsideTheDownloadFolderIsKept() {
        val file = File(folder.newFolder("lib", "arm"), LIBRARY).apply { writeText("core") }
        assertFalse(isFromAnotherVersion(file))
    }

    @Test
    fun deletingOtherVersionsKeepsTheCurrentOne() {
        core("1.22.0")
        core("1.23.0")
        val current = core("1.24.0")

        DownloadedCores.deleteOtherVersions(coresDir, "1.24.0")

        assertArrayEquals(arrayOf("1.24.0"), coresDir.list())
        assertTrue(current.exists())
    }

    @Test
    fun apkWithCoresNeverDownloadsInBulk() {
        val libs = folder.newFolder("app", "lib")
        File(libs, "libsnes9x_libretro_android.so").writeText("core")
        assertTrue(DownloadedCores.isShippedWithApk(libs))
    }

    @Test
    fun apkWithoutCoresStillDownloadsInBulk() {
        val libs = folder.newFolder("app", "lib")
        File(libs, "liblibretrodroid.so").writeText("bridge")
        assertFalse(DownloadedCores.isShippedWithApk(libs))
        assertFalse(DownloadedCores.isShippedWithApk(File(libs, "missing")))
    }

    private fun core(version: String) =
        File(File(coresDir, version).apply { mkdirs() }, LIBRARY).apply { writeText("core") }

    private fun isFromAnotherVersion(file: File) = DownloadedCores.isFromAnotherVersion(file, coresDir, "1.24.0")

    private companion object {
        const val LIBRARY = "libfbneo_libretro_android.so"
    }
}
