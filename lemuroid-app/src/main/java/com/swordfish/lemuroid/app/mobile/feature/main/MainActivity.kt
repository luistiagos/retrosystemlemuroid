package com.swordfish.lemuroid.app.mobile.feature.main

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.fredporciuncula.flow.preferences.FlowSharedPreferences
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.favorites.FavoritesScreen
import com.swordfish.lemuroid.app.mobile.feature.favorites.FavoritesViewModel
import com.swordfish.lemuroid.app.mobile.feature.games.GamesScreen
import com.swordfish.lemuroid.app.mobile.feature.games.GamesViewModel
import com.swordfish.lemuroid.app.mobile.feature.home.HomeScreen
import com.swordfish.lemuroid.app.mobile.feature.home.HomeViewModel
import com.swordfish.lemuroid.app.mobile.feature.installed.InstalledGameGroupUiModel
import com.swordfish.lemuroid.app.mobile.feature.installed.InstalledGamesScreen
import com.swordfish.lemuroid.app.mobile.feature.installed.InstalledGamesViewModel
import com.swordfish.lemuroid.app.mobile.feature.installed.StorageAvailabilityMonitor
import com.swordfish.lemuroid.app.mobile.feature.search.SearchScreen
import com.swordfish.lemuroid.app.mobile.feature.search.SearchViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.advanced.AdvancedSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.advanced.AdvancedSettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.bios.BiosScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.bios.BiosSettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.coreselection.CoresSelectionScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.coreselection.CoresSelectionViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.general.SettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.general.SettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.inputdevices.InputDevicesSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.inputdevices.InputDevicesSettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.inputdevices.PortAssignmentScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.inputdevices.PortAssignmentViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.romset.RomsetExportScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.romset.RomsetImportScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.romset.RomsetSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.romset.RomsetViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.savesync.SaveSyncSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.savesync.SaveSyncSettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.transfer.TransferExportScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.transfer.TransferImportScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.transfer.TransferSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.transfer.TransferViewModel
import com.swordfish.lemuroid.app.mobile.feature.shortcuts.ShortcutsGenerator
import com.swordfish.lemuroid.app.mobile.feature.systems.MetaSystemsScreen
import com.swordfish.lemuroid.app.mobile.feature.systems.MetaSystemsViewModel
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppTheme
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LocalDimens
import com.swordfish.lemuroid.app.shared.GameInteractor
import com.swordfish.lemuroid.app.shared.conta.ContaPortao
import com.swordfish.lemuroid.app.shared.conta.ContaSaida
import com.swordfish.lemuroid.app.shared.conta.ContaValidacao
import com.swordfish.lemuroid.app.shared.game.BaseGameActivity
import com.swordfish.lemuroid.app.shared.game.CoreCrashFallback
import com.swordfish.lemuroid.app.shared.game.GameLauncher
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
import com.swordfish.lemuroid.app.shared.main.BusyActivity
import com.swordfish.lemuroid.app.shared.main.GameLaunchTaskHandler
import com.swordfish.lemuroid.app.shared.roms.RomOnDemandManager
import com.swordfish.lemuroid.app.shared.roms.SaveQueueManager
import com.swordfish.lemuroid.app.shared.search.SystemSearchResolver
import com.swordfish.lemuroid.app.shared.settings.SettingsInteractor
import com.swordfish.lemuroid.app.shared.updates.AppUpdateViewModel
import com.swordfish.lemuroid.app.utils.android.startActivitySafely
import com.swordfish.lemuroid.common.coroutines.safeLaunch
import com.swordfish.lemuroid.common.displayToast
import com.swordfish.lemuroid.ext.feature.review.ReviewManager
import com.swordfish.lemuroid.lib.android.RetrogradeComponentActivity
import com.swordfish.lemuroid.lib.bios.BiosManager
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.injection.PerActivity
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.MetaSystemID
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.romset.RomsetExportManager
import com.swordfish.lemuroid.lib.romset.RomsetImportManager
import com.swordfish.lemuroid.lib.savesync.SaveSyncManager
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.transfer.GameExportManager
import com.swordfish.lemuroid.lib.transfer.GameImportManager
import dagger.Lazy
import dagger.Provides
import de.charlex.compose.material3.HtmlText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import timber.log.Timber
import java.io.File
import javax.inject.Inject

class MainActivity : RetrogradeComponentActivity(), BusyActivity {
    @Inject
    lateinit var gameLaunchTaskHandler: GameLaunchTaskHandler

    @Inject
    lateinit var saveSyncManager: SaveSyncManager

    @Inject
    lateinit var retrogradeDb: RetrogradeDatabase

    @Inject
    lateinit var gameInteractor: GameInteractor

    @Inject
    lateinit var biosManager: Lazy<BiosManager>

    @Inject
    lateinit var coresSelection: CoresSelection

    @Inject
    lateinit var settingsInteractor: Lazy<SettingsInteractor>

    @Inject
    lateinit var inputDeviceManager: Lazy<InputDeviceManager>

    @Inject
    lateinit var romOnDemandManager: RomOnDemandManager

    @Inject
    lateinit var saveQueueManager: SaveQueueManager

    @Inject
    lateinit var gameExportManager: Lazy<GameExportManager>

    @Inject
    lateinit var gameImportManager: Lazy<GameImportManager>

    @Inject
    lateinit var romsetExportManager: Lazy<RomsetExportManager>

    @Inject
    lateinit var romsetImportManager: Lazy<RomsetImportManager>

    @Inject
    lateinit var directoriesManager: DirectoriesManager

    @Inject
    lateinit var okHttpClient: OkHttpClient

    private val reviewManager = ReviewManager()

    private val mainViewModel: MainViewModel by viewModels {
        MainViewModel.Factory(applicationContext, saveSyncManager, retrogradeDb)
    }

    private val updateViewModel: AppUpdateViewModel by viewModels {
        AppUpdateViewModel.Factory(applicationContext)
    }

    private val saveQueueViewModel: SaveQueueViewModel by viewModels {
        SaveQueueViewModel.Factory(saveQueueManager)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge(
            SystemBarStyle.dark(Color.TRANSPARENT),
            SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        if (ContaPortao.precisaEntrar(this)) {
            ContaPortao.abrirEntrada(this, ContaPortao.Destino.MOBILE)
            return
        }
        ContaValidacao.acompanhar(this, ContaPortao.Destino.MOBILE, okHttpClient)

        setContent {
            val navController = rememberNavController()
            MainScreen(navController)
        }

        // Post-UI: these run after the first frame is scheduled
        lifecycleScope.safeLaunch {
            reviewManager.initialize(applicationContext)
        }
        updateViewModel.checkOnStartup()
        requestBatteryOptimizationExemption()
        requestNotificationPermissionOnStartup()
    }

    private fun requestNotificationPermissionOnStartup() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            val permission = android.Manifest.permission.POST_NOTIFICATIONS
            if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 0)
            }
        }
    }

    /**
     * Pede isenção de otimização de bateria — quando o aparelho tem o que isentar.
     *
     * Doze e `isIgnoringBatteryOptimizations` chegaram na API 23; abaixo dela a chamada é
     * `NoSuchMethodError`, e isto roda no `onCreate`, ou seja, mataria o app na abertura em todo
     * Android 5.0/5.1. O `catch` acompanha o teste de versão pelo motivo do pitfall 12: as TV Box
     * baratas anunciam Android 9/11 rodando 7.1 de verdade.
     *
     * Falhar aqui significa "não há isenção a pedir": o aparelho sem a API também não tem a tela
     * de Ajustes correspondente, então o certo é seguir em silêncio.
     */
    private fun requestBatteryOptimizationExemption() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return

        val pm = getSystemService(POWER_SERVICE) as? PowerManager ?: return
        val alreadyExempt =
            try {
                pm.isIgnoringBatteryOptimizations(packageName)
            } catch (e: NoSuchMethodError) {
                Timber.w(e, "isIgnoringBatteryOptimizations ausente com SDK_INT=${Build.VERSION.SDK_INT}")
                true
            }
        if (alreadyExempt) return

        // Intent implícita: algumas ROMs de OEM e builds de TV não embarcam esta tela (pitfall 9).
        startActivitySafely(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:$packageName")
            },
        )
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun MainScreen(navController: NavHostController) {
        AppTheme {
            val navBackStackEntry = navController.currentBackStackEntryAsState()
            val currentDestination = navBackStackEntry.value?.destination
            val currentRoute =
                currentDestination?.route
                    ?.let { MainRoute.findByRoute(it) }
                    ?: MainRoute.HOME

            val infoDialogDisplayed =
                remember {
                    mutableStateOf(false)
                }

            val searchScopeInstalled = remember { mutableStateOf(false) }
            val previousRoute = remember { mutableStateOf<MainRoute?>(null) }

            LaunchedEffect(currentRoute) {
                if (previousRoute.value == MainRoute.INSTALLED && currentRoute == MainRoute.SEARCH) {
                    searchScopeInstalled.value = true
                } else if (currentRoute != MainRoute.SEARCH) {
                    searchScopeInstalled.value = false
                }
                previousRoute.value = currentRoute

                mainViewModel.changeRoute(currentRoute)
                if (currentRoute != MainRoute.SEARCH && currentRoute != MainRoute.SYSTEM_GAMES) {
                    mainViewModel.setCurrentMetaSystem(null)
                }
            }

            val storageAvailabilityMonitor = remember { StorageAvailabilityMonitor(applicationContext) }
            val systemSearchResolver = remember { SystemSearchResolver(applicationContext) }

            val selectedGameState =
                remember {
                    mutableStateOf<Game?>(null)
                }

            val saveQueueModalVisible = remember { mutableStateOf(false) }
            val hasSaveQueueActive by saveQueueViewModel.hasActiveOrQueued.collectAsState()
            val saveQueueProgress by saveQueueViewModel.activeProgress.collectAsState()
            val saveQueueCount by saveQueueViewModel.activeCount.collectAsState()

            val pendingDownloadGame = remember { mutableStateOf<Game?>(null) }

            // Both deletions are destructive and sit right below "pin to launcher" in the
            // context menu, so each one goes through a confirmation dialog first.
            val pendingDeleteRomGame = remember { mutableStateOf<Game?>(null) }
            val pendingDeleteCatalogGame = remember { mutableStateOf<Game?>(null) }

            // Game selected to show variant-picker modal (has multiple ROMs with same title).
            val pendingVariantsGame = remember { mutableStateOf<Game?>(null) }
            val pendingVariantsOnlyInstalled = remember { mutableStateOf(false) }
            val variantGames = remember { mutableStateOf<List<Game>>(emptyList()) }
            LaunchedEffect(pendingVariantsGame.value, pendingVariantsOnlyInstalled.value) {
                val game =
                    pendingVariantsGame.value ?: run {
                        variantGames.value = emptyList()
                        return@LaunchedEffect
                    }
                if (pendingVariantsOnlyInstalled.value) {
                    val romsDirPrefix =
                        runCatching {
                            directoriesManager.getInternalRomsDirectory().toUri().toString().trimEnd('/')
                        }.getOrDefault("")
                    val managedMarker = directoriesManager.getManagedRomsMarker()
                    variantGames.value =
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            retrogradeDb.gameDao().getInstalledVariantsForGroup(
                                systemId = game.systemId,
                                title = game.title,
                                romsDirPrefix = romsDirPrefix,
                                managedMarker = managedMarker,
                            )
                        }
                } else {
                    retrogradeDb.gameDao()
                        .selectVariantsByTitle(game.systemId, game.title)
                        .collect { variantGames.value = it }
                }
            }

            val playAfterDownload = remember { mutableStateOf<Game?>(null) }
            LaunchedEffect(Unit) {
                saveQueueViewModel.justCompleted.collect { game ->
                    playAfterDownload.value = game
                }
            }

            val downloadedGameKeys =
                mainViewModel.downloadedGameKeys
                    .collectAsState()
                    .value

            val titlesWithVariants =
                mainViewModel.titlesWithVariants
                    .collectAsState()
                    .value

            // Kept as State: the progress ticks several times per second, and only the cover whose
            // state changed should recompose (read inside the item, see rememberCoverSaveState).
            val saveQueueEntries = saveQueueViewModel.entriesByKey.collectAsState()

            val onGameLongClick = { game: Game ->
                selectedGameState.value = game
            }

            val onGameClick: (Game) -> Unit = { game: Game ->
                val variantKey = "${game.systemId}/${game.title}"
                if (variantKey in titlesWithVariants) {
                    pendingVariantsOnlyInstalled.value = false
                    pendingVariantsGame.value = game
                } else {
                    lifecycleScope.launch {
                        if (!isGamePlaceholder(game)) {
                            gameInteractor.onGamePlay(game)
                        } else {
                            pendingDownloadGame.value = game
                        }
                    }
                }
            }

            // Tap on a saved game (Saved games tab and its row on the Home): unavailable media warns;
            // more than one saved version opens the picker with only the saved ones; one plays.
            val onInstalledGameClick: (InstalledGameGroupUiModel) -> Unit = onInstalledGameClick@{ uiModel ->
                val game = uiModel.group.game
                if (!uiModel.isAvailable) {
                    displayToast(R.string.installed_media_unavailable)
                    return@onInstalledGameClick
                }
                if (uiModel.group.installedVariantsCount > 1) {
                    pendingVariantsOnlyInstalled.value = true
                    pendingVariantsGame.value = game
                } else {
                    lifecycleScope.launch {
                        if (!isGamePlaceholder(game)) {
                            gameInteractor.onGamePlay(game)
                        } else {
                            pendingDownloadGame.value = game
                        }
                    }
                }
            }

            val onGameFavoriteToggle = { game: Game, isFavorite: Boolean ->
                gameInteractor.onFavoriteToggle(game, isFavorite)
            }

            val onHelpPressed = {
                infoDialogDisplayed.value = true
            }

            val mainUIState =
                mainViewModel.state
                    .collectAsState(MainViewModel.UiState())
                    .value

            // Window wider than tall: the 5 tabs move to a side rail (with the save queue at its
            // foot) and the top bar hides while scrolling down. See "Especificação visual ›
            // Deitado" in docs/backlogs/2026-10-13-redesenho-visual-inspirado-pegasus.md.
            val isLandscape = LocalDimens.current.isLandscape
            val showRail = isLandscape && currentRoute.showBottomNavigation
            val topBarScrollBehavior = if (isLandscape) TopAppBarDefaults.enterAlwaysScrollBehavior() else null
            LaunchedEffect(currentRoute) {
                // Every screen opens with its top bar visible.
                topBarScrollBehavior?.state?.heightOffset = 0f
            }

            Row(modifier = Modifier.fillMaxSize()) {
                if (showRail) {
                    MainNavigationRail(
                        currentRoute = currentRoute,
                        navController = navController,
                        hasSaveQueueActive = hasSaveQueueActive,
                        saveQueueProgress = saveQueueProgress,
                        saveQueueCount = saveQueueCount,
                        onOpenSaveQueue = { saveQueueModalVisible.value = true },
                    )
                }
                Scaffold(
                    modifier =
                        Modifier
                            .weight(1f)
                            .let { modifier ->
                                topBarScrollBehavior
                                    ?.let { modifier.nestedScroll(it.nestedScrollConnection) }
                                    ?: modifier
                            },
                    topBar = {
                        MainTopBar(
                            currentRoute = currentRoute,
                            navController = navController,
                            onHelpPressed = onHelpPressed,
                            mainUIState = mainUIState,
                            onUpdateQueryString = { mainViewModel.changeQueryString(it) },
                            hasSaveQueueActive = hasSaveQueueActive,
                            saveQueueProgress = saveQueueProgress,
                            onOpenSaveQueue = { saveQueueModalVisible.value = true },
                            // The rail already shows the queue.
                            showSaveQueueAction = !showRail,
                            // The search field lives in the top bar: it never hides.
                            scrollBehavior = topBarScrollBehavior.takeIf { currentRoute != MainRoute.SEARCH },
                            // Same as the content below: the rail already took the insets of its side.
                            windowInsets =
                                if (showRail) {
                                    TopAppBarDefaults.windowInsets.only(WindowInsetsSides.Top + WindowInsetsSides.End)
                                } else {
                                    TopAppBarDefaults.windowInsets
                                },
                        )
                    },
                    bottomBar = { if (!isLandscape) MainNavigationBar(currentRoute, navController) },
                    // The rail already took the insets of its side (cutout, navigation bar).
                    contentWindowInsets =
                        if (showRail) {
                            ScaffoldDefaults.contentWindowInsets
                                .only(WindowInsetsSides.Vertical + WindowInsetsSides.End)
                        } else {
                            ScaffoldDefaults.contentWindowInsets
                        },
                ) { padding ->
                    NavHost(
                        modifier = Modifier.fillMaxSize(),
                        navController = navController,
                        startDestination = MainRoute.HOME.route,
                    ) {
                        composable(MainRoute.HOME) {
                            HomeScreen(
                                modifier = Modifier.padding(padding),
                                viewModel =
                                    viewModel(
                                        factory =
                                            HomeViewModel.Factory(
                                                applicationContext,
                                                retrogradeDb,
                                                coresSelection,
                                                directoriesManager,
                                            ),
                                    ),
                                downloadedGameKeys = downloadedGameKeys,
                                onGameClick = onGameClick,
                                onGameLongClick = onGameLongClick,
                                onOpenCoreSelection = {
                                    navController.navigateToRoute(
                                        MainRoute.SETTINGS_CORES_SELECTION,
                                    )
                                },
                                saveQueueEntries = saveQueueEntries,
                                // The systems carousel exists only in landscape: upright, the Home
                                // does not pay for the query. Same ViewModel (and RAM filter) as the
                                // Systems tab.
                                metaSystems =
                                    if (isLandscape) {
                                        viewModel<MetaSystemsViewModel>(
                                            factory = MetaSystemsViewModel.Factory(retrogradeDb, applicationContext),
                                        ).availableMetaSystems.collectAsState().value
                                    } else {
                                        null
                                    },
                                onSystemClick = { navController.navigate("systems/${it.metaSystem.name}") },
                                onSavedGameClick = onInstalledGameClick,
                                onShowAllSavedGames = { navController.navigateToTab(MainNavigationRoutes.INSTALLED) },
                                onOpenSaveQueue = { saveQueueModalVisible.value = true },
                            )
                        }
                        composable(MainRoute.INSTALLED) {
                            val installedViewModel: InstalledGamesViewModel =
                                viewModel(
                                    factory =
                                        InstalledGamesViewModel.Factory(
                                            retrogradeDb = retrogradeDb,
                                            directoriesManager = directoriesManager,
                                            storageAvailabilityMonitor = storageAvailabilityMonitor,
                                            systemSearchResolver = systemSearchResolver,
                                        ),
                                )
                            InstalledGamesScreen(
                                modifier = Modifier.padding(padding),
                                viewModel = installedViewModel,
                                onGameClick = onInstalledGameClick,
                                onGameLongClick = onGameLongClick,
                            )
                        }
                        composable(MainRoute.FAVORITES) {
                            FavoritesScreen(
                                modifier = Modifier.padding(padding),
                                viewModel =
                                    viewModel(
                                        factory = FavoritesViewModel.Factory(retrogradeDb),
                                    ),
                                downloadedGameKeys = downloadedGameKeys,
                                titlesWithVariants = titlesWithVariants,
                                saveQueueEntries = saveQueueEntries,
                                onGameClick = onGameClick,
                                onGameLongClick = onGameLongClick,
                            )
                        }
                        composable(MainRoute.SEARCH) {
                            val searchViewModel: SearchViewModel =
                                viewModel(
                                    factory = SearchViewModel.Factory(retrogradeDb, directoriesManager),
                                )
                            LaunchedEffect(searchScopeInstalled.value) {
                                searchViewModel.setOnlyInstalled(searchScopeInstalled.value)
                            }
                            SearchScreen(
                                modifier = Modifier.padding(padding),
                                viewModel = searchViewModel,
                                searchQuery = mainUIState.searchQuery,
                                systemIds = mainUIState.currentSystemIds,
                                systemName = mainUIState.currentMetaSystem?.let { stringResource(it.titleResId) },
                                downloadedGameKeys = downloadedGameKeys,
                                titlesWithVariants = titlesWithVariants,
                                saveQueueEntries = saveQueueEntries,
                                onGameClick = { game ->
                                    if (searchViewModel.onlyInstalled.value) {
                                        lifecycleScope.launch {
                                            val romsDirPrefix =
                                                runCatching {
                                                    directoriesManager.getInternalRomsDirectory()
                                                        .toUri()
                                                        .toString()
                                                        .trimEnd('/')
                                                }.getOrDefault("")
                                            val managedMarker = directoriesManager.getManagedRomsMarker()
                                            val installedVariants =
                                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                    retrogradeDb.gameDao().getInstalledVariantsForGroup(
                                                        systemId = game.systemId,
                                                        title = game.title,
                                                        romsDirPrefix = romsDirPrefix,
                                                        managedMarker = managedMarker,
                                                    )
                                                }
                                            if (installedVariants.size > 1) {
                                                pendingVariantsOnlyInstalled.value = true
                                                pendingVariantsGame.value = game
                                            } else if (installedVariants.isNotEmpty()) {
                                                val single = installedVariants.first()
                                                if (!storageAvailabilityMonitor.isGameAvailable(single)) {
                                                    displayToast(R.string.installed_media_unavailable)
                                                } else if (!isGamePlaceholder(single)) {
                                                    gameInteractor.onGamePlay(single)
                                                } else {
                                                    pendingDownloadGame.value = single
                                                }
                                            } else {
                                                onGameClick(game)
                                            }
                                        }
                                    } else {
                                        onGameClick(game)
                                    }
                                },
                                onGameLongClick = onGameLongClick,
                                onGameFavoriteToggle = onGameFavoriteToggle,
                                onResetSearchQuery = { mainViewModel.changeQueryString("") },
                                onClearSystemScope = { mainViewModel.setCurrentMetaSystem(null) },
                            )
                        }
                        composable(MainRoute.SYSTEMS) {
                            MetaSystemsScreen(
                                modifier = Modifier.padding(padding),
                                navController = navController,
                                viewModel =
                                    viewModel(
                                        factory =
                                            MetaSystemsViewModel.Factory(
                                                retrogradeDb,
                                                applicationContext,
                                            ),
                                    ),
                            )
                        }
                        composable(MainRoute.SYSTEM_GAMES) { entry ->
                            val metaSystemId = entry.arguments?.getString("metaSystemId") ?: return@composable
                            LaunchedEffect(metaSystemId) {
                                mainViewModel.setCurrentMetaSystem(metaSystemId)
                            }
                            GamesScreen(
                                modifier = Modifier.padding(padding),
                                viewModel =
                                    viewModel(
                                        factory =
                                            GamesViewModel.Factory(
                                                retrogradeDb,
                                                MetaSystemID.valueOf(metaSystemId),
                                            ),
                                    ),
                                onGameClick = onGameClick,
                                onGameLongClick = onGameLongClick,
                                onGameFavoriteToggle = onGameFavoriteToggle,
                                downloadedGameKeys = downloadedGameKeys,
                                titlesWithVariants = titlesWithVariants,
                                metaSystem = MetaSystemID.valueOf(metaSystemId),
                                saveQueueEntries = saveQueueEntries,
                            )
                        }
                        composable(MainRoute.SETTINGS) {
                            SettingsScreen(
                                modifier = Modifier.padding(padding),
                                viewModel =
                                    viewModel(
                                        factory =
                                            SettingsViewModel.Factory(
                                                applicationContext,
                                                settingsInteractor.get(),
                                                saveSyncManager,
                                                FlowSharedPreferences(
                                                    SharedPreferencesHelper.getLegacySharedPreferences(
                                                        applicationContext,
                                                    ),
                                                ),
                                            ),
                                    ),
                                navController = navController,
                                onCheckUpdate = { updateViewModel.checkManually() },
                                contaEmail = remember { ContaPortao.emailNosAjustes(this@MainActivity) },
                                onSairDaConta = {
                                    ContaSaida.executar(this@MainActivity, ContaPortao.Destino.MOBILE, okHttpClient)
                                },
                            )
                        }
                        composable(MainRoute.SETTINGS_ADVANCED) {
                            AdvancedSettingsScreen(
                                modifier = Modifier.padding(padding),
                                viewModel =
                                    viewModel(
                                        factory =
                                            AdvancedSettingsViewModel.Factory(
                                                applicationContext,
                                                settingsInteractor.get(),
                                            ),
                                    ),
                                navController = navController,
                            )
                        }
                        composable(MainRoute.SETTINGS_BIOS) {
                            BiosScreen(
                                modifier = Modifier.padding(padding),
                                viewModel =
                                    viewModel(
                                        factory = BiosSettingsViewModel.Factory(biosManager.get()),
                                    ),
                            )
                        }
                        composable(MainRoute.SETTINGS_CORES_SELECTION) {
                            CoresSelectionScreen(
                                modifier = Modifier.padding(padding),
                                viewModel =
                                    viewModel(
                                        factory =
                                            CoresSelectionViewModel.Factory(
                                                applicationContext,
                                                coresSelection,
                                            ),
                                    ),
                            )
                        }
                        composable(MainRoute.SETTINGS_INPUT_DEVICES) {
                            InputDevicesSettingsScreen(
                                modifier = Modifier.padding(padding),
                                navController = navController,
                                viewModel =
                                    viewModel(
                                        factory =
                                            InputDevicesSettingsViewModel.Factory(
                                                applicationContext,
                                                inputDeviceManager.get(),
                                            ),
                                    ),
                            )
                        }
                        composable(MainRoute.SETTINGS_PORT_ASSIGNMENT) {
                            PortAssignmentScreen(
                                modifier = Modifier.padding(padding),
                                viewModel =
                                    viewModel(
                                        factory =
                                            PortAssignmentViewModel.Factory(
                                                inputDeviceManager.get(),
                                            ),
                                    ),
                            )
                        }
                        composable(MainRoute.SETTINGS_SAVE_SYNC) {
                            SaveSyncSettingsScreen(
                                modifier = Modifier.padding(padding),
                                viewModel =
                                    viewModel(
                                        factory =
                                            SaveSyncSettingsViewModel.Factory(
                                                application,
                                                saveSyncManager,
                                            ),
                                    ),
                            )
                        }
                        composable(MainRoute.SETTINGS_TRANSFER) {
                            TransferSettingsScreen(
                                modifier = Modifier.padding(padding),
                                navController = navController,
                            )
                        }
                        composable(MainRoute.SETTINGS_TRANSFER_EXPORT) {
                            TransferExportScreen(
                                modifier = Modifier.padding(padding),
                                viewModel =
                                    viewModel(
                                        factory =
                                            TransferViewModel.Factory(
                                                applicationContext,
                                                retrogradeDb,
                                                gameExportManager.get(),
                                                gameImportManager.get(),
                                            ),
                                    ),
                            )
                        }
                        composable(MainRoute.SETTINGS_TRANSFER_IMPORT) {
                            TransferImportScreen(
                                modifier = Modifier.padding(padding),
                                viewModel =
                                    viewModel(
                                        factory =
                                            TransferViewModel.Factory(
                                                applicationContext,
                                                retrogradeDb,
                                                gameExportManager.get(),
                                                gameImportManager.get(),
                                            ),
                                    ),
                            )
                        }
                        composable(MainRoute.SETTINGS_ROMSET) {
                            RomsetSettingsScreen(
                                modifier = Modifier.padding(padding),
                                navController = navController,
                            )
                        }
                        composable(MainRoute.SETTINGS_ROMSET_EXPORT) {
                            RomsetExportScreen(
                                modifier = Modifier.padding(padding),
                                viewModel =
                                    viewModel(
                                        factory =
                                            RomsetViewModel.Factory(
                                                applicationContext,
                                                romsetExportManager.get(),
                                                romsetImportManager.get(),
                                            ),
                                    ),
                            )
                        }
                        composable(MainRoute.SETTINGS_ROMSET_IMPORT) {
                            RomsetImportScreen(
                                modifier = Modifier.padding(padding),
                                viewModel =
                                    viewModel(
                                        factory =
                                            RomsetViewModel.Factory(
                                                applicationContext,
                                                romsetExportManager.get(),
                                                romsetImportManager.get(),
                                            ),
                                    ),
                            )
                        }
                    }
                }
            }

            // A ROM downloaded before downloaded_roms tracking existed (or imported by
            // the user) has no row in that table, so fall back to what is on disk —
            // otherwise "delete downloaded ROM" silently disappears for those games.
            // The in-memory check answers first; the disk check runs off the main thread.
            // Keyed remember, not produceState: produceState keeps the previous game's value
            // when the keys change and only restarts the producer.
            val contextMenuGame = selectedGameState.value
            val isContextMenuGameDownloaded =
                remember(contextMenuGame, downloadedGameKeys) {
                    mutableStateOf(contextMenuGame?.let { downloadedGameKeys.contains(it.downloadKey) } ?: true)
                }
            LaunchedEffect(isContextMenuGameDownloaded) {
                if (contextMenuGame != null && !isContextMenuGameDownloaded.value) {
                    isContextMenuGameDownloaded.value = !isGamePlaceholder(contextMenuGame)
                }
            }

            val pendingCorePickerGame = remember { mutableStateOf<Game?>(null) }
            val contextMenuAvailableCores =
                remember(contextMenuGame) {
                    contextMenuGame?.let {
                        GameSystem.findByIdOrNull(it.systemId)?.systemCoreConfigs.orEmpty()
                    }.orEmpty()
                }
            val contextMenuCoreConfig = remember(contextMenuGame) { mutableStateOf<SystemCoreConfig?>(null) }
            LaunchedEffect(contextMenuGame, contextMenuAvailableCores) {
                contextMenuCoreConfig.value =
                    if (contextMenuGame != null && contextMenuAvailableCores.size > 1) {
                        val system = GameSystem.findByIdOrNull(contextMenuGame.systemId)
                        system?.let { coresSelection.getCoreConfigForGame(it, contextMenuGame) }
                    } else {
                        null
                    }
            }

            MainGameContextActions(
                selectedGameState = selectedGameState,
                shortcutSupported = gameInteractor.supportShortcuts(),
                isGameDownloaded = isContextMenuGameDownloaded.value,
                onGamePlay = { game ->
                    lifecycleScope.launch {
                        if (!isGamePlaceholder(game)) {
                            gameInteractor.onGamePlay(game)
                        } else {
                            saveQueueManager.enqueue(game)
                            saveQueueModalVisible.value = true
                        }
                    }
                },
                onGameRestart = { game ->
                    lifecycleScope.launch {
                        if (!isGamePlaceholder(game)) {
                            gameInteractor.onGameRestart(game)
                        } else {
                            saveQueueManager.enqueue(game)
                            saveQueueModalVisible.value = true
                        }
                    }
                },
                onFavoriteToggle = { game: Game, isFavorite: Boolean ->
                    gameInteractor.onFavoriteToggle(game, isFavorite)
                },
                onCreateShortcut = { gameInteractor.onCreateShortcut(it) },
                onDeleteRom = { game -> pendingDeleteRomGame.value = game },
                onDeleteFromCatalog = { game -> pendingDeleteCatalogGame.value = game },
                availableCores = contextMenuAvailableCores,
                selectedCoreConfig = contextMenuCoreConfig.value,
                onChangeCore = { game -> pendingCorePickerGame.value = game },
            )

            pendingCorePickerGame.value?.let { game ->
                val system = remember(game) { GameSystem.findByIdOrNull(game.systemId) }
                val cores = system?.systemCoreConfigs.orEmpty()
                val selectedCore = remember(game) { mutableStateOf<SystemCoreConfig?>(null) }
                LaunchedEffect(game, system) {
                    selectedCore.value = system?.let { coresSelection.getCoreConfigForGame(it, game) }
                }
                if (cores.size > 1) {
                    AlertDialog(
                        onDismissRequest = { pendingCorePickerGame.value = null },
                        title = { Text(stringResource(R.string.game_core_picker_title, game.title)) },
                        text = {
                            Column(modifier = Modifier.selectableGroup()) {
                                cores.forEach { coreConfig ->
                                    val isSelected = selectedCore.value?.coreID == coreConfig.coreID
                                    Row(
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .height(56.dp)
                                                .selectable(
                                                    selected = isSelected,
                                                    role = Role.RadioButton,
                                                    onClick = {
                                                        pendingCorePickerGame.value = null
                                                        lifecycleScope.launch {
                                                            coresSelection.updateCoreConfigForGame(
                                                                game,
                                                                coreConfig.coreID,
                                                            )
                                                            coresSelection.clearAllFallbackPromptsDismissed(game)
                                                            displayToast(
                                                                getString(
                                                                    R.string.game_core_changed_toast,
                                                                    coreConfig.coreID.coreDisplayName,
                                                                ),
                                                            )
                                                        }
                                                    },
                                                ),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        RadioButton(selected = isSelected, onClick = null)
                                        Text(
                                            text = coreConfig.coreID.coreDisplayName,
                                            style = MaterialTheme.typography.bodyLarge,
                                            modifier = Modifier.padding(start = 16.dp),
                                        )
                                    }
                                }
                            }
                        },
                        confirmButton = {},
                        dismissButton = {
                            androidx.compose.material3.TextButton(
                                onClick = { pendingCorePickerGame.value = null },
                            ) {
                                Text(stringResource(R.string.cancel))
                            }
                        },
                    )
                }
            }

            pendingDeleteRomGame.value?.let { game ->
                AlertDialog(
                    onDismissRequest = { pendingDeleteRomGame.value = null },
                    title = { Text(stringResource(R.string.delete_rom_confirm_title)) },
                    text = { Text(stringResource(R.string.delete_rom_confirm_message, game.title)) },
                    confirmButton = {
                        androidx.compose.material3.TextButton(onClick = {
                            pendingDeleteRomGame.value = null
                            lifecycleScope.launch {
                                romOnDemandManager.deleteRom(game)
                            }
                        }) {
                            Text(stringResource(R.string.delete_confirm_action))
                        }
                    },
                    dismissButton = {
                        androidx.compose.material3.TextButton(onClick = {
                            pendingDeleteRomGame.value = null
                        }) {
                            Text(stringResource(R.string.cancel))
                        }
                    },
                )
            }

            pendingDeleteCatalogGame.value?.let { game ->
                AlertDialog(
                    onDismissRequest = { pendingDeleteCatalogGame.value = null },
                    title = { Text(stringResource(R.string.delete_from_catalog_confirm_title)) },
                    text = {
                        Text(stringResource(R.string.delete_from_catalog_confirm_message, game.title))
                    },
                    confirmButton = {
                        androidx.compose.material3.TextButton(onClick = {
                            pendingDeleteCatalogGame.value = null
                            lifecycleScope.launch {
                                romOnDemandManager.deleteFromCatalog(game)
                            }
                        }) {
                            Text(stringResource(R.string.delete_confirm_action))
                        }
                    },
                    dismissButton = {
                        androidx.compose.material3.TextButton(onClick = {
                            pendingDeleteCatalogGame.value = null
                        }) {
                            Text(stringResource(R.string.cancel))
                        }
                    },
                )
            }

            pendingDownloadGame.value?.let { game ->
                AlertDialog(
                    onDismissRequest = { pendingDownloadGame.value = null },
                    title = { Text(stringResource(R.string.save_confirm_title)) },
                    text = { Text(stringResource(R.string.save_confirm_message, game.title)) },
                    confirmButton = {
                        androidx.compose.material3.TextButton(onClick = {
                            pendingDownloadGame.value = null
                            lifecycleScope.launch {
                                saveQueueManager.enqueue(game)
                                saveQueueModalVisible.value = true
                            }
                        }) {
                            Text(stringResource(R.string.save_action_save))
                        }
                    },
                    dismissButton = {
                        androidx.compose.material3.TextButton(onClick = {
                            pendingDownloadGame.value = null
                        }) {
                            Text(stringResource(R.string.save_action_cancel))
                        }
                    },
                )
            }

            // O jogo anterior morreu dentro do core: sem excecao Java, sem tela de crash, o app
            // simplesmente sumia no meio da partida. O aviso vem aqui, na home, e nunca durante o
            // boot de um jogo — enfileirar UI com a main thread carregando o core e o que derruba
            // as TV box de Android 7.1 (pitfall 7 do CLAUDE.md).
            val coreCrashNotice = CoreCrashFallback.pendingNotice.collectAsState()
            coreCrashNotice.value?.let { crashNotice ->
                AlertDialog(
                    onDismissRequest = { CoreCrashFallback.consumeNotice(applicationContext) },
                    title = { Text(stringResource(R.string.core_crash_notice_title)) },
                    text = {
                        Text(
                            if (crashNotice.optionDisabled) {
                                stringResource(
                                    R.string.core_crash_notice_message_option_disabled,
                                    crashNotice.gameTitle,
                                    crashNotice.coreName,
                                )
                            } else {
                                stringResource(
                                    R.string.core_crash_notice_message,
                                    crashNotice.gameTitle,
                                    crashNotice.coreName,
                                )
                            },
                        )
                    },
                    confirmButton = {
                        androidx.compose.material3.TextButton(onClick = {
                            CoreCrashFallback.consumeNotice(applicationContext)
                        }) {
                            Text(stringResource(android.R.string.ok))
                        }
                    },
                )
            }

            if (saveQueueModalVisible.value) {
                SaveQueueModal(
                    viewModel = saveQueueViewModel,
                    onDismiss = { saveQueueModalVisible.value = false },
                )
            }

            pendingVariantsGame.value?.let { game ->
                GameVariantsModal(
                    game = game,
                    variants = variantGames.value,
                    downloadedGameKeys = downloadedGameKeys,
                    saveQueueEntries = saveQueueEntries,
                    onDismiss = {
                        pendingVariantsGame.value = null
                        pendingVariantsOnlyInstalled.value = false
                    },
                    onVariantSelected = { variant ->
                        pendingVariantsGame.value = null
                        pendingVariantsOnlyInstalled.value = false
                        lifecycleScope.launch {
                            // Placeholder first: a not-yet-downloaded variant is a 0-byte file,
                            // which isGameAvailable reports as unavailable.
                            if (isGamePlaceholder(variant)) {
                                pendingDownloadGame.value = variant
                            } else if (!storageAvailabilityMonitor.isGameAvailable(variant)) {
                                displayToast(R.string.installed_media_unavailable)
                            } else {
                                gameInteractor.onGamePlay(variant)
                            }
                        }
                    },
                    onVariantLongClick = { variant ->
                        pendingVariantsGame.value = null
                        pendingVariantsOnlyInstalled.value = false
                        selectedGameState.value = variant
                    },
                )
            }

            playAfterDownload.value?.let { game ->
                AlertDialog(
                    onDismissRequest = { playAfterDownload.value = null },
                    title = { Text(stringResource(R.string.download_complete_title)) },
                    text = { Text(stringResource(R.string.download_complete_message, game.title)) },
                    confirmButton = {
                        androidx.compose.material3.TextButton(onClick = {
                            playAfterDownload.value = null
                            gameInteractor.onGamePlay(game)
                        }) {
                            Text(stringResource(R.string.download_complete_play))
                        }
                    },
                    dismissButton = {
                        androidx.compose.material3.TextButton(onClick = {
                            playAfterDownload.value = null
                        }) {
                            Text(stringResource(R.string.download_complete_later))
                        }
                    },
                )
            }

            when (val updateState = updateViewModel.state.collectAsState().value) {
                is AppUpdateViewModel.State.UpdateAvailable -> {
                    AlertDialog(
                        onDismissRequest = { updateViewModel.dismissUpdate() },
                        title = {
                            Text(stringResource(R.string.update_dialog_title, updateState.info.versionName))
                        },
                        text = {
                            Text(stringResource(R.string.update_dialog_message))
                        },
                        confirmButton = {
                            androidx.compose.material3.TextButton(
                                onClick = { updateViewModel.startUpdate(updateState.info) },
                            ) {
                                Text(stringResource(R.string.update_dialog_yes))
                            }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(
                                onClick = { updateViewModel.dismissUpdate() },
                            ) {
                                Text(stringResource(R.string.update_dialog_no))
                            }
                        },
                    )
                }
                is AppUpdateViewModel.State.PermissionRequired -> {
                    AlertDialog(
                        onDismissRequest = { updateViewModel.resetState() },
                        title = {
                            Text(stringResource(R.string.update_permission_title))
                        },
                        text = {
                            Text(stringResource(R.string.update_permission_message))
                        },
                        confirmButton = {
                            androidx.compose.material3.TextButton(
                                onClick = {
                                    updateViewModel.resetState()
                                    if (!updateViewModel.openAllowInstallSettings(this@MainActivity)) {
                                        displayToast(R.string.update_permission_settings_unavailable)
                                    }
                                },
                            ) {
                                Text(stringResource(R.string.update_permission_action))
                            }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(
                                onClick = { updateViewModel.resetState() },
                            ) {
                                Text(stringResource(R.string.update_dialog_no))
                            }
                        },
                    )
                }
                is AppUpdateViewModel.State.Downloading -> {
                    AlertDialog(
                        onDismissRequest = {},
                        title = {
                            Text(stringResource(R.string.update_downloading_title))
                        },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    stringResource(
                                        R.string.update_downloading_message,
                                        (updateState.progress * 100).toInt(),
                                    ),
                                )
                                LinearProgressIndicator(
                                    progress = { updateState.progress },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        },
                        confirmButton = {},
                    )
                }
                AppUpdateViewModel.State.NoUpdate -> {
                    AlertDialog(
                        onDismissRequest = { updateViewModel.resetState() },
                        title = {
                            Text(stringResource(R.string.update_no_update_title))
                        },
                        text = {
                            Text(stringResource(R.string.update_no_update_message))
                        },
                        confirmButton = {
                            androidx.compose.material3.TextButton(
                                onClick = { updateViewModel.resetState() },
                            ) {
                                Text(stringResource(R.string.ok))
                            }
                        },
                    )
                }
                is AppUpdateViewModel.State.Error -> {
                    AlertDialog(
                        onDismissRequest = { updateViewModel.resetState() },
                        title = {
                            Text(stringResource(R.string.update_error_title))
                        },
                        text = {
                            Text(updateState.message)
                        },
                        confirmButton = {
                            androidx.compose.material3.TextButton(
                                onClick = { updateViewModel.resetState() },
                            ) {
                                Text(stringResource(R.string.ok))
                            }
                        },
                    )
                }
                AppUpdateViewModel.State.Checking,
                AppUpdateViewModel.State.Idle,
                AppUpdateViewModel.State.Installing,
                -> Unit
            }

            if (infoDialogDisplayed.value) {
                val message =
                    remember {
                        val systemFolders =
                            SystemID.values()
                                .joinToString(", ") { "<i>${it.dbname}</i>" }

                        getString(R.string.lemuroid_help_content)
                            .replace("\$SYSTEMS", systemFolders)
                    }

                AlertDialog(
                    text = { HtmlText(text = message) },
                    onDismissRequest = { infoDialogDisplayed.value = false },
                    confirmButton = { },
                )
            }
        }
    }

    // A game is a streaming placeholder (needs download) when its file:// URI
    // points to a 0-byte file on disk. SAF (content://) and already-downloaded
    // games always have content, so they play directly.
    // The stat runs off the main thread: the ROMs may live on an SD card served by
    // FUSE, where a busy MediaProvider can hold it for seconds (input-dispatch ANR).
    private suspend fun isGamePlaceholder(game: Game): Boolean =
        withContext(Dispatchers.IO) {
            val uri = Uri.parse(game.fileUri)
            uri.scheme == "file" &&
                uri.path?.let { File(it).length() == 0L } == true
        }

    override fun activity(): Activity = this

    override fun isBusy(): Boolean = mainViewModel.state.value.operationInProgress ?: false

    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        when (requestCode) {
            BaseGameActivity.REQUEST_PLAY_GAME -> {
                lifecycleScope.launch {
                    gameLaunchTaskHandler.handleGameFinish(
                        true,
                        this@MainActivity,
                        resultCode,
                        data,
                    )
                }
            }
        }
    }

    @dagger.Module
    abstract class Module {
        @dagger.Module
        companion object {
            @Provides
            @PerActivity
            @JvmStatic
            fun settingsInteractor(
                activity: MainActivity,
                directoriesManager: DirectoriesManager,
            ) = SettingsInteractor(activity, directoriesManager)

            @Provides
            @PerActivity
            @JvmStatic
            fun gameInteractor(
                activity: MainActivity,
                retrogradeDb: RetrogradeDatabase,
                shortcutsGenerator: ShortcutsGenerator,
                gameLauncher: GameLauncher,
            ): GameInteractor {
                val hasNoTouchscreen =
                    !activity.packageManager
                        .hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
                return GameInteractor(activity, retrogradeDb, hasNoTouchscreen, shortcutsGenerator, gameLauncher)
            }
        }
    }
}
