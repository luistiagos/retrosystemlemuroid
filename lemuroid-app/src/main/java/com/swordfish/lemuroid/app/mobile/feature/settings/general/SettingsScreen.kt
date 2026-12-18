package com.swordfish.lemuroid.app.mobile.feature.settings.general

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import androidx.navigation.NavController
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.main.MainRoute
import com.swordfish.lemuroid.app.mobile.feature.main.navigateToRoute
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsList
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSlider
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSwitch
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.indexPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.intPreferenceState
import com.swordfish.lemuroid.app.utils.android.startActivitySafely
import com.swordfish.lemuroid.app.utils.android.stringListResource
import com.swordfish.lemuroid.app.utils.settings.rememberSafePreferenceIndexSettingState
import com.swordfish.lemuroid.common.displayToast
import android.provider.DocumentsContract
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.swordfish.lemuroid.lib.preferences.LocaleHelper

@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel,
    navController: NavController,
    onCheckUpdate: () -> Unit = {},
    contaEmail: String? = null,
    onSairDaConta: () -> Unit = {},
) {
    val state =
        viewModel.uiState
            .collectAsState(SettingsViewModel.State())
            .value

    val scanInProgress =
        viewModel.directoryScanInProgress
            .collectAsState(false)
            .value

    val indexingInProgress =
        viewModel.indexingInProgress
            .collectAsState(false)
            .value

    val context = LocalContext.current
    val catalogRemovalCount by viewModel.catalogRemovalCount.collectAsState()
    val catalogResetInProgress by viewModel.catalogResetInProgress.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.catalogResetCompleted.collect {
            context.displayToast(R.string.settings_reset_catalog_done)
        }
    }

    LemuroidSettingsPage(modifier = modifier) {
        RomsSettings(
            state = state,
            onChangeFolder = { viewModel.changeLocalStorageFolder() },
            indexingInProgress = indexingInProgress,
            scanInProgress = scanInProgress,
            smartStorageUsingRemovable = state.smartStorageUsingRemovable,
            smartStorageUserOverride = state.smartStorageUserOverride,
            smartStorageVolumes = state.smartStorageVolumes,
            catalogRemovalCount = catalogRemovalCount,
            catalogResetInProgress = catalogResetInProgress,
            onResetCatalog = { viewModel.resetCatalog() },
        )
        GeneralSettings()
        InputSettings(navController = navController)
        MiscSettings(
            indexingInProgress = indexingInProgress,
            isSaveSyncSupported = state.isSaveSyncSupported,
            navController = navController,
            onCheckUpdate = onCheckUpdate,
        )
        if (contaEmail != null) {
            ContaSettings(email = contaEmail, onSair = onSairDaConta)
        }
    }
}

/** Conta da Área de Membros (EA-12/13); só no canal com `contaObrigatoria`. */
@Composable
private fun ContaSettings(
    email: String,
    onSair: () -> Unit,
) {
    var confirmVisible by remember { mutableStateOf(false) }

    LemuroidCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.conta_ajustes_categoria)) },
    ) {
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.conta_ajustes_sair)) },
            subtitle = {
                Text(
                    text =
                        if (email.isNotEmpty()) {
                            stringResource(id = R.string.conta_ajustes_email, email)
                        } else {
                            stringResource(id = R.string.conta_ajustes_conectado)
                        },
                )
            },
            onClick = { confirmVisible = true },
        )
    }

    if (confirmVisible) {
        AlertDialog(
            onDismissRequest = { confirmVisible = false },
            title = { Text(stringResource(R.string.conta_ajustes_sair)) },
            text = { Text(stringResource(R.string.conta_ajustes_sair_confirmar)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmVisible = false
                    onSair()
                }) {
                    Text(stringResource(R.string.conta_ajustes_sair_sim))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmVisible = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun MiscSettings(
    indexingInProgress: Boolean,
    isSaveSyncSupported: Boolean,
    navController: NavController,
    onCheckUpdate: () -> Unit,
) {
    LemuroidCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_category_misc)) },
    ) {
        if (isSaveSyncSupported) {
            LemuroidSettingsMenuLink(
                title = { Text(text = stringResource(id = R.string.settings_title_save_sync)) },
                subtitle = {
                    Text(text = stringResource(id = R.string.settings_description_save_sync))
                },
                onClick = { navController.navigateToRoute(MainRoute.SETTINGS_SAVE_SYNC) },
            )
        }
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.settings_title_open_cores_selection)) },
            subtitle = {
                Text(text = stringResource(id = R.string.settings_description_open_cores_selection))
            },
            onClick = { navController.navigateToRoute(MainRoute.SETTINGS_CORES_SELECTION) },
        )
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.settings_title_display_bios_info)) },
            subtitle = {
                Text(text = stringResource(id = R.string.settings_description_display_bios_info))
            },
            enabled = !indexingInProgress,
            onClick = { navController.navigateToRoute(MainRoute.SETTINGS_BIOS) },
        )
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.settings_title_advanced_settings)) },
            subtitle = {
                Text(text = stringResource(id = R.string.settings_description_advanced_settings))
            },
            onClick = { navController.navigateToRoute(MainRoute.SETTINGS_ADVANCED) },
        )
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.transfer_title)) },
            subtitle = {
                Text(text = stringResource(id = R.string.transfer_settings_description))
            },
            onClick = { navController.navigateToRoute(MainRoute.SETTINGS_TRANSFER) },
        )
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.romset_title)) },
            subtitle = {
                Text(text = stringResource(id = R.string.romset_settings_description))
            },
            onClick = { navController.navigateToRoute(MainRoute.SETTINGS_ROMSET) },
        )
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.settings_title_check_update)) },
            subtitle = {
                Text(text = stringResource(id = R.string.settings_description_check_update))
            },
            onClick = onCheckUpdate,
        )
    }
}

@Composable
private fun InputSettings(navController: NavController) {
    LemuroidCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_category_input)) },
    ) {
        LemuroidSettingsList(
            state =
                indexPreferenceState(
                    R.string.pref_key_haptic_feedback_mode,
                    "press",
                    stringListResource(R.array.pref_key_haptic_feedback_mode_values),
                ),
            title = {
                Text(text = stringResource(id = R.string.settings_title_enable_touch_feedback))
            },
            items = stringListResource(R.array.pref_key_haptic_feedback_mode_display_names),
        )
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.settings_title_gamepad_settings)) },
            subtitle = {
                Text(text = stringResource(id = R.string.settings_description_gamepad_settings))
            },
            onClick = { navController.navigateToRoute(MainRoute.SETTINGS_INPUT_DEVICES) },
        )
    }
}

@Composable
private fun GeneralSettings() {
    val context = LocalContext.current
    val hdMode = booleanPreferenceState(R.string.pref_key_hd_mode, false)
    val immersiveMode = booleanPreferenceState(R.string.pref_key_enable_immersive_mode, false)

    val languageValues = LocaleHelper.ALL_VALUES
    val languageState = rememberSafePreferenceIndexSettingState(
        key = LocaleHelper.PREF_KEY,
        values = languageValues,
        defaultValue = LocaleHelper.VALUE_SYSTEM,
        preferences = LocaleHelper.getSharedPreferences(context),
    )
    val languageDisplayNames = listOf(
        stringResource(R.string.language_system),
        stringResource(R.string.language_en),
        stringResource(R.string.language_pt),
    )

    LemuroidCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_category_general)) },
    ) {
        LemuroidSettingsSwitch(
            state = booleanPreferenceState(R.string.pref_key_autosave, true),
            title = { Text(text = stringResource(id = R.string.settings_title_enable_autosave)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_enable_autosave)) },
        )
        LemuroidSettingsSwitch(
            state = booleanPreferenceState(R.string.pref_key_catalog_layout_grid, true),
            title = { Text(text = stringResource(id = R.string.settings_title_catalog_layout_grid)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_catalog_layout_grid)) },
        )
        LemuroidSettingsSwitch(
            state = immersiveMode,
            title = { Text(text = stringResource(id = R.string.settings_title_immersive_mode)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_immersive_mode)) },
        )
        LemuroidSettingsSwitch(
            state = hdMode,
            title = { Text(text = stringResource(id = R.string.settings_title_hd_mode)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_hd_mode)) },
        )
        LemuroidSettingsSlider(
            enabled = hdMode.value,
            state =
                intPreferenceState(
                    key = stringResource(id = R.string.pref_key_hd_mode_quality),
                    default = 2,
                ),
            steps = 1,
            valueRange = 0f..2f,
            title = { Text(text = stringResource(R.string.settings_title_hd_quality)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_hd_quality)) },
        )
        LemuroidSettingsList(
            enabled = !hdMode.value,
            state =
                indexPreferenceState(
                    R.string.pref_key_shader_filter,
                    "auto",
                    stringListResource(R.array.pref_key_shader_filter_values).toList(),
                ),
            title = { Text(text = stringResource(id = R.string.display_filter)) },
            items = stringListResource(R.array.pref_key_shader_filter_display_names),
        )
        LemuroidSettingsList(
            state =
                indexPreferenceState(
                    R.string.pref_key_screen_aspect_ratio,
                    "auto",
                    stringListResource(R.array.pref_key_screen_aspect_ratio_values).toList(),
                ),
            title = { Text(text = stringResource(id = R.string.settings_title_screen_aspect_ratio)) },
            items = stringListResource(R.array.pref_key_screen_aspect_ratio_display_names),
        )
        LemuroidSettingsList(
            state = languageState,
            title = { Text(text = stringResource(id = R.string.settings_title_language)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_language)) },
            items = languageDisplayNames,
            useSelectedValueAsSubtitle = false,
            onItemSelected = { index, _ ->
                LocaleHelper.setLanguage(context, languageValues[index])
                (context as? Activity)?.recreate()
            },
        )
    }
}

@Composable
private fun RomsSettings(
    state: SettingsViewModel.State,
    onChangeFolder: () -> Unit,
    indexingInProgress: Boolean,
    scanInProgress: Boolean,
    smartStorageUsingRemovable: Boolean,
    smartStorageUserOverride: Boolean,
    smartStorageVolumes: List<com.swordfish.lemuroid.lib.storage.SmartStoragePicker.VolumeInfo>,
    catalogRemovalCount: Int,
    catalogResetInProgress: Boolean,
    onResetCatalog: () -> Unit,
) {
    val context = LocalContext.current

    val currentDirectory = state.currentDirectory
    val emptyDirectory = stringResource(R.string.none)

    val currentDirectoryName =
        remember(state.currentDirectory, state.defaultRomsDirPath) {
            when {
                currentDirectory.isNotEmpty() ->
                    runCatching {
                        val treeDocId = DocumentsContract.getTreeDocumentId(Uri.parse(currentDirectory))
                        treeDocId.replace(Regex("^primary:"), "/sdcard/")
                    }.getOrElse {
                        DocumentFile.fromTreeUri(context, Uri.parse(currentDirectory))?.name ?: emptyDirectory
                    }
                state.defaultRomsDirPath.isNotEmpty() -> state.defaultRomsDirPath
                else -> emptyDirectory
            }
        }

    LemuroidCardSettingsGroup(title = { Text(text = stringResource(id = R.string.roms)) }) {
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.directory)) },
            subtitle = { Text(text = currentDirectoryName) },
            action = when {
                currentDirectory.isNotEmpty() -> {
                    {
                        IconButton(
                            onClick = { openSafFolderInFileManager(context, currentDirectory) },
                            enabled = !indexingInProgress,
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderOpen,
                                contentDescription = stringResource(id = R.string.settings_open_folder),
                            )
                        }
                    }
                }
                state.defaultRomsDirPath.isNotEmpty() -> {
                    {
                        IconButton(
                            onClick = { openFolderInFileManager(context, state.defaultRomsDirPath) },
                            enabled = !indexingInProgress,
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderOpen,
                                contentDescription = stringResource(id = R.string.settings_open_folder),
                            )
                        }
                    }
                }
                else -> null
            },
            onClick = { onChangeFolder() },
            enabled = !indexingInProgress,
        )
        if (scanInProgress) {
            LemuroidSettingsMenuLink(
                title = { Text(text = stringResource(id = R.string.stop)) },
                onClick = { LibraryIndexScheduler.cancelLibrarySync(context) },
            )
        } else {
            LemuroidSettingsMenuLink(
                title = { Text(text = stringResource(id = R.string.rescan)) },
                onClick = { LibraryIndexScheduler.scheduleLibrarySync(context) },
                enabled = !indexingInProgress,
            )
        }
        ResetCatalogItem(
            removalCount = catalogRemovalCount,
            resetInProgress = catalogResetInProgress,
            onResetCatalog = onResetCatalog,
        )
        val storageProvidersPrefs = context.getSharedPreferences(com.swordfish.lemuroid.lib.storage.StorageProviderRegistry.PREF_NAME, android.content.Context.MODE_PRIVATE)

        val allFilesState = booleanPreferenceState("all_files", false, storageProvidersPrefs)

        LemuroidSettingsSwitch(
            state = allFilesState,
            title = { Text(text = stringResource(id = com.swordfish.lemuroid.lib.R.string.all_files_storage)) },
            subtitle = { Text(text = stringResource(id = com.swordfish.lemuroid.lib.R.string.all_files_storage_desc)) },
            onCheckedChange = { isChecked ->
                if (isChecked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    if (!Environment.isExternalStorageManager()) {
                        // A tela específica do app não existe em todo firmware, e em Android TV / Fire OS
                        // nenhuma das duas existe — daí o toast e a reversão do switch no fim da cadeia.
                        val appSpecificIntent =
                            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                        val genericIntent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)

                        val opened =
                            context.startActivitySafely(appSpecificIntent) ||
                                context.startActivitySafely(
                                    genericIntent,
                                    R.string.settings_no_all_files_screen,
                                )

                        // Sem tela para conceder a permissão o switch mentiria: ficaria ligado e o
                        // scan não enxergaria nada fora das pastas já acessíveis.
                        if (!opened) allFilesState.value = false
                    }
                }
            }
        )

        // Smart storage info — only shown when the user has not selected a custom directory
        // OR when a removable volume was auto-selected (always informative in that case).
        SmartStorageInfoItem(
            usingRemovable = smartStorageUsingRemovable,
            userOverride = smartStorageUserOverride,
            volumes = smartStorageVolumes,
            defaultRomsDirPath = state.defaultRomsDirPath,
        )

        val streamingPrefs = context.getSharedPreferences(
            "streaming_roms_prefs", android.content.Context.MODE_PRIVATE
        )
        LemuroidSettingsSwitch(
            state = booleanPreferenceState(
                com.swordfish.lemuroid.app.shared.roms.StreamingRomsManager.PREF_WIFI_ONLY,
                true,
                streamingPrefs,
            ),
            title = { Text(text = stringResource(id = R.string.settings_wifi_only_title)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_wifi_only_subtitle)) },
        )
    }
}

/**
 * Brings back the games removed one by one with "excluir do catálogo" in the game context menu.
 * Always visible (not only when something was removed) so a user who wiped part of the catalog
 * on an older session can still find the way back.
 */
@Composable
private fun ResetCatalogItem(
    removalCount: Int,
    resetInProgress: Boolean,
    onResetCatalog: () -> Unit,
) {
    var confirmVisible by remember { mutableStateOf(false) }

    LemuroidSettingsMenuLink(
        title = { Text(text = stringResource(id = R.string.settings_title_reset_catalog)) },
        subtitle = {
            Text(
                text = when {
                    resetInProgress -> stringResource(id = R.string.settings_reset_catalog_in_progress)
                    removalCount > 0 ->
                        stringResource(id = R.string.settings_description_reset_catalog_count, removalCount)
                    else -> stringResource(id = R.string.settings_description_reset_catalog)
                },
            )
        },
        enabled = !resetInProgress,
        onClick = { confirmVisible = true },
    )

    if (confirmVisible) {
        AlertDialog(
            onDismissRequest = { confirmVisible = false },
            title = { Text(stringResource(R.string.settings_title_reset_catalog)) },
            text = { Text(stringResource(R.string.settings_reset_catalog_confirm_message)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmVisible = false
                    onResetCatalog()
                }) {
                    Text(stringResource(R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmVisible = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun SmartStorageInfoItem(
    usingRemovable: Boolean,
    userOverride: Boolean,
    volumes: List<com.swordfish.lemuroid.lib.storage.SmartStoragePicker.VolumeInfo>,
    defaultRomsDirPath: String,
) {
    // Only show the card when there is something noteworthy to display:
    // • a removable volume was auto-selected, OR
    // • multiple volumes exist even if the user overrode the selection
    val hasMultipleVolumes = volumes.size > 1
    if (!hasMultipleVolumes && !usingRemovable) return

    val activeVolume =
        volumes.firstOrNull {
            java.io.File(it.directory, com.swordfish.lemuroid.lib.storage.RomsDirChoice.ROMS_DIR_NAME)
                .absolutePath == defaultRomsDirPath
        }
    val subtitle = when {
        userOverride && !usingRemovable -> stringResource(R.string.settings_smart_storage_user_override)
        usingRemovable -> {
            val removableVol = activeVolume ?: volumes.firstOrNull { it.isRemovable }
            if (removableVol != null)
                stringResource(R.string.settings_smart_storage_active_removable, removableVol.freeSpaceMB)
            else
                stringResource(R.string.settings_smart_storage_desc)
        }
        else -> {
            val primaryVol = activeVolume ?: volumes.firstOrNull { !it.isRemovable }
            if (primaryVol != null)
                stringResource(R.string.settings_smart_storage_active_internal, primaryVol.freeSpaceMB)
            else
                stringResource(R.string.settings_smart_storage_desc)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_smart_storage_title),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun openSafFolderInFileManager(context: android.content.Context, treeUriString: String) {
    try {
        val treeUri = Uri.parse(treeUriString)
        val docUri = DocumentsContract.buildDocumentUriUsingTree(
            treeUri,
            DocumentsContract.getTreeDocumentId(treeUri)
        )
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(docUri, DocumentsContract.Document.MIME_TYPE_DIR)
            addFlags(
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    android.content.Intent.FLAG_ACTIVITY_NEW_TASK
            )
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        context.displayToast(treeUriString, android.widget.Toast.LENGTH_LONG)
    }
}

private fun openFolderInFileManager(context: android.content.Context, path: String) {
    try {
        val externalRoot = android.os.Environment.getExternalStorageDirectory().absolutePath
        val relative = path.removePrefix(externalRoot).removePrefix("/")
        val docUri = android.provider.DocumentsContract.buildDocumentUri(
            "com.android.externalstorage.documents",
            "primary:$relative"
        )
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(docUri, android.provider.DocumentsContract.Document.MIME_TYPE_DIR)
            addFlags(
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    android.content.Intent.FLAG_ACTIVITY_NEW_TASK
            )
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        context.displayToast(path, android.widget.Toast.LENGTH_LONG)
    }
}
