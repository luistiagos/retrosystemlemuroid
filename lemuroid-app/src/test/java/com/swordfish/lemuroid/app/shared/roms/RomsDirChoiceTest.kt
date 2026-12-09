package com.swordfish.lemuroid.app.shared.roms

import com.swordfish.lemuroid.lib.storage.RomsDirChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RomsDirChoiceTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun volume(name: String): File = tmp.newFolder(name, "Android", "data", "pkg", "files")

    private fun choose(
        stored: File?,
        volumes: List<File>,
        free: Map<File, Long>,
        saf: Boolean = false,
        userPinned: Boolean = false,
    ) = RomsDirChoice.choose(
        stored = stored,
        volumes = volumes,
        userSelectedSaf = saf,
        freeBytes = { free[it] ?: 0L },
        fallback = File(tmp.root, "fallback"),
        userPinned = userPinned,
    )

    @Test
    fun savedChoiceSurvivesFreeSpaceInversion() {
        val primary = volume("primary")
        val sd = volume("sd")
        val first = choose(null, listOf(primary, sd), mapOf(primary to 1L, sd to 9L))
        assertEquals(File(sd, "roms"), first.dir)
        assertTrue(first.persist)

        // The bug: next launch, primary has more free space and the dir jumped back.
        val second = choose(first.dir, listOf(primary, sd), mapOf(primary to 9L, sd to 1L))
        assertEquals(first.dir, second.dir)
        assertFalse(second.persist)
    }

    @Test
    fun missingSavedVolumeFallsBackToPrimaryWithoutOverwritingTheChoice() {
        val primary = volume("primary")
        val sd = volume("sd")
        val saved = File(sd, "roms")

        val unplugged = choose(saved, listOf(primary), mapOf(primary to 9L))
        assertEquals(File(primary, "roms"), unplugged.dir)
        assertFalse(unplugged.persist)

        val back = choose(saved, listOf(primary, sd), mapOf(primary to 9L, sd to 1L))
        assertEquals(saved, back.dir)
    }

    @Test
    fun upgradeKeepsTheVolumeThatAlreadyHoldsTheLibrary() {
        val primary = volume("primary")
        val sd = volume("sd")
        File(primary, "roms").mkdirs()

        val result = choose(null, listOf(primary, sd), mapOf(primary to 1L, sd to 9L))
        assertEquals(File(primary, "roms"), result.dir)
        assertTrue(result.persist)
    }

    @Test
    fun safSelectionKeepsPrimaryOnFirstDecision() {
        val primary = volume("primary")
        val sd = volume("sd")
        val result = choose(null, listOf(primary, sd), mapOf(primary to 1L, sd to 9L), saf = true)
        assertEquals(File(primary, "roms"), result.dir)
    }

    @Test
    fun noVolumeUsesFallbackAndPersistsNothing() {
        val result = choose(null, emptyList(), emptyMap())
        assertEquals(File(tmp.root, "fallback"), result.dir)
        assertFalse(result.persist)
    }

    @Test
    fun managedRootIsFoundOnAnyVolume() {
        val marker = RomsDirChoice.managedRomsMarker("pkg")
        assertEquals(
            "file:///storage/1A2B-3C4D/Android/data/pkg/files/roms",
            RomsDirChoice.managedRomsRoot("file:///storage/1A2B-3C4D/Android/data/pkg/files/roms/nes/a.nes", marker),
        )
        assertEquals(
            "/storage/emulated/0/Android/data/pkg/files/roms",
            RomsDirChoice.managedRomsRoot("/storage/emulated/0/Android/data/pkg/files/roms/psx/g/g.cue", marker),
        )
        assertNull(RomsDirChoice.managedRomsRoot("file:///storage/emulated/0/Download/a.nes", marker))
        assertNull(RomsDirChoice.managedRomsRoot("file:///storage/x/Android/data/other/files/roms/a.nes", marker))
    }

    @Test
    fun savedPrimaryAutoPromotesOnceWhenLargerRemovableAppears() {
        val primary = volume("primary")
        val usb = volume("usb")

        // First boot without USB drive: saves internal storage.
        val first = choose(null, listOf(primary), mapOf(primary to 177L))
        assertEquals(File(primary, "roms"), first.dir)
        assertTrue(first.persist)

        // USB drive plugged later with more space: promotes once to USB and persists.
        val promoted = choose(first.dir, listOf(primary, usb), mapOf(primary to 177L, usb to 500_000L))
        assertEquals(File(usb, "roms"), promoted.dir)
        assertTrue(promoted.persist)

        // Subsequent launch where primary has more free space: stays on USB, never flaps back.
        val locked = choose(promoted.dir, listOf(primary, usb), mapOf(primary to 500_000L, usb to 100L))
        assertEquals(File(usb, "roms"), locked.dir)
        assertFalse(locked.persist)
    }

    @Test
    fun savedPrimaryDoesNotPromoteToSmallerRemovable() {
        val primary = volume("primary")
        val sd = volume("sd")

        val result = choose(File(primary, "roms"), listOf(primary, sd), mapOf(primary to 100L, sd to 16L))
        assertEquals(File(primary, "roms"), result.dir)
        assertFalse(result.persist)
    }

    @Test
    fun userPinnedPrimaryDoesNotAutoPromoteToLargerRemovable() {
        val primary = volume("primary")
        val usb = volume("usb")

        val result =
            choose(
                stored = File(primary, "roms"),
                volumes = listOf(primary, usb),
                free = mapOf(primary to 1L, usb to 500_000L),
                userPinned = true,
            )
        assertEquals(File(primary, "roms"), result.dir)
        assertFalse(result.persist)
    }

    @Test
    fun missingSavedRemovableUsesOtherLargerRemovableWithoutOverwritingChoice() {
        val primary = volume("primary")
        val hd1 = volume("hd1")
        val hd2 = volume("hd2")
        val saved = File(hd1, "roms")

        val swapped = choose(saved, listOf(primary, hd2), mapOf(primary to 177L, hd2 to 500_000L))
        assertEquals(File(hd2, "roms"), swapped.dir)
        assertFalse(swapped.persist)

        // Original drive plugged back in: saved choice wins again.
        val restored = choose(saved, listOf(primary, hd1, hd2), mapOf(primary to 177L, hd1 to 10L, hd2 to 500_000L))
        assertEquals(saved, restored.dir)
        assertFalse(restored.persist)
    }

    @Test
    fun missingSavedRemovableFallsBackToPrimaryWhenOtherRemovableIsSmaller() {
        val primary = volume("primary")
        val hd1 = volume("hd1")
        val tinyUsb = volume("tiny")

        val swapped = choose(File(hd1, "roms"), listOf(primary, tinyUsb), mapOf(primary to 10_000L, tinyUsb to 367L))
        assertEquals(File(primary, "roms"), swapped.dir)
        assertFalse(swapped.persist)
    }

    @Test
    fun matchVolumeForPathMatchesRootAndSubdirsWithoutPrefixCollision() {
        val primary = File("/storage/emulated/0/Android/data/pkg/files")
        val part1 = File("/storage/AE40-9992/Android/data/pkg/files")
        val part2 = File("/storage/9230-344C/Android/data/pkg/files")
        val volumes = listOf(primary, part1, part2)

        assertEquals(primary, RomsDirChoice.matchVolumeForPath("/storage/emulated/0", volumes))
        assertEquals(primary, RomsDirChoice.matchVolumeForPath("/storage/emulated/0/ROMs", volumes))
        assertEquals(part2, RomsDirChoice.matchVolumeForPath("/storage/9230-344C", volumes))
        assertEquals(part2, RomsDirChoice.matchVolumeForPath("/storage/9230-344C/Games/psx", volumes))
        assertNull(RomsDirChoice.matchVolumeForPath("/storage/9230-344C2", volumes))
        assertNull(RomsDirChoice.matchVolumeForPath("/storage/OTHER-DISK", volumes))
    }

    @Test
    fun matchVolumeForSafTreeIdMatchesPrimaryAndSecondaryVolumes() {
        val primary = File("/storage/emulated/0/Android/data/pkg/files")
        val usb = File("/storage/9230-344C/Android/data/pkg/files")
        val volumes = listOf(primary, usb)

        assertEquals(primary, RomsDirChoice.matchVolumeForSafTreeId("primary:", volumes))
        assertEquals(primary, RomsDirChoice.matchVolumeForSafTreeId("primary:ROMs/psx", volumes))
        assertEquals(usb, RomsDirChoice.matchVolumeForSafTreeId("9230-344C:", volumes))
        assertEquals(usb, RomsDirChoice.matchVolumeForSafTreeId("9230-344C:Games", volumes))
        assertNull(RomsDirChoice.matchVolumeForSafTreeId("UNKNOWN-1234:Games", volumes))
    }

    @Test
    fun resolveManagedDownloadTargetRedirectsPlaceholderOnly() {
        val marker = RomsDirChoice.managedRomsMarker("pkg")
        val primaryRoms = File("/storage/emulated/0/Android/data/pkg/files/roms")
        val usbRoms = File("/storage/9230-344C/Android/data/pkg/files/roms")
        val placeholderOnPrimary = File(File(primaryRoms, "psx"), "Crash.chd")

        val redirected =
            RomsDirChoice.resolveManagedDownloadTarget(
                initialDestFile = placeholderOnPrimary,
                activeRomsDir = usbRoms,
                systemId = "psx",
                fileName = "Crash.chd",
                managedMarker = marker,
                initialFileHasContent = false,
            )
        assertEquals(File(File(usbRoms, "psx"), "Crash.chd"), redirected)

        // Already downloaded on primary: stays put.
        val alreadyOnDisk =
            RomsDirChoice.resolveManagedDownloadTarget(
                initialDestFile = placeholderOnPrimary,
                activeRomsDir = usbRoms,
                systemId = "psx",
                fileName = "Crash.chd",
                managedMarker = marker,
                initialFileHasContent = true,
            )
        assertEquals(placeholderOnPrimary, alreadyOnDisk)

        // Unmanaged user ROM outside Android/data/<pkg>/files/roms: never redirected.
        val unmanaged = File("/storage/emulated/0/Download/Crash.chd")
        val keptUnmanaged =
            RomsDirChoice.resolveManagedDownloadTarget(
                initialDestFile = unmanaged,
                activeRomsDir = usbRoms,
                systemId = "psx",
                fileName = "Crash.chd",
                managedMarker = marker,
                initialFileHasContent = false,
            )
        assertEquals(unmanaged, keptUnmanaged)

        // Already pointing to active volume: unchanged.
        val alreadyOnUsb = File(File(usbRoms, "psx"), "Crash.chd")
        val keptOnUsb =
            RomsDirChoice.resolveManagedDownloadTarget(
                initialDestFile = alreadyOnUsb,
                activeRomsDir = usbRoms,
                systemId = "psx",
                fileName = "Crash.chd",
                managedMarker = marker,
                initialFileHasContent = false,
            )
        assertEquals(alreadyOnUsb, keptOnUsb)
    }

    @Test
    fun displayVolumeLabelExtractsMountRootForManagedPaths() {
        assertEquals(
            "/storage/emulated/0",
            RomsDirChoice.displayVolumeLabel(
                File("/storage/emulated/0/Android/data/pkg/files/roms/psx/Game.chd"),
            ),
        )
        assertEquals(
            "/storage/9230-344C",
            RomsDirChoice.displayVolumeLabel(
                File("/storage/9230-344C/Android/data/pkg/files/roms/psx/Game.chd"),
            ),
        )
        assertEquals(
            File("/mnt/usb/roms").path,
            RomsDirChoice.displayVolumeLabel(File("/mnt/usb/roms/Game.chd")),
        )
    }
}
