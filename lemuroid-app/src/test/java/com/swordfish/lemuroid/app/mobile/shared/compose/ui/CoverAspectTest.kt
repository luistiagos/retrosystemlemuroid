package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// romsrepository docs/backlog/2026-12-12-estrategia-metadados-e-capas.md §14.62
class CoverAspectTest {
    @Test
    fun portraitCoversKeepTheCrop() {
        assertFalse(CoverAspect.isWide(300f, 400f))
        assertFalse(CoverAspect.isWide(450f, 500f))
    }

    @Test
    fun squareAndNearSquareCdCasesKeepTheCrop() {
        assertFalse(CoverAspect.isWide(500f, 500f))
        // Dreamcast case, 1.03
        assertFalse(CoverAspect.isWide(515f, 500f))
        assertFalse(CoverAspect.isWide(109f, 100f))
    }

    @Test
    fun screensAndWideBoxesAreShownWhole() {
        assertTrue(CoverAspect.isWide(110f, 100f))
        // 4:3 title/in-game screen
        assertTrue(CoverAspect.isWide(640f, 480f))
        // DOS 320x200
        assertTrue(CoverAspect.isWide(320f, 200f))
        // US SNES box
        assertTrue(CoverAspect.isWide(700f, 500f))
    }

    @Test
    fun unknownSizesKeepTheCrop() {
        assertFalse(CoverAspect.isWide(0f, 0f))
        assertFalse(CoverAspect.isWide(640f, 0f))
        assertFalse(CoverAspect.isWide(-1f, -1f))
        assertFalse(CoverAspect.isWide(Float.NaN, Float.NaN))
    }
}
