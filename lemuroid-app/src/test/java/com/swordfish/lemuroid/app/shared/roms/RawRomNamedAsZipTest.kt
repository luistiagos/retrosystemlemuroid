package com.swordfish.lemuroid.app.shared.roms

import android.content.Context
import android.content.ContextWrapper
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.storage.local.GameCacheUtils
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** docs/bugs: 2026-12-28-neo-geo-pocket-24-jogos-baixam-e-nao-abrem-arquivo-cru-com-nome-zip. */
class RawRomNamedAsZipTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var romsDir: File

    /** Cabeçalho SNK real: é o que os links dos 24 títulos `.zip` entregam. */
    private val rawRom = "COPYRIGHT BY SNK CORPORATION".toByteArray() + ByteArray(4_096) { it.toByte() }

    @Before
    fun setUp() {
        val cache = folder.newFolder("cache")
        context =
            object : ContextWrapper(null) {
                override fun getCacheDir(): File = cache
            }
        romsDir = folder.newFolder("roms")
    }

    private fun romFile(
        name: String,
        content: ByteArray,
    ) = File(romsDir, name).apply { writeBytes(content) }

    private fun zipFile(
        name: String,
        entryName: String,
        content: ByteArray,
    ) = File(romsDir, name).apply {
        ZipOutputStream(outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry(entryName))
            zip.write(content)
            zip.closeEntry()
        }
    }

    private fun resolve(
        file: File,
        system: SystemID,
    ): File? {
        val game =
            Game(
                fileName = file.name,
                fileUri = file.toURI().toString(),
                title = file.nameWithoutExtension,
                systemId = system.dbname,
                developer = null,
                coverFrontUrl = null,
                lastIndexedAt = 0L,
            )
        return GameCacheUtils.getRawRomNamedAsZip(CACHE_FOLDER, context, game, file)
    }

    @Test
    fun rawRomNamedZipReachesTheCoreWithTheSystemExtension() {
        val original = romFile("Last Blade, The - Beyond the Destiny (Europe).zip", rawRom)

        val ngp = requireNotNull(resolve(original, SystemID.NGP))
        val ngc = requireNotNull(resolve(original, SystemID.NGC))

        assertEquals("Last Blade, The - Beyond the Destiny (Europe).ngp", ngp.name)
        assertEquals("Last Blade, The - Beyond the Destiny (Europe).ngc", ngc.name)
        assertArrayEquals(rawRom, ngp.readBytes())
        assertArrayEquals(rawRom, ngc.readBytes())
        assertArrayEquals("O arquivo baixado não muda", rawRom, original.readBytes())
    }

    @Test
    fun cachedCopyIsReusedOnlyWhileItMatchesTheOriginal() {
        val original = romFile("Magical Drop Pocket (USA, Europe).zip", rawRom)
        val cached = requireNotNull(resolve(original, SystemID.NGP))
        val marked = rawRom.copyOf().also { it[0] = 0 }

        cached.writeBytes(marked)
        cached.setLastModified(original.lastModified() + 60_000L)
        assertEquals(cached, resolve(original, SystemID.NGP))
        assertArrayEquals("Cópia em dia não é refeita", marked, cached.readBytes())

        cached.setLastModified(original.lastModified() - 60_000L)
        assertEquals(cached, resolve(original, SystemID.NGP))
        assertArrayEquals("ROM baixada de novo depois da cópia vale", rawRom, cached.readBytes())

        cached.writeBytes(rawRom.copyOf(10))
        cached.setLastModified(original.lastModified() + 60_000L)
        assertEquals(cached, resolve(original, SystemID.NGP))
        assertArrayEquals("Cópia interrompida é refeita", rawRom, cached.readBytes())
    }

    @Test
    fun realZipKeepsTheRegularExtraction() {
        val zip = zipFile("Game (USA).zip", "Game (USA).ngc", rawRom)

        assertTrue(GameCacheUtils.hasZipSignature(zip))
        assertNull(resolve(zip, SystemID.NGC))
        assertEquals("Game (USA).ngc", GameCacheUtils.findInnerRomEntry(zip, listOf("ngc")))
    }

    @Test
    fun emptyZipIsStillAZip() {
        val emptyZip = romFile("vazio.zip", byteArrayOf(0x50, 0x4B, 0x05, 0x06) + ByteArray(18))

        assertTrue(GameCacheUtils.hasZipSignature(emptyZip))
        assertNull(resolve(emptyZip, SystemID.NGC))
    }

    @Test
    fun emptyOrTinyFileIsNotAZip() {
        val empty = romFile("nao-baixado.zip", ByteArray(0))
        val tiny = romFile("curto.zip", byteArrayOf(0x50, 0x4B))

        assertFalse(GameCacheUtils.hasZipSignature(empty))
        assertFalse(GameCacheUtils.hasZipSignature(tiny))
        assertNull("Arquivo de 0 byte não é ROM: nada vai para o cache", resolve(empty, SystemID.NGC))
    }

    @Test
    fun systemsThatReceiveTheWholeZipAreLeftAlone() {
        val raw = romFile("mslug.zip", rawRom)

        listOf(SystemID.FBNEO, SystemID.NEOGEO, SystemID.MAME2003PLUS, SystemID.MAME289, SystemID.DOS)
            .forEach { assertNull(it.dbname, resolve(raw, it)) }
    }

    @Test
    fun noSystemThrowsOnARawFileNamedZip() {
        val raw = romFile("qualquer.zip", rawRom)

        GameSystem.all().forEach { system ->
            val resolved = resolve(raw, system.id)
            if (system.uniqueExtensions.isEmpty() || system.id == SystemID.DOS) {
                assertNull(system.id.dbname, resolved)
            } else {
                assertEquals(system.id.dbname, "qualquer.${system.uniqueExtensions.first()}", resolved?.name)
            }
        }
    }

    private companion object {
        const val CACHE_FOLDER = "test-games"
    }
}
