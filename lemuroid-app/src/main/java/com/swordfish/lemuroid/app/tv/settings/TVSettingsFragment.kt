package com.swordfish.lemuroid.app.tv.settings

import android.app.AlertDialog
import android.content.Context
import android.os.Bundle
import android.view.InputDevice
import android.view.View
import androidx.leanback.preference.LeanbackPreferenceFragmentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.conta.ContaPortao
import com.swordfish.lemuroid.app.shared.conta.ContaSaida
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.app.shared.library.PendingOperationsMonitor
import com.swordfish.lemuroid.app.shared.settings.SaveSyncPreferences
import com.swordfish.lemuroid.app.shared.settings.SettingsInteractor
import com.swordfish.lemuroid.app.tv.shared.TVAppUpdateDialog
import com.swordfish.lemuroid.common.coroutines.launchOnState
import com.swordfish.lemuroid.common.coroutines.safeCollect
import com.swordfish.lemuroid.common.displayToast
import com.swordfish.lemuroid.common.kotlin.NTuple2
import com.swordfish.lemuroid.lib.library.catalog.CatalogRemovals
import com.swordfish.lemuroid.lib.library.catalog.ManifestQuickLoader
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.savesync.SaveSyncManager
import dagger.android.support.AndroidSupportInjection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import javax.inject.Inject

class TVSettingsFragment : LeanbackPreferenceFragmentCompat() {
    @Inject
    lateinit var settingsInteractor: SettingsInteractor

    @Inject
    lateinit var biosPreferences: BiosPreferences

    @Inject
    lateinit var gamePadPreferencesHelper: GamePadPreferencesHelper

    @Inject
    lateinit var inputDeviceManager: InputDeviceManager

    @Inject
    lateinit var coresSelectionPreferences: CoresSelectionPreferences

    @Inject
    lateinit var saveSyncManager: SaveSyncManager

    @Inject
    lateinit var okHttpClient: OkHttpClient

    lateinit var saveSyncPreferences: SaveSyncPreferences

    override fun onAttach(context: Context) {
        AndroidSupportInjection.inject(this)

        saveSyncPreferences = SaveSyncPreferences(saveSyncManager)

        super.onAttach(context)
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)

        launchOnState(Lifecycle.State.CREATED) {
            val gamePadStatus =
                combine(
                    inputDeviceManager.getGamePadsObservable(),
                    inputDeviceManager.getEnabledInputsObservable(),
                    ::NTuple2,
                )

            gamePadStatus
                .distinctUntilChanged()
                .collect { (pads, enabledPads) -> addGamePadBindingsScreen(pads, enabledPads) }
        }

        launchOnState(Lifecycle.State.RESUMED) {
            inputDeviceManager.getEnabledInputsObservable()
                .distinctUntilChanged()
                .collect { refreshGamePadBindingsScreen(it) }
        }

        launchOnState(Lifecycle.State.RESUMED) {
            getSaveSyncScreen()?.let { screen ->
                PendingOperationsMonitor(requireContext())
                    .anySaveOperationInProgress()
                    .safeCollect { syncInProgress ->
                        saveSyncPreferences.updatePreferences(screen, syncInProgress)
                    }
            }
        }
    }

    override fun onCreatePreferences(
        savedInstanceState: Bundle?,
        rootKey: String?,
    ) {
        preferenceManager.preferenceDataStore =
            SharedPreferencesHelper.getSharedPreferencesDataStore(requireContext())
        setPreferencesFromResource(R.xml.tv_settings, rootKey)

        getCoresSelectionScreen()?.let {
            coresSelectionPreferences.addCoresSelectionPreferences(it)
        }

        getBiosInfoPreferenceScreen()?.let {
            biosPreferences.addBiosPreferences(it)
        }

        getAdvancedSettingsPreferenceScreen()?.let {
            AdvancedSettingsPreferences.updateCachePreferences(it)
        }

        getSaveSyncScreen()?.let {
            if (saveSyncManager.isSupported()) {
                saveSyncPreferences.addSaveSyncPreferences(it)
            }
            it.isVisible = saveSyncManager.isSupported()
        }
    }

    override fun onResume() {
        super.onResume()
        refreshSaveSyncScreen()
        refreshResetCatalogSummary()
        refreshContaPreference()
    }

    private fun getGamePadPreferenceScreen(): PreferenceScreen? {
        return findPreference(resources.getString(R.string.pref_key_open_gamepad_settings))
    }

    private fun getSaveSyncScreen(): PreferenceScreen? {
        return findPreference(resources.getString(R.string.pref_key_open_save_sync_settings))
    }

    private fun getCoresSelectionScreen(): PreferenceScreen? {
        return findPreference(resources.getString(R.string.pref_key_open_cores_selection))
    }

    private fun getBiosInfoPreferenceScreen(): PreferenceScreen? {
        return findPreference(resources.getString(R.string.pref_key_display_bios_info))
    }

    private fun getAdvancedSettingsPreferenceScreen(): PreferenceScreen? {
        return findPreference(resources.getString(R.string.pref_key_advanced_settings))
    }

    private fun getResetCatalogPreference(): Preference? {
        return findPreference(resources.getString(R.string.pref_key_reset_catalog))
    }

    private fun addGamePadBindingsScreen(
        gamePads: List<InputDevice>,
        enabledGamePads: List<InputDevice>,
    ) {
        lifecycleScope.launch {
            getGamePadPreferenceScreen()?.let {
                it.removeAll()
                gamePadPreferencesHelper.addGamePadsPreferencesToScreen(
                    it.context,
                    it,
                    gamePads,
                    enabledGamePads,
                )
            }
        }
    }

    private fun refreshGamePadBindingsScreen(enabledGamePads: List<InputDevice>) {
        lifecycleScope.launch {
            getGamePadPreferenceScreen()?.let {
                gamePadPreferencesHelper.refreshGamePadsPreferencesToScreen(it, enabledGamePads)
            }
        }
    }

    private fun refreshSaveSyncScreen() {
        getSaveSyncScreen()?.let {
            saveSyncPreferences.updatePreferences(it, false)
        }
    }

    override fun onPreferenceTreeClick(preference: Preference): Boolean {
        if (saveSyncPreferences.onPreferenceTreeClick(activity, preference)) {
            return true
        }

        when (preference.key) {
            getString(R.string.pref_key_reset_gamepad_bindings) ->
                lifecycleScope.launch {
                    handleResetGamePadBindings()
                }
            getString(R.string.pref_key_reset_settings) -> handleResetSettings()
            getString(R.string.pref_key_reset_catalog) -> handleResetCatalog()
            getString(R.string.pref_key_conta_sair) -> handleSairDaConta()
            getString(R.string.pref_key_check_update) -> TVAppUpdateDialog(requireActivity()).checkManually()
        }
        return super.onPreferenceTreeClick(preference)
    }

    /** Shows how many games were removed from the catalog, so the action explains itself. */
    private fun refreshResetCatalogSummary() {
        val preference = getResetCatalogPreference() ?: return
        val removed = CatalogRemovals.all(requireContext()).size
        preference.summary = if (removed > 0) {
            getString(R.string.settings_description_reset_catalog_count, removed)
        } else {
            getString(R.string.settings_description_reset_catalog)
        }
    }

    /** "Conta: fu***@exemplo.com" + "Sair da conta" (EA-12); some no canal sem conta. */
    private fun refreshContaPreference() {
        val email = ContaPortao.emailNosAjustes(requireContext())
        findPreference<Preference>(getString(R.string.pref_key_conta_categoria))?.isVisible = email != null
        val preference = findPreference<Preference>(getString(R.string.pref_key_conta_sair)) ?: return
        preference.summary =
            when {
                email == null -> null
                email.isNotEmpty() -> getString(R.string.conta_ajustes_email, email)
                else -> getString(R.string.conta_ajustes_conectado)
            }
    }

    private fun handleSairDaConta() {
        val hostActivity = activity ?: return
        if (hostActivity.isFinishing || hostActivity.isDestroyed) return
        AlertDialog.Builder(hostActivity, R.style.LemuroidTVDialog)
            .setTitle(R.string.conta_ajustes_sair)
            .setMessage(R.string.conta_ajustes_sair_confirmar)
            .setPositiveButton(R.string.conta_ajustes_sair_sim) { _, _ ->
                if (!hostActivity.isFinishing) {
                    ContaSaida.executar(hostActivity, ContaPortao.Destino.TV, okHttpClient)
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun handleResetCatalog() {
        val hostActivity = activity ?: return
        if (hostActivity.isFinishing || hostActivity.isDestroyed) return
        AlertDialog.Builder(hostActivity)
            .setTitle(R.string.settings_title_reset_catalog)
            .setMessage(R.string.settings_reset_catalog_confirm_message)
            .setPositiveButton(R.string.ok) { _, _ -> runCatalogReset() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun runCatalogReset() {
        val appContext = requireContext().applicationContext
        val preference = getResetCatalogPreference()
        preference?.isEnabled = false
        preference?.setSummary(R.string.settings_reset_catalog_in_progress)

        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    CatalogRemovals.clear(appContext)
                    ManifestQuickLoader.forceReload(appContext)
                }
                LibraryIndexScheduler.triggerCatalogQuickLoad(appContext)
                // Only on the happy path: leaving the screen cancels this coroutine, and the
                // reset then finishes on the next launch (the force flag is already persisted).
                appContext.displayToast(R.string.settings_reset_catalog_done)
            } finally {
                if (isAdded) {
                    preference?.isEnabled = true
                    refreshResetCatalogSummary()
                }
            }
        }
    }

    private suspend fun handleResetGamePadBindings() {
        inputDeviceManager.resetAllBindings()
        refreshGamePadBindingsScreen(inputDeviceManager.getGamePadsObservable().first())
    }

    private fun handleResetSettings() {
        settingsInteractor.resetAllSettings()
        activity?.finish()
    }

    @dagger.Module
    class Module
}
