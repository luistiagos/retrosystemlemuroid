package com.swordfish.touchinput.radial.layouts

import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import com.swordfish.touchinput.radial.controls.LemuroidControlCross
import com.swordfish.touchinput.radial.controls.LemuroidControlFaceButtons
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonKeyboard
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonMenu
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonSelect
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonStart
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.ui.LemuroidButtonForeground
import gg.padkit.PadKitScope
import gg.padkit.ids.Id
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf

/**
 * Atari ST controller layout (Hatari core).
 *
 * What each button does in the core, with the options set for ATARI_ST in GameSystem.kt:
 *   D-pad                   → Joystick directions (in mouse mode, moves the mouse)
 *   RetroPad B (BUTTON_B)   → Fire (in mouse mode, left click)
 *   RetroPad A (BUTTON_A)   → Turbo fire (in mouse mode, right click)
 *   RetroPad START          → Fire, so that Start begins the game
 *   RetroPad L (L1)         → Switches between joystick and mouse (sent by the select button)
 *   RetroPad X (BUTTON_X)   → Virtual keyboard (sent by the keyboard button)
 *
 * SELECT and L3 do nothing: they are the first button of the menu shortcuts and also reach the core.
 * With the virtual keyboard open, the D-pad picks the key and B presses it.
 */
@Composable
fun PadKitScope.AtariSTLeft(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    BaseLayoutLeft(
        settings = settings,
        modifier = modifier,
        primaryDial = { LemuroidControlCross(id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD)) },
        secondaryDials = {
            SecondaryButtonSelect(position = 1, keyCode = KeyEvent.KEYCODE_BUTTON_L1)
            SecondaryButtonKeyboard(settings, keyCode = KeyEvent.KEYCODE_BUTTON_X)
        },
    )
}

@Composable
fun PadKitScope.AtariSTRight(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    BaseLayoutRight(
        settings = settings,
        modifier = modifier,
        primaryDial = {
            LemuroidControlFaceButtons(
                ids =
                    persistentListOf(
                        Id.Key(KeyEvent.KEYCODE_BUTTON_B),
                        Id.Key(KeyEvent.KEYCODE_BUTTON_A),
                    ),
                idsForegrounds =
                    persistentMapOf<Id.Key, @Composable (State<Boolean>) -> Unit>(
                        Id.Key(KeyEvent.KEYCODE_BUTTON_B) to { LemuroidButtonForeground(pressed = it, label = "Fire") },
                        Id.Key(KeyEvent.KEYCODE_BUTTON_A) to { LemuroidButtonForeground(pressed = it, label = "Fire2") },
                    ),
                includeComposite = false,
            )
        },
        secondaryDials = {
            SecondaryButtonStart()
            SecondaryButtonMenu(settings)
        },
    )
}
