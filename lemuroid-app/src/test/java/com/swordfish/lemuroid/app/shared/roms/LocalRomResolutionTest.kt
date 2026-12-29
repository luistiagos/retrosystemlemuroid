package com.swordfish.lemuroid.app.shared.roms

import android.content.Context
import android.content.ContextWrapper
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.storage.local.GameCacheUtils
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipOutputStream

/**
 * docs/bugs: 2026-12-29-amiga-varios-disquetes-provedor-de-arquivo-nao-e-fixo e
 * 2026-12-29-dos-zip-com-compressao-antiga-implode-nao-abre.
 */
class LocalRomResolutionTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var cacheDir: File
    private lateinit var romsDir: File

    @Before
    fun setUp() {
        cacheDir = folder.newFolder("cache")
        val cache = cacheDir
        context =
            object : ContextWrapper(null) {
                override fun getCacheDir(): File = cache
            }
        romsDir = folder.newFolder("roms")
    }

    private fun content(seed: Int) = ByteArray(2_048) { (it + seed).toByte() }

    private fun zipOf(
        name: String,
        vararg entries: Pair<String, ByteArray>,
    ) = File(romsDir, name).apply {
        ZipOutputStream(outputStream()).use { zip ->
            entries.forEach { (entryName, bytes) ->
                val entry = ZipEntry(entryName)
                entry.method = ZipEntry.STORED
                entry.size = bytes.size.toLong()
                entry.crc = CRC32().apply { update(bytes) }.value
                zip.putNextEntry(entry)
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }

    /** Troca o método gravado nos cabeçalhos: o ZipFile recusa pelo número, sem olhar os dados. */
    private fun File.markAsImploded() {
        val bytes = readBytes()
        for (i in 0 until bytes.size - 12) {
            if (bytes[i] != 0x50.toByte() || bytes[i + 1] != 0x4B.toByte()) continue
            if (bytes[i + 2] == 3.toByte() && bytes[i + 3] == 4.toByte()) bytes[i + 8] = 6
            if (bytes[i + 2] == 1.toByte() && bytes[i + 3] == 2.toByte()) bytes[i + 10] = 6
        }
        writeBytes(bytes)
    }

    private fun resolve(
        file: File,
        system: SystemID,
        fileName: String = file.name,
    ): File {
        val game =
            Game(
                fileName = fileName,
                fileUri = file.toURI().toString(),
                title = file.nameWithoutExtension,
                systemId = system.dbname,
                developer = null,
                coverFrontUrl = null,
                lastIndexedAt = 0L,
            )
        return GameCacheUtils.resolveLocalRom(context, game, file)
    }

    private fun legacyFile(
        system: SystemID,
        name: String,
        bytes: ByteArray,
    ) = File(cacheDir, "all-files-storage-games/${system.dbname}/$name").apply {
        parentFile?.mkdirs()
        writeBytes(bytes)
    }

    @Test
    fun multiFloppyZipBecomesAPlaylistWithEveryDisk() {
        val zip = zipOf("1869 (AGA).zip", "1869_Disk2.adf" to content(2), "1869_Disk1.adf" to content(1))

        val rom = resolve(zip, SystemID.AMIGA_1200)

        assertEquals("1869 (AGA).m3u", rom.name)
        assertEquals(listOf("1869_Disk1.adf", "1869_Disk2.adf"), rom.readLines())
        assertArrayEquals(content(1), File(rom.parentFile, "1869_Disk1.adf").readBytes())
        assertArrayEquals(content(2), File(rom.parentFile, "1869_Disk2.adf").readBytes())
        assertEquals("Abrir de novo devolve o mesmo arquivo", rom, resolve(zip, SystemID.AMIGA_1200))
    }

    /** O save rápido guarda o caminho do disquete: o arquivo antigo tem de continuar no lugar. */
    @Test
    fun floppySavedByAnOlderVersionIsUsedWhereItIs() {
        val zip = zipOf("Jogo.zip", "Disk1.adf" to content(1), "Disk2.adf" to content(2))
        val withProgress = content(1).also { it[100] = 99 }
        val legacy = legacyFile(SystemID.AMIGA_1200, "Disk1.adf", withProgress)

        val rom = resolve(zip, SystemID.AMIGA_1200)

        assertEquals(listOf(legacy.absolutePath, "Disk2.adf"), rom.readLines())
        assertArrayEquals(withProgress, legacy.readBytes())
        assertArrayEquals(content(2), File(rom.parentFile, "Disk2.adf").readBytes())
        assertFalse("O disco antigo não fica duplicado", File(rom.parentFile, "Disk1.adf").exists())
    }

    @Test
    fun playlistFollowsTheDiskWhenTheOldCacheIsCleaned() {
        val zip = zipOf("Jogo.zip", "Disk1.adf" to content(1), "Disk2.adf" to content(2))
        val legacy = legacyFile(SystemID.AMIGA_1200, "Disk1.adf", content(1))
        resolve(zip, SystemID.AMIGA_1200)
        legacy.delete()

        val rom = resolve(zip, SystemID.AMIGA_1200)

        assertEquals(listOf("Disk1.adf", "Disk2.adf"), rom.readLines())
        assertArrayEquals(content(1), File(rom.parentFile, "Disk1.adf").readBytes())
    }

    /** Quem alternou entre os 2 provedores tem o disco nas 2 pastas: vale o da pasta atual. */
    @Test
    fun diskAlreadyInTheCurrentCacheWins() {
        val zip = zipOf("Jogo.zip", "Disk1.adf" to content(1), "Disk2.adf" to content(2))
        val rom = resolve(zip, SystemID.AMIGA_1200)
        val withProgress = content(1).also { it[100] = 99 }
        File(rom.parentFile, "Disk1.adf").writeBytes(withProgress)
        legacyFile(SystemID.AMIGA_1200, "Disk1.adf", content(1))

        assertEquals(listOf("Disk1.adf", "Disk2.adf"), resolve(zip, SystemID.AMIGA_1200).readLines())
        assertArrayEquals(withProgress, File(rom.parentFile, "Disk1.adf").readBytes())
    }

    @Test
    fun truncatedFloppyFromAnOlderVersionIsExtractedAgain() {
        val zip = zipOf("Jogo.zip", "Disk1.adf" to content(1), "Disk2.adf" to content(2))
        legacyFile(SystemID.AMIGA_1200, "Disk1.adf", content(1).copyOf(10))

        val rom = resolve(zip, SystemID.AMIGA_1200)

        assertEquals(listOf("Disk1.adf", "Disk2.adf"), rom.readLines())
        assertArrayEquals(content(1), File(rom.parentFile, "Disk1.adf").readBytes())
    }

    @Test
    fun singleRomZipIsExtractedOrTakenFromTheOldCache() {
        val single = zipOf("Um disco.zip", "leia.txt" to content(9), "Um disco.adf" to content(1))
        assertArrayEquals(content(1), resolve(single, SystemID.AMIGA_1200).readBytes())

        val progress = content(5)
        val legacy = legacyFile(SystemID.AMIGA_1200, "Outro.adf", progress)
        val rom = resolve(zipOf("Outro.zip", "Outro.adf" to content(1)), SystemID.AMIGA_1200)
        assertEquals(legacy, rom)
        assertArrayEquals(progress, rom.readBytes())
    }

    @Test
    fun scannedGameKeepsTheEntryChosenByTheScanner() {
        val zip = zipOf("Pacote.zip", "a.sfc" to content(1), "b.sfc" to content(2))

        assertArrayEquals(content(2), resolve(zip, SystemID.SNES, fileName = "b.sfc").readBytes())
    }

    @Test
    fun arcadeAndNonZipFilesGoToTheCoreUntouched() {
        val arcade = zipOf("1941.zip", "41em_30.11f" to content(1))
        val plain = File(romsDir, "jogo.ngc").apply { writeBytes(content(1)) }

        assertEquals(arcade, resolve(arcade, SystemID.CPS1))
        assertEquals(plain, resolve(plain, SystemID.NGC))
    }

    @Test
    fun oldCompressionGoesWholeToACoreThatReadsZip() {
        val dos = zipOf("Nam.zip", "NAM.EXE" to content(1)).apply { markAsImploded() }
        val snes = zipOf("Jogo.zip", "jogo.sfc" to content(1)).apply { markAsImploded() }

        assertEquals(dos, resolve(dos, SystemID.DOS))
        assertThrows(ZipException::class.java) { resolve(snes, SystemID.SNES) }
    }

    @Test
    fun interruptedDownloadIsStillAnError() {
        val whole = zipOf("Nam.zip", "NAM.EXE" to content(1))
        val cut = File(romsDir, "Cortado.zip").apply { writeBytes(whole.readBytes().copyOf(1_000)) }

        assertTrue(GameCacheUtils.hasCompleteZipIndex(whole))
        assertFalse(GameCacheUtils.hasCompleteZipIndex(cut))
        assertThrows(ZipException::class.java) { resolve(cut, SystemID.DOS) }
    }

    @Test
    fun zipIndexCheckTellsWholeFromBroken() {
        val imploded = zipOf("Nam.zip", "NAM.EXE" to content(1)).apply { markAsImploded() }
        val withComment =
            File(romsDir, "comentario.zip").apply {
                ZipOutputStream(outputStream()).use { zip ->
                    zip.setComment("x".repeat(300))
                    zip.putNextEntry(ZipEntry("a"))
                    zip.closeEntry()
                }
            }
        val empty = File(romsDir, "vazio.zip").apply { writeBytes(byteArrayOf(0x50, 0x4B, 5, 6) + ByteArray(18)) }
        val raw = File(romsDir, "cru.zip").apply { writeBytes(content(1)) }

        assertTrue(GameCacheUtils.hasCompleteZipIndex(imploded))
        assertTrue(GameCacheUtils.hasCompleteZipIndex(withComment))
        assertFalse("Zip sem nenhum arquivo não serve", GameCacheUtils.hasCompleteZipIndex(empty))
        assertFalse(GameCacheUtils.hasCompleteZipIndex(raw))
    }
}
