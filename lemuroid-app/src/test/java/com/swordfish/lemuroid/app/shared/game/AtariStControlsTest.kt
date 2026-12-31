package com.swordfish.lemuroid.app.shared.game

import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemID
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Hatari's own button defaults do not suit a player: the D-pad moves the ST mouse and Start opens the
 * core's settings panel, which kills the process on Android 7.1 (docs/bugs,
 * 2026-12-29-atari-st-direcional-nao-move-o-personagem-modo-mouse and 2026-12-29-atari-st-start-fecha-o-jogo).
 */
class AtariStControlsTest {
    private val options =
        GameSystem.findById(SystemID.ATARI_ST.dbname).systemCoreConfigs.single()
            .defaultSettings.associate { it.key to it.value }

    @Test
    fun theDpadMovesTheJoystickFromTheStart() {
        assertEquals("false", options["hatari_start_in_mouse_mode"])
    }

    @Test
    fun startBeginsTheGameInsteadOfOpeningThePanelOfTheCore() {
        assertEquals("JOYSTICK_FIRE", options["hatari_mapper_start"])
        assertEquals(emptyList<String>(), options.filterValues { it == "TOGGLE_SETTINGS" }.keys.toList())
    }

    /** In AtariST.kt the keyboard button sends X and the select button sends L1. */
    @Test
    fun theButtonsOfTheTouchPadReachTheKeyboardAndTheMouse() {
        assertEquals("TOGGLE_VKBD", options["hatari_mapper_x"])
        assertEquals("TOGGLE_JOYMOUSE", options["hatari_mapper_l"])
    }

    /**
     * The first button of the menu shortcut (L3 + R3 or Select + Start) also reaches the core. With the
     * keyboard or the mouse on it, the D-pad no longer moves the character after the menu.
     */
    @Test
    fun theMenuShortcutsLeaveTheGameAsItWas() {
        assertEquals("RETROK_LCTRL", options["hatari_mapper_l3"])
        assertEquals("RETROK_LCTRL", options["hatari_mapper_select"])
    }

    /**
     * An input left on "---" sends 0xFF to the ST on ARM, which reads it as joystick data. The core
     * leaves L3 and both sticks like that; the left stick also carries the D-pad of a gamepad.
     */
    @Test
    fun noInputIsLeftWithoutAFunction() {
        val directions =
            mapOf(
                'u' to "JOYSTICK_UP",
                'd' to "JOYSTICK_DOWN",
                'l' to "JOYSTICK_LEFT",
                'r' to "JOYSTICK_RIGHT",
            )

        listOf('l', 'r').forEach { stick ->
            directions.forEach { (direction, function) ->
                assertEquals(function, options["hatari_mapper_$stick$direction"])
            }
        }
        assertEquals(emptyList<String>(), options.filterValues { it == "---" }.keys.toList())
    }
}
