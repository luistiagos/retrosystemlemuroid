package com.swordfish.lemuroid.app.shared.game

import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.SystemID
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "Modo dual-core" do Dolphin exposto no menu do jogo do GameCube (TASK-0022 de
 * docs/bugs/aberto/2026-11-26-gamecube-mario-kart-double-dash-trava-tela-dolby-s20-fe/).
 */
class GameSystemGamecubeDualCoreTest {
    private val dolphin: SystemCoreConfig =
        GameSystem.findById(SystemID.GAMECUBE.dbname).systemCoreConfigs.first { it.coreID == CoreID.DOLPHIN }

    @Test
    fun gamecubeExpoeDualCore() {
        val setting = dolphin.exposedSettings.firstOrNull { it.key == KEY }
        assertNotNull("$KEY não exposta: ${dolphin.exposedSettings.map { it.key }}", setting)
        // Sem `values`: o menu usa os do core (enabled|disabled) e mostra um switch (BOOLEAN_SET).
        assertTrue("$KEY não pode fixar valores: ${setting!!.values}", setting.values.isEmpty())
    }

    @Test
    fun gamecubeNaoMudaPadraoDoDualCore() {
        // O padrão continua o do core (enabled): desligar para todos custa ~20% de FPS.
        val defaults = dolphin.defaultSettings.filter { it.key == KEY }
        assertTrue("$KEY não pode estar em defaultSettings: $defaults", defaults.isEmpty())
    }

    private companion object {
        const val KEY = "dolphin_main_cpu_thread"
    }
}
