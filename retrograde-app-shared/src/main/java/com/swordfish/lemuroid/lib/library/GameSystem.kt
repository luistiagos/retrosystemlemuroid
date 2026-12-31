/*
 * GameSystem.kt
 *
 * Copyright (C) 2017 Retrograde Project
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.swordfish.lemuroid.lib.library

import androidx.annotation.StringRes
import com.swordfish.lemuroid.lib.R
import com.swordfish.lemuroid.lib.core.CoreVariable
import java.util.Locale

data class GameSystem(
    val id: SystemID,
    val libretroFullName: String,
    @StringRes
    val titleResId: Int,
    @StringRes
    val shortTitleResId: Int,
    val systemCoreConfigs: List<SystemCoreConfig>,
    val uniqueExtensions: List<String>,
    val scanOptions: ScanOptions = ScanOptions(),
    val supportedExtensions: List<String> = uniqueExtensions,
    val hasMultiDiskSupport: Boolean = false,
    val fastForwardSupport: Boolean = true,
    val hasTouchScreen: Boolean = false,
) {
    companion object {
        private val SYSTEMS =
            listOf(
                GameSystem(
                    SystemID.ATARI2600,
                    "Atari - 2600",
                    R.string.game_system_title_atari2600,
                    R.string.game_system_abbr_atari2600,
                    listOf(
                        SystemCoreConfig(
                            coreID = CoreID.STELLA,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "stella_filter",
                                        R.string.setting_stella_filter,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "disabled",
                                                R.string.value_stella_filter_disabled,
                                            ),
                                            ExposedSetting.Value(
                                                "composite",
                                                R.string.value_stella_filter_composite,
                                            ),
                                            ExposedSetting.Value(
                                                "s-video",
                                                R.string.value_stella_filter_svideo,
                                            ),
                                            ExposedSetting.Value("rgb", R.string.value_stella_filter_rgb),
                                            ExposedSetting.Value(
                                                "badly adjusted",
                                                R.string.value_stella_filter_badlyadjusted,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "stella_crop_hoverscan",
                                        R.string.setting_stella_crop_hoverscan,
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.ATARI_2600),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("a26"),
                ),
                GameSystem(
                    SystemID.NES,
                    "Nintendo - Nintendo Entertainment System",
                    R.string.game_system_title_nes,
                    R.string.game_system_abbr_nes,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FCEUMM,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "fceumm_overscan_h",
                                        R.string.setting_fceumm_overscan_h,
                                    ),
                                    ExposedSetting(
                                        "fceumm_overscan_v",
                                        R.string.setting_fceumm_overscan_v,
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "fceumm_nospritelimit",
                                        R.string.setting_fceumm_nospritelimit,
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.NES),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("nes"),
                ),
                GameSystem(
                    SystemID.FDS,
                    "Nintendo - Family Computer Disk System",
                    R.string.game_system_title_fds,
                    R.string.game_system_abbr_fds,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FCEUMM,
                            requiredBIOSFiles = listOf("disksys.rom"),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.FDS),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("fds"),
                    supportedExtensions = listOf("fds", "zip"),
                    hasMultiDiskSupport = true,
                ),
                GameSystem(
                    SystemID.SNES,
                    "Nintendo - Super Nintendo Entertainment System",
                    R.string.game_system_title_snes,
                    R.string.game_system_abbr_snes,
                    listOf(
                        SystemCoreConfig(
                            CoreID.SNES9X,
                            // Version 0 may contain auto-states created while .fig/.swc/.bs
                            // archives were incorrectly passed to Snes9x as raw ZIP files.
                            statesVersion = 1,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.SNES),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("smc", "sfc"),
                    // Snes9x advertises smc|sfc|swc|fig|bs|st. Keep .st out because it
                    // conflicts with Atari ST, but accept the other native SNES dump formats
                    // (including copier formats like gd3/gd7/dx2/ufo) so single-ROM ZIPs are extracted
                    // before being handed to the core.
                    supportedExtensions = listOf("smc", "sfc", "swc", "fig", "bs", "gd3", "gd7", "dx2", "ufo"),
                ),
                GameSystem(
                    SystemID.SMS,
                    "Sega - Master System - Mark III",
                    R.string.game_system_title_sms,
                    R.string.game_system_abbr_sms,
                    listOf(
                        SystemCoreConfig(
                            CoreID.GENESIS_PLUS_GX,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "genesis_plus_gx_blargg_ntsc_filter",
                                        R.string.setting_genesis_plus_gx_blargg_ntsc_filter,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "disabled",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_disabled,
                                            ),
                                            ExposedSetting.Value(
                                                "monochrome",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_monochrome,
                                            ),
                                            ExposedSetting.Value(
                                                "composite",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_composite,
                                            ),
                                            ExposedSetting.Value(
                                                "svideo",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_svideo,
                                            ),
                                            ExposedSetting.Value(
                                                "rgb",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_rgb,
                                            ),
                                        ),
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "genesis_plus_gx_no_sprite_limit",
                                        R.string.setting_genesis_plus_gx_no_sprite_limit,
                                    ),
                                    ExposedSetting(
                                        "genesis_plus_gx_overscan",
                                        R.string.setting_genesis_plus_gx_overscan,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "disabled",
                                                R.string.value_genesis_plus_gx_overscan_disabled,
                                            ),
                                            ExposedSetting.Value(
                                                "top/bottom",
                                                R.string.value_genesis_plus_gx_overscan_topbottom,
                                            ),
                                            ExposedSetting.Value(
                                                "left/right",
                                                R.string.value_genesis_plus_gx_overscan_leftright,
                                            ),
                                            ExposedSetting.Value(
                                                "full",
                                                R.string.value_genesis_plus_gx_overscan_full,
                                            ),
                                        ),
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.SMS),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("sms"),
                ),
                GameSystem(
                    SystemID.GENESIS,
                    "Sega - Mega Drive - Genesis",
                    R.string.game_system_title_genesis,
                    R.string.game_system_abbr_genesis,
                    listOf(
                        SystemCoreConfig(
                            CoreID.GENESIS_PLUS_GX,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "genesis_plus_gx_blargg_ntsc_filter",
                                        R.string.setting_genesis_plus_gx_blargg_ntsc_filter,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "disabled",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_disabled,
                                            ),
                                            ExposedSetting.Value(
                                                "monochrome",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_monochrome,
                                            ),
                                            ExposedSetting.Value(
                                                "composite",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_composite,
                                            ),
                                            ExposedSetting.Value(
                                                "svideo",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_svideo,
                                            ),
                                            ExposedSetting.Value(
                                                "rgb",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_rgb,
                                            ),
                                        ),
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "genesis_plus_gx_no_sprite_limit",
                                        R.string.setting_genesis_plus_gx_no_sprite_limit,
                                    ),
                                    ExposedSetting(
                                        "genesis_plus_gx_overscan",
                                        R.string.setting_genesis_plus_gx_overscan,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "disabled",
                                                R.string.value_genesis_plus_gx_overscan_disabled,
                                            ),
                                            ExposedSetting.Value(
                                                "top/bottom",
                                                R.string.value_genesis_plus_gx_overscan_topbottom,
                                            ),
                                            ExposedSetting.Value(
                                                "left/right",
                                                R.string.value_genesis_plus_gx_overscan_leftright,
                                            ),
                                            ExposedSetting.Value(
                                                "full",
                                                R.string.value_genesis_plus_gx_overscan_full,
                                            ),
                                        ),
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to
                                        arrayListOf(
                                            ControllerConfigs.GENESIS_6,
                                            ControllerConfigs.GENESIS_3,
                                        ),
                                    1 to
                                        arrayListOf(
                                            ControllerConfigs.GENESIS_6,
                                            ControllerConfigs.GENESIS_3,
                                        ),
                                    2 to
                                        arrayListOf(
                                            ControllerConfigs.GENESIS_6,
                                            ControllerConfigs.GENESIS_3,
                                        ),
                                    3 to
                                        arrayListOf(
                                            ControllerConfigs.GENESIS_6,
                                            ControllerConfigs.GENESIS_3,
                                        ),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("gen", "smd", "md"),
                ),
                GameSystem(
                    SystemID.SEGACD,
                    "Sega - Mega-CD - Sega CD",
                    R.string.game_system_title_scd,
                    R.string.game_system_abbr_scd,
                    listOf(
                        SystemCoreConfig(
                            CoreID.GENESIS_PLUS_GX,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "genesis_plus_gx_blargg_ntsc_filter",
                                        R.string.setting_genesis_plus_gx_blargg_ntsc_filter,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "disabled",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_disabled,
                                            ),
                                            ExposedSetting.Value(
                                                "monochrome",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_monochrome,
                                            ),
                                            ExposedSetting.Value(
                                                "composite",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_composite,
                                            ),
                                            ExposedSetting.Value(
                                                "svideo",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_svideo,
                                            ),
                                            ExposedSetting.Value(
                                                "rgb",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_rgb,
                                            ),
                                        ),
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "genesis_plus_gx_no_sprite_limit",
                                        R.string.setting_genesis_plus_gx_no_sprite_limit,
                                    ),
                                    ExposedSetting(
                                        "genesis_plus_gx_overscan",
                                        R.string.setting_genesis_plus_gx_overscan,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "disabled",
                                                R.string.value_genesis_plus_gx_overscan_disabled,
                                            ),
                                            ExposedSetting.Value(
                                                "top/bottom",
                                                R.string.value_genesis_plus_gx_overscan_topbottom,
                                            ),
                                            ExposedSetting.Value(
                                                "left/right",
                                                R.string.value_genesis_plus_gx_overscan_leftright,
                                            ),
                                            ExposedSetting.Value(
                                                "full",
                                                R.string.value_genesis_plus_gx_overscan_full,
                                            ),
                                        ),
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to
                                        arrayListOf(
                                            ControllerConfigs.GENESIS_6,
                                            ControllerConfigs.GENESIS_3,
                                        ),
                                    1 to
                                        arrayListOf(
                                            ControllerConfigs.GENESIS_6,
                                            ControllerConfigs.GENESIS_3,
                                        ),
                                    2 to
                                        arrayListOf(
                                            ControllerConfigs.GENESIS_6,
                                            ControllerConfigs.GENESIS_3,
                                        ),
                                    3 to
                                        arrayListOf(
                                            ControllerConfigs.GENESIS_6,
                                            ControllerConfigs.GENESIS_3,
                                        ),
                                ),
                            regionalBIOSFiles =
                                mapOf(
                                    "Europe" to "bios_CD_E.bin",
                                    "Japan" to "bios_CD_J.bin",
                                    "USA" to "bios_CD_U.bin",
                                ),
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndSupportedExtensions = true,
                            scanBySimilarSerial = true,
                        ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("cue", "iso", "chd"),
                ),
                GameSystem(
                    SystemID.GG,
                    "Sega - Game Gear",
                    R.string.game_system_title_gg,
                    R.string.game_system_abbr_gg,
                    listOf(
                        SystemCoreConfig(
                            CoreID.GENESIS_PLUS_GX,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "genesis_plus_gx_lcd_filter",
                                        R.string.setting_genesis_plus_gx_lcd_filter,
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "genesis_plus_gx_no_sprite_limit",
                                        R.string.setting_genesis_plus_gx_no_sprite_limit,
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.GG),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("gg"),
                ),
                GameSystem(
                    SystemID.GB,
                    "Nintendo - Game Boy",
                    R.string.game_system_title_gb,
                    R.string.game_system_abbr_gb,
                    listOf(
                        SystemCoreConfig(
                            CoreID.GAMBATTE,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "gambatte_gb_colorization",
                                        R.string.setting_gambatte_gb_colorization,
                                    ),
                                    ExposedSetting(
                                        "gambatte_gb_internal_palette",
                                        R.string.setting_gambatte_gb_internal_palette,
                                    ),
                                    ExposedSetting(
                                        "gambatte_mix_frames",
                                        R.string.setting_gambatte_mix_frames,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "disabled",
                                                R.string.value_gambatte_mix_frames_disabled,
                                            ),
                                            ExposedSetting.Value(
                                                "mix",
                                                R.string.value_gambatte_mix_frames_mix,
                                            ),
                                            ExposedSetting.Value(
                                                "lcd_ghosting",
                                                R.string.value_gambatte_mix_frames_lcd_ghosting,
                                            ),
                                            ExposedSetting.Value(
                                                "lcd_ghosting_fast",
                                                R.string.value_gambatte_mix_frames_lcd_ghosting_fast,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "gambatte_dark_filter_level",
                                        R.string.setting_gambatte_dark_filter_level,
                                    ),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("gambatte_gb_colorization", "internal"),
                                    CoreVariable("gambatte_gb_internal_palette", "GB - Pocket"),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.GB),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("gb"),
                ),
                GameSystem(
                    SystemID.GBC,
                    "Nintendo - Game Boy Color",
                    R.string.game_system_title_gbc,
                    R.string.game_system_abbr_gbc,
                    listOf(
                        SystemCoreConfig(
                            CoreID.GAMBATTE,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "gambatte_mix_frames",
                                        R.string.setting_gambatte_mix_frames,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "disabled",
                                                R.string.value_gambatte_mix_frames_disabled,
                                            ),
                                            ExposedSetting.Value(
                                                "mix",
                                                R.string.value_gambatte_mix_frames_mix,
                                            ),
                                            ExposedSetting.Value(
                                                "lcd_ghosting",
                                                R.string.value_gambatte_mix_frames_lcd_ghosting,
                                            ),
                                            ExposedSetting.Value(
                                                "lcd_ghosting_fast",
                                                R.string.value_gambatte_mix_frames_lcd_ghosting_fast,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "gambatte_gbc_color_correction",
                                        R.string.setting_gambatte_gbc_color_correction,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "disabled",
                                                R.string.value_gambatte_gbc_color_correction_disabled,
                                            ),
                                            ExposedSetting.Value(
                                                "always",
                                                R.string.value_gambatte_gbc_color_correction_always,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "gambatte_dark_filter_level",
                                        R.string.setting_gambatte_dark_filter_level,
                                    ),
                                ),
                            rumbleSupported = true,
                            defaultSettings =
                                listOf(
                                    CoreVariable("gambatte_gbc_color_correction", "disabled"),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.GB),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("gbc"),
                ),
                GameSystem(
                    SystemID.GBA,
                    "Nintendo - Game Boy Advance",
                    R.string.game_system_title_gba,
                    R.string.game_system_abbr_gba,
                    listOf(
                        SystemCoreConfig(
                            CoreID.MGBA,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "mgba_solar_sensor_level",
                                        R.string.setting_mgba_solar_sensor_level,
                                    ),
                                    ExposedSetting(
                                        "mgba_interframe_blending",
                                        R.string.setting_mgba_interframe_blending,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "OFF",
                                                R.string.value_mgba_interframe_blending_off,
                                            ),
                                            ExposedSetting.Value(
                                                "mix",
                                                R.string.value_mgba_interframe_blending_mix,
                                            ),
                                            ExposedSetting.Value(
                                                "lcd_ghosting",
                                                R.string.value_mgba_interframe_blending_lcd_ghosting,
                                            ),
                                            ExposedSetting.Value(
                                                "lcd_ghosting_fast",
                                                R.string.value_mgba_interframe_blending_lcd_ghosting_fast,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "mgba_frameskip",
                                        R.string.setting_mgba_frameskip,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "disabled",
                                                R.string.value_mgba_frameskip_disabled,
                                            ),
                                            ExposedSetting.Value("auto", R.string.value_mgba_frameskip_auto),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "mgba_color_correction",
                                        R.string.setting_mgba_color_correction,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "OFF",
                                                R.string.value_mgba_color_correction_off,
                                            ),
                                            ExposedSetting.Value(
                                                "GBA",
                                                R.string.value_mgba_color_correction_gba,
                                            ),
                                        ),
                                    ),
                                ),
                            rumbleSupported = true,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.GBA),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("gba"),
                ),
                GameSystem(
                    SystemID.N64,
                    "Nintendo - Nintendo 64",
                    R.string.game_system_title_n64,
                    R.string.game_system_abbr_n64,
                    listOf(
                        SystemCoreConfig(
                            CoreID.MUPEN64_PLUS_NEXT,
                            exposedSettings =
                                listOf(
                                    // "16:9 adjusted" e o widescreen hack do core: alarga o
                                    // frustum para o jogo RENDERIZAR mais cena, em vez de esticar
                                    // a imagem 4:3. "16:9" puro so estica. O tamanho de render
                                    // usado passa a ser o 169screensize, nao o 43screensize.
                                    ExposedSetting(
                                        "mupen64plus-aspect",
                                        R.string.setting_mupen64plus_aspect,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "4:3",
                                                R.string.value_mupen64plus_aspect_4_3,
                                            ),
                                            ExposedSetting.Value(
                                                "16:9 adjusted",
                                                R.string.value_mupen64plus_aspect_169_adjusted,
                                            ),
                                            ExposedSetting.Value(
                                                "16:9",
                                                R.string.value_mupen64plus_aspect_169,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "mupen64plus-43screensize",
                                        R.string.setting_mupen64plus_43screensize,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "320x240",
                                                R.string.value_resolution_native_320x240,
                                            ),
                                            ExposedSetting.Value(
                                                "640x480",
                                                R.string.value_resolution_2x_640x480,
                                            ),
                                            ExposedSetting.Value(
                                                "960x720",
                                                R.string.value_resolution_3x_960x720,
                                            ),
                                            ExposedSetting.Value(
                                                "1280x960",
                                                R.string.value_resolution_4x_1280x960,
                                            ),
                                            ExposedSetting.Value(
                                                "1440x1080",
                                                R.string.value_resolution_1440x1080,
                                            ),
                                            ExposedSetting.Value(
                                                "1600x1200",
                                                R.string.value_resolution_5x_1600x1200,
                                            ),
                                            ExposedSetting.Value(
                                                "1920x1440",
                                                R.string.value_resolution_6x_1920x1440,
                                            ),
                                            ExposedSetting.Value(
                                                "2240x1680",
                                                R.string.value_resolution_7x_2240x1680,
                                            ),
                                            ExposedSetting.Value(
                                                "2560x1920",
                                                R.string.value_resolution_8x_2560x1920,
                                            ),
                                            ExposedSetting.Value(
                                                "2880x2160",
                                                R.string.value_resolution_9x_2880x2160,
                                            ),
                                            ExposedSetting.Value(
                                                "3200x2400",
                                                R.string.value_resolution_10x_3200x2400,
                                            ),
                                            ExposedSetting.Value(
                                                "3520x2640",
                                                R.string.value_resolution_11x_3520x2640,
                                            ),
                                            ExposedSetting.Value(
                                                "3840x2880",
                                                R.string.value_resolution_12x_3840x2880,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "mupen64plus-169screensize",
                                        R.string.setting_mupen64plus_169screensize,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "640x360",
                                                R.string.value_resolution_640x360,
                                            ),
                                            ExposedSetting.Value(
                                                "960x540",
                                                R.string.value_resolution_960x540,
                                            ),
                                            ExposedSetting.Value(
                                                "1280x720",
                                                R.string.value_resolution_720p_1280x720,
                                            ),
                                            ExposedSetting.Value(
                                                "1366x768",
                                                R.string.value_resolution_1366x768,
                                            ),
                                            ExposedSetting.Value(
                                                "1706x720",
                                                R.string.value_resolution_1706x720,
                                            ),
                                            ExposedSetting.Value(
                                                "1920x810",
                                                R.string.value_resolution_1920x810,
                                            ),
                                            ExposedSetting.Value(
                                                "1920x1080",
                                                R.string.value_resolution_1080p_1920x1080,
                                            ),
                                            ExposedSetting.Value(
                                                "2560x1080",
                                                R.string.value_resolution_2560x1080,
                                            ),
                                            ExposedSetting.Value(
                                                "2560x1440",
                                                R.string.value_resolution_1440p_2560x1440,
                                            ),
                                            ExposedSetting.Value(
                                                "3414x1440",
                                                R.string.value_resolution_3414x1440,
                                            ),
                                            ExposedSetting.Value(
                                                "5120x1440",
                                                R.string.value_resolution_5120x1440,
                                            ),
                                            ExposedSetting.Value(
                                                "3840x2160",
                                                R.string.value_resolution_4k_3840x2160,
                                            ),
                                            ExposedSetting.Value(
                                                "4096x2160",
                                                R.string.value_resolution_4096x2160,
                                            ),
                                            ExposedSetting.Value(
                                                "5120x2160",
                                                R.string.value_resolution_5120x2160,
                                            ),
                                            ExposedSetting.Value(
                                                "7680x2160",
                                                R.string.value_resolution_7680x2160,
                                            ),
                                            ExposedSetting.Value(
                                                "7680x3240",
                                                R.string.value_resolution_7680x3240,
                                            ),
                                            ExposedSetting.Value(
                                                "7680x4320",
                                                R.string.value_resolution_8k_7680x4320,
                                            ),
                                            ExposedSetting.Value(
                                                "10240x4320",
                                                R.string.value_resolution_10240x4320,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "mupen64plus-cpucore",
                                        R.string.setting_mupen64plus_cpucore,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "dynamic_recompiler",
                                                R.string.value_mupen64plus_cpucore_dynamicrecompiler,
                                            ),
                                            ExposedSetting.Value(
                                                "pure_interpreter",
                                                R.string.value_mupen64plus_cpucore_pureinterpreter,
                                            ),
                                            ExposedSetting.Value(
                                                "cached_interpreter",
                                                R.string.value_mupen64plus_cpucore_cachedinterpreter,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "mupen64plus-BilinearMode",
                                        R.string.setting_mupen64plus_BilinearMode,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "standard",
                                                R.string.value_mupen64plus_bilinearmode_standard,
                                            ),
                                            ExposedSetting.Value(
                                                "3point",
                                                R.string.value_mupen64plus_bilinearmode_3point,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "mupen64plus-pak1",
                                        R.string.setting_mupen64plus_pak1,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "memory",
                                                R.string.value_mupen64plus_mupen64plus_pak1_memory,
                                            ),
                                            ExposedSetting.Value(
                                                "rumble",
                                                R.string.value_mupen64plus_mupen64plus_pak1_rumble,
                                            ),
                                            ExposedSetting.Value(
                                                "none",
                                                R.string.value_mupen64plus_mupen64plus_pak1_none,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "mupen64plus-pak2",
                                        R.string.setting_mupen64plus_pak2,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "none",
                                                R.string.value_mupen64plus_mupen64plus_pak2_none,
                                            ),
                                            ExposedSetting.Value(
                                                "rumble",
                                                R.string.value_mupen64plus_mupen64plus_pak2_rumble,
                                            ),
                                        ),
                                    ),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("mupen64plus-43screensize", "320x240"),
                                    CoreVariable("mupen64plus-FrameDuping", "True"),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.N64),
                                ),
                            rumbleSupported = true,
                            skipDuplicateFrames = false,
                        ),
                    ),
                    uniqueExtensions = listOf("n64", "z64"),
                ),
                GameSystem(
                    SystemID.PSX,
                    "Sony - PlayStation",
                    R.string.game_system_title_psx,
                    R.string.game_system_abbr_psx,
                    listOf(
                        SystemCoreConfig(
                            CoreID.PCSX_REARMED,
                            controllerConfigs =
                                hashMapOf(
                                    0 to
                                        arrayListOf(
                                            ControllerConfigs.PSX_STANDARD,
                                            ControllerConfigs.PSX_DUALSHOCK,
                                        ),
                                    1 to
                                        arrayListOf(
                                            ControllerConfigs.PSX_STANDARD,
                                            ControllerConfigs.PSX_DUALSHOCK,
                                        ),
                                    2 to
                                        arrayListOf(
                                            ControllerConfigs.PSX_STANDARD,
                                            ControllerConfigs.PSX_DUALSHOCK,
                                        ),
                                    3 to
                                        arrayListOf(
                                            ControllerConfigs.PSX_STANDARD,
                                            ControllerConfigs.PSX_DUALSHOCK,
                                        ),
                                ),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "pcsx_rearmed_frameskip",
                                        R.string.setting_pcsx_rearmed_frameskip,
                                    ),
                                    ExposedSetting(
                                        "pcsx_rearmed_neon_enhancement_enable",
                                        R.string.setting_pcsx_rearmed_internal_resolution,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "disabled",
                                                R.string.value_resolution_native,
                                            ),
                                            ExposedSetting.Value(
                                                "enabled",
                                                R.string.value_resolution_2x,
                                            ),
                                        ),
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "pcsx_rearmed_drc",
                                        R.string.setting_pcsx_rearmed_drc,
                                    ),
                                ),
                            // Resolução interna nativa explícita: não depender do default do .so.
                            defaultSettings =
                                listOf(
                                    CoreVariable("pcsx_rearmed_drc", "disabled"),
                                    CoreVariable("pcsx_rearmed_neon_enhancement_enable", "disabled"),
                                ),
                            rumbleSupported = true,
                            supportsLibretroVFS = true,
                            skipDuplicateFrames = false,
                        ),
                    ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("iso", "pbp", "chd", "cue", "m3u"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    hasMultiDiskSupport = true,
                ),
                GameSystem(
                    SystemID.PSP,
                    "Sony - PlayStation Portable",
                    R.string.game_system_title_psp,
                    R.string.game_system_abbr_psp,
                    listOf(
                        SystemCoreConfig(
                            CoreID.PPSSPP,
                            defaultSettings =
                                listOf(
                                    CoreVariable("ppsspp_frame_duplication", "enabled"),
                                ),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "ppsspp_auto_frameskip",
                                        R.string.setting_ppsspp_auto_frameskip,
                                    ),
                                    ExposedSetting(
                                        "ppsspp_frameskip",
                                        R.string.setting_mgba_frameskip,
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "ppsspp_cpu_core",
                                        R.string.setting_ppsspp_cpu_core,
                                        arrayListOf(
                                            ExposedSetting.Value("JIT", R.string.value_ppsspp_cpu_core_jit),
                                            ExposedSetting.Value(
                                                "IR JIT",
                                                R.string.value_ppsspp_cpu_core_irjit,
                                            ),
                                            ExposedSetting.Value(
                                                "Interpreter",
                                                R.string.value_ppsspp_cpu_core_interpreter,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "ppsspp_internal_resolution",
                                        R.string.setting_ppsspp_internal_resolution,
                                    ),
                                    ExposedSetting(
                                        "ppsspp_texture_scaling_level",
                                        R.string.setting_ppsspp_texture_scaling_level,
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.PSP),
                                ),
                            supportsLibretroVFS = true,
                        ),
                    ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("iso", "cso", "pbp"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                ),
                GameSystem(
                    SystemID.FBNEO,
                    "FBNeo - Arcade Games",
                    R.string.game_system_title_arcade_fbneo,
                    R.string.game_system_abbr_arcade_fbneo,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FBNEO,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "fbneo-frameskip",
                                        R.string.setting_fbneo_frameskip,
                                    ),
                                    ExposedSetting(
                                        "fbneo-cpu-speed-adjust",
                                        R.string.setting_fbneo_cpu_speed_adjust,
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.FB_NEO_6, ControllerConfigs.FB_NEO_4),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("zip"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndFilename = true,
                            scanByPathAndSupportedExtensions = false,
                        ),
                ),
                GameSystem(
                    SystemID.NEOGEO,
                    "SNK Neo Geo",
                    R.string.game_system_title_neogeo,
                    R.string.game_system_abbr_neogeo,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FBNEO,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "fbneo-frameskip",
                                        R.string.setting_fbneo_frameskip,
                                    ),
                                    ExposedSetting(
                                        "fbneo-cpu-speed-adjust",
                                        R.string.setting_fbneo_cpu_speed_adjust,
                                    ),
                                ),
                            requiredBIOSFiles = listOf("neogeo.zip"),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.FB_NEO_4, ControllerConfigs.FB_NEO_6),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("zip"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndFilename = true,
                            scanByPathAndSupportedExtensions = false,
                        ),
                ),
                GameSystem(
                    SystemID.CPS1,
                    "Capcom CPS-1",
                    R.string.game_system_title_cps1,
                    R.string.game_system_abbr_cps1,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FBNEO,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "fbneo-frameskip",
                                        R.string.setting_fbneo_frameskip,
                                    ),
                                    ExposedSetting(
                                        "fbneo-cpu-speed-adjust",
                                        R.string.setting_fbneo_cpu_speed_adjust,
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.FB_NEO_6, ControllerConfigs.FB_NEO_4),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("zip"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndFilename = true,
                            scanByPathAndSupportedExtensions = false,
                        ),
                ),
                GameSystem(
                    SystemID.CPS2,
                    "Capcom CPS-2",
                    R.string.game_system_title_cps2,
                    R.string.game_system_abbr_cps2,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FBNEO,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "fbneo-frameskip",
                                        R.string.setting_fbneo_frameskip,
                                    ),
                                    ExposedSetting(
                                        "fbneo-cpu-speed-adjust",
                                        R.string.setting_fbneo_cpu_speed_adjust,
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.FB_NEO_6, ControllerConfigs.FB_NEO_4),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("zip"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndFilename = true,
                            scanByPathAndSupportedExtensions = false,
                        ),
                ),
                GameSystem(
                    SystemID.CPS3,
                    "Capcom CPS-3",
                    R.string.game_system_title_cps3,
                    R.string.game_system_abbr_cps3,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FBNEO,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "fbneo-frameskip",
                                        R.string.setting_fbneo_frameskip,
                                    ),
                                    ExposedSetting(
                                        "fbneo-cpu-speed-adjust",
                                        R.string.setting_fbneo_cpu_speed_adjust,
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.FB_NEO_6, ControllerConfigs.FB_NEO_4),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("zip"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndFilename = true,
                            scanByPathAndSupportedExtensions = false,
                        ),
                ),
                GameSystem(
                    SystemID.DATAEAST,
                    "Data East Arcade",
                    R.string.game_system_title_dataeast,
                    R.string.game_system_abbr_dataeast,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FBNEO,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "fbneo-frameskip",
                                        R.string.setting_fbneo_frameskip,
                                    ),
                                    ExposedSetting(
                                        "fbneo-cpu-speed-adjust",
                                        R.string.setting_fbneo_cpu_speed_adjust,
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.FB_NEO_6, ControllerConfigs.FB_NEO_4),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("zip"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndFilename = true,
                            scanByPathAndSupportedExtensions = false,
                        ),
                ),
                GameSystem(
                    SystemID.GALAXIAN,
                    "Galaxian Classics",
                    R.string.game_system_title_galaxian,
                    R.string.game_system_abbr_galaxian,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FBNEO,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "fbneo-frameskip",
                                        R.string.setting_fbneo_frameskip,
                                    ),
                                    ExposedSetting(
                                        "fbneo-cpu-speed-adjust",
                                        R.string.setting_fbneo_cpu_speed_adjust,
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.FB_NEO_4, ControllerConfigs.FB_NEO_6),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("zip"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndFilename = true,
                            scanByPathAndSupportedExtensions = false,
                        ),
                ),
                GameSystem(
                    SystemID.TOAPLAN,
                    "Toaplan Arcade",
                    R.string.game_system_title_toaplan,
                    R.string.game_system_abbr_toaplan,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FBNEO,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "fbneo-frameskip",
                                        R.string.setting_fbneo_frameskip,
                                    ),
                                    ExposedSetting(
                                        "fbneo-cpu-speed-adjust",
                                        R.string.setting_fbneo_cpu_speed_adjust,
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.FB_NEO_4, ControllerConfigs.FB_NEO_6),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("zip"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndFilename = true,
                            scanByPathAndSupportedExtensions = false,
                        ),
                ),
                GameSystem(
                    SystemID.TAITO,
                    "Taito Arcade",
                    R.string.game_system_title_taito,
                    R.string.game_system_abbr_taito,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FBNEO,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "fbneo-frameskip",
                                        R.string.setting_fbneo_frameskip,
                                    ),
                                    ExposedSetting(
                                        "fbneo-cpu-speed-adjust",
                                        R.string.setting_fbneo_cpu_speed_adjust,
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.FB_NEO_4, ControllerConfigs.FB_NEO_6),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("zip"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndFilename = true,
                            scanByPathAndSupportedExtensions = false,
                        ),
                ),
                GameSystem(
                    SystemID.PSIKYO,
                    "Psikyo Arcade",
                    R.string.game_system_title_psikyo,
                    R.string.game_system_abbr_psikyo,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FBNEO,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "fbneo-frameskip",
                                        R.string.setting_fbneo_frameskip,
                                    ),
                                    ExposedSetting(
                                        "fbneo-cpu-speed-adjust",
                                        R.string.setting_fbneo_cpu_speed_adjust,
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.FB_NEO_4, ControllerConfigs.FB_NEO_6),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("zip"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndFilename = true,
                            scanByPathAndSupportedExtensions = false,
                        ),
                ),
                GameSystem(
                    SystemID.PGM,
                    "PolyGame Master",
                    R.string.game_system_title_pgm,
                    R.string.game_system_abbr_pgm,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FBNEO,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "fbneo-frameskip",
                                        R.string.setting_fbneo_frameskip,
                                    ),
                                    ExposedSetting(
                                        "fbneo-cpu-speed-adjust",
                                        R.string.setting_fbneo_cpu_speed_adjust,
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.FB_NEO_4, ControllerConfigs.FB_NEO_6),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("zip"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndFilename = true,
                            scanByPathAndSupportedExtensions = false,
                        ),
                ),
                GameSystem(
                    SystemID.KANEKO,
                    "Kaneko Arcade",
                    R.string.game_system_title_kaneko,
                    R.string.game_system_abbr_kaneko,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FBNEO,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "fbneo-frameskip",
                                        R.string.setting_fbneo_frameskip,
                                    ),
                                    ExposedSetting(
                                        "fbneo-cpu-speed-adjust",
                                        R.string.setting_fbneo_cpu_speed_adjust,
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.FB_NEO_4, ControllerConfigs.FB_NEO_6),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("zip"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndFilename = true,
                            scanByPathAndSupportedExtensions = false,
                        ),
                ),
                GameSystem(
                    SystemID.CAVE,
                    "Cave Arcade",
                    R.string.game_system_title_cave,
                    R.string.game_system_abbr_cave,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FBNEO,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "fbneo-frameskip",
                                        R.string.setting_fbneo_frameskip,
                                    ),
                                    ExposedSetting(
                                        "fbneo-cpu-speed-adjust",
                                        R.string.setting_fbneo_cpu_speed_adjust,
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.FB_NEO_4, ControllerConfigs.FB_NEO_6),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("zip"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndFilename = true,
                            scanByPathAndSupportedExtensions = false,
                        ),
                ),
                GameSystem(
                    SystemID.TECHNOS,
                    "Technos Arcade",
                    R.string.game_system_title_technos,
                    R.string.game_system_abbr_technos,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FBNEO,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "fbneo-frameskip",
                                        R.string.setting_fbneo_frameskip,
                                    ),
                                    ExposedSetting(
                                        "fbneo-cpu-speed-adjust",
                                        R.string.setting_fbneo_cpu_speed_adjust,
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.FB_NEO_4, ControllerConfigs.FB_NEO_6),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("zip"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndFilename = true,
                            scanByPathAndSupportedExtensions = false,
                        ),
                ),
                GameSystem(
                    SystemID.SETA,
                    "Seta Arcade",
                    R.string.game_system_title_seta,
                    R.string.game_system_abbr_seta,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FBNEO,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "fbneo-frameskip",
                                        R.string.setting_fbneo_frameskip,
                                    ),
                                    ExposedSetting(
                                        "fbneo-cpu-speed-adjust",
                                        R.string.setting_fbneo_cpu_speed_adjust,
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.FB_NEO_4, ControllerConfigs.FB_NEO_6),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("zip"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndFilename = true,
                            scanByPathAndSupportedExtensions = false,
                        ),
                ),
                GameSystem(
                    SystemID.MAME2003PLUS,
                    "MAME 2003-Plus",
                    R.string.game_system_title_arcade_mame2003_plus,
                    R.string.game_system_abbr_arcade_mame2003_plus,
                    listOf(
                        SystemCoreConfig(
                            CoreID.MAME2003PLUS,
                            statesSupported = false,
                            controllerConfigs =
                                hashMapOf(
                                    0 to
                                        arrayListOf(
                                            ControllerConfigs.MAME_2003_6,
                                            ControllerConfigs.MAME_2003_4,
                                        ),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("zip"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndFilename = true,
                            scanByPathAndSupportedExtensions = false,
                        ),
                ),
                GameSystem(
                    SystemID.MAME289,
                    "MAME 0.289",
                    R.string.game_system_title_arcade_mame289,
                    R.string.game_system_abbr_arcade_mame289,
                    listOf(
                        SystemCoreConfig(
                            CoreID.MAMEARCADE,
                            statesSupported = false,
                            controllerConfigs =
                                hashMapOf(
                                    0 to
                                        arrayListOf(
                                            ControllerConfigs.MAME_2003_6,
                                            ControllerConfigs.MAME_2003_4,
                                        ),
                                    1 to
                                        arrayListOf(
                                            ControllerConfigs.MAME_2003_6,
                                            ControllerConfigs.MAME_2003_4,
                                        ),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("zip", "7z"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndFilename = true,
                            scanByPathAndSupportedExtensions = false,
                        ),
                ),
                GameSystem(
                    SystemID.NDS,
                    "Nintendo - Nintendo DS",
                    R.string.game_system_title_nds,
                    R.string.game_system_abbr_nds,
                    listOf(
                        SystemCoreConfig(
                            CoreID.DESMUME,
                            requiredBIOSFiles = listOf("bios7.bin", "bios9.bin", "firmware.bin"),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "desmume_screens_layout",
                                        R.string.setting_desmume_screens_layout,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "top/bottom",
                                                R.string.value_desmume_screens_layout_topbottom,
                                            ),
                                            ExposedSetting.Value(
                                                "left/right",
                                                R.string.value_desmume_screens_layout_leftright,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "desmume_frameskip",
                                        R.string.setting_desmume_frameskip,
                                    ),
                                    ExposedSetting(
                                        "desmume_internal_resolution",
                                        R.string.setting_desmume_internal_resolution,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "256x192",
                                                R.string.value_resolution_native_256x192,
                                            ),
                                            ExposedSetting.Value(
                                                "512x384",
                                                R.string.value_resolution_2x_512x384,
                                            ),
                                            ExposedSetting.Value(
                                                "768x576",
                                                R.string.value_resolution_3x_768x576,
                                            ),
                                            ExposedSetting.Value(
                                                "1024x768",
                                                R.string.value_resolution_4x_1024x768,
                                            ),
                                            ExposedSetting.Value(
                                                "1280x960",
                                                R.string.value_resolution_5x_1280x960,
                                            ),
                                            ExposedSetting.Value(
                                                "1536x1152",
                                                R.string.value_resolution_6x_1536x1152,
                                            ),
                                            ExposedSetting.Value(
                                                "1792x1344",
                                                R.string.value_resolution_7x_1792x1344,
                                            ),
                                            ExposedSetting.Value(
                                                "2048x1536",
                                                R.string.value_resolution_8x_2048x1536,
                                            ),
                                            ExposedSetting.Value(
                                                "2304x1728",
                                                R.string.value_resolution_9x_2304x1728,
                                            ),
                                            ExposedSetting.Value(
                                                "2560x1920",
                                                R.string.value_resolution_10x_2560x1920,
                                            ),
                                        ),
                                    ),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("desmume_pointer_type", "touch"),
                                    CoreVariable("desmume_frameskip", "1"),
                                    CoreVariable("desmume_internal_resolution", "256x192"),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.DESMUME),
                                ),
                            skipDuplicateFrames = false,
                        ),
                        SystemCoreConfig(
                            CoreID.MELONDS,
                            requiredBIOSFiles = listOf("bios7.bin", "bios9.bin", "firmware.bin"),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "melonds_screen_layout1",
                                        R.string.setting_melonds_screen_layout,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "top-bottom",
                                                R.string.value_melonds_screen_layout_topbottom,
                                            ),
                                            ExposedSetting.Value(
                                                "left-right",
                                                R.string.value_melonds_screen_layout_leftright,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "melonds_mic_input",
                                        R.string.setting_melonds_mic_input,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "microphone",
                                                R.string.value_melonds_mic_input_microphone,
                                            ),
                                            ExposedSetting.Value(
                                                "blow",
                                                R.string.value_melonds_mic_input_blow,
                                            ),
                                        ),
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "melonds_threaded_renderer",
                                        R.string.setting_melonds_threaded_renderer,
                                    ),
                                    ExposedSetting(
                                        "melonds_jit_enable",
                                        R.string.setting_melonds_jit_enable,
                                    ),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("melonds_number_of_screen_layouts", "1"),
                                    CoreVariable("melonds_touch_mode", "Touch"),
                                    CoreVariable("melonds_threaded_renderer", "enabled"),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.MELONDS),
                                ),
                            statesVersion = 2,
                            supportsMicrophone = true,
                        ),
                    ),
                    uniqueExtensions = listOf("nds"),
                    hasTouchScreen = true,
                ),
                GameSystem(
                    SystemID.ATARI7800,
                    "Atari - 7800",
                    R.string.game_system_title_atari7800,
                    R.string.game_system_abbr_atari7800,
                    listOf(
                        SystemCoreConfig(
                            CoreID.PROSYSTEM,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.ATARI7800),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("a78"),
                    supportedExtensions = listOf("bin"),
                ),
                GameSystem(
                    SystemID.ATARI5200,
                    "Atari - 5200",
                    R.string.game_system_title_atari5200,
                    R.string.game_system_abbr_atari5200,
                    listOf(
                        SystemCoreConfig(
                            CoreID.A5200,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.ATARI7800),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("a52"),
                    supportedExtensions = listOf("rom", "bin", "car"),
                ),
                GameSystem(
                    SystemID.LYNX,
                    "Atari - Lynx",
                    R.string.game_system_title_lynx,
                    R.string.game_system_abbr_lynx,
                    listOf(
                        SystemCoreConfig(
                            CoreID.HANDY,
                            requiredBIOSFiles =
                                listOf(
                                    "lynxboot.img",
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.LYNX),
                                ),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "handy_rot",
                                        R.string.setting_handy_rot,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "None",
                                                R.string.value_handy_rot_none,
                                            ),
                                            ExposedSetting.Value(
                                                "90",
                                                R.string.value_handy_rot_90,
                                            ),
                                            ExposedSetting.Value(
                                                "270",
                                                R.string.value_handy_rot_270,
                                            ),
                                        ),
                                    ),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("handy_rot", "None"),
                                    CoreVariable("handy_refresh_rate", "60"),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("lnx"),
                ),
                GameSystem(
                    SystemID.PC_ENGINE,
                    "NEC - PC Engine - TurboGrafx 16",
                    R.string.game_system_title_pce,
                    R.string.game_system_abbr_pce,
                    listOf(
                        SystemCoreConfig(
                            CoreID.MEDNAFEN_PCE_FAST,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.PCE),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("pce"),
                    supportedExtensions = listOf("bin"),
                ),
                GameSystem(
                    SystemID.NGP,
                    "SNK - Neo Geo Pocket",
                    R.string.game_system_title_ngp,
                    R.string.game_system_abbr_ngp,
                    listOf(
                        SystemCoreConfig(
                            CoreID.MEDNAFEN_NGP,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.NGP),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("ngp"),
                ),
                GameSystem(
                    SystemID.NGC,
                    "SNK - Neo Geo Pocket Color",
                    R.string.game_system_title_ngc,
                    R.string.game_system_abbr_ngc,
                    listOf(
                        SystemCoreConfig(
                            CoreID.MEDNAFEN_NGP,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.NGP),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("ngc"),
                ),
                GameSystem(
                    SystemID.WS,
                    "Bandai - WonderSwan",
                    R.string.game_system_title_ws,
                    R.string.game_system_abbr_ws,
                    listOf(
                        SystemCoreConfig(
                            CoreID.MEDNAFEN_WSWAN,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.WS_LANDSCAPE, ControllerConfigs.WS_PORTRAIT),
                                ),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "wswan_rotate_display",
                                        R.string.setting_wswan_rotate_display,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "landscape",
                                                R.string.value_wswan_rotate_display_landscape,
                                            ),
                                            ExposedSetting.Value(
                                                "portrait",
                                                R.string.value_wswan_rotate_display_portrait,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "wswan_mono_palette",
                                        R.string.setting_wswan_mono_palette,
                                    ),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("wswan_rotate_display", "landscape"),
                                    CoreVariable("wswan_mono_palette", "wonderswan"),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("ws"),
                ),
                GameSystem(
                    SystemID.WSC,
                    "Bandai - WonderSwan Color",
                    R.string.game_system_title_wsc,
                    R.string.game_system_abbr_wsc,
                    listOf(
                        SystemCoreConfig(
                            CoreID.MEDNAFEN_WSWAN,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.WS_LANDSCAPE, ControllerConfigs.WS_PORTRAIT),
                                ),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "wswan_rotate_display",
                                        R.string.setting_wswan_rotate_display,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "landscape",
                                                R.string.value_wswan_rotate_display_landscape,
                                            ),
                                            ExposedSetting.Value(
                                                "portrait",
                                                R.string.value_wswan_rotate_display_portrait,
                                            ),
                                        ),
                                    ),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("wswan_rotate_display", "landscape"),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("wsc"),
                ),
                GameSystem(
                    SystemID.DOS,
                    "DOS",
                    R.string.game_system_title_dos,
                    R.string.game_system_abbr_dos,
                    listOf(
                        SystemCoreConfig(
                            CoreID.DOSBOX_PURE,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.DOS_AUTO),
                                ),
                            statesSupported = false,
                        ),
                    ),
                    fastForwardSupport = false,
                    uniqueExtensions = listOf("dosz"),
                    supportedExtensions = listOf("dosz", "zip"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = true,
                            scanByPathAndFilename = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                ),
                GameSystem(
                    SystemID.NINTENDO_3DS,
                    "Nintendo - Nintendo 3DS",
                    R.string.game_system_title_3ds,
                    R.string.game_system_abbr_3ds,
                    listOf(
                        SystemCoreConfig(
                            CoreID.CITRA,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.NINTENDO_3DS),
                                ),
                            defaultSettings =
                                listOf(
                                    // The core is Azahar (CoreID.CITRA kept its name and file).
                                    // On Android it picks Vulkan unless told otherwise, and
                                    // LibretroDroid only speaks GLES: without this key the core
                                    // dies in context_reset. Never expose it. See
                                    // docs/bugs/retest/2026-11-07-3ds-sem-tela-unica-controles-em-coluna-e-imagem-deformada.md
                                    CoreVariable("citra_graphics_api", "OpenGL"),
                                    // User dir = <saves>/Azahar/. AzaharMigrationHandler copies the
                                    // old core's <saves>/Citra/ there, so this must stay pinned.
                                    CoreVariable("citra_use_libretro_save_path", "LibRetro Default"),
                                    // Never "disabled" (the core's bogus default, breaks std::stoi).
                                    // 2x: Azahar GL ran 2x..5x at full speed on the moto g86 (T8).
                                    CoreVariable("citra_resolution_factor", "2"),
                                    CoreVariable("citra_shaders_accurate_mul", "disabled"),
                                    CoreVariable("citra_enable_touch_touchscreen", "enabled"),
                                    CoreVariable("citra_enable_mouse_touchscreen", "disabled"),
                                    CoreVariable("citra_use_disk_shader_cache", "disabled"),
                                    // Same as the core's own default. Spelled out because it is the
                                    // knob CoreCrashFallback flips after the core aborts on a shader
                                    // link failure, and a default nobody can see is a default
                                    // nobody maintains.
                                    CoreVariable("citra_use_hw_shader", "enabled"),
                                ),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "citra_layout_option",
                                        R.string.setting_citra_layout_option,
                                        arrayListOf(
                                            // Keys must be the values the core declares, or
                                            // LemuroidCoreOption drops them from the menu.
                                            ExposedSetting.Value(
                                                "default",
                                                R.string.value_citra_layout_option_topbottom,
                                            ),
                                            // Top screen only. The core turns the touch screen
                                            // off here (emulated_pointer = false), so it is an
                                            // option, never the default. `large_screen` was
                                            // measured and left out: between the pad columns it
                                            // shrinks the top screen and leaves the bottom one
                                            // as a thumbnail too small to touch.
                                            ExposedSetting.Value(
                                                "single_screen",
                                                R.string.value_citra_layout_option_singlescreen,
                                            ),
                                            ExposedSetting.Value(
                                                "side_by_side",
                                                R.string.value_citra_layout_option_sidebyside,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "citra_resolution_factor",
                                        R.string.setting_citra_resolution_factor,
                                    ),
                                    ExposedSetting(
                                        "citra_shaders_accurate_mul",
                                        R.string.setting_citra_use_acc_mul,
                                    ),
                                    // The way out of the SIGTRAP on drivers whose GLSL compiler
                                    // rejects the generated PICA shaders: off means the
                                    // accelerated draw path — and that shader link — never runs.
                                    // `citra_use_acc_geo_shaders` used to sit here and was
                                    // removed: citra_libretro declared it and never read it, so
                                    // the switch did nothing.
                                    ExposedSetting(
                                        "citra_use_hw_shader",
                                        R.string.setting_citra_use_hw_shaders,
                                    ),
                                ),
                            statesSupported = false,
                            supportsLibretroVFS = true,
                            supportedOnlyArchitectures = setOf("arm64-v8a"),
                            // In landscape: controls over the game and the picture stretched to
                            // fill, the owner's choice (2026-11-08). Must match the exposed value
                            // above; GameSystemSingleScreenTest guards that.
                            singleScreenLayout = CoreVariable("citra_layout_option", "single_screen"),
                            // "Stretch" or 16:9 from Settings deformed each screen of top-bottom and
                            // side by side (bug doc above, T6).
                            ignoresScreenAspectRatio = true,
                            // The pad's swap button (T3). Values declared by Azahar 2126.2
                            // ("Prominent 3DS Screen"); the core's own L3 toggle is relative to it.
                            screenSwap = ScreenSwap("citra_swap_screen", "Top", "Bottom"),
                        ),
                        SystemCoreConfig(
                            CoreID.CITRA_LEGACY,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.NINTENDO_3DS),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("citra_use_libretro_save_path", "LibRetro Default"),
                                    CoreVariable("citra_resolution_factor", "1x (Native)"),
                                    CoreVariable("citra_use_acc_mul", "disabled"),
                                    CoreVariable("citra_touch_touchscreen", "enabled"),
                                    CoreVariable("citra_mouse_touchscreen", "disabled"),
                                    CoreVariable("citra_render_touchscreen", "disabled"),
                                    CoreVariable("citra_use_hw_shader_cache", "disabled"),
                                    CoreVariable("citra_use_hw_shaders", "enabled"),
                                ),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "citra_layout_option",
                                        R.string.setting_citra_layout_option,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "Default Top-Bottom Screen",
                                                R.string.value_citra_layout_option_topbottom,
                                            ),
                                            ExposedSetting.Value(
                                                "Single Screen Only",
                                                R.string.value_citra_layout_option_singlescreen,
                                            ),
                                            ExposedSetting.Value(
                                                "Side by Side",
                                                R.string.value_citra_layout_option_sidebyside,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "citra_resolution_factor",
                                        R.string.setting_citra_resolution_factor,
                                    ),
                                    ExposedSetting(
                                        "citra_use_acc_mul",
                                        R.string.setting_citra_use_acc_mul,
                                    ),
                                    ExposedSetting(
                                        "citra_use_hw_shaders",
                                        R.string.setting_citra_use_hw_shaders,
                                    ),
                                ),
                            statesSupported = false,
                            supportsLibretroVFS = true,
                            supportedOnlyArchitectures = setOf("arm64-v8a"),
                            singleScreenLayout = CoreVariable("citra_layout_option", "Single Screen Only"),
                            ignoresScreenAspectRatio = true,
                            screenSwap = ScreenSwap("citra_swap_screen", "Top", "Bottom"),
                            variablesNamespace = "3ds_citra_legacy",
                        ),
                    ),
                    uniqueExtensions = listOf("3ds"),
                    hasTouchScreen = true,
                ),
                GameSystem(
                    SystemID.MSX,
                    "Microsoft - MSX",
                    R.string.game_system_title_msx,
                    R.string.game_system_abbr_msx,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FMSX,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.MSX),
                                    1 to arrayListOf(ControllerConfigs.MSX),
                                ),
                            requiredBIOSFiles =
                                listOf(
                                    "MSX.ROM",
                                    "MSX2.ROM",
                                    "MSX2EXT.ROM",
                                    "MSX2P.ROM",
                                    "MSX2PEXT.ROM",
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("mx1"),
                    supportedExtensions = listOf("rom", "mx1", "mx2", "dsk", "fdi", "cas", "m3u"),
                ),
                GameSystem(
                    SystemID.MSX2,
                    "Microsoft - MSX2",
                    R.string.game_system_title_msx2,
                    R.string.game_system_abbr_msx2,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FMSX,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.MSX),
                                    1 to arrayListOf(ControllerConfigs.MSX),
                                ),
                            requiredBIOSFiles =
                                listOf(
                                    "MSX.ROM",
                                    "MSX2.ROM",
                                    "MSX2EXT.ROM",
                                    "MSX2P.ROM",
                                    "MSX2PEXT.ROM",
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("mx2"),
                    supportedExtensions = listOf("rom", "mx1", "mx2", "dsk", "fdi", "cas", "m3u"),
                ),
                GameSystem(
                    SystemID.SG_1000,
                    "Sega - SG-1000",
                    R.string.game_system_title_sg1000,
                    R.string.game_system_abbr_sg1000,
                    listOf(
                        SystemCoreConfig(
                            CoreID.GENESIS_PLUS_GX,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.SMS),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("sg"),
                ),
                GameSystem(
                    SystemID.SC_3000,
                    "Sega - SC-3000",
                    R.string.game_system_title_sc3000,
                    R.string.game_system_abbr_sc3000,
                    listOf(
                        SystemCoreConfig(
                            CoreID.GENESIS_PLUS_GX,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.SMS),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("sc"),
                ),
                GameSystem(
                    SystemID.COLECOVISION,
                    "Coleco - ColecoVision",
                    R.string.game_system_title_coleco,
                    R.string.game_system_abbr_coleco,
                    listOf(
                        SystemCoreConfig(
                            CoreID.GEARCOLECO,
                            requiredBIOSFiles = listOf("coleco.rom"),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.SMS),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("col"),
                    supportedExtensions = listOf("col", "bin", "rom"),
                ),
                GameSystem(
                    SystemID.PC_ENGINE_CD,
                    "NEC - PC Engine CD - TurboGrafx-CD",
                    R.string.game_system_title_pcecd,
                    R.string.game_system_abbr_pcecd,
                    listOf(
                        SystemCoreConfig(
                            CoreID.MEDNAFEN_PCE_FAST,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.PCE),
                                ),
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndSupportedExtensions = true,
                            scanBySimilarSerial = true,
                        ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("cue", "chd", "iso"),
                ),
                GameSystem(
                    SystemID.VIRTUAL_BOY,
                    "Nintendo - Virtual Boy",
                    R.string.game_system_title_vb,
                    R.string.game_system_abbr_vb,
                    listOf(
                        SystemCoreConfig(
                            CoreID.MEDNAFEN_VB,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.VIRTUAL_BOY),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("vb", "vboy"),
                ),
                GameSystem(
                    SystemID.COMMODORE_64,
                    "Commodore - 64",
                    R.string.game_system_title_c64,
                    R.string.game_system_abbr_c64,
                    listOf(
                        SystemCoreConfig(
                            CoreID.VICE_X64SC,
                            defaultSettings =
                                listOf(
                                    CoreVariable("vice_joyport", "2"),
                                    CoreVariable("vice_mapper_l3", "TOGGLE_VKBD"),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.C64),
                                ),
                            statesSupported = false,
                        ),
                    ),
                    uniqueExtensions = listOf("d64"),
                    supportedExtensions = listOf("d64", "t64", "prg", "p00", "crt", "tap", "nib"),
                ),
                GameSystem(
                    SystemID.ZX_SPECTRUM,
                    "Sinclair - ZX Spectrum",
                    R.string.game_system_title_zxspectrum,
                    R.string.game_system_abbr_zxspectrum,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FUSE,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.NES),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("z80", "tzx"),
                    supportedExtensions = listOf("z80", "tzx", "tap", "sna", "scl", "trd"),
                ),
                GameSystem(
                    SystemID.AMSTRAD_CPC,
                    "Amstrad - CPC",
                    R.string.game_system_title_amstradcpc,
                    R.string.game_system_abbr_amstradcpc,
                    listOf(
                        SystemCoreConfig(
                            CoreID.CAP32,
                            defaultSettings =
                                listOf(
                                    CoreVariable("cap32_retrojoy0", "joystick_port1"),
                                    // SELECT + START toggles the virtual keyboard overlay
                                    CoreVariable("cap32_combokey", "select"),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.AMSTRAD_CPC),
                                ),
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("dsk", "sna", "cpr", "tap"),
                ),
                GameSystem(
                    SystemID.VECTREX,
                    "GCE - Vectrex",
                    R.string.game_system_title_vectrex,
                    R.string.game_system_abbr_vectrex,
                    listOf(
                        SystemCoreConfig(
                            CoreID.VECX,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.VECTREX),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("vecx_use_hw", "Hardware"),
                                    CoreVariable("vecx_scale_x", "0.845"),
                                    CoreVariable("vecx_scale_y", "0.845"),
                                    CoreVariable("vecx_shift_y", "-0.035"),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("vec"),
                    supportedExtensions = listOf("vec", "bin", "gam"),
                ),
                GameSystem(
                    SystemID.INTELLIVISION,
                    "Mattel - Intellivision",
                    R.string.game_system_title_intellivision,
                    R.string.game_system_abbr_intellivision,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FREEINTV,
                            requiredBIOSFiles = listOf("exec.bin", "grom.bin"),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.INTELLIVISION),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("int"),
                    supportedExtensions = listOf("int", "bin", "rom"),
                ),
                GameSystem(
                    SystemID.POKEMON_MINI,
                    "Nintendo - Pokemon Mini",
                    R.string.game_system_title_pokemini,
                    R.string.game_system_abbr_pokemini,
                    listOf(
                        SystemCoreConfig(
                            CoreID.POKEMINI,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.POKEMON_MINI),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("min"),
                ),
                GameSystem(
                    SystemID.SUPERVISION,
                    "Watara - Supervision",
                    R.string.game_system_title_supervision,
                    R.string.game_system_abbr_supervision,
                    listOf(
                        SystemCoreConfig(
                            CoreID.POTATOR,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.GB),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("sv"),
                    supportedExtensions = listOf("sv", "bin"),
                ),
                GameSystem(
                    SystemID.DREAMCAST,
                    "Sega - Dreamcast",
                    R.string.game_system_title_dc,
                    R.string.game_system_abbr_dc,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FLYCAST,
                            requiredBIOSFiles = listOf("dc/dc_boot.bin", "dc/dc_flash.bin"),
                            controllerConfigs =
                                hashMapOf(
                                    0 to
                                        arrayListOf(
                                            ControllerConfigs.DREAMCAST,
                                        ),
                                    1 to
                                        arrayListOf(
                                            ControllerConfigs.DREAMCAST,
                                        ),
                                    2 to
                                        arrayListOf(
                                            ControllerConfigs.DREAMCAST,
                                        ),
                                    3 to
                                        arrayListOf(
                                            ControllerConfigs.DREAMCAST,
                                        ),
                                ),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "reicast_internal_resolution",
                                        R.string.setting_flycast_internal_resolution,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "640x480",
                                                R.string.value_flycast_resolution_native,
                                            ),
                                            ExposedSetting.Value(
                                                "1280x960",
                                                R.string.value_flycast_resolution_2x,
                                            ),
                                            ExposedSetting.Value(
                                                "1920x1440",
                                                R.string.value_flycast_resolution_3x,
                                            ),
                                            ExposedSetting.Value(
                                                "2560x1920",
                                                R.string.value_flycast_resolution_4x,
                                            ),
                                        ),
                                    ),
                                    // Alarga o frustum para o jogo renderizar mais cena. O core
                                    // marca a opcao como "Restart Required": o valor so entra em
                                    // vigor no proximo boot do jogo, porque as variaveis sao
                                    // passadas no LibretroDroid.create(), antes do retro_load_game.
                                    ExposedSetting(
                                        "reicast_widescreen_hack",
                                        R.string.setting_reicast_widescreen_hack,
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    // Cheats por jogo que forcam widescreen em titulos que o
                                    // hack de frustum sozinho nao cobre. Existem para poucos
                                    // jogos, dai ficar no avancado.
                                    ExposedSetting(
                                        "reicast_widescreen_cheats",
                                        R.string.setting_reicast_widescreen_cheats,
                                    ),
                                    ExposedSetting(
                                        "reicast_force_wince",
                                        R.string.setting_reicast_force_wince,
                                    ),
                                    ExposedSetting(
                                        "reicast_emulate_framebuffer",
                                        R.string.setting_reicast_emulate_framebuffer,
                                    ),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("reicast_internal_resolution", "640x480"),
                                    CoreVariable("reicast_anisotropic_filtering", "4"),
                                    // BIOS real (dc_boot.bin/dc_flash.bin ja sao requiredBIOSFiles
                                    // deste core). Ligar o HLE foi testado em 2026-09-03 contra o
                                    // GTA2 e nao mudou nada — segue travando a 9,68 fps — entao
                                    // nao ha ganho que pague o risco de trocar a BIOS real por uma
                                    // HLE incompleta na biblioteca inteira.
                                    CoreVariable("reicast_hle_bios", "disabled"),
                                    // VGA (default do core) deixa tela preta após a licença SEGA
                                    // em jogos sem suporte a cabo VGA (GTA2, Unreal Tournament,
                                    // SF Rush 2049...). TV (RGB) funciona com todos.
                                    CoreVariable("reicast_cable_type", "TV (RGB)"),
                                    CoreVariable("reicast_broadcast", "Default"),
                                    CoreVariable("reicast_enable_dsp", "disabled"),
                                    CoreVariable("reicast_threaded_rendering", "enabled"),
                                ),
                            rumbleSupported = true,
                            statesSupported = true,
                            skipDuplicateFrames = false,
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("chd", "gdi", "cdi", "cue", "iso", "zip"),
                    hasMultiDiskSupport = false,
                ),
                GameSystem(
                    SystemID.NAOMI,
                    "Sega - Naomi",
                    R.string.game_system_title_naomi,
                    R.string.game_system_abbr_naomi,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FLYCAST,
                            requiredBIOSFiles = listOf("dc/naomi.zip"),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.DREAMCAST),
                                    1 to arrayListOf(ControllerConfigs.DREAMCAST),
                                    2 to arrayListOf(ControllerConfigs.DREAMCAST),
                                    3 to arrayListOf(ControllerConfigs.DREAMCAST),
                                ),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "reicast_internal_resolution",
                                        R.string.setting_flycast_internal_resolution,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "640x480",
                                                R.string.value_flycast_resolution_native,
                                            ),
                                            ExposedSetting.Value(
                                                "1280x960",
                                                R.string.value_flycast_resolution_2x,
                                            ),
                                            ExposedSetting.Value(
                                                "1920x1440",
                                                R.string.value_flycast_resolution_3x,
                                            ),
                                            ExposedSetting.Value(
                                                "2560x1920",
                                                R.string.value_flycast_resolution_4x,
                                            ),
                                        ),
                                    ),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("reicast_internal_resolution", "640x480"),
                                    CoreVariable("reicast_anisotropic_filtering", "4"),
                                    CoreVariable("reicast_threaded_rendering", "enabled"),
                                ),
                            rumbleSupported = false,
                            statesSupported = true,
                            skipDuplicateFrames = false,
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndFilename = true,
                            scanByPathAndSupportedExtensions = false,
                        ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("zip", "7z", "bin", "dat", "lst", "chd"),
                    hasMultiDiskSupport = false,
                ),
                GameSystem(
                    SystemID.ATOMISWAVE,
                    "Sammy - Atomiswave",
                    R.string.game_system_title_atomiswave,
                    R.string.game_system_abbr_atomiswave,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FLYCAST,
                            requiredBIOSFiles = listOf("dc/awbios.zip"),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.DREAMCAST),
                                    1 to arrayListOf(ControllerConfigs.DREAMCAST),
                                    2 to arrayListOf(ControllerConfigs.DREAMCAST),
                                    3 to arrayListOf(ControllerConfigs.DREAMCAST),
                                ),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "reicast_internal_resolution",
                                        R.string.setting_flycast_internal_resolution,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "640x480",
                                                R.string.value_flycast_resolution_native,
                                            ),
                                            ExposedSetting.Value(
                                                "1280x960",
                                                R.string.value_flycast_resolution_2x,
                                            ),
                                            ExposedSetting.Value(
                                                "1920x1440",
                                                R.string.value_flycast_resolution_3x,
                                            ),
                                            ExposedSetting.Value(
                                                "2560x1920",
                                                R.string.value_flycast_resolution_4x,
                                            ),
                                        ),
                                    ),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("reicast_internal_resolution", "640x480"),
                                    CoreVariable("reicast_anisotropic_filtering", "4"),
                                    CoreVariable("reicast_threaded_rendering", "enabled"),
                                ),
                            rumbleSupported = false,
                            statesSupported = true,
                            skipDuplicateFrames = false,
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndFilename = true,
                            scanByPathAndSupportedExtensions = false,
                        ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("zip", "7z", "bin", "dat", "lst", "chd"),
                    hasMultiDiskSupport = false,
                ),

                GameSystem(
                    SystemID.THREE_DO,
                    "The 3DO Company - 3DO",
                    R.string.game_system_title_3do,
                    R.string.game_system_abbr_3do,
                    listOf(
                        SystemCoreConfig(
                            CoreID.OPERA,
                            requiredBIOSFiles = listOf("panafz1.bin"),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.THREE_DO),
                                    1 to arrayListOf(ControllerConfigs.THREE_DO),
                                ),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "opera_cpu_overclock",
                                        R.string.setting_opera_cpu_overclock,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "1.0x (12.5Mhz)",
                                                R.string.value_opera_cpu_overclock_1x,
                                            ),
                                            ExposedSetting.Value(
                                                "1.5x (18.75Mhz)",
                                                R.string.value_opera_cpu_overclock_1_5x,
                                            ),
                                            ExposedSetting.Value(
                                                "2.0x (25Mhz)",
                                                R.string.value_opera_cpu_overclock_2x,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "opera_high_resolution",
                                        R.string.setting_opera_internal_resolution,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "disabled",
                                                R.string.value_resolution_native_320x240,
                                            ),
                                            ExposedSetting.Value(
                                                "enabled",
                                                R.string.value_resolution_2x_640x480,
                                            ),
                                        ),
                                    ),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("opera_cpu_overclock", "1.0x (12.5Mhz)"),
                                    CoreVariable("opera_vdlp_pixel_format", "RGB565"),
                                    CoreVariable("opera_high_resolution", "disabled"),
                                ),
                            statesSupported = true,
                            skipDuplicateFrames = false,
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("iso", "chd", "cue", "bin"),
                    hasMultiDiskSupport = false,
                ),

                GameSystem(
                    SystemID.PICO_8,
                    "Lexaloffle PICO-8",
                    R.string.game_system_title_pico8,
                    R.string.game_system_abbr_pico8,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FAKE_08,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.PICO_8),
                                    1 to arrayListOf(ControllerConfigs.PICO_8),
                                ),
                            statesSupported = true,
                            skipDuplicateFrames = false,
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("p8", "png"),
                    hasMultiDiskSupport = false,
                ),

                GameSystem(
                    SystemID.VIRCON32,
                    "Vircon32",
                    R.string.game_system_title_vircon32,
                    R.string.game_system_abbr_vircon32,
                    listOf(
                        SystemCoreConfig(
                            CoreID.VIRCON32,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.VIRCON32),
                                    1 to arrayListOf(ControllerConfigs.VIRCON32),
                                    2 to arrayListOf(ControllerConfigs.VIRCON32),
                                    3 to arrayListOf(ControllerConfigs.VIRCON32),
                                ),
                            statesSupported = true,
                            skipDuplicateFrames = false,
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    uniqueExtensions = listOf("v32"),
                    supportedExtensions = listOf("v32"),
                    hasMultiDiskSupport = false,
                ),

                GameSystem(
                    SystemID.SEGA_32X,
                    "Sega - 32X",
                    R.string.game_system_title_sega32x,
                    R.string.game_system_abbr_sega32x,
                    listOf(
                        SystemCoreConfig(
                            CoreID.PICODRIVE,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.SEGA_32X),
                                    1 to arrayListOf(ControllerConfigs.SEGA_32X),
                                ),
                            statesSupported = true,
                            rumbleSupported = false,
                            skipDuplicateFrames = false,
                            // The sega32x catalog mixes real 32X cartridges with Sega CD / 32X-CD
                            // disc images (.chd). PicoDrive needs the Mega-CD BIOS to boot any CD
                            // image (same BIOS files as the SEGACD system). Declaring them here lets
                            // the existing auto-BIOS download fetch them; cartridge games simply
                            // ignore the BIOS. Without this, CD images fail with "Missing BIOS",
                            // which the launcher misreports as a corrupted ROM.
                            regionalBIOSFiles =
                                mapOf(
                                    "Europe" to "bios_CD_E.bin",
                                    "Japan" to "bios_CD_J.bin",
                                    "USA" to "bios_CD_U.bin",
                                ),
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    uniqueExtensions = listOf("32x"),
                    supportedExtensions = listOf("32x", "bin", "md", "smd", "zip", "chd", "cue", "iso"),
                    hasMultiDiskSupport = true,
                ),
                GameSystem(
                    SystemID.ATARI800,
                    "Atari - 8-bit",
                    R.string.game_system_title_atari800,
                    R.string.game_system_abbr_atari800,
                    listOf(
                        SystemCoreConfig(
                            CoreID.ATARI800,
                            // The atari800 core ships the built-in Altirra OS/BASIC, so no
                            // real BIOS ROMs are required to boot.
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.ATARI800),
                                    1 to arrayListOf(ControllerConfigs.ATARI800),
                                ),
                            statesSupported = true,
                            skipDuplicateFrames = false,
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    uniqueExtensions = listOf(),
                    supportedExtensions =
                        listOf("atr", "xex", "xfd", "atx", "dcm", "cas", "car", "rom", "bin", "com"),
                    hasMultiDiskSupport = false,
                ),
                GameSystem(
                    SystemID.AMSTRAD_GX4000,
                    "Amstrad - GX4000",
                    R.string.game_system_title_gx4000,
                    R.string.game_system_abbr_gx4000,
                    listOf(
                        SystemCoreConfig(
                            CoreID.CAP32,
                            defaultSettings =
                                listOf(
                                    CoreVariable("cap32_model", "6128+ (experimental)"),
                                    CoreVariable("cap32_gfx_colors", "24bit"),
                                    // Map the d-pad to joystick port 1 (the GX4000 had a single joystick port).
                                    CoreVariable("cap32_retrojoy0", "joystick_port1"),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.AMSTRAD_GX4000),
                                ),
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("cpr"),
                ),
                GameSystem(
                    SystemID.MEGADUCK,
                    "Mega Duck",
                    R.string.game_system_title_megaduck,
                    R.string.game_system_abbr_megaduck,
                    listOf(
                        SystemCoreConfig(
                            CoreID.SAMEDUCK,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.MEGADUCK),
                                ),
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    uniqueExtensions = listOf(),
                    // Mega Duck dumps use the generic ".bin" (or ".zip" in the catalog); neither
                    // is a unique extension, so path-based scanning (folder "megaduck/") resolves
                    // them. ".zip" is auto-extracted by the game loader before reaching the core.
                    supportedExtensions = listOf("bin", "zip"),
                ),
                GameSystem(
                    SystemID.CHANNEL_F,
                    "Fairchild - Channel F",
                    R.string.game_system_title_channelf,
                    R.string.game_system_abbr_channelf,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FREECHAF,
                            // FreeChaF cannot boot any game without the two PSU BIOS ROMs.
                            requiredBIOSFiles = listOf("sl31253.bin", "sl31254.bin"),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.CHANNEL_F),
                                    1 to arrayListOf(ControllerConfigs.CHANNEL_F),
                                ),
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = true,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    // ".chf" is the distinctive Channel F extension (safe as unique);
                    // ".bin"/".rom" are generic, and the catalog ships ".zip" — all resolved via
                    // the "channelf/" folder. ".zip" is auto-extracted before reaching the core.
                    uniqueExtensions = listOf("chf"),
                    supportedExtensions = listOf("chf", "bin", "rom", "zip"),
                ),
                GameSystem(
                    SystemID.UZEBOX,
                    "Uzebox",
                    R.string.game_system_title_uzebox,
                    R.string.game_system_abbr_uzebox,
                    listOf(
                        SystemCoreConfig(
                            CoreID.UZEM,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.UZEBOX),
                                    1 to arrayListOf(ControllerConfigs.UZEBOX),
                                ),
                        ),
                    ),
                    // ".uze" is the dedicated Uzebox ROM extension (safe as unique).
                    uniqueExtensions = listOf("uze"),
                ),
                GameSystem(
                    SystemID.LOWRES_NX,
                    "LowRes NX",
                    R.string.game_system_title_lowresnx,
                    R.string.game_system_abbr_lowresnx,
                    listOf(
                        SystemCoreConfig(
                            CoreID.LOWRESNX,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.LOWRES_NX),
                                ),
                        ),
                    ),
                    // ".nx" is the dedicated LowRes NX ROM extension (safe as unique).
                    uniqueExtensions = listOf("nx"),
                ),
                GameSystem(
                    SystemID.ARDUBOY,
                    "Arduboy",
                    R.string.game_system_title_arduboy,
                    R.string.game_system_abbr_arduboy,
                    listOf(
                        SystemCoreConfig(
                            CoreID.ARDUOUS,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.ARDUBOY),
                                ),
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = true,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    // ".arduboy" (packaged) is distinctive (safe as unique); ".hex" (raw) is
                    // generic so it's resolved via the "arduboy/" folder path scan.
                    uniqueExtensions = listOf("arduboy"),
                    supportedExtensions = listOf("arduboy", "hex"),
                ),
                GameSystem(
                    SystemID.GAMECUBE,
                    "Nintendo - GameCube",
                    R.string.game_system_title_gc,
                    R.string.game_system_abbr_gc,
                    listOf(
                        SystemCoreConfig(
                            CoreID.DOLPHIN,
                            // Dolphin boots GameCube titles with an HLE IPL, so no BIOS file
                            // is required (unlike Dreamcast/3DO).
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.GAMECUBE),
                                    1 to arrayListOf(ControllerConfigs.GAMECUBE),
                                    2 to arrayListOf(ControllerConfigs.GAMECUBE),
                                    3 to arrayListOf(ControllerConfigs.GAMECUBE),
                                ),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "dolphin_efb_scale",
                                        R.string.setting_dolphin_internal_resolution,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "1",
                                                R.string.value_resolution_native_640x528,
                                            ),
                                            ExposedSetting.Value(
                                                "2",
                                                R.string.value_resolution_2x_1280x1056,
                                            ),
                                            ExposedSetting.Value(
                                                "3",
                                                R.string.value_resolution_3x_1920x1584,
                                            ),
                                            ExposedSetting.Value(
                                                "4",
                                                R.string.value_resolution_4x_2560x2112,
                                            ),
                                            ExposedSetting.Value(
                                                "5",
                                                R.string.value_resolution_5x_3200x2640,
                                            ),
                                            ExposedSetting.Value(
                                                "6",
                                                R.string.value_resolution_6x_3840x3168,
                                            ),
                                        ),
                                    ),
                                    // Sem `values` (switch) e fora de defaultSettings: o padrão segue o do
                                    // core, ligado. Exposto para quem trava no boot desligar (MKDD no S20 FE,
                                    // docs/bugs/aberto/2026-11-26-gamecube-mario-kart-double-dash-trava-tela-dolby-s20-fe/).
                                    ExposedSetting(
                                        "dolphin_main_cpu_thread",
                                        R.string.setting_dolphin_dual_core,
                                    ),
                                ),
                            // `1` = 1x nativa (640x528), valor lido em execução pelo printRetroVariables
                            // (docs/backlog/arquivados/2026-10-25-suporte-nintendo-wii.md).
                            defaultSettings =
                                listOf(
                                    CoreVariable("dolphin_efb_scale", "1"),
                                ),
                            rumbleSupported = true,
                            statesSupported = true,
                            skipDuplicateFrames = false,
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    uniqueExtensions = listOf(),
                    supportedExtensions =
                        listOf("iso", "gcm", "gcz", "rvz", "ciso", "tgc", "wbfs", "dol", "elf"),
                    hasMultiDiskSupport = false,
                ),
                GameSystem(
                    SystemID.SATURN,
                    "Sega - Saturn",
                    R.string.game_system_title_saturn,
                    R.string.game_system_abbr_saturn,
                    listOf(
                        SystemCoreConfig(
                            CoreID.YABASANSHIRO,
                            // YabaSanshiro declares a single non-optional firmware,
                            // saturn_bios.bin (in system/ root). Auto-downloaded from the
                            // HuggingFace BIOS dataset (see BiosManager.SUPPORTED_BIOS).
                            requiredBIOSFiles = listOf("saturn_bios.bin"),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "yabasanshiro_sh2coretype",
                                        R.string.setting_yabasanshiro_sh2coretype,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "interpreter",
                                                R.string.value_yabasanshiro_sh2coretype_interpreter,
                                            ),
                                            ExposedSetting.Value(
                                                "dynarec",
                                                R.string.value_yabasanshiro_sh2coretype_dynarec,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "yabasanshiro_frameskip",
                                        R.string.setting_yabasanshiro_frameskip,
                                    ),
                                    ExposedSetting(
                                        "yabasanshiro_resolution_mode",
                                        R.string.setting_yabasanshiro_internal_resolution,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "original",
                                                R.string.value_resolution_native,
                                            ),
                                            ExposedSetting.Value(
                                                "2x",
                                                R.string.value_resolution_2x,
                                            ),
                                            ExposedSetting.Value(
                                                "4x",
                                                R.string.value_resolution_4x,
                                            ),
                                            ExposedSetting.Value(
                                                "720p",
                                                R.string.value_resolution_720p,
                                            ),
                                            ExposedSetting.Value(
                                                "1080p",
                                                R.string.value_resolution_1080p,
                                            ),
                                            ExposedSetting.Value(
                                                "4k",
                                                R.string.value_resolution_4k,
                                            ),
                                        ),
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "yabasanshiro_polygon_mode",
                                        R.string.setting_yabasanshiro_polygon_mode,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "perspective_correction",
                                                R.string.value_yabasanshiro_polygon_mode_perspective,
                                            ),
                                            ExposedSetting.Value(
                                                "cpu_tesselation",
                                                R.string.value_yabasanshiro_polygon_mode_cpu,
                                            ),
                                            ExposedSetting.Value(
                                                "gpu_tesselation",
                                                R.string.value_yabasanshiro_polygon_mode_gpu,
                                            ),
                                        ),
                                    ),
                                ),
                            // Fixa a configuração validada no aparelho (moto g86 / Mali-G615), toda
                            // ela igual ao default do próprio core, mas explícita para não depender
                            // de mudança de default num rebuild futuro do .so:
                            //  - `sh2coretype = dynarec`: medido a 60 fps sem crash em Quake, MK II
                            //    e Tomb Raider. O interpretador continua exposto como opção — é a
                            //    primeira coisa a testar se algum aparelho ainda crashar.
                            //  - `polygon_mode`/`rbg_use_compute_shader`: mantêm o core no caminho
                            //    GLES 3.0; os outros valores usam shaders `#version 310 es`
                            //    (tessellation e compute do RBG).
                            //  - `resolution_mode = original`: resolução nativa por padrão; desde
                            //    2026-11-25 o usuário pode subir pelo menu (sem teto, decisão do dono).
                            // A tela preta do Saturn NÃO vinha daqui — era o FBO recriado pelo
                            // LibretroDroid a cada troca de modo de vídeo. Ver
                            // docs/bugs/done/2026-08-13-saturn-tela-preta-yabasanshiro.md
                            defaultSettings =
                                listOf(
                                    CoreVariable("yabasanshiro_sh2coretype", "dynarec"),
                                    CoreVariable("yabasanshiro_resolution_mode", "original"),
                                    CoreVariable("yabasanshiro_polygon_mode", "perspective_correction"),
                                    CoreVariable("yabasanshiro_rbg_use_compute_shader", "disabled"),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.SATURN),
                                    1 to arrayListOf(ControllerConfigs.SATURN),
                                ),
                            rumbleSupported = false,
                            statesSupported = true,
                            skipDuplicateFrames = false,
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("cue", "iso", "chd", "ccd", "mds"),
                    hasMultiDiskSupport = false,
                ),
                GameSystem(
                    SystemID.JAGUAR,
                    "Atari - Jaguar",
                    R.string.game_system_title_jaguar,
                    R.string.game_system_abbr_jaguar,
                    listOf(
                        SystemCoreConfig(
                            CoreID.VIRTUALJAGUAR,
                            // Virtual Jaguar boots most titles with its built-in HLE BIOS,
                            // so no external BIOS file is required.
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.JAGUAR),
                                    1 to arrayListOf(ControllerConfigs.JAGUAR),
                                ),
                            statesSupported = true,
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = true,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    // ".j64" and ".jag" are Jaguar-specific (safe as unique); the generic
                    // extensions are resolved via the "jaguar/" folder path scan.
                    uniqueExtensions = listOf("j64", "jag"),
                    supportedExtensions = listOf("j64", "jag", "rom", "abs", "cof", "bin", "prg"),
                ),
                GameSystem(
                    SystemID.ODYSSEY2,
                    "Magnavox - Odyssey2",
                    R.string.game_system_title_odyssey2,
                    R.string.game_system_abbr_odyssey2,
                    listOf(
                        SystemCoreConfig(
                            CoreID.O2EM,
                            // O2EM requires the console BIOS; o2rom.bin (G7000) is the default.
                            // Auto-downloaded from the HuggingFace BIOS dataset.
                            requiredBIOSFiles = listOf("o2rom.bin"),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.ODYSSEY2),
                                    1 to arrayListOf(ControllerConfigs.ODYSSEY2),
                                ),
                            statesSupported = true,
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    // ".bin" is generic, so Odyssey2 ROMs are resolved via the "odyssey2/"
                    // folder path scan rather than by unique extension.
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("bin"),
                ),
                GameSystem(
                    SystemID.NEOCD,
                    "SNK - Neo Geo CD",
                    R.string.game_system_title_neocd,
                    R.string.game_system_abbr_neocd,
                    listOf(
                        SystemCoreConfig(
                            CoreID.NEOCD,
                            // Stock CDZ BIOS, auto-downloaded from HuggingFace. With the Universe
                            // BIOS CD (uni-bioscd.rom, the previous default) no game ever booted:
                            // the CDZ dashboard stays frozen with an empty TOC. The front/top
                            // loader BIOSes read the disc but stop at "PUSH START BUTTON"; CDZ
                            // boots straight into the game
                            // (docs/bugs/done/2026-10-25-neogeo-cd-jogo-nao-inicia.md).
                            requiredBIOSFiles = listOf("neocd/neocd_z.rom"),
                            // NeoCD lists every BIOS found in system/neocd/ and defaults to the
                            // first one. Users who already downloaded uni-bioscd.rom keep it on
                            // disk, so neocd_bios is pinned instead of trusting directory order.
                            // The speed hacks were forced Off while chasing this bug; they were
                            // not the cause, but stay Off (the libretro defaults).
                            defaultSettings =
                                listOf(
                                    CoreVariable("neocd_bios", "neocd_z.rom (CDZ)"),
                                    CoreVariable("neocd_cdspeedhack", "Off"),
                                    CoreVariable("neocd_loadskip", "Off"),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.NEOCD),
                                    1 to arrayListOf(ControllerConfigs.NEOCD),
                                ),
                            statesSupported = true,
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("cue", "chd"),
                    hasMultiDiskSupport = false,
                ),
                GameSystem(
                    SystemID.AMIGA,
                    "Commodore - Amiga",
                    R.string.game_system_title_amiga,
                    R.string.game_system_abbr_amiga,
                    listOf(
                        SystemCoreConfig(
                            CoreID.PUAE,
                            // PUAE needs a Kickstart ROM in system/. Both A500 (KS 1.3) and
                            // A1200 (KS 3.1) are required so OCS/ECS and AGA titles both run.
                            // Auto-downloaded from the HuggingFace BIOS dataset.
                            requiredBIOSFiles = listOf("kick34005.A500", "kick40068.A1200"),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.AMIGA),
                                    1 to arrayListOf(ControllerConfigs.AMIGA),
                                ),
                            // Analog sticks drive the Amiga mouse; map their press (L3/R3) to the
                            // mouse buttons so mouse-driven intros/cracktros and point-and-click
                            // games (e.g. Workbench, Simon the Sorcerer) are usable from touch.
                            defaultSettings =
                                listOf(
                                    CoreVariable("puae_mapper_l3", "MOUSE_LEFT_BUTTON"),
                                    CoreVariable("puae_mapper_r3", "MOUSE_RIGHT_BUTTON"),
                                ),
                            statesSupported = true,
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = true,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    // Amiga-specific extensions are safe as unique; .m3u handles multi-floppy sets.
                    uniqueExtensions =
                        listOf("adf", "adz", "dms", "fdi", "ipf", "hdf", "hdz", "uae", "lha", "rp9"),
                    supportedExtensions =
                        listOf(
                            "adf", "adz", "dms", "fdi", "ipf", "hdf", "hdz", "uae", "lha", "rp9",
                            "cue", "ccd", "iso", "chd", "m3u",
                        ),
                    hasMultiDiskSupport = true,
                ),
                // Amiga 1200 (AGA) — same PUAE core, forced to the A1200 model. Shares the
                // Amiga touch layout. Unique extensions stay on the base "amiga" system;
                // these model-specific systems are folder-scanned (amiga1200/, etc.).
                GameSystem(
                    SystemID.AMIGA_1200,
                    "Commodore - Amiga",
                    R.string.game_system_title_amiga1200,
                    R.string.game_system_abbr_amiga1200,
                    listOf(
                        SystemCoreConfig(
                            CoreID.PUAE,
                            requiredBIOSFiles = listOf("kick40068.A1200"),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.AMIGA),
                                    1 to arrayListOf(ControllerConfigs.AMIGA),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("puae_model", "A1200"),
                                    CoreVariable("puae_mapper_l3", "MOUSE_LEFT_BUTTON"),
                                    CoreVariable("puae_mapper_r3", "MOUSE_RIGHT_BUTTON"),
                                ),
                            statesSupported = true,
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    uniqueExtensions = listOf(),
                    supportedExtensions =
                        listOf(
                            "adf", "adz", "dms", "fdi", "ipf", "hdf", "hdz", "uae", "lha", "rp9",
                            "cue", "ccd", "iso", "chd", "m3u",
                        ),
                    hasMultiDiskSupport = true,
                ),
                // Amiga CD32 — PUAE forced to the CD32 model (CD-based console gamepad).
                GameSystem(
                    SystemID.AMIGA_CD32,
                    "Commodore - CD32",
                    R.string.game_system_title_amigacd32,
                    R.string.game_system_abbr_amigacd32,
                    listOf(
                        SystemCoreConfig(
                            CoreID.PUAE,
                            requiredBIOSFiles = listOf("kick40060.CD32", "kick40060.CD32.ext"),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.AMIGA),
                                    1 to arrayListOf(ControllerConfigs.AMIGA),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("puae_model", "CD32"),
                                    CoreVariable("puae_mapper_l3", "MOUSE_LEFT_BUTTON"),
                                    CoreVariable("puae_mapper_r3", "MOUSE_RIGHT_BUTTON"),
                                ),
                            statesSupported = true,
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("cue", "ccd", "nrg", "mds", "iso", "chd", "m3u"),
                    hasMultiDiskSupport = false,
                ),
                // Amiga CDTV — PUAE forced to the CDTV model (CD-based, A500-class).
                GameSystem(
                    SystemID.AMIGA_CDTV,
                    "Commodore - CDTV",
                    R.string.game_system_title_amigacdtv,
                    R.string.game_system_abbr_amigacdtv,
                    listOf(
                        SystemCoreConfig(
                            CoreID.PUAE,
                            requiredBIOSFiles = listOf("kick34005.A500", "kick34005.CDTV"),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.AMIGA),
                                    1 to arrayListOf(ControllerConfigs.AMIGA),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("puae_model", "CDTV"),
                                    CoreVariable("puae_mapper_l3", "MOUSE_LEFT_BUTTON"),
                                    CoreVariable("puae_mapper_r3", "MOUSE_RIGHT_BUTTON"),
                                ),
                            statesSupported = true,
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("cue", "ccd", "nrg", "mds", "iso", "chd", "m3u"),
                    hasMultiDiskSupport = false,
                ),
                GameSystem(
                    SystemID.PCFX,
                    "NEC - PC-FX",
                    R.string.game_system_title_pcfx,
                    R.string.game_system_abbr_pcfx,
                    listOf(
                        SystemCoreConfig(
                            CoreID.MEDNAFEN_PCFX,
                            // Beetle PC-FX requires the console BIOS (pcfx.rom) in system/ root.
                            // Auto-downloaded from the HuggingFace BIOS dataset.
                            requiredBIOSFiles = listOf("pcfx.rom"),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.PCFX),
                                    1 to arrayListOf(ControllerConfigs.PCFX),
                                ),
                            statesSupported = true,
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("cue", "ccd", "toc", "chd"),
                    hasMultiDiskSupport = false,
                ),
                GameSystem(
                    SystemID.ATARI_ST,
                    "Atari - ST",
                    R.string.game_system_title_atarist,
                    R.string.game_system_abbr_atarist,
                    listOf(
                        SystemCoreConfig(
                            CoreID.HATARI,
                            // Hatari does not start without tos.img in system/ root ("TOS image not found.
                            // Content cannot be loaded"): this core has no built-in EmuTOS.
                            // Auto-downloaded from the HuggingFace BIOS dataset.
                            requiredBIOSFiles = listOf("tos.img"),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.ATARI_ST),
                                    1 to arrayListOf(ControllerConfigs.ATARI_ST),
                                ),
                            // The core's fast floppy (on by default) makes some disks fail to boot depending on
                            // the random drive position: Rick Dangerous dropped to the ST desktop in 10 of 60
                            // boots with it and in 0 of 60 without it. The price is a longer loading time.
                            defaultSettings =
                                listOf(
                                    CoreVariable("hatari_fastfdc", "false"),
                                    // By default the D-pad moves the ST mouse. L1 switches to the mouse, for the games
                                    // that need it (Lemmings).
                                    CoreVariable("hatari_start_in_mouse_mode", "false"),
                                    CoreVariable("hatari_mapper_l", "TOGGLE_JOYMOUSE"),
                                    // Default: the core's own settings panel, which aborts the process on
                                    // Android 7.1 (FORTIFY: vsprintf). Fire is what starts the games.
                                    CoreVariable("hatari_mapper_start", "JOYSTICK_FIRE"),
                                    // The keyboard button of the touch pad sends X.
                                    CoreVariable("hatari_mapper_x", "TOGGLE_VKBD"),
                                    // Never leave an input on "---" (the default of L3 and of both sticks): on ARM
                                    // the core then sends 0xFF to the ST, which reads it as joystick data. The
                                    // D-pad of a gamepad also arrives as the left stick, so the character would
                                    // jump and shoot by itself.
                                    CoreVariable("hatari_mapper_lu", "JOYSTICK_UP"),
                                    CoreVariable("hatari_mapper_ld", "JOYSTICK_DOWN"),
                                    CoreVariable("hatari_mapper_ll", "JOYSTICK_LEFT"),
                                    CoreVariable("hatari_mapper_lr", "JOYSTICK_RIGHT"),
                                    CoreVariable("hatari_mapper_ru", "JOYSTICK_UP"),
                                    CoreVariable("hatari_mapper_rd", "JOYSTICK_DOWN"),
                                    CoreVariable("hatari_mapper_rl", "JOYSTICK_LEFT"),
                                    CoreVariable("hatari_mapper_rr", "JOYSTICK_RIGHT"),
                                    // The core also gets the first button of the menu shortcut (L3 + R3 or
                                    // Select + Start), so both have a key that does nothing alone: with the
                                    // keyboard or the mouse on them, the D-pad is dead after the menu.
                                    CoreVariable("hatari_mapper_l3", "RETROK_LCTRL"),
                                    CoreVariable("hatari_mapper_select", "RETROK_LCTRL"),
                                ),
                            statesSupported = true,
                            skipDuplicateFrames = false,
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("st", "msa", "stx", "dim", "ipf", "m3u", "zip"),
                    hasMultiDiskSupport = true,
                ),

                GameSystem(
                    SystemID.GAME_WATCH,
                    "Nintendo - Game & Watch",
                    R.string.game_system_title_gw,
                    R.string.game_system_abbr_gw,
                    listOf(
                        SystemCoreConfig(
                            CoreID.GW,
                            // gw core includes all game data in the .mgw ROM; no external BIOS needed.
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.GAME_WATCH),
                                ),
                            statesSupported = true,
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = true,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    // ".mgw" is the Game & Watch ROM format — safe as unique extension.
                    uniqueExtensions = listOf("mgw"),
                    supportedExtensions = listOf("mgw"),
                ),
            )

        private val byIdCache by lazy { mapOf(*SYSTEMS.map { it.id.dbname to it }.toTypedArray()) }
        private val byExtensionCache by lazy {
            val mutableMap = mutableMapOf<String, GameSystem>()
            for (system in SYSTEMS) {
                for (extension in system.uniqueExtensions) {
                    mutableMap[extension.lowercase(Locale.US)] = system
                }
            }
            mutableMap.toMap()
        }

        fun findById(id: String): GameSystem = byIdCache.getValue(id)

        /** Returns the [GameSystem] for [id], or null if the ID is not recognised. */
        fun findByIdOrNull(id: String): GameSystem? = byIdCache[id]

        fun all() = SYSTEMS

        fun getSupportedExtensions(): List<String> {
            return SYSTEMS.flatMap { it.supportedExtensions }
        }

        fun findSystemForCore(coreID: CoreID): List<GameSystem> {
            return all().filter { system -> system.systemCoreConfigs.any { it.coreID == coreID } }
        }

        fun findByUniqueFileExtension(fileExtension: String): GameSystem? =
            byExtensionCache[fileExtension.lowercase(Locale.US)]

        data class ScanOptions(
            val scanByFilename: Boolean = true,
            val scanByUniqueExtension: Boolean = true,
            val scanByPathAndFilename: Boolean = false,
            val scanByPathAndSupportedExtensions: Boolean = true,
            val scanBySimilarSerial: Boolean = false,
        )
    }
}
