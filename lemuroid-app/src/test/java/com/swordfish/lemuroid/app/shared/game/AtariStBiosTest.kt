package com.swordfish.lemuroid.app.shared.game

import com.swordfish.lemuroid.lib.bios.BiosManager
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * Hatari refuses every game without `tos.img` in the system directory, and the app only downloads a
 * BIOS that the core config declares (docs/bugs, 2026-12-29-atari-st-nao-abre-falta-tos-img).
 */
class AtariStBiosTest {
    @Test
    fun atariStRequiresTheTosImage() {
        val config = GameSystem.findById(SystemID.ATARI_ST.dbname).systemCoreConfigs.single()

        assertEquals(CoreID.HATARI, config.coreID)
        assertEquals(listOf("tos.img"), config.requiredBIOSFiles)
    }

    @Test
    fun tosImageIsVerifiedAgainstTheHostedFile() {
        val tos = requireNotNull(BiosManager.biosEntryFor("tos.img"))

        assertEquals(SystemID.ATARI_ST, tos.systemID)
        assertEquals("C1C57CE48E8EE4135885CEE9E63A68A2", tos.md5)
        assertEquals("D3C32283", tos.externalCRC32)
        // Name of the file in the download repository, which has it in the root.
        assertEquals("tos.img", tos.externalName)
    }

    /** With the core's fast floppy some disks fail to boot at random (Rick Dangerous: 10 of 60 boots). */
    @Test
    fun fastFloppyIsOff() {
        val defaults = GameSystem.findById(SystemID.ATARI_ST.dbname).systemCoreConfigs.single().defaultSettings

        assertEquals(listOf("false"), defaults.filter { it.key == "hatari_fastfdc" }.map { it.value })
    }

    /** Without the entry, the download is not verified and a truncated file would stay in place. */
    @Test
    fun everyRequiredBiosHasAnEntryToVerifyTheDownload() {
        GameSystem.all().flatMap { system -> system.systemCoreConfigs }
            .flatMap { it.requiredBIOSFiles + it.regionalBIOSFiles.values }
            .distinct()
            .forEach { assertNotNull("$it is required but missing from SUPPORTED_BIOS", BiosManager.biosEntryFor(it)) }
    }
}
