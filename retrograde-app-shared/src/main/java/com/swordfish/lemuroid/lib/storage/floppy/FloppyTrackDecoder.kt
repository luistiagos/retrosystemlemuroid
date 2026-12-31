package com.swordfish.lemuroid.lib.storage.floppy

/**
 * What the Atari ST floppy controller (WD1772) finds on a track.
 *
 * [cells] is one turn of the track: position 0 is the index pulse and follows the last one.
 */
internal class FloppyTrackDecoder(private val cells: ByteArray) {
    /**
     * [id] has the six bytes of the ID field: track, side, sector, size and checksum.
     * [bitPosition] is where they start, in decoded bits. [data] is null when the ID has no data after it.
     */
    class Sector(
        val id: ByteArray,
        val bitPosition: Int,
        val status: Int,
        val data: ByteArray?,
    )

    /** Position right after each sync word, in ascending order. */
    private val syncs: IntArray = findSyncs()

    /** Position right after each group of three sync words, where the type of the field is. */
    private val marks: List<Int> =
        syncs.toHashSet().let { all ->
            syncs.filter { sync ->
                wrap(sync - BYTE_CELLS) in all &&
                    wrap(sync - 2 * BYTE_CELLS) in all &&
                    wrap(sync + BYTE_CELLS) !in all
            }
        }

    /** Every sector ID of the track, in the order they pass under the head. */
    fun readSectors(): List<Sector> =
        marks
            .filter { byteAt(it) and MARK_MASK == ID_MARK }
            .map { readSector(it) }
            .sortedBy { it.bitPosition }

    private fun readSector(mark: Int): Sector {
        val idStart = wrap(mark + BYTE_CELLS)
        val id = bytesAt(idStart, ID_SIZE)
        val bitPosition = idStart / 2
        if (checksum(mark, 1 + ID_SIZE) != 0) return Sector(id, bitPosition, STATUS_NOT_FOUND or STATUS_CRC, null)

        val idEnd = idStart + ID_SIZE * BYTE_CELLS
        val dataMark =
            marks
                .minByOrNull { wrap(it - idEnd) }
                ?.takeIf { wrap(it - idEnd) <= DATA_MARK_WINDOW * BYTE_CELLS && byteAt(it) and MARK_MASK == DATA_MARK }
                ?: return Sector(id, bitPosition, STATUS_NOT_FOUND, null)

        val size = 128 shl (id[3].toInt() and 3)
        val isDeleted = byteAt(dataMark) and 2 == 0
        val hasBadChecksum = checksum(dataMark, 1 + size + 2) != 0
        val status = (if (isDeleted) STATUS_DELETED else 0) or (if (hasBadChecksum) STATUS_CRC else 0)
        return Sector(id, bitPosition, status, bytesAt(dataMark + BYTE_CELLS, size))
    }

    /** The bytes of the whole track, as the "read track" command returns them: each sync word realigns it. */
    fun readTrackImage(): ByteArray {
        val image = ByteArray(cells.size / BYTE_CELLS)
        var next = 0
        var position = syncs.firstOrNull()?.rem(BYTE_CELLS) ?: 0
        for (written in image.indices) {
            while (next < syncs.size && syncs[next] <= position) next++
            image[written] = byteAt(wrap(position)).toByte()
            position += BYTE_CELLS
            // A sync word that ends inside this byte cuts it short.
            if (next < syncs.size && syncs[next] < position) position = syncs[next]
        }
        return image
    }

    private fun findSyncs(): IntArray {
        val found = ArrayList<Int>()
        var window = 0
        for (i in cells.size - BYTE_CELLS + 1 until cells.size) window = window shl 1 or cells[wrap(i)].toInt()
        for (i in cells.indices) {
            window = (window shl 1 or cells[i].toInt()) and 0xFFFF
            if (window == SYNC_WORD) found.add(wrap(i + 1))
        }
        return found.sorted().toIntArray()
    }

    private fun wrap(position: Int) = Math.floorMod(position, cells.size)

    /** Decodes the byte whose first clock cell is at [position]. */
    private fun byteAt(position: Int): Int {
        var value = 0
        var cell = position + 1
        repeat(8) {
            if (cell >= cells.size) cell = wrap(cell)
            value = value shl 1 or cells[cell].toInt()
            cell += 2
        }
        return value
    }

    private fun bytesAt(
        position: Int,
        count: Int,
    ) = ByteArray(count) { byteAt(position + it * BYTE_CELLS).toByte() }

    /** CRC of [count] bytes that follow three sync words. Zero when they end with their own checksum. */
    private fun checksum(
        position: Int,
        count: Int,
    ): Int {
        var crc = CRC_AFTER_SYNC
        for (i in 0 until count) {
            crc = crc xor (byteAt(position + i * BYTE_CELLS) shl 8)
            repeat(8) { crc = if (crc and 0x8000 != 0) crc shl 1 xor 0x1021 else crc shl 1 }
            crc = crc and 0xFFFF
        }
        return crc
    }

    private companion object {
        /** Clock and data cells of one byte. */
        const val BYTE_CELLS = 16

        /** The byte A1 with a missing clock, which never appears in normal data. */
        const val SYNC_WORD = 0x4489
        const val CRC_AFTER_SYNC = 0xCDB4

        const val MARK_MASK = 0xFC
        const val ID_MARK = 0xFC
        const val DATA_MARK = 0xF8
        const val ID_SIZE = 6

        /** How far after the ID the controller looks for the data, in bytes. */
        const val DATA_MARK_WINDOW = 43 + 3

        const val STATUS_CRC = 1 shl 3
        const val STATUS_NOT_FOUND = 1 shl 4
        const val STATUS_DELETED = 1 shl 5
    }
}
