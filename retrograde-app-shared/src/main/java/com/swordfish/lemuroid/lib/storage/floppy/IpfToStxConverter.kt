package com.swordfish.lemuroid.lib.storage.floppy

import java.io.ByteArrayOutputStream

/**
 * Turns an Atari ST floppy image from IPF into STX (Pasti), keeping what copy protections look at:
 * where each sector lies on the track, its status, and what a "read track" returns.
 *
 * The packaged Hatari core reads STX but not IPF, and the library it would need for IPF (CAPS/SPS)
 * forbids commercial use: docs/bugs, 2026-12-29-atari-st-ipf-nao-abre-nucleo-sem-suporte.
 */
object IpfToStxConverter {
    private const val STX_VERSION = 3
    private const val STX_TOOL = 1
    private const val STX_REVISION = 2
    private const val SECTOR_HEADER_SIZE = 16
    private const val TRACK_HEADER_SIZE = 16

    /** Sector headers present, protected track, track image present. */
    private const val TRACK_FLAGS = 0x61

    /** Throws [InvalidIpfException] when [ipf] is damaged or has nothing to boot from. */
    fun convert(ipf: ByteArray): ByteArray {
        val tracks = IpfReader(ipf).readTracks()
        if (tracks.isEmpty()) throw InvalidIpfException("no formatted track")

        val output = ByteArrayOutputStream(ipf.size + ipf.size / 2)
        output.write(byteArrayOf('R'.code.toByte(), 'S'.code.toByte(), 'Y'.code.toByte(), 0))
        output.writeShort(STX_VERSION)
        output.writeShort(STX_TOOL)
        output.writeShort(0)
        output.write(tracks.size)
        output.write(STX_REVISION)
        output.writeInt(0)
        tracks.forEach { writeTrack(output, it) }
        return output.toByteArray()
    }

    private fun writeTrack(
        output: ByteArrayOutputStream,
        track: FloppyTrack,
    ) {
        val decoder = FloppyTrackDecoder(track.cells)
        val sectors = decoder.readSectors()
        val image = decoder.readTrackImage()

        // Even size, as in the files written by Pasti.
        val dataSize = 2 + image.size + sectors.sumOf { it.data?.size ?: 0 }
        val padding = dataSize and 1

        output.writeInt(TRACK_HEADER_SIZE + sectors.size * SECTOR_HEADER_SIZE + dataSize + padding)
        output.writeInt(0) // No fuzzy bits.
        output.writeShort(sectors.size)
        output.writeShort(TRACK_FLAGS)
        output.writeShort(image.size)
        output.write(track.cylinder or (track.head shl 7))
        output.write(0)

        var dataOffset = 2 + image.size
        sectors.forEach { sector ->
            output.writeInt(if (sector.data == null) 0 else dataOffset)
            output.writeShort(sector.bitPosition)
            output.writeShort(0) // Standard read time.
            output.write(sector.id)
            output.write(sector.status)
            output.write(0)
            dataOffset += sector.data?.size ?: 0
        }

        output.writeShort(image.size)
        output.write(image)
        sectors.forEach { sector -> sector.data?.let { output.write(it) } }
        repeat(padding) { output.write(0) }
    }

    private fun ByteArrayOutputStream.write(bytes: ByteArray) = write(bytes, 0, bytes.size)

    private fun ByteArrayOutputStream.writeShort(value: Int) {
        write(value)
        write(value shr 8)
    }

    private fun ByteArrayOutputStream.writeInt(value: Int) {
        writeShort(value)
        writeShort(value shr 16)
    }
}
