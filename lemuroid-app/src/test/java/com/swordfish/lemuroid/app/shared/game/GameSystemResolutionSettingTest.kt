package com.swordfish.lemuroid.app.shared.game

import com.swordfish.lemuroid.lib.R
import com.swordfish.lemuroid.lib.core.CoreVariable
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.ExposedSetting
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.SystemID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Resolução interna nos sistemas 3D (TASK-0017 de
 * docs/features/aberto/2026-11-25-resolucao-interna-sistemas-3d/) e rótulos (TASK-0019).
 */
class GameSystemResolutionSettingTest {
    private fun config(
        system: SystemID,
        core: CoreID,
    ): SystemCoreConfig = GameSystem.findById(system.dbname).systemCoreConfigs.first { it.coreID == core }

    private fun assertExposes(
        system: SystemID,
        core: CoreID,
        key: String,
    ) {
        val exposed = config(system, core).exposedSettings.map { it.key }
        assertTrue("$key não exposta em ${system.dbname}/$core: $exposed", key in exposed)
    }

    @Test
    fun psxExpoeResolucao() = assertExposes(SystemID.PSX, CoreID.PCSX_REARMED, "pcsx_rearmed_neon_enhancement_enable")

    @Test
    fun gamecubeExpoeResolucao() = assertExposes(SystemID.GAMECUBE, CoreID.DOLPHIN, "dolphin_efb_scale")

    @Test
    fun ndsExpoeResolucao() {
        // Só no DeSmuME, escolhido à mão em Ajustes: o padrão do DS é o melonDS
        // (CoresSelection.getDefaultCoreForSystem), cujo build empacotado não declara resolução.
        assertExposes(SystemID.NDS, CoreID.DESMUME, "desmume_internal_resolution")
    }

    @Test
    fun saturnExpoeResolucao() = assertExposes(SystemID.SATURN, CoreID.YABASANSHIRO, "yabasanshiro_resolution_mode")

    @Test
    fun operaExpoeResolucao() = assertExposes(SystemID.THREE_DO, CoreID.OPERA, "opera_high_resolution")

    private fun native(
        key: String,
        value: String,
    ) = CoreVariable(key, value)

    @Test
    fun padraoNativoNosCinco() {
        val expected =
            listOf(
                Triple(SystemID.PSX, CoreID.PCSX_REARMED, native("pcsx_rearmed_neon_enhancement_enable", "disabled")),
                Triple(SystemID.GAMECUBE, CoreID.DOLPHIN, native("dolphin_efb_scale", "1")),
                Triple(SystemID.NDS, CoreID.DESMUME, native("desmume_internal_resolution", "256x192")),
                Triple(SystemID.SATURN, CoreID.YABASANSHIRO, native("yabasanshiro_resolution_mode", "original")),
                Triple(SystemID.THREE_DO, CoreID.OPERA, native("opera_high_resolution", "disabled")),
            )
        for ((system, core, variable) in expected) {
            val defaults = config(system, core).defaultSettings.filter { it.key == variable.key }
            assertEquals("default de ${variable.key} em ${system.dbname}", listOf(variable), defaults)
        }
    }

    private fun values(
        system: SystemID,
        core: CoreID,
        key: String,
    ): List<ExposedSetting.Value> = config(system, core).exposedSettings.first { it.key == key }.values

    /**
     * Valores que cada core declara, na ordem do core. Capturados em execução no moto g86 (tabela
     * "Valores declarados pelos cores" do design); o DeSmuME foi lido no `.so` arm64 (TASK-0019).
     * Valor do app fora da lista some em silêncio do menu (LemuroidCoreOption.getCorrectExposedSettings).
     */
    private val declared =
        listOf(
            Triple(SystemID.PSX, CoreID.PCSX_REARMED, "pcsx_rearmed_neon_enhancement_enable") to "disabled|enabled",
            Triple(SystemID.GAMECUBE, CoreID.DOLPHIN, "dolphin_efb_scale") to "1|2|3|4|5|6",
            Triple(SystemID.NDS, CoreID.DESMUME, "desmume_internal_resolution") to
                "256x192|512x384|768x576|1024x768|1280x960|1536x1152|1792x1344|2048x1536|2304x1728|2560x1920",
            Triple(SystemID.SATURN, CoreID.YABASANSHIRO, "yabasanshiro_resolution_mode") to
                "original|2x|4x|720p|1080p|4k",
            Triple(SystemID.THREE_DO, CoreID.OPERA, "opera_high_resolution") to "disabled|enabled",
            Triple(SystemID.N64, CoreID.MUPEN64_PLUS_NEXT, "mupen64plus-43screensize") to
                "640x480|320x240|960x720|1280x960|1440x1080|1600x1200|1920x1440|2240x1680|2560x1920|" +
                "2880x2160|3200x2400|3520x2640|3840x2880",
            Triple(SystemID.N64, CoreID.MUPEN64_PLUS_NEXT, "mupen64plus-169screensize") to
                "960x540|640x360|1280x720|1706x720|1366x768|1920x810|1920x1080|2560x1080|2560x1440|" +
                "3414x1440|3840x2160|4096x2160|5120x1440|5120x2160|7680x3240|7680x4320|7680x2160|10240x4320",
        )

    @Test
    fun valoresContidosNosDeclaradosPeloCore() {
        for ((target, list) in declared) {
            val (system, core, key) = target
            val offered = values(system, core, key).map { it.key }
            val expected = list.split("|")
            assertEquals("valor repetido em $key", offered.size, offered.toSet().size)
            // Sem teto (decisão 1 do dono): todos os valores do core, e só eles.
            assertEquals("valores de $key", expected.toSet(), offered.toSet())
        }
    }

    @Test
    fun nativaPrimeiroNoMenu() {
        for ((target, _) in declared) {
            val (system, core, key) = target
            if (key == "mupen64plus-169screensize") continue // o N64 é 4:3: nenhum valor 16:9 é nativo
            val native = config(system, core).defaultSettings.first { it.key == key }.value
            assertEquals("1º valor de $key", native, values(system, core, key).first().key)
        }
    }

    @Test
    fun n64ValoresRotulados() {
        val labels =
            values(SystemID.N64, CoreID.MUPEN64_PLUS_NEXT, "mupen64plus-43screensize")
                .associate { it.key to it.titleId }
        assertEquals(R.string.value_resolution_native_320x240, labels["320x240"])
        assertEquals(R.string.value_resolution_2x_640x480, labels["640x480"])
        assertEquals(R.string.value_resolution_12x_3840x2880, labels["3840x2880"])
        // 4,5x não é múltiplo inteiro: só WxH.
        assertEquals(R.string.value_resolution_1440x1080, labels["1440x1080"])
    }

    @Test
    fun n64ChavesGravadasInalteradas() {
        // A preferência é cv_n64_<chave> com o valor cru: mudar chave ou valor perde a escolha de quem atualiza.
        val n64 = config(SystemID.N64, CoreID.MUPEN64_PLUS_NEXT)
        val keys = n64.exposedSettings.map { it.key }
        assertTrue("mupen64plus-43screensize" in keys)
        assertTrue("mupen64plus-169screensize" in keys)
        assertEquals(
            listOf(CoreVariable("mupen64plus-43screensize", "320x240")),
            n64.defaultSettings.filter { it.key == "mupen64plus-43screensize" },
        )
    }
}
