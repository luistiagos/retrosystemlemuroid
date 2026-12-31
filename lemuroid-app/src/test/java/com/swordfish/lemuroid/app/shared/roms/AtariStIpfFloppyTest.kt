package com.swordfish.lemuroid.app.shared.roms

import android.content.Context
import android.content.ContextWrapper
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.storage.RomFiles
import com.swordfish.lemuroid.lib.storage.floppy.InvalidIpfException
import com.swordfish.lemuroid.lib.storage.floppy.IpfToStxConverter
import com.swordfish.lemuroid.lib.storage.local.GameCacheUtils
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.CRC32

/** docs/bugs: 2026-12-29-atari-st-ipf-nao-abre-nucleo-sem-suporte. Os discos são montados aqui, sem ROM. */
class AtariStIpfFloppyTest {
    @get:Rule
    val folder = TemporaryFolder()

    private class Bytes : ByteArrayOutputStream() {
        fun int(vararg values: Int) =
            apply {
                values.forEach { value -> for (shift in 24 downTo 0 step 8) write(value ushr shift) }
            }

        fun bytes(vararg values: Int) = apply { values.forEach { write(it) } }

        /** Elemento de um bloco: o tipo, a quantidade em 2 bytes e o conteúdo. */
        fun element(
            type: Int,
            amount: Int,
            content: ByteArray = ByteArray(0),
        ) = apply {
            bytes(0x40 or type, amount shr 8, amount)
            write(content, 0, content.size)
        }
    }

    private class IpfSector(
        val number: Int,
        val data: ByteArray,
        val hasBadChecksum: Boolean = false,
        val hasData: Boolean = true,
    )

    private fun crc16(bytes: ByteArray): Int {
        var crc = 0xFFFF
        (byteArrayOf(0xA1.toByte(), 0xA1.toByte(), 0xA1.toByte()) + bytes).forEach { byte ->
            crc = crc xor ((byte.toInt() and 0xFF) shl 8)
            repeat(8) { crc = if (crc and 0x8000 != 0) (crc shl 1) xor 0x1021 else crc shl 1 }
            crc = crc and 0xFFFF
        }
        return crc
    }

    private fun withCrc(
        bytes: ByteArray,
        error: Int = 0,
    ) = crc16(bytes).xor(error).let { bytes + byteArrayOf((it shr 8).toByte(), it.toByte()) }

    private fun record(
        type: String,
        body: ByteArray = ByteArray(0),
    ): ByteArray {
        fun assemble(crc: Int) =
            Bytes().apply {
                write(type.toByteArray(), 0, 4)
                int(12 + body.size, crc)
                write(body, 0, body.size)
            }.toByteArray()
        return assemble(CRC32().apply { update(assemble(0)) }.value.toInt())
    }

    private fun trackRecords(
        key: Int,
        cylinder: Int,
        head: Int,
        sectors: List<IpfSector>,
    ): ByteArray {
        val headers = Bytes()
        val streams = Bytes()
        val sync = ByteArray(6) { if (it % 2 == 0) 0x44 else 0x89.toByte() }
        sectors.forEach { sector ->
            val gapStart = sectors.size * 32 + streams.size()
            // Como nos discos do catálogo: 4E dos dois lados, até se encontrarem, e 12 zeros antes do setor seguinte.
            streams.element(2, 8, byteArrayOf(0x4E)).bytes(0)
            streams.element(2, 8, byteArrayOf(0x4E)).element(1, 96).element(2, 8, byteArrayOf(0)).bytes(0)

            val dataStart = sectors.size * 32 + streams.size()
            val id = byteArrayOf(0xFE.toByte(), cylinder.toByte(), head.toByte(), sector.number.toByte(), 2)
            streams.element(1, 6, sync).element(2, 7, withCrc(id))
            var size = 6 * 8 + 7 * 16
            if (sector.hasData) {
                val data = withCrc(byteArrayOf(0xFB.toByte()) + sector.data, if (sector.hasBadChecksum) 1 else 0)
                streams.element(3, 34, ByteArray(34) { if (it < 22) 0x4E else 0 })
                streams.element(1, 6, sync).element(2, data.size, data)
                size += 34 * 16 + 6 * 8 + data.size * 16
            }
            streams.bytes(0)
            headers.int(size, GAP_CELLS, gapStart, 1, 1, 3, 0, dataStart)
        }
        val content = headers.toByteArray() + streams.toByteArray()
        val density = if (sectors.isEmpty()) 1 else 2
        val image =
            Bytes().int(cylinder, head, density, 1, 0, 0, INDEX_CELLS, 0, 0, 100_000, sectors.size, 0, 0, key, 0, 0, 0)
        val contentCrc = CRC32().apply { update(content) }.value.toInt()
        return record("IMGE", image.toByteArray()) +
            record("DATA", Bytes().int(content.size, content.size * 8, contentCrc, key).toByteArray()) +
            content
    }

    private fun sectorData(seed: Int) = ByteArray(512) { (it * 7 + seed).toByte() }

    private fun disk(vararg tracks: ByteArray) =
        record("CAPS") + record("INFO", Bytes().int(1, 2, 1, *IntArray(18)).toByteArray()) +
            tracks.fold(ByteArray(0)) { all, track -> all + track }

    private fun sampleDisk() =
        disk(
            trackRecords(1, 0, 0, (1..9).map { IpfSector(it, sectorData(it)) }),
            trackRecords(2, 0, 1, emptyList()),
            trackRecords(
                3,
                79,
                1,
                listOf(
                    IpfSector(5, sectorData(50), hasBadChecksum = true),
                    IpfSector(200, ByteArray(0), hasData = false),
                    IpfSector(6, sectorData(60)),
                ),
            ),
        )

    private class StxSector(val id: List<Int>, val bitPosition: Int, val status: Int, val data: ByteArray?)

    private class StxTrack(val number: Int, val sectors: List<StxSector>, val image: ByteArray)

    /** Lê o STX como o Hatari 1.8 (floppy_stx.c, STX_BuildStruct). */
    private fun parseStx(stx: ByteArray): List<StxTrack> {
        fun u8(offset: Int) = stx[offset].toInt() and 0xFF

        fun u16(offset: Int) = u8(offset) or (u8(offset + 1) shl 8)

        fun u32(offset: Int) = u16(offset) or (u16(offset + 2) shl 16)

        assertEquals("RSY\u0000", String(stx, 0, 4, Charsets.ISO_8859_1))
        assertEquals(3, u16(4))
        var start = 16
        val tracks =
            List(u8(10)) {
                val count = u16(start + 8)
                val content = start + 16 + count * 16 + u32(start + 4)
                val imageSize = u16(content)
                assertEquals(imageSize, u16(start + 12))
                val sectors =
                    List(count) { index ->
                        val header = start + 16 + index * 16
                        val status = u8(header + 14)
                        val data = content + u32(header)
                        StxSector(
                            id = List(6) { u8(header + 8 + it) },
                            bitPosition = u16(header + 4),
                            status = status,
                            data = if (status and 0x10 != 0) null else stx.copyOfRange(data, data + 512),
                        )
                    }
                val track = StxTrack(u8(start + 15 - 1), sectors, stx.copyOfRange(content + 2, content + 2 + imageSize))
                start += u32(start)
                track
            }
        assertEquals("O arquivo termina na última trilha", stx.size, start)
        return tracks
    }

    @Test
    fun everySectorKeepsItsDataAndItsPlaceOnTheTrack() {
        val track = parseStx(IpfToStxConverter.convert(sampleDisk())).first()

        assertEquals(0, track.number)
        assertEquals((1..9).toList(), track.sectors.map { it.id[2] })
        track.sectors.forEachIndexed { index, sector ->
            assertEquals(0, sector.status)
            assertArrayEquals(sectorData(index + 1), sector.data)
            // Depois do pulso de índice, dos setores anteriores e de A1 A1 A1 FE.
            assertEquals(INDEX_CELLS / 2 + index * SECTOR_BITS + 4 * 8, sector.bitPosition)
        }
    }

    @Test
    fun unformattedTracksAreLeftOutAndSideOneIsMarked() {
        assertEquals(listOf(0, 79 or 0x80), parseStx(IpfToStxConverter.convert(sampleDisk())).map { it.number })
    }

    @Test
    fun copyProtectionSectorsKeepTheirErrors() {
        val (badChecksum, withoutData, good) = parseStx(IpfToStxConverter.convert(sampleDisk())).last().sectors

        assertEquals(0x08, badChecksum.status)
        assertArrayEquals(sectorData(50), badChecksum.data)
        assertEquals(0x10, withoutData.status)
        assertEquals(200, withoutData.id[2])
        assertNull(withoutData.data)
        assertEquals(0, good.status)
    }

    @Test
    fun trackImageShowsGapsSyncsAndSectors() {
        val track = parseStx(IpfToStxConverter.convert(sampleDisk())).first()
        val image = String(track.image, Charsets.ISO_8859_1)
        val header = "\u0000".repeat(12) + "\u00A1\u00A1\u00A1\u00FE\u0000\u0000\u0002\u0002"

        assertEquals(9 * SECTOR_BITS / 8, track.image.size)
        val start = image.indexOf(header)
        assertEquals("Um setor depois do primeiro", (INDEX_CELLS / 2 + SECTOR_BITS) / 8 - 12, start)
        assertEquals("N".repeat(20), image.substring(start - 20, start))
        assertTrue(String(sectorData(2), Charsets.ISO_8859_1) in image)
    }

    @Test
    fun damagedFilesAreRefused() {
        val disk = sampleDisk()
        val damaged = disk.copyOf().also { it[disk.size - 40] = (it[disk.size - 40] + 1).toByte() }

        listOf(damaged, disk.copyOf(disk.size - 10), ByteArray(0), "não é IPF".toByteArray(), disk()).forEach {
            assertThrows(InvalidIpfException::class.java) { IpfToStxConverter.convert(it) }
        }
    }

    private fun game(system: SystemID) =
        Game(
            fileName = "Jogo.ipf",
            fileUri = "file:///Jogo.ipf",
            title = "Jogo",
            systemId = system.dbname,
            developer = null,
            coverFrontUrl = null,
            lastIndexedAt = 0L,
        )

    private fun filesForCore(
        context: Context,
        system: SystemID,
        file: File,
    ): File {
        val romFiles = RomFiles.Standard(listOf(file))
        val replaced = GameCacheUtils.replaceUnsupportedFloppies(context, game(system), romFiles)
        return (replaced as RomFiles.Standard).files.single()
    }

    @Test
    fun atariStReceivesAnStxCopyAndOtherFilesAreUntouched() {
        val cache = folder.newFolder("cache")
        val context =
            object : ContextWrapper(null) {
                override fun getCacheDir(): File = cache
            }
        val ipf = folder.newFile("Jogo.ipf").apply { writeBytes(sampleDisk()) }
        val st = folder.newFile("Jogo.st")

        val converted = filesForCore(context, SystemID.ATARI_ST, ipf)
        assertEquals("Jogo.ipf.stx", converted.name)
        assertArrayEquals(IpfToStxConverter.convert(sampleDisk()), converted.readBytes())
        assertEquals("Só a cópia fica no cache", 1, converted.parentFile?.list()?.size)
        assertEquals(st, filesForCore(context, SystemID.ATARI_ST, st))
        assertEquals("O núcleo de Amiga lê IPF", ipf, filesForCore(context, SystemID.AMIGA, ipf))

        // Abrir de novo não converte outra vez, a não ser que o arquivo baixado seja mais novo.
        converted.writeText("marca")
        converted.setLastModified(ipf.lastModified() + 5_000)
        assertEquals("marca", filesForCore(context, SystemID.ATARI_ST, ipf).readText())
        ipf.setLastModified(converted.lastModified() + 5_000)
        assertFalse(filesForCore(context, SystemID.ATARI_ST, ipf).readText() == "marca")
    }

    private companion object {
        const val INDEX_CELLS = 1_600
        const val GAP_CELLS = 52 * 16

        /** ID, intervalo, dados e intervalo até o próximo setor, em bits já decodificados. */
        const val SECTOR_BITS = (3 + 7 + 34 + 3 + 515 + 52) * 8
    }
}
