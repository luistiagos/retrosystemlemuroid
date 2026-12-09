package com.swordfish.lemuroid.app.shared.roms

import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.storage.local.GameCacheUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PcfxDosCatalogTest {
    private fun findAssetFile(relativePath: String): File {
        val candidates =
            listOf(
                File("lemuroid-app/src/main/assets/$relativePath"),
                File("../lemuroid-app/src/main/assets/$relativePath"),
                File("src/main/assets/$relativePath"),
            )
        return candidates.firstOrNull { it.exists() }
            ?: error("$relativePath not found from ${File(".").absolutePath}")
    }

    @Test
    fun dosSupportsZipInFolderScanAndPassesZipDirectlyToDosBoxPure() {
        val dos = GameSystem.findByIdOrNull(SystemID.DOS.dbname)
        assertNotNull(dos)
        requireNotNull(dos)

        assertEquals(CoreID.DOSBOX_PURE, dos.systemCoreConfigs.first().coreID)
        assertEquals(listOf("dosz"), dos.uniqueExtensions)
        assertTrue(dos.supportedExtensions.contains("zip"))
        assertTrue(dos.supportedExtensions.contains("dosz"))
        assertTrue(dos.scanOptions.scanByPathAndSupportedExtensions)

        val innerExts = GameCacheUtils.getInnerRomExtensions(dos)
        assertFalse(innerExts.contains("zip"))
        assertEquals(listOf("dosz"), innerExts)
    }

    @Test
    fun pcfxUsesMednafenPcfxAndSupportsChdWithBios() {
        val pcfx = GameSystem.findByIdOrNull(SystemID.PCFX.dbname)
        assertNotNull(pcfx)
        requireNotNull(pcfx)

        val coreConfig = pcfx.systemCoreConfigs.first()
        assertEquals(CoreID.MEDNAFEN_PCFX, coreConfig.coreID)
        assertEquals(listOf("pcfx.rom"), coreConfig.requiredBIOSFiles)
        assertTrue(pcfx.supportedExtensions.contains("chd"))
    }

    @Test
    fun mnemonicoMapContainsDosAndPcfx() {
        val mapFile = findAssetFile("mnemonico_map.json")
        val entries =
            Regex(""""([^"]+)"\s*:\s*"([^"]+)"""")
                .findAll(mapFile.readText())
                .associate { it.groupValues[1] to it.groupValues[2] }
        assertEquals("dos", entries["dos"])
        assertEquals("pcfx", entries["pcfx"])
    }

    @Test
    fun catalogManifestContainsPcfxAndDosEntriesWithValidFormat() {
        val manifestFile = findAssetFile("catalog_manifest.txt")
        var pcfxCount = 0
        var dosCount = 0
        var dosRepCount = 0

        manifestFile.useLines { lines ->
            lines.forEach { raw ->
                val line = raw.trim()
                if (line.isEmpty()) return@forEach
                val parts = line.split('|')
                assertTrue("Expected at least 5 fields: $line", parts.size >= 5)
                val path = parts[0]
                val title = parts[1]
                when {
                    path.startsWith("pcfx/") -> {
                        pcfxCount++
                        assertTrue("PC-FX entry should be .chd: $path", path.endsWith(".chd"))
                        assertTrue("PC-FX title should not be blank: $line", title.isNotBlank())
                    }
                    path.startsWith("dos/") -> {
                        dosCount++
                        assertTrue("DOS entry should be .zip: $path", path.endsWith(".zip"))
                        assertTrue("DOS title should not be blank: $line", title.isNotBlank())
                        if (parts[4].trim() != "0") dosRepCount++
                    }
                }
            }
        }

        assertEquals(74, pcfxCount)
        assertEquals(11966, dosCount)
        assertTrue(
            "Expected grouped DOS representatives < total ($dosRepCount vs $dosCount)",
            dosRepCount in 1 until dosCount,
        )
    }
}
