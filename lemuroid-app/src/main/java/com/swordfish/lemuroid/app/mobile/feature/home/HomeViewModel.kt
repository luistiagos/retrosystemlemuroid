package com.swordfish.lemuroid.app.mobile.feature.home

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.swordfish.lemuroid.app.mobile.feature.installed.InstalledGameGroupUiModel
import com.swordfish.lemuroid.app.mobile.feature.installed.StorageAvailabilityMonitor
import com.swordfish.lemuroid.app.shared.library.PendingOperationsMonitor
import com.swordfish.lemuroid.app.shared.roms.DownloadRomsState
import com.swordfish.lemuroid.app.shared.roms.RomsDownloadManager
import com.swordfish.lemuroid.app.shared.roms.StreamingRomsManager
import com.swordfish.lemuroid.app.shared.roms.StreamingRomsState
import com.swordfish.lemuroid.app.utils.android.MobileGeneration
import com.swordfish.lemuroid.app.utils.android.connectivityManagerCompat
import com.swordfish.lemuroid.app.utils.android.isOnWifiCompat
import com.swordfish.lemuroid.app.utils.android.mobileGenerationCompat
import com.swordfish.lemuroid.common.coroutines.combine
import com.swordfish.lemuroid.common.coroutines.debounceAfterFirst
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.catalog.ManifestQuickLoader
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

@OptIn(FlowPreview::class)
class HomeViewModel(
    appContext: Context,
    private val retrogradeDb: RetrogradeDatabase,
    private val coresSelection: CoresSelection,
    private val directoriesManager: DirectoriesManager,
) : ViewModel() {
    companion object {
        const val CAROUSEL_MAX_ITEMS = 10
        const val DEBOUNCE_TIME = 100L

        // Discover grows by this many games each time the user gets near the end of the row.
        private const val DISCOVER_PAGE_SIZE = 20

        // Ids per query: old Android accepts at most 999 SQL variables.
        private const val DISCOVER_QUERY_CHUNK = 500
    }

    class Factory(
        val appContext: Context,
        val retrogradeDb: RetrogradeDatabase,
        val coresSelection: CoresSelection,
        val directoriesManager: DirectoriesManager,
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(appContext, retrogradeDb, coresSelection, directoriesManager) as T
        }
    }

    private val storageAvailabilityMonitor = StorageAvailabilityMonitor(appContext)

    // Both live as long as the screen: the row keeps its order and length when the user comes back.
    private val discoverSeed = Random.nextLong()
    private val discoverLimit = MutableStateFlow(DISCOVER_PAGE_SIZE)

    /**
     * The "Saved games" row: the [CAROUSEL_MAX_ITEMS] most recent groups of the Saved games tab,
     * from the same query and with the same media check (`InstalledGamesViewModel.installedGames`).
     *
     * Cold on purpose: the query walks the whole `games` table, so the Home starts collecting it
     * only after its first frame. `InstalledGamesViewModel` is not reused because its `init` scans
     * the ROMs folder.
     */
    val savedGames: Flow<List<InstalledGameGroupUiModel>> =
        flow {
            // Resolving the ROMs folder touches the storage: done here, on the IO dispatcher.
            val romsDirPrefix =
                runCatching {
                    directoriesManager.getInternalRomsDirectory().toUri().toString().trimEnd('/')
                }.getOrDefault("")
            val managedMarker = directoriesManager.getManagedRomsMarker()
            emitAll(
                retrogradeDb.gameDao().observeInstalledGameGroups(romsDirPrefix, managedMarker)
                    .combine(storageAvailabilityMonitor.mediaStateChanges) { groups, _ ->
                        groups.take(CAROUSEL_MAX_ITEMS).map { group ->
                            InstalledGameGroupUiModel(
                                group = group,
                                isAvailable = storageAvailabilityMonitor.isGameAvailable(group.game),
                            )
                        }
                    },
            )
        }.flowOn(Dispatchers.IO)

    data class UIState(
        val favoritesGames: List<Game> = emptyList(),
        val recentGames: List<Game> = emptyList(),
        val discoveryGames: List<Game> = emptyList(),
        val indexInProgress: Boolean = true,
        val isInitialLoadComplete: Boolean = false,
        val userScanInProgress: Boolean = false,
        val showNoNotificationPermissionCard: Boolean = false,
        val showNoMicrophonePermissionCard: Boolean = false,
        val showNoGamesCard: Boolean = false,
        val showDesmumeDeprecatedCard: Boolean = false,
        val showDownloadPromptDialog: Boolean = false,
    )

    private val microphonePermissionEnabledState = MutableStateFlow(true)
    private val notificationsPermissionEnabledState = MutableStateFlow(true)
    private val uiStates = MutableStateFlow(UIState())

    @SuppressLint("StaticFieldLeak") // appContext is the Application context, not Activity
    private val appCtx: Context = appContext
    private val romsDownloadManager = RomsDownloadManager(appContext)
    private val streamingRomsManager = StreamingRomsManager(appContext)
    private val downloadDialogDismissed = MutableStateFlow(false)

    // Emits the mobile network label (e.g. "4G", "5G") when WiFi is lost during an active download
    private val _mobileSwitchEvent = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val mobileSwitchEvent: Flow<String> = _mobileSwitchEvent

    /** Flow that emits true while WiFi is available, false when it's lost. */
    private fun wifiStatusFlow(): Flow<Boolean> =
        callbackFlow {
            val cm = appCtx.connectivityManagerCompat()
            if (cm == null) {
                trySend(true)
                awaitClose { }
                return@callbackFlow
            }
            val cb =
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        trySend(true)
                    }

                    override fun onLost(network: Network) {
                        trySend(false)
                    }
                }
            cm.registerNetworkCallback(
                NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(),
                cb,
            )
            // emit initial WiFi state immediately
            trySend(cm.isOnWifiCompat())
            awaitClose { cm.unregisterNetworkCallback(cb) }
        }.distinctUntilChanged()

    fun getViewStates(): Flow<UIState> {
        return uiStates
    }

    // True while a library index operation is running (e.g. right after download completes).
    private val indexingFlow: Flow<Boolean> = indexingInProgress(appContext).distinctUntilChanged()

    // Combines WorkManager download state with DB emptiness and indexing status.
    // When state=Done but the ROMs directory was later deleted (noGames=true and NOT
    // currently indexing), override back to Idle so the download card/prompt reappear.
    // The !isIndexing guard prevents a false Idle during the post-download library scan,
    // which would otherwise flash the "Download ROMs" card and dialog right after a
    // successful download while the scanner is still populating the DB.
    fun getDownloadRomsState(): Flow<DownloadRomsState> =
        combine(
            romsDownloadManager.state,
            uiStates.map { it.showNoGamesCard }.distinctUntilChanged(),
            indexingFlow,
        ) { dlState, noGames, isIndexing ->
            val nothingToShow = noGames && !isIndexing && !romsDownloadManager.isDownloadStarted()
            if (dlState is DownloadRomsState.Done && nothingToShow) {
                DownloadRomsState.Idle
            } else {
                dlState
            }
        }

    fun cancelDownload() {
        viewModelScope.launch {
            romsDownloadManager.cancelDownload()
        }
        // Suppress the auto-prompt dialog after cancellation so it doesn't
        // immediately reappear.
        downloadDialogDismissed.value = true
    }

    fun downloadAndExtractRoms() {
        romsDownloadManager.downloadAndExtract()
    }

    fun getStreamingRomsState(): Flow<StreamingRomsState> = streamingRomsManager.state

    fun startStreamingDownload() {
        streamingRomsManager.startDownload()
    }

    fun cancelStreamingDownload() {
        streamingRomsManager.cancelDownload()
        // Suppress the auto-prompt dialog after cancellation, just like cancelDownload() does
        // for the old download manager. Without this the dialog immediately re-shows because
        // PREF_DOWNLOAD_STARTED is cleared to false by cancelDownload().
        downloadDialogDismissed.value = true
    }

    fun pauseStreamingDownload() {
        streamingRomsManager.pauseDownload()
    }

    fun resumeStreamingDownload() {
        streamingRomsManager.resumeDownload()
    }

    private fun getMobileNetworkLabel(): String {
        val generation = appCtx.connectivityManagerCompat()?.mobileGenerationCompat()
        return when (generation) {
            MobileGeneration.G5 -> "5G"
            MobileGeneration.G4 -> "4G"
            MobileGeneration.G3 -> "3G"
            MobileGeneration.G2 -> "2G"
            null -> "Móvel"
        }
    }

    fun dismissDownloadDialog() {
        downloadDialogDismissed.value = true
    }

    fun updatePermissions(context: Context) {
        notificationsPermissionEnabledState.value = isNotificationsPermissionGranted(context)
        microphonePermissionEnabledState.value = isMicrophonePermissionGranted(context)
    }

    private fun isNotificationsPermissionGranted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return true
        }

        val permissionResult =
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            )

        return permissionResult == PackageManager.PERMISSION_GRANTED
    }

    private fun isMicrophonePermissionGranted(context: Context): Boolean {
        val permissionResult =
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            )

        return permissionResult == PackageManager.PERMISSION_GRANTED
    }

    private fun buildViewState(
        favoritesGames: List<Game>,
        recentGames: List<Game>,
        discoveryGames: List<Game>,
        indexInProgress: Boolean,
        notificationsPermissionEnabled: Boolean,
        showMicrophoneCard: Boolean,
        showDesmumeWarning: Boolean,
    ): UIState {
        val noGames = recentGames.isEmpty() && favoritesGames.isEmpty() && discoveryGames.isEmpty()

        return UIState(
            favoritesGames = favoritesGames,
            recentGames = recentGames,
            discoveryGames = discoveryGames,
            indexInProgress = indexInProgress,
            isInitialLoadComplete = true,
            showNoNotificationPermissionCard = !notificationsPermissionEnabled,
            showNoMicrophonePermissionCard = showMicrophoneCard,
            showNoGamesCard = noGames,
            showDesmumeDeprecatedCard = showDesmumeWarning,
        )
    }

    init {
        // Auto-start the streaming catalog download the first time the app opens when no
        // download has been done yet and the user hasn't dismissed it this session.
        // Also retry automatically if the previous attempt ended in Error (e.g. Worker
        // failed on a prior APK version and WorkManager cached the FAILED state).
        viewModelScope.launch {
            val initialState = streamingRomsManager.state.first()
            if ((initialState is StreamingRomsState.Idle || initialState is StreamingRomsState.Error) &&
                !streamingRomsManager.isDownloadDone() &&
                !downloadDialogDismissed.value
            ) {
                startStreamingDownload()
                downloadDialogDismissed.value = true
            }
        }
        // Monitor WiFi loss during an active download. When WiFi drops while wifiOnly=true,
        // pause the download immediately (before the Worker's HTTP request fails and clears
        // PREF_DOWNLOAD_STARTED) and notify the UI so it can offer to resume on mobile.
        viewModelScope.launch {
            wifiStatusFlow().collect { isWifi ->
                if (isWifi) return@collect // WiFi available – nothing to do
                val wifiOnly =
                    appCtx.getSharedPreferences(
                        "streaming_roms_prefs",
                        Context.MODE_PRIVATE,
                    ).getBoolean(StreamingRomsManager.PREF_WIFI_ONLY, true)
                if (!wifiOnly) return@collect
                if (!streamingRomsManager.isCurrentlyDownloading()) return@collect
                // Pause first so the UI transitions to Paused state and the Worker is
                // cancelled cleanly before any IOException has a chance to clear
                // PREF_DOWNLOAD_STARTED and make isCurrentlyDownloading() return false.
                streamingRomsManager.pauseDownload()
                _mobileSwitchEvent.emit(getMobileNetworkLabel())
            }
        }
        viewModelScope.launch {
            val uiStatesFlow =
                combine(
                    favoritesGames(retrogradeDb),
                    recentGames(retrogradeDb),
                    discoveryGames(retrogradeDb),
                    indexingInProgress(appContext).onStart { emit(false) },
                    notificationsPermissionEnabledState,
                    microphoneNotification(retrogradeDb).onStart { emit(false) },
                    desmumeWarningNotification().onStart { emit(false) },
                    ::buildViewState,
                ).combine(downloadDialogDismissed) { state, dismissed ->
                    state.copy(
                        showDownloadPromptDialog =
                            state.showNoGamesCard &&
                                !state.indexInProgress &&
                                !romsDownloadManager.isDownloadStarted() &&
                                !streamingRomsManager.isDownloadStarted() &&
                                !dismissed,
                    )
                }.combine(userScanInProgress(appContext)) { state, userScan ->
                    state.copy(userScanInProgress = userScan)
                }.combine(ManifestQuickLoader.catalogReady) { state, ready ->
                    // Keep spinner (isInitialLoadComplete=false) until the catalog has been
                    // inserted into the DB. Skip the wait if the DB already has games so
                    // subsequent launches don't show a spinner unnecessarily.
                    val hasGames =
                        state.recentGames.isNotEmpty() ||
                            state.favoritesGames.isNotEmpty() ||
                            state.discoveryGames.isNotEmpty()
                    if (ready || hasGames) state else state.copy(isInitialLoadComplete = false)
                }

            uiStatesFlow
                .debounceAfterFirst(DEBOUNCE_TIME)
                .flowOn(Dispatchers.IO)
                .collect { state ->
                    if (state.showDownloadPromptDialog) {
                        startStreamingDownload()
                        downloadDialogDismissed.value = true
                    }
                    uiStates.value = state.copy(showDownloadPromptDialog = false)
                }
        }
    }

    private fun indexingInProgress(appContext: Context) =
        PendingOperationsMonitor(appContext).anyLibraryOperationInProgress()

    private fun userScanInProgress(appContext: Context) =
        PendingOperationsMonitor(appContext).isUserLibraryScanInProgress()

    /** The user is near the end of Discover, which has [shownCount] games: bring the next page. */
    fun loadMoreDiscovery(shownCount: Int) {
        discoverLimit.update { maxOf(it, shownCount + DISCOVER_PAGE_SIZE) }
    }

    /**
     * The "Descubra" (Discover) row: popular games with artwork, one system after the other (see
     * [DiscoverFeed]). No system is excluded: every system is offered on every device (owner
     * decision, 2026-11-24).
     *
     * The order is drawn once, so favoriting or playing a game does not shuffle the row again;
     * [loadMoreDiscovery] only makes the visible part of it longer.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun discoveryGames(retrogradeDb: RetrogradeDatabase): Flow<List<Game>> {
        var order = emptyList<Int>()
        val orderFlow =
            retrogradeDb.gameDao().selectDiscoverCandidates()
                .distinctUntilChanged()
                .map { candidates ->
                    val next = DiscoverFeed.buildOrder(candidates, discoverSeed)
                    order = DiscoverFeed.keepShown(order, discoverLimit.value, next)
                    order
                }

        return combine(orderFlow, discoverLimit) { ids, limit -> ids.take(limit) }
            .distinctUntilChanged()
            .flatMapLatest { ids -> gamesInOrder(retrogradeDb, ids) }
    }

    private fun gamesInOrder(
        retrogradeDb: RetrogradeDatabase,
        ids: List<Int>,
    ): Flow<List<Game>> {
        if (ids.isEmpty()) return flowOf(emptyList())
        val chunks = ids.chunked(DISCOVER_QUERY_CHUNK).map { retrogradeDb.gameDao().observeByIds(it) }
        return combine(chunks) { results ->
            val byId = results.flatMap { it }.associateBy { it.id }
            ids.mapNotNull { byId[it] }
        }
    }

    private fun recentGames(retrogradeDb: RetrogradeDatabase) =
        retrogradeDb.gameDao().selectFirstUnfavoriteRecents(CAROUSEL_MAX_ITEMS)

    private fun favoritesGames(retrogradeDb: RetrogradeDatabase) =
        retrogradeDb.gameDao().selectFirstFavorites(CAROUSEL_MAX_ITEMS)

    private fun dsGamesCount(retrogradeDb: RetrogradeDatabase): Flow<Int> {
        return retrogradeDb.gameDao().selectSystemsWithCount()
            .map { systems ->
                systems
                    .firstOrNull { it.systemId == SystemID.NDS.dbname }
                    ?.count
                    ?: 0
            }
            .distinctUntilChanged()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun microphoneNotification(db: RetrogradeDatabase): Flow<Boolean> {
        return microphonePermissionEnabledState
            .flatMapLatest { isMicrophoneEnabled ->
                if (isMicrophoneEnabled) {
                    flowOf(false)
                } else {
                    combine(
                        coresSelection.getSelectedCores(),
                        dsGamesCount(db),
                    ) { cores, dsCount ->
                        cores.any { it.coreConfig.supportsMicrophone } &&
                            dsCount > 0
                    }
                }
                    .distinctUntilChanged()
            }
    }

    private fun desmumeWarningNotification(): Flow<Boolean> {
        return coresSelection.getSelectedCores()
            .map { cores -> cores.any { it.coreConfig.coreID == CoreID.DESMUME } }
            .distinctUntilChanged()
    }
}
