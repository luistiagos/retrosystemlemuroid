/*
 * The track rebuilding rules (block data, gap streams, index position) follow the IPF reader of
 * MAME and Hatari (ipf_dsk), used under this license:
 *
 * SPDX-License-Identifier: BSD-3-Clause
 * Copyright (c) Olivier Galibert
 *
 * Redistribution and use in source and binary forms, with or without modification, are permitted
 * provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this list of conditions
 *    and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice, this list of
 *    conditions and the following disclaimer in the documentation and/or other materials provided
 *    with the distribution.
 * 3. Neither the name of the copyright holder nor the names of its contributors may be used to
 *    endorse or promote products derived from this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY EXPRESS OR
 * IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND
 * FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR
 * CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
 * DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
 * DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER
 * IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT
 * OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */

package com.swordfish.lemuroid.lib.storage.floppy

import java.io.IOException
import java.util.zip.CRC32

/** The file is not an IPF image, is damaged, or uses a feature that no known disk of ours has. */
class InvalidIpfException(message: String) : IOException(message)

/** One turn of a formatted track, from the index pulse on. Each [cells] item is a raw MFM cell, 0 or 1. */
internal class FloppyTrack(
    val cylinder: Int,
    val head: Int,
    val cells: ByteArray,
)

/** Rebuilds the magnetic tracks described by an IPF (Interchangeable Preservation Format) floppy image. */
internal class IpfReader(private val data: ByteArray) {
    private class TrackInfo(
        val cylinder: Int,
        val head: Int,
        val density: Int,
        val indexCells: Int,
        val blockCount: Int,
    )

    private class TrackData(val start: Int, val end: Int)

    private var encoder = 0

    /** Every formatted track, by cylinder and head. Unformatted ones are left out. */
    fun readTracks(): List<FloppyTrack> {
        val infos = mutableMapOf<Int, TrackInfo>()
        val contents = mutableMapOf<Int, TrackData>()
        parseRecords(infos, contents)
        ensure(encoder != 0) { "no INFO record" }

        return infos
            .filterValues { it.density != DENSITY_UNFORMATTED && it.blockCount > 0 }
            .map { (key, info) ->
                val content = contents[key] ?: throw InvalidIpfException("track without data")
                FloppyTrack(info.cylinder, info.head, buildCells(info, content))
            }
            .sortedWith(compareBy({ it.cylinder }, { it.head }))
    }

    private fun parseRecords(
        infos: MutableMap<Int, TrackInfo>,
        contents: MutableMap<Int, TrackData>,
    ) {
        ensure(data.size >= RECORD_HEADER_SIZE && int(0) == RECORD_CAPS) { "no CAPS header" }
        var start = 0
        while (start < data.size) {
            ensure(data.size - start >= RECORD_HEADER_SIZE) { "truncated record" }
            val size = int(start + 4)
            ensure(size >= RECORD_HEADER_SIZE && size <= data.size - start) { "bad record size" }
            ensure(recordCrc(start, size) == int(start + 8)) { "bad record checksum" }

            var end = start + size
            when (int(start)) {
                RECORD_INFO -> {
                    ensure(size >= INFO_SIZE) { "short INFO record" }
                    ensure(int(start + 12) == MEDIA_FLOPPY) { "not a floppy" }
                    encoder = int(start + 16)
                    ensure(encoder == ENCODER_CAPS || encoder == ENCODER_SPS) { "unknown encoder" }
                }
                RECORD_IMAGE -> {
                    ensure(size >= IMAGE_SIZE) { "short IMGE record" }
                    infos[int(start + 64)] =
                        TrackInfo(
                            cylinder = int(start + 12),
                            head = int(start + 16),
                            density = int(start + 20),
                            indexCells = int(start + 36),
                            blockCount = int(start + 52),
                        )
                }
                RECORD_DATA -> {
                    ensure(size >= DATA_SIZE) { "short DATA record" }
                    val extra = int(start + 12)
                    ensure(extra >= 0 && extra <= data.size - end) { "truncated DATA record" }
                    ensure(crc(end, extra) == int(start + 20)) { "bad data checksum" }
                    contents[int(start + 24)] = TrackData(end, end + extra)
                    end += extra
                }
            }
            start = end
        }
    }

    private fun buildCells(
        info: TrackInfo,
        content: TrackData,
    ): ByteArray {
        ensure(info.cylinder in 0..MAX_CYLINDER && info.head in 0..1) { "bad track number" }
        ensure(info.blockCount <= (content.end - content.start) / BLOCK_SIZE) { "bad block count" }

        val blocks = List(info.blockCount) { content.start + it * BLOCK_SIZE }
        val total = blocks.sumOf { dataCells(it).toLong() + gapCells(it) }
        ensure(total in 1..MAX_TRACK_CELLS && blocks.all { dataCells(it) >= 0 }) { "bad track size" }
        val size = total.toInt()
        ensure(info.indexCells in 0 until size) { "bad index position" }

        val writer = CellWriter(size)
        blocks.forEachIndexed { index, block ->
            val gapStart = writer.position + dataCells(block)
            writeData(writer, block, content, gapStart)
            val isLast = index == blocks.lastIndex
            val indexInGap = if (isLast) maxOf(size - info.indexCells - gapStart, 0) else Int.MAX_VALUE
            writeGap(writer, block, content, indexInGap)
        }

        // The first block starts indexCells after the index pulse.
        val cells = ByteArray(size)
        System.arraycopy(writer.cells, 0, cells, info.indexCells, size - info.indexCells)
        System.arraycopy(writer.cells, size - info.indexCells, cells, 0, info.indexCells)
        return cells
    }

    private fun dataCells(block: Int) = int(block)

    private fun gapCells(block: Int) = int(block + 4).let { if (it < MIN_GAP_CELLS) 0 else it }

    private fun writeData(
        writer: CellWriter,
        block: Int,
        content: TrackData,
        end: Int,
    ) {
        val encoding = int(block + 16)
        ensure(encoding == ENCODING_MFM || encoding == ENCODING_RAW) { "unknown block encoding" }
        val sizesInBits = encoder == ENCODER_SPS && int(block + 20) and FLAG_SIZES_IN_BITS != 0
        val stream = ElementStream(content.start + int(block + 28), content)

        while (stream.next()) {
            val bits = if (sizesInBits && encoding == ENCODING_MFM) stream.value else stream.value * 8
            val isRaw = stream.type == DATA_SYNC || stream.type == DATA_RAW
            val cells = if (isRaw) bits else bits * 2
            ensure(bits >= 0 && cells >= 0 && cells <= end - writer.position) { "block data too long" }
            ensure((stream.type == DATA_RAW) == (encoding == ENCODING_RAW)) { "unexpected data element" }
            when (stream.type) {
                DATA_SYNC, DATA_RAW -> writer.writeRaw(data, stream.takeBits(bits), bits)
                DATA_BYTES, DATA_GAP -> writer.writeMfm(data, stream.takeBits(bits), bits, 0, cells)
                else -> throw InvalidIpfException("unsupported data element ${stream.type}")
            }
        }
        ensure(writer.position == end) { "block data too short" }
    }

    private fun writeGap(
        writer: CellWriter,
        block: Int,
        content: TrackData,
        indexInGap: Int,
    ) {
        val size = gapCells(block)
        val gapType = if (encoder == ENCODER_SPS) int(block + 20) and FLAG_GAP_STREAMS else 0
        if (gapType == 0) {
            writeDefaultGap(writer, size, int(block + 24), indexInGap)
            return
        }

        val streamStart = content.start + int(block + 8)
        val hasForward = gapType and FLAG_FORWARD_GAP != 0
        val hasBackward = gapType and FLAG_BACKWARD_GAP != 0
        if (!hasBackward) return writeGapStream(writer, ElementStream(streamStart, content), size, forward = true)
        if (!hasForward) return writeGapStream(writer, ElementStream(streamStart, content), size, forward = false)

        // Two streams: one grows from the block before, the other from the block after. They meet at
        // the index pulse when it falls in this gap, else in the middle of what neither one fixes.
        val sizes = ElementStream(streamStart, content)
        var before = fixedGapCells(sizes)
        val backwardStart = sizes.position
        var after = fixedGapCells(sizes)
        val odd = size and 1
        val usable = size - odd
        val excess = before + after - usable
        if (excess > 0) {
            var cutBefore = excess / 2
            var cutAfter = excess - cutBefore
            if (before < cutBefore) {
                cutAfter += cutBefore - before
                cutBefore = before
            }
            if (after < cutAfter) {
                cutBefore += cutAfter - after
                cutAfter = after
            }
            before -= cutBefore
            after -= cutAfter
        }
        val meeting =
            if (indexInGap >= INDEX_MARGIN && indexInGap < size - INDEX_MARGIN) {
                indexInGap.coerceIn(before, usable - after)
            } else {
                before + (usable - before - after) / 2
            }
        writeGapStream(writer, ElementStream(streamStart, content), meeting, forward = true)
        if (odd == 1) writer.writeZero()
        writeGapStream(writer, ElementStream(backwardStart, content), usable - meeting, forward = false)
    }

    private fun writeDefaultGap(
        writer: CellWriter,
        size: Int,
        pattern: Int,
        indexInGap: Int,
    ) {
        val bytes = byteArrayOf(pattern.toByte())
        val meeting = if (indexInGap in INDEX_MARGIN..size - INDEX_MARGIN) indexInGap else size / 2
        val odd = size and 1
        writer.writeMfm(bytes, 0, 8, 0, meeting)
        if (odd == 1) writer.writeZero()
        val rest = size - meeting - odd
        writer.writeMfm(bytes, 0, 8, -rest, rest)
    }

    /** Cells that a gap stream declares; its last sample fills whatever is left. */
    private fun fixedGapCells(stream: ElementStream): Int {
        var cells = 0
        while (stream.next()) {
            when (stream.type) {
                GAP_LENGTH -> cells += stream.value * 2
                GAP_SAMPLE -> stream.takeBits(stream.value)
                else -> throw InvalidIpfException("unknown gap element ${stream.type}")
            }
            ensure(cells in 0..MAX_TRACK_CELLS.toInt()) { "bad gap size" }
        }
        return cells
    }

    private fun writeGapStream(
        writer: CellWriter,
        stream: ElementStream,
        size: Int,
        forward: Boolean,
    ) {
        val end = writer.position + size
        val fixed = fixedGapCells(ElementStream(stream.position, stream.content))
        var declared = 0
        var isFirst = true
        while (stream.next()) {
            if (stream.type == GAP_LENGTH) {
                declared = stream.value * 2
                continue
            }
            val sampleBits = stream.value
            val sample = stream.takeBits(sampleBits)
            ensure(sampleBits > 0) { "empty gap sample" }
            val left = end - writer.position
            val cells =
                when {
                    forward && stream.isAtEnd() -> left
                    forward -> if (declared == 0) sampleBits else declared
                    isFirst && declared != 0 && fixed != size -> size - (fixed - declared)
                    declared == 0 -> size - fixed
                    else -> declared
                }.coerceIn(0, left)
            writer.writeMfm(data, sample, sampleBits, if (forward) 0 else -cells, cells)
            declared = 0
            isFirst = false
        }
        while (writer.position < end) writer.writeZero()
    }

    /** Elements of a block: a type, a number and, for most types, that many bits or bytes after it. */
    private inner class ElementStream(start: Int, val content: TrackData) {
        var position = start
            private set
        var type = 0
            private set
        var value = 0
            private set

        /** Moves to the next element, or returns false on the end mark. */
        fun next(): Boolean {
            val header = byteAt(position++)
            type = header and 0x1F
            value = 0
            repeat(header shr 5) { value = (value shl 8) or byteAt(position++) }
            ensure(value in 0..MAX_TRACK_CELLS.toInt()) { "bad element size" }
            return type != ELEMENT_END
        }

        fun isAtEnd() = byteAt(position) and 0x1F == ELEMENT_END

        /** Skips the [bits] stored after the element and returns where they start. */
        fun takeBits(bits: Int): Int {
            val start = position
            position += (bits + 7) / 8
            ensure(position <= content.end) { "truncated element" }
            return start
        }

        private fun byteAt(offset: Int): Int {
            ensure(offset in content.start until content.end) { "truncated element" }
            return data[offset].toInt() and 0xFF
        }
    }

    private class CellWriter(size: Int) {
        val cells = ByteArray(size)
        var position = 0
            private set
        private var lastBit = 0

        fun writeZero() {
            cells[position++] = 0
        }

        fun writeRaw(
            source: ByteArray,
            start: Int,
            count: Int,
        ) {
            for (i in 0 until count) cells[position++] = bit(source, start, i).toByte()
            if (count > 0) lastBit = cells[position - 1].toInt()
        }

        /** Encodes [count] cells of the [patternBits] at [start], repeated, from cell [offset] of the pattern on. */
        fun writeMfm(
            source: ByteArray,
            start: Int,
            patternBits: Int,
            offset: Int,
            count: Int,
        ) {
            if (count == 0) return
            val patternCells = patternBits * 2
            var cell = Math.floorMod(offset, patternCells)
            repeat(count) {
                val bit = bit(source, start, cell shr 1)
                if (cell and 1 == 1) {
                    cells[position++] = bit.toByte()
                    lastBit = bit
                } else {
                    cells[position++] = if (lastBit or bit == 0) 1 else 0
                }
                if (++cell == patternCells) cell = 0
            }
        }

        private fun bit(
            source: ByteArray,
            start: Int,
            index: Int,
        ) = (source[start + (index shr 3)].toInt() shr (7 - (index and 7))) and 1
    }

    private fun int(offset: Int): Int =
        (data[offset].toInt() and 0xFF shl 24) or
            (data[offset + 1].toInt() and 0xFF shl 16) or
            (data[offset + 2].toInt() and 0xFF shl 8) or
            (data[offset + 3].toInt() and 0xFF)

    private fun crc(
        offset: Int,
        size: Int,
    ) = CRC32().apply { update(data, offset, size) }.value.toInt()

    /** The checksum of a record is taken with its own field zeroed. */
    private fun recordCrc(
        start: Int,
        size: Int,
    ) = CRC32().apply {
        update(data, start, 8)
        update(ByteArray(4))
        update(data, start + RECORD_HEADER_SIZE, size - RECORD_HEADER_SIZE)
    }.value.toInt()

    private inline fun ensure(
        condition: Boolean,
        message: () -> String,
    ) {
        if (!condition) throw InvalidIpfException(message())
    }

    private companion object {
        const val RECORD_CAPS = 0x43415053
        const val RECORD_INFO = 0x494E464F
        const val RECORD_IMAGE = 0x494D4745
        const val RECORD_DATA = 0x44415441
        const val RECORD_HEADER_SIZE = 12
        const val INFO_SIZE = 96
        const val IMAGE_SIZE = 80
        const val DATA_SIZE = 28
        const val BLOCK_SIZE = 32

        const val MEDIA_FLOPPY = 1
        const val ENCODER_CAPS = 1
        const val ENCODER_SPS = 2
        const val DENSITY_UNFORMATTED = 1
        const val MAX_CYLINDER = 83
        const val MAX_TRACK_CELLS = 250_000L

        const val ENCODING_MFM = 1
        const val ENCODING_RAW = 2
        const val FLAG_FORWARD_GAP = 1
        const val FLAG_BACKWARD_GAP = 2
        const val FLAG_GAP_STREAMS = 3
        const val FLAG_SIZES_IN_BITS = 4
        const val MIN_GAP_CELLS = 8
        const val INDEX_MARGIN = 16

        const val ELEMENT_END = 0
        const val DATA_SYNC = 1
        const val DATA_BYTES = 2
        const val DATA_GAP = 3
        const val DATA_RAW = 4
        const val GAP_LENGTH = 1
        const val GAP_SAMPLE = 2
    }
}
