package com.hypernova.launcher.ui

import android.app.Application
import com.hypernova.launcher.appGraph
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.hypernova.launcher.AppGraph
import com.hypernova.launcher.R
import com.hypernova.launcher.data.AppCatalog
import com.hypernova.launcher.data.AppItemEdits
import com.hypernova.launcher.data.AppChange
import com.hypernova.launcher.data.AppOverride
import com.hypernova.launcher.data.AutoAdd
import com.hypernova.launcher.data.ContainerType
import com.hypernova.launcher.data.CustomIcons
import com.hypernova.launcher.data.CustomShapeSpec
import com.hypernova.launcher.data.DeviceProfile
import com.hypernova.launcher.data.DrawerFolderOrder
import com.hypernova.launcher.data.DrawerGroup
import com.hypernova.launcher.data.DrawerGroupCopy
import com.hypernova.launcher.data.DrawerGroupEdit
import com.hypernova.launcher.data.DrawerGroupOrder
import com.hypernova.launcher.data.DrawerGroupType
import com.hypernova.launcher.data.DrawerTarget
import com.hypernova.launcher.data.FolderCopy
import com.hypernova.launcher.data.FolderFromDrawer
import com.hypernova.launcher.data.FolderMove
import com.hypernova.launcher.data.GroupPick
import com.hypernova.launcher.data.HiddenLabels
import com.hypernova.launcher.data.IconPack
import com.hypernova.launcher.data.IconPackCoverage
import com.hypernova.launcher.data.IconShape
import com.hypernova.launcher.data.ItemType
import com.hypernova.launcher.data.LabelOrder
import com.hypernova.launcher.data.LaunchableApp
import com.hypernova.launcher.data.LauncherItem
import com.hypernova.launcher.data.LauncherPreferences
import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.data.LauncherRepository
import com.hypernova.launcher.data.PausedApps
import com.hypernova.launcher.data.Placeholders
import com.hypernova.launcher.data.Pref
import com.hypernova.launcher.data.PrefSpec
import com.hypernova.launcher.data.PrivateSpace
import com.hypernova.launcher.data.RestoreMark
import com.hypernova.launcher.data.TabFolders
import com.hypernova.launcher.data.UsagePrivacy
import com.hypernova.launcher.data.WorkspaceGeometry
import com.hypernova.launcher.data.imports.BackupFiles
import com.hypernova.launcher.data.imports.LayoutConverter
import com.hypernova.launcher.data.imports.PickedBackup
import com.hypernova.launcher.gesture.DrawerOpenMode
import com.hypernova.launcher.gesture.DrawerOpenNote
import com.hypernova.launcher.gesture.DrawerOpening
import com.hypernova.launcher.gesture.Gesture
import com.hypernova.launcher.gesture.GestureBinding
import com.hypernova.launcher.gesture.GestureDefaults
import com.hypernova.launcher.gesture.NovaGestures
import com.hypernova.launcher.onboarding.DefaultLayoutBuilder
import com.hypernova.launcher.ui.ScrollEffect
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class LauncherViewModel(
    application: Application,
    private val repository: LauncherRepository,
    private val preferences: LauncherPreferences,
    private val catalog: AppCatalog
) : AndroidViewModel(application) {

    // Each activity keeps its own view model, but all of them share the
    // app's one repository, preferences and catalog (and so its one icon
    // cache): see AppGraph.
    class Factory(private val graph: AppGraph) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            LauncherViewModel(graph.application, graph.repository, graph.preferences, graph.catalog) as T
    }

    private val appsFlow = MutableStateFlow(emptyList<LaunchableApp>())
    private val privateSpaceFlow = MutableStateFlow<PrivateSpace?>(null)
    private val pausedAppsFlow = MutableStateFlow(PausedApps())
    private val currentPageFlow = MutableStateFlow(0)
    // Launch counts for most-used sort; device-local, collected eagerly.
    private var launchCounts: Map<String, Int> = emptyMap()
    private var recentLaunches: List<String> = emptyList()
    // Opens per app per day, the last 14 days (#131): the Your week card and
    // the Recently used order's sections.
    private var launchHistory: Map<String, Map<Long, Int>> = emptyMap()
    private var lastOpenedDays: Map<String, Long> = emptyMap()
    // The day each recent app was last opened on, from its exact time.
    private var recentLaunchDays: Map<String, Long> = emptyMap()
    // Bumped whenever either of those moves. Launches stay out of state (each
    // would re-render every screen), so the rows that list them - the
    // drawer's frequent row, the feed's - watch this to catch up while open.
    private val launches = MutableStateFlow(0)
    val launchGeneration: StateFlow<Int> = launches

    // Bumped when the icon pack changes so the workspace redraws cached icons.
    private val iconGeneration = MutableStateFlow(0)

    // Bumped on each return to the home screen, for Greyscale icons' hours
    // to be looked at again (#121).
    private val greyChecks = MutableStateFlow(0)

    // Whether this view model's screens last drew icons grey.
    private var greyDrawn = false

    // Bumped when names in another script get their Latin forms (LatinNames),
    // so a query typed before they were ready runs again and finds them.
    private val latinNames = MutableStateFlow(0)
    val latinNamesGeneration: StateFlow<Int> = latinNames

    // Rescan requests. The Boolean is "run it now": an icon-config change is
    // one the user is waiting to see, while package callbacks can wait for
    // their burst to settle. Only the newest pending ask is kept
    // (DROP_OLDEST), which is what coalesces a burst; replay = 1 so an ask
    // made before the collector below has subscribed still lands.
    private val refreshRequests = MutableSharedFlow<Boolean>(
        replay = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    // What state holds until the first real one: not loaded, but with the
    // settings as the process last read them rather than the defaults. A
    // screen that took the default accent color from here drew itself, then
    // found the real one and started over - on every cold start, and every
    // time Settings opened.
    private val placeholderState = LauncherUiState(prefs = preferences.latest ?: LauncherPrefs())

    val state = combine(
        repository.modelFlow,
        // A custom label font is read from its file here, off the main
        // thread, before the settings naming it reach a screen (#122).
        preferences.flow
            .onEach { CustomLabelFont.warm(application, LabelConfig.decode(it.labelConfig).customFont) }
            .flowOn(Dispatchers.IO),
        combine(appsFlow, privateSpaceFlow, pausedAppsFlow, ::Triple),
        currentPageFlow,
        iconGeneration
    ) { model, prefs, (apps, privateSpace, pausedApps), page, generation ->
        LauncherUiState(
            model = model,
            prefs = prefs,
            apps = apps,
            privateSpace = privateSpace,
            pausedApps = pausedApps,
            currentPage = page,
            iconGeneration = generation,
            loaded = true,
            // 0 means the icon configuration has not been applied yet, so
            // nothing has been warmed; see the startup scan in init.
            iconsReady = generation > 0
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, placeholderState)

    // A setting's write: off the main thread, fire and forget. Every plain
    // setter below is one of these.
    // A write that fails (a full disk) is noted, not a crash on every tap.
    private fun persist(block: suspend () -> Unit) {
        viewModelScope.launch {
            com.hypernova.launcher.runLogged("save to the settings store") { block() }.onFailure { tellSaveFailed() }
        }
    }

    // A change that couldn't be saved (a full disk): said once per run, not
    // only logged, so it isn't silently gone at the next start (B157).
    private val saveFailedFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val saveFailed: kotlinx.coroutines.flow.SharedFlow<Unit> = saveFailedFlow

    private fun tellSaveFailed() {
        if (saveFailureTold) return
        saveFailureTold = true
        saveFailedFlow.tryEmit(Unit)
    }

    // A layout or drawer-group write started from the screen, guarded as
    // persist is: a write that fails (a full disk) is noted, not a crash.
    private fun launchWrite(
        context: kotlin.coroutines.CoroutineContext = kotlin.coroutines.EmptyCoroutineContext,
        block: suspend kotlinx.coroutines.CoroutineScope.() -> Unit
    ): kotlinx.coroutines.Job = viewModelScope.launch(context) {
        com.hypernova.launcher.runLogged("save a layout change") { block() }.onFailure { tellSaveFailed() }
    }

    // Any one setting: viewModel.set(Pref.gridRows, 7). The settings that
    // need more than their own key written keep a function of their own.
    fun <T : Any> set(spec: PrefSpec<T>, value: T) = persist { preferences.set(spec, value) }

    // Several settings in one write (the first run's looks). With replant,
    // the planted first-run layout is built again for the grid they set.
    fun setAll(writes: List<com.hypernova.launcher.data.PrefWrite<*>>, replant: Boolean = false) = persist {
        preferences.setAll(writes)
        if (replant) {
            val prefs = preferences.snapshot()
            val items = withContext(Dispatchers.Default) {
                DefaultLayoutBuilder.buildItems(
                    getApplication(), catalog, prefs.gridCols, prefs.gridRows, prefs.dockCount
                )
            }
            repository.replantDefaultLayout(items)
        }
    }

    private var appliedIconPack: String? = null
    private var appliedIconShape: IconShape? = null
    private var appliedIconShapeCustom: String? = null
    private var appliedReshape: com.hypernova.launcher.data.ReshapeLegacy? = null
    private var appliedSizeNormalize: Boolean? = null
    private var appliedShadow: Boolean? = null
    private var appliedWorkBadge: Boolean? = null
    private var appliedLegacyIcons: Boolean? = null
    private var appliedOriginalIcons: Boolean? = null
    // The icons' glass with Custom's numbers (glassSignature).
    private var appliedGlass: String? = null
    // Themed-icon colors depend on the whole palette, so track a signature.
    private var appliedThemedSig: String? = null
    private var appliedNight: Boolean? = null
    // The themed colors and Android's palette the icons on screen were drawn in.
    @Volatile private var drawnLook: com.hypernova.launcher.ui.theme.IconLook? = null
    // One look refresh at a time, so one change redraws once however many
    // signals bring it.
    private val lookRefresh = kotlinx.coroutines.sync.Mutex()
    // Set while the session's snapshot is written and once it is in; a
    // failed write clears it, and the tries are counted.
    private var autoBackupWritten = false
    private var autoBackupTries = 0
    private var shortcutsRepinned = false

    // Whether each of the two icon-configuration collectors has applied its
    // first emission. The startup scan waits for both: a warm that runs
    // before applyIconPack / applyIconShape / applyOverrides is thrown away
    // by their evictAll, and the workspace would draw the stock icons it
    // produced only to replace them a moment later.
    @Volatile private var prefsApplied = false
    @Volatile private var overridesApplied = false
    private val configApplied = CompletableDeferred<Unit>()
    // Held so onCleared can remove exactly this view model's listener from
    // the shared catalog.
    private val appChangeListener: (AppChange) -> Unit

    init {
        // The one place the app list is enumerated. A single collector makes
        // the scans single-file and ordered: before this, every package
        // callback launched its own coroutine, so a Play Store batch ran a
        // full enumeration per app and an older scan finishing last could
        // overwrite a newer list.
        viewModelScope.launch(Dispatchers.Default) {
            refreshRequests.collect { immediate ->
                // Package changes arrive in bursts, so let the burst settle
                // and enumerate once over the result. Deliberately a plain
                // delay rather than Flow.debounce: debounce is still
                // @FlowPreview in coroutines 1.8.1 and this codebase opts in
                // to nothing. It also starves the rescan while a long burst
                // keeps arriving, where this scans every COALESCE_MS.
                if (!immediate) delay(REFRESH_COALESCE_MS)
                // Ended only once it is done: one cancelled with its view
                // model (Settings closed) read the apps but warmed nothing.
                val ticket = scans.begin()
                doRefresh()
                scans.end(ticket)
            }
        }
        // Greyscale icons (#121): grey or in colour as the setting and the
        // hour say, looked at again as either changes, at each of its hours'
        // boundaries while the process runs, and on each return to the home
        // screen (recheckGreyIcons), which catches a boundary passed while
        // the phone slept.
        viewModelScope.launch {
            combine(
                // E-ink mode holds them grey all day.
                preferences.flow.map {
                    if (com.hypernova.launcher.ui.LauncherModes.eink(it)) GreyIcons.Setting(on = true) else GreyIcons.setting(it)
                }.distinctUntilChanged(),
                greyChecks
            ) { setting, _ -> setting }.collectLatest { setting ->
                while (true) {
                    val now = java.util.Calendar.getInstance()
                    val minute = now.get(java.util.Calendar.HOUR_OF_DAY) * 60 + now.get(java.util.Calendar.MINUTE)
                    showGreyIcons(setting.activeAt(minute))
                    delay(setting.untilChangeMs(minute, now.get(java.util.Calendar.SECOND)) ?: break)
                }
            }
        }
        // Labs' Reload app list, asked for in any activity: every view
        // model lists the apps again and redraws their icons.
        viewModelScope.launch {
            appListReloads.collect {
                SearchMarks.forget()
                requestRefresh(immediate = true)
                iconGeneration.value += 1
            }
        }
        // The icon configuration's two collectors and the startup scan they
        // release run off the main thread from the start. On a cold start the
        // main thread is busy building the activity and its first frames; a
        // collector resumed there waited for all of it before the first-frame
        // warm could even begin, so the home screen came up empty and its
        // icons arrived late. Off it, the warm runs while the activity is
        // built.
        viewModelScope.launch(Dispatchers.Default) {
            // Under the look lock: refreshThemedIcons applies the look too,
            // from the main thread, and writes the same applied* fields.
            preferences.flow.collect { prefs -> lookRefresh.withLock {
                WorkspaceGeometry.allowWidgetOverlap = prefs.widgetOverlap
                WorkspaceGeometry.subgridPositions = prefs.subgrid
                WorkspaceGeometry.allowPlacementOverlap = prefs.overlapWhenPlacing
                val packChanged = prefs.iconPack != appliedIconPack
                val shapeChanged = prefs.iconShape != appliedIconShape ||
                    prefs.iconShapeCustom != appliedIconShapeCustom
                val reshape = com.hypernova.launcher.data.ReshapeLegacy.fromPrefs(prefs)
                val normalizeChanged = reshape != appliedReshape
                val sizeNormalizeChanged = prefs.iconNormalization != appliedSizeNormalize
                val shadowChanged = prefs.iconShadow != appliedShadow
                val workBadgeChanged = prefs.workBadge != appliedWorkBadge
                val legacyIconsChanged = prefs.legacyIcons != appliedLegacyIcons
                // Apps' original icons (#41), kept in the style settings.
                val originalIcons = com.hypernova.launcher.data.OriginalAppIcons.enabled(prefs)
                val originalIconsChanged = originalIcons != appliedOriginalIcons
                val customGlass = com.hypernova.launcher.data.CustomGlass.from(prefs)
                val glass = com.hypernova.launcher.data.glassSignature(prefs.iconGlass, customGlass)
                val glassChanged = glass != appliedGlass
                val themedSig = themedIconSignature(prefs)
                val themedChanged = themedSig != appliedThemedSig
                val resolution = iconResolution(prefs)
                val resolutionChanged = resolution != appliedResolution
                val largeResolution = largeIconResolution(prefs, resolution)
                val largeResolutionChanged = largeResolution != appliedLargeResolution
                val night = isNightMode(prefs)
                val nightChanged = night != appliedNight
                val changes = listOf(
                    packChanged, shapeChanged, normalizeChanged, sizeNormalizeChanged, shadowChanged,
                    glassChanged, themedChanged, resolutionChanged, largeResolutionChanged, nightChanged,
                    workBadgeChanged, legacyIconsChanged, originalIconsChanged
                )
                if (changes.none { it }) return@withLock
                appliedResolution = resolution
                appliedLargeResolution = largeResolution
                appliedIconPack = prefs.iconPack
                appliedIconShape = prefs.iconShape
                appliedIconShapeCustom = prefs.iconShapeCustom
                appliedReshape = reshape
                appliedSizeNormalize = prefs.iconNormalization
                appliedShadow = prefs.iconShadow
                appliedWorkBadge = prefs.workBadge
                appliedLegacyIcons = prefs.legacyIcons
                appliedOriginalIcons = originalIcons
                appliedGlass = glass
                appliedThemedSig = themedSig
                appliedNight = night
                // A themed-color change that dropped no icon (Themed icons
                // off) has nothing to redraw.
                val redraw = run {
                    // Before the pack: a pack loads in the mode and palette
                    // it is set to.
                    val lookChanged = applyLook(prefs)
                    if (packChanged) catalog.applyIconPack(prefs.iconPack)
                    if (shapeChanged) {
                        catalog.applyIconShape(
                            prefs.iconShape,
                            CustomShapeSpec.decode(prefs.iconShapeCustom)
                        )
                    }
                    if (normalizeChanged || sizeNormalizeChanged) {
                        catalog.applyReshapeLegacy(reshape, prefs.iconNormalization)
                    }
                    if (shadowChanged) catalog.applyIconShadow(prefs.iconShadow)
                    if (workBadgeChanged) catalog.applyWorkBadge(prefs.workBadge)
                    if (legacyIconsChanged) catalog.applyLegacyIcons(prefs.legacyIcons)
                    if (originalIconsChanged) catalog.applyOriginalIcons(originalIcons)
                    if (glassChanged) {
                        catalog.applyIconGlass(prefs.iconGlass, customGlass)
                    }
                    if (resolutionChanged) catalog.applyIconResolution(resolution)
                    if (largeResolutionChanged) catalog.applyLargeIconResolution(largeResolution)
                    lookChanged || packChanged || shapeChanged || normalizeChanged ||
                        sizeNormalizeChanged || shadowChanged ||
                        glassChanged || resolutionChanged || largeResolutionChanged || workBadgeChanged ||
                        legacyIconsChanged || originalIconsChanged
                }
                // The first emission is the startup configuration: it applies
                // it and stops there, leaving the enumeration, the warm and
                // the single generation bump to the startup scan. Only a
                // LATER change rescans and redraws on its own - and the user
                // is watching for that one, so it skips the coalescing wait.
                val firstConfig = !prefsApplied
                prefsApplied = true
                signalConfigAppliedIfReady()
                if (!firstConfig && redraw) {
                    // What the home screen shows draws before it rebinds, so
                    // it changes at once rather than icon by icon; the rest
                    // follows in the refresh's warm (#288).
                    warmHomeFirst()
                    requestRefresh(immediate = true)
                    iconGeneration.update { it + 1 }
                }
            } }
        }
        // Both flows re-emit on every store write; only a real move counts.
        viewModelScope.launch {
            preferences.launchCountsFlow.distinctUntilChanged().collect {
                launchCounts = it
                launches.value += 1
            }
        }
        viewModelScope.launch {
            // Labs' Clear icon cache, asked for from whichever activity:
            // the first value is only where the store stands.
            preferences.iconCacheClearsFlow.drop(1).collect {
                withContext(Dispatchers.Default) { catalog.clearIconCache() }
                requestRefresh(immediate = true)
                iconGeneration.value += 1
            }
        }
        viewModelScope.launch {
            preferences.recentLaunchesFlow.distinctUntilChanged().collect {
                recentLaunches = it
                launches.value += 1
            }
        }
        viewModelScope.launch {
            preferences.launchHistoryFlow.collect {
                launchHistory = it
                lastOpenedDays = com.hypernova.launcher.data.LaunchHistory.lastDays(it)
                launches.value += 1
            }
        }
        viewModelScope.launch {
            preferences.recentLaunchDaysFlow.collect {
                recentLaunchDays = it
                launches.value += 1
            }
        }
        // Smart folders are on by default, so the category folders are made
        // automatically; the toggle and the install hook regenerate them, so
        // this first pass only covers a store that has none yet.
        launchWrite {
            val ready = state.first { it.loaded && it.apps.isNotEmpty() }
            // Once per install: after that, the toggle, Reset and installs
            // keep the smart folders up to date (E6).
            if (ready.prefs.smartFolders && !preferences.smartFoldersFirstPassDone()) {
                if (drawerGroups().none { it.smart }) regenerateSmartFolders()
                preferences.markSmartFoldersFirstPassDone()
            }
        }
        watchPopupWidgetIds()
        viewModelScope.launch(Dispatchers.Default) {
            repository.modelFlow.map(::iconOverrides).distinctUntilChanged().collect { overrides ->
                catalog.applyOverrides(overrides)
                // A name the user gave is found by its Latin form too.
                launch(Dispatchers.Default) {
                    warmLatin(overrides.values.mapNotNull { it.customLabel })
                }
                // As above: the first emission only settles the overrides.
                val firstConfig = !overridesApplied
                overridesApplied = true
                signalConfigAppliedIfReady()
                if (!firstConfig) iconGeneration.update { it + 1 }
            }
        }
        appChangeListener = { change ->
            // Only the enumeration is coalesced. Everything below stays
            // immediate: an uninstall has to clear its items now, and a new
            // install's auto-add and smart-folder placement both run their
            // own fresh lookups rather than waiting on appsFlow.
            requestRefresh(immediate = false)
            SearchMarks.forget()
            when (change) {
                is AppChange.Removed -> {
                    viewModelScope.launch(Dispatchers.Default) { catalog.invalidatePackages(listOf(change.packageName)) }
                    // Only an app surely gone: one a work-profile manager hid,
                    // or one being reinstalled, reports removed too and comes
                    // back, so its icons stay (pruneUninstalled settles it).
                    launchWrite(Dispatchers.Default) {
                        if (catalog.isUninstalled(change.packageName, change.userSerial)) {
                            repository.removeItemsForPackage(change.packageName, change.userSerial)
                        }
                    }
                }
                is AppChange.Added -> {
                    // Its placeholders (#103) come alive where they wait.
                    launchWrite(Dispatchers.Default) {
                        revivePlaceholders(setOf("${change.userSerial}/${change.packageName}"))
                    }
                    maybeAutoAddToHome(change.packageName, change.userSerial)
                    // New installs slot into their smart folder while enabled,
                    // from the coalesced rescan's list: each install used to
                    // run its own enumeration of every profile (E35).
                    if (state.value.prefs.smartFolders) smartFoldersDirty = true
                }
                is AppChange.Updated -> {
                    // The screens draw an updated app's new icon once the
                    // rescan has it: nothing else about the app changed, so
                    // no list or signature would have moved. In that order:
                    // the old icons (and, for the icon pack in use, the old
                    // pack) go first, then a rescan is asked for, whose
                    // redraw so always follows them.
                    viewModelScope.launch(Dispatchers.Default) {
                        catalog.invalidatePackages(change.packageNames)
                        catalog.onPackagesUpdated(change.packageNames)
                        iconsStale = true
                        requestRefresh(immediate = false)
                    }
                }
                // Only how its icons look: the rescan above finds it.
                AppChange.Suspension -> Unit
            }
        }
        catalog.registerAppChangeListener(appChangeListener)
        // Startup: one enumeration and one warm, run once both icon-config
        // collectors have applied their first emission. This is the only
        // thing that moves the generation off 0, so it is also what lets the
        // workspace bind at all.
        launchWrite(Dispatchers.Default) {
            configApplied.await()
            runStartupScan()
        }
        // Safety valve for a warm that takes too long (a big icon pack, a
        // large work profile): let the workspace draw anyway.
        //
        // It waits for the configuration first, deliberately. A main-thread
        // icon render takes AppCatalog's renderLock, and applyIconPack holds
        // that lock for the whole appfilter parse - so flipping early during
        // a slow pack would park the main thread on the lock rather than
        // produce an earlier frame. The second wait is the last resort: if
        // the configuration never arrives at all, a workspace drawn with
        // stock icons still beats one that never draws.
        viewModelScope.launch {
            delay(STARTUP_VALVE_MS)
            withTimeoutOrNull(STARTUP_VALVE_GIVE_UP_MS) { configApplied.await() }
            iconGeneration.compareAndSet(0, 1)
        }
    }

    private fun signalConfigAppliedIfReady() {
        if (prefsApplied && overridesApplied) configApplied.complete(Unit)
    }

    // The icons the first frame actually draws: the dock, the default page,
    // and the members of any folder on either - a folder's icon is drawn from
    // its members, so they are first-frame work too.
    //
    // Built straight from the model, exactly as the workspace builds them
    // (LauncherActivity.viewForItem turns each item into its own
    // LaunchableApp), so warming these needs no app-list enumeration.
    private fun firstFrameApps(model: com.hypernova.launcher.data.LauncherModel): List<LaunchableApp> {
        val front = model.items.filter {
            it.container == ContainerType.DOCK ||
                (it.container == ContainerType.WORKSPACE && it.page == model.defaultPage)
        }
        // Those inside folders inside them too: a nested folder's preview
        // draws its own members (#369).
        val members = front.filter { it.itemType == ItemType.FOLDER }
            .flatMap { com.hypernova.launcher.data.NestedFolders.contents(model.items, it.id) }
        return (front + members).mapNotNull { item ->
            val pkg = item.packageName ?: return@mapNotNull null
            val cls = item.className ?: return@mapNotNull null
            LaunchableApp(pkg, cls, item.label, item.userSerial)
        }
    }

    // The home screen's front icons, drawn ahead of a redraw's rebind.
    private suspend fun warmHomeFirst() {
        catalog.warmIcons(firstFrameApps(repository.modelFlow.first()))
    }

    // Every app the home screen shows, on any page, in the dock or in their
    // folders, the front ones first: a redraw warms them before the drawer.
    private fun homeApps(model: com.hypernova.launcher.data.LauncherModel): List<LaunchableApp> {
        val rest = model.items.filter {
            it.itemType == ItemType.APP &&
                (it.container == ContainerType.WORKSPACE || it.container == ContainerType.FOLDER)
        }.mapNotNull { item ->
            val pkg = item.packageName ?: return@mapNotNull null
            val cls = item.className ?: return@mapNotNull null
            LaunchableApp(pkg, cls, item.label, item.userSerial)
        }
        return (firstFrameApps(model) + rest).distinctBy { "${it.userSerial}/${it.packageName}/${it.className}" }
    }

    // Load all home pages at start (#115): called once the home screen's
    // first frame is drawn, it renders every page's icons behind it, off the
    // main thread, the pages nearest the default one first, while the icon
    // cache has room (AppCatalog.warmPlacedIcons). Icons already cached are
    // passed over at once, so a recreated screen calling it again costs
    // little; binds find them cached, or render the few the cache let go as
    // they always did.
    fun preloadHomePages() {
        val now = state.value
        if (!HomePreload.enabled(now.prefs)) return
        val items = HomePreload.items(now.model, now.prefs.infiniteScroll)
        viewModelScope.launch(Dispatchers.Default) {
            com.hypernova.launcher.runLogged("load all home pages") { catalog.warmPlacedIcons(items) }
        }
    }

    // The single enumeration the first frame waits for. What the first frame
    // shows is warmed BEFORE the workspace is allowed to bind, so those binds
    // are cache hits; the rest of the drawer warms behind the drawn frame.
    private suspend fun runStartupScan() {
        // What the first frame shows, warmed first and on its own. The full
        // enumeration below is the drawer's, and the workspace must not wait
        // on it: it costs ~350-750 ms on a 58-app device, and the home screen
        // needs a handful of icons it can already name from the model.
        catalog.warmIcons(firstFrameApps(repository.modelFlow.first()))
        iconGeneration.compareAndSet(0, 1)

        // The list as the last run left it, so a drawer opened now has its
        // apps while they are listed afresh: with a few hundred apps that
        // takes seconds, and the drawer was empty until it was done.
        if (appsFlow.value.isEmpty()) appsFlow.value = appListCache.load()
        // Their names' Latin forms too, beside the listing rather than after
        // it and every icon, so "wx" finds 微信 in the cached list.
        val cached = appsFlow.value
        if (cached.isNotEmpty()) viewModelScope.launch(Dispatchers.Default) { warmLatinNames(cached) }

        // Behind the drawn frame: the list the drawer needs, and every other
        // icon. The first-frame icons are cache hits here.
        val apps = catalog.listLaunchableApps()
        followApps(apps)
        privateSpaceFlow.value = catalog.privateSpace()
        pausedAppsFlow.value = catalog.pausedApps()
        appsFlow.value = apps
        viewModelScope.launch(Dispatchers.IO) { forgetUnkeptUsage() }
        // Before the list is saved: a layout restored to this phone is told
        // by there being none yet (RestoreMark).
        pruneUninstalled(apps)
        appListCache.save(apps)
        // Only names the cached list did not have are left to work out.
        warmLatinNames(apps)
        catalog.warmIcons(apps)
    }

    // The Latin forms of names in other scripts, for search (LatinNames):
    // worked out here, off the main thread, for the names the apps have and
    // the ones the user gave them.
    private suspend fun warmLatinNames(apps: List<LaunchableApp>) {
        val custom = repository.modelFlow.first().appOverrides.values.mapNotNull { it.customLabel }
        warmLatin(apps.map { it.label } + custom)
    }

    private fun warmLatin(labels: List<String>) {
        val added = com.hypernova.launcher.runLogged("work out Latin app names") {
            com.hypernova.launcher.search.LatinNames.warm(labels)
        }.getOrDefault(false)
        if (added) latinNames.update { it + 1 }
    }

    // What the launcher keeps by app, after a renamed or switched app
    // (LauncherRepository.followApps). Guarded as pruneUninstalled's writes
    // are: the rescan's collector is not a launchWrite, so a full disk would
    // otherwise crash the launcher, and at startup leave the drawer on the
    // cached list.
    private suspend fun followApps(apps: List<LaunchableApp>) {
        com.hypernova.launcher.runLogged("follow renamed and switched apps") {
            repository.followApps(appsFlow.value, apps, ::mainActivityOf)
        }
    }

    // An app's own launcher activity, the first the system lists for it.
    private fun mainActivityOf(packageName: String, userSerial: Long): String? =
        catalog.mainActivityFor(packageName, userSerial)?.className

    private val appListCache by lazy { com.hypernova.launcher.data.AppListCache(getApplication()) }

    // Catching up on uninstalls the launcher missed (its process was gone
    // when the app went): an item whose app is no longer installed goes, as
    // it does on onPackageRemoved. Only apps the scan didn't list are asked
    // about, and isUninstalled keeps anything that may come back. An app
    // still being installed waits as a placeholder (#103), and so does every
    // missing app of a layout restored to this phone (B131): a new phone has
    // Play install them one by one. A placeholder is never pruned, and one
    // whose app the scan lists comes alive (an install while the launcher
    // was not running).
    private suspend fun pruneUninstalled(apps: List<LaunchableApp>) {
        val restored = layoutRestored
        val listed = apps.mapTo(HashSet()) { "${it.userSerial}/${it.packageName}" }
        val items = repository.modelFlow.first().items
        // Guarded as the writes below are: the rescan's collector is not a
        // launchWrite, so a full disk would otherwise crash the launcher.
        com.hypernova.launcher.runLogged("bring placeholders of installed apps alive") {
            revivePlaceholders(items.filter { it.placeholder }.map(Placeholders::key).filterTo(HashSet()) { it in listed })
        }
        val pending by lazy { catalog.pendingInstalls() }
        val missing = items.asSequence()
            .filter { Placeholders.needsApp(it) && !it.placeholder }
            .mapNotNull { item -> item.packageName?.let { it to item.userSerial } }
            .distinct()
            .filter { (pkg, serial) -> "$serial/$pkg" !in listed }
            .toList()
        val waiting = missing.filter { (pkg, serial) -> "$serial/$pkg" in pending }
        val gone = (missing - waiting.toSet()).filter { (pkg, serial) -> catalog.isUninstalled(pkg, serial) }
        val placeholders = waiting + if (restored) gone else emptyList()
        if (placeholders.isNotEmpty()) {
            com.hypernova.launcher.runLogged("keep missing apps' items as placeholders") {
                repository.markPlaceholders(placeholders.mapTo(HashSet()) { (pkg, serial) -> "$serial/$pkg" })
            }
        }
        if (!restored) {
            gone.forEach { (pkg, serial) ->
                com.hypernova.launcher.runLogged("remove an uninstalled app's items") {
                    repository.removeItemsForPackage(pkg, serial)
                }
            }
        }
        restoreMark.settle()
    }

    // Whether this run's layout came with a restore to this phone, asked
    // once, before the first scan saves the app list (RestoreMark).
    private val restoreMark by lazy { RestoreMark(getApplication<Application>().noBackupFilesDir) }
    private val layoutRestored by lazy { restoreMark.restored() }

    // These apps' ("serial/package") placeholders come alive, their app
    // shortcuts pinned again: a layout restored before the app was here
    // could not pin them.
    private suspend fun revivePlaceholders(apps: Set<String>) {
        if (apps.isEmpty()) return
        val waiting = repository.modelFlow.first().items.filter { it.placeholder && Placeholders.key(it) in apps }
        if (waiting.isEmpty()) return
        repository.revivePlaceholders(apps)
        com.hypernova.launcher.runLogged("pin a revived app's shortcuts") {
            com.hypernova.launcher.data.ShortcutPins.repin(getApplication(), waiting)
        }
    }

    // Remove missing apps (#103): how many placeholders there are, and every
    // one of them gone, after an automatic backup.
    fun placeholderCount(): Int = Placeholders.count(state.value.model.items)

    fun removePlaceholders() = persist {
        check(repository.writeAutoBackup()) { "couldn't save a backup first" }
        repository.removePlaceholders()
    }

    // Data and privacy > Clean up leftovers (#108): what is kept for apps or
    // profiles that are gone, counted off the main thread. An app being
    // installed is not gone, nor is one in a paused or locked profile; a
    // removed profile's are (AppCatalog.isUninstalled, B133).
    internal suspend fun findLeftovers(): com.hypernova.launcher.data.Leftovers.Found = withContext(Dispatchers.IO) {
        val listed = state.value.apps.mapTo(HashSet()) { "${it.userSerial}/${it.packageName}" }
        val pending = catalog.pendingInstalls()
        val gone = { pkg: String, serial: Long ->
            "$serial/$pkg" !in listed && "$serial/$pkg" !in pending && catalog.isUninstalled(pkg, serial)
        }
        val dead = deadWidgetCheck(gone)
        com.hypernova.launcher.data.Leftovers.find(
            repository.modelFlow.first(),
            preferences.snapshot().hiddenApps,
            preferences.launchKeys(),
            gone,
            { item -> dead(item.appWidgetId, item.widgetProvider, item.userSerial) },
            // An app's pop-up widget (#129) is its app's profile's.
            deadPopup = { key, edit ->
                dead(edit.popupWidgetId, edit.popupWidgetProvider, key.substringBefore('/').toLongOrNull() ?: 0L)
            },
            // A card's widget keeps no profile: it is the launcher's own
            // user's, as its rebind after a restore takes it to be.
            deadCard = { card -> dead(card.appWidgetId, card.widgetProvider, 0L) }
        )
    }

    // All of it gone, after an automatic backup (as a restore point is), and
    // found afresh first so an app back since the count keeps its things.
    // The placeholders, and what is kept for their apps, only when asked.
    internal suspend fun cleanUpLeftovers(withPlaceholders: Boolean): Boolean {
        if (!repository.writeAutoBackup()) return false
        val found = findLeftovers()
        repository.removeLeftovers(found, withPlaceholders)
        preferences.forgetHiddenApps(found.hidden(withPlaceholders))
        val usage = found.usage(withPlaceholders)
        if (usage.isNotEmpty()) preferences.forgetLaunches { it in usage }
        return true
    }

    // A widget with no live id and no provider to bind again: its app gone,
    // or still here without that widget. A paused profile, or one that lists
    // no widgets at all, says nothing, and its widgets stay. Widgets saved
    // before their profile was kept say 0, the launcher's own user. Asked of
    // a home screen widget and of a feed card's featured widget alike.
    private fun deadWidgetCheck(
        gone: (String, Long) -> Boolean
    ): (appWidgetId: Int?, provider: String?, userSerial: Long) -> Boolean {
        val manager = android.appwidget.AppWidgetManager.getInstance(getApplication())
        val own = catalog.ownUserSerial()
        val paused = catalog.pausedWorkProfiles()
        val providers = HashMap<Long, List<android.appwidget.AppWidgetProviderInfo>>()
        return check@{ appWidgetId, provider, userSerial ->
            val live = appWidgetId?.let { id -> runCatching { manager.getAppWidgetInfo(id) }.getOrNull() }
            if (live != null) return@check false
            val component = provider?.let(android.content.ComponentName::unflattenFromString)
                ?: return@check true
            val serial = if (userSerial == 0L) own else userSerial
            if (gone(component.packageName, serial)) return@check true
            // Being installed, disabled or out of reach: kept.
            if (serial in paused || !catalog.isInstalled(component.packageName, serial)) return@check false
            val user = catalog.userForSerial(serial) ?: return@check false
            val listed = providers.getOrPut(serial) {
                runCatching { manager.getInstalledProvidersForProfile(user) }.getOrNull().orEmpty()
            }
            listed.isNotEmpty() && listed.none { it.provider == component }
        }
    }

    // Auto-add: a newly installed app of the launcher's own user (and a work
    // profile's, with that switch on) lands where the setting says - the
    // first free spot, a chosen page or the New apps folder (AutoAdd) -
    // when the pref is on.
    private fun maybeAutoAddToHome(packageName: String, userSerial: Long) {
        launchWrite(Dispatchers.Default) {
            val prefs = preferences.flow.first()
            if (!prefs.autoAddApps) return@launchWrite
            val wanted = AutoAdd.wanted(userSerial, catalog.ownUserSerial(), prefs.autoAddWorkApps) {
                catalog.isWorkSerial(userSerial)
            }
            if (!wanted) return@launchWrite
            val app = catalog.mainActivityFor(packageName, userSerial) ?: return@launchWrite
            repository.autoAddApp(
                app, prefs.gridCols, prefs.gridRows, prefs.autoAddPlace, prefs.autoAddPage,
                getApplication<Application>().getString(R.string.auto_add_folder_name)
            )
        }
    }

    // The private space locking or unlocking, work apps pausing or turning
    // back on, or either profile coming or going: their apps show or vanish
    // with it.
    private val profileReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // A new language: the search row's provider marks are read again
            // too, as after an app change (B152).
            if (intent.action == Intent.ACTION_LOCALE_CHANGED) SearchMarks.forget()
            requestRefresh(immediate = true)
        }
    }

    init {
        registerProfileReceiver()
        // A retired setting still has something to settle in the store.
        persist { repository.retireFolderSortAz() }
    }

    private fun registerProfileReceiver() {
        val filter = IntentFilter().apply {
            // The work profile's own broadcasts: Android 15's profile ones
            // below only come with private space support, which not every
            // phone has. Both arriving coalesce into one rescan or two.
            addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_ADDED)
            addAction(Intent.ACTION_MANAGED_PROFILE_REMOVED)
            // A new phone language renames the apps: the list is read again,
            // where their old names stayed until an install or a restart.
            addAction(Intent.ACTION_LOCALE_CHANGED)
            // There is no private space before Android 15.
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                addAction(Intent.ACTION_PROFILE_AVAILABLE)
                addAction(Intent.ACTION_PROFILE_UNAVAILABLE)
                addAction(Intent.ACTION_PROFILE_ADDED)
                addAction(Intent.ACTION_PROFILE_REMOVED)
            }
        }
        androidx.core.content.ContextCompat.registerReceiver(
            getApplication(), profileReceiver, filter, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    fun privateSpace(): PrivateSpace? = state.value.privateSpace

    fun setPrivateSpaceLocked(locked: Boolean) = viewModelScope.launch(Dispatchers.Default) {
        catalog.setPrivateSpaceLocked(locked)
        // The broadcast follows; this covers a refused request too.
        requestRefresh(immediate = true)
    }

    fun isPrivateSerial(userSerial: Long): Boolean = state.value.privateSpace?.userSerial == userSerial

    // Work apps paused: the Work tab shows a card that turns them back on
    // in their place.
    fun workPaused(): Boolean = state.value.pausedWorkProfiles.isNotEmpty()

    fun setWorkPaused(paused: Boolean) = viewModelScope.launch(Dispatchers.Default) {
        catalog.setWorkPaused(paused)
        // The broadcast follows; this covers a refused request too.
        requestRefresh(immediate = true)
    }

    override fun onCleared() {
        runCatching { getApplication<Application>().unregisterReceiver(profileReceiver) }
        catalog.unregisterAppChangeListener(appChangeListener)
        super.onCleared()
    }

    fun appCatalog(): AppCatalog = catalog

    // Returns once this view model has applied the icon configuration
    // (shape, pack, glass, themed colours, work badge, Edits) to the shared
    // catalog, so a render made after it draws icons as the launcher shows
    // them: Export icons as shown, run in a process just started.
    suspend fun awaitIconConfig() {
        configApplied.await()
    }

    fun setCurrentPage(page: Int) {
        currentPageFlow.value = page
    }

    // Ask for a rescan; the collector in init decides when it runs.
    private fun requestRefresh(immediate: Boolean) {
        refreshRequests.tryEmit(immediate)
    }

    // The enumeration itself. Only ever called from the single collector, so
    // two scans can never be in flight at once and a slow one can't finish
    // last and overwrite a newer list.
    private suspend fun doRefresh() {
        val stale = iconsStale
        iconsStale = false
        val apps = catalog.listLaunchableApps()
        followApps(apps)
        privateSpaceFlow.value = catalog.privateSpace()
        pausedAppsFlow.value = catalog.pausedApps()
        appsFlow.value = apps
        pruneUninstalled(apps)
        appListCache.save(apps)
        if (smartFoldersDirty) {
            smartFoldersDirty = false
            if (state.value.prefs.smartFolders) {
                com.hypernova.launcher.runLogged("regenerate smart folders") { regenerateSmartFolders(listed = apps) }
            }
        }
        // Pre-warm off the main thread so binds become cache hits; the
        // render lock keeps this safe alongside main-thread misses. The home
        // screen's icons first, after a redraw (#288); all hits otherwise.
        catalog.warmIcons(homeApps(repository.modelFlow.first()) + apps)
        if (stale) iconGeneration.value += 1
        warmLatinNames(apps)
    }

    // An app was updated since the last scan: its icon may have changed.
    @Volatile private var iconsStale = false

    // An app was installed since the last scan: the smart folders take it in.
    @Volatile private var smartFoldersDirty = false

    fun workspaceItems(page: Int): List<LauncherItem> {
        return state.value.model.items.filter { it.container == ContainerType.WORKSPACE && it.page == page }
    }

    fun dockItems(): List<LauncherItem> {
        return state.value.model.items.filter { it.container == ContainerType.DOCK }.sortedBy { it.rank }
    }

    private var appliedResolution = 0f
    private var appliedLargeResolution = 0f

    // The largest icon size any surface draws at, rounded up to a fifth so a
    // size slider's drag re-renders at a few steps rather than every tick.
    // A Large icon's copy is rendered on its own (largeIconResolution); one
    // on the home screen used to raise every icon to it, so the cache held a
    // fifth as many.
    private fun iconResolution(prefs: com.hypernova.launcher.data.LauncherPrefs): Float {
        val scales = listOf(
            prefs.iconScale,
            if (prefs.dockMatchDesktop) prefs.iconScale else prefs.dockIconScale,
            if (prefs.drawerMatchDesktop) prefs.iconScale else prefs.drawerIconScale,
            if (prefs.folderMatchDesktop) prefs.iconScale else prefs.folderIconScale
        )
        val largest = scales.maxOrNull()?.coerceIn(1f, MAX_ICON_RESOLUTION) ?: 1f
        return kotlin.math.ceil(largest * 5f - 0.001f) / 5f
    }

    // A Large icon fills its 2x2 block, about two and a half times the
    // desktop size, rounded up to a fifth as iconResolution is.
    private fun largeIconResolution(prefs: com.hypernova.launcher.data.LauncherPrefs, normal: Float): Float {
        val large = (prefs.iconScale * LARGE_ICON_RESOLUTION).coerceIn(1f, LARGE_ICON_RESOLUTION)
        return maxOf(normal, kotlin.math.ceil(large * 5f - 0.001f) / 5f)
    }

    // Called as the launcher's activity is created: a Display size change
    // recreates it (the view model survives), and icons rendered for the
    // old density are drawn again.
    fun onDisplayDensity(densityDpi: Int) {
        viewModelScope.launch(Dispatchers.Default) {
            if (catalog.applyDensity(densityDpi)) {
                requestRefresh(immediate = true)
                iconGeneration.value += 1
            }
        }
    }

    fun recheckGreyIcons() {
        greyChecks.value += 1
    }

    // The icons are drawn grey or in colour from now on, and those already
    // bound bind again: the cached renders stay as they are (GreyIcons).
    // Before the first icons are ready, nothing is bound to redo.
    private fun showGreyIcons(on: Boolean) {
        GreyIcons.shown = on
        if (on == greyDrawn) return
        greyDrawn = on
        if (iconGeneration.value > 0) iconGeneration.value += 1
    }

    // Signature over everything themed-icon colors depend on, so a palette or
    // theme change re-tints monochrome icons even though no icon-shape pref moved.
    private fun themedIconSignature(prefs: com.hypernova.launcher.data.LauncherPrefs): String {
        val night = isNightMode(prefs)
        return "${prefs.themedIcons}|${prefs.themedIconsAutogen}|${prefs.paletteSource}|${prefs.paletteSeed}|" +
            "${prefs.accentColor}|${prefs.themeMode}|$night"
    }

    // The launcher's own dark or light, Schedule's and Auto's windows
    // included, not the system's.
    private fun isNightMode(prefs: com.hypernova.launcher.data.LauncherPrefs): Boolean =
        com.hypernova.launcher.ui.theme.ThemeEngine.isNight(getApplication(), prefs)

    // The launcher can turn dark or light, or the palette change, with no
    // pref changing: the system's dark mode, Schedule's and Auto's
    // boundaries, the system's colors, the wallpaper. Judged by the colors
    // themselves, so a signal that changed none of them redraws nothing.
    fun refreshThemedIcons() {
        if (!prefsApplied) return
        viewModelScope.launch {
            lookRefresh.withLock {
                if (refreshLook(state.value.prefs)) iconGeneration.value += 1 else return@launch
            }
            // Nothing else warms after a theme flip: the drawer drew its
            // icons one by one as it was opened.
            withContext(Dispatchers.Default) {
                catalog.warmIcons(homeApps(repository.modelFlow.first()) + appsFlow.value)
            }
        }
    }

    private suspend fun refreshLook(prefs: com.hypernova.launcher.data.LauncherPrefs): Boolean {
        appliedThemedSig = themedIconSignature(prefs)
        appliedNight = isNightMode(prefs)
        return withContext(Dispatchers.Default) {
            applyLook(prefs).also { if (it) warmHomeFirst() }
        }
    }

    // Gives the catalog the mode, palette and themed colors as they now are
    // (a day/night icon pack swaps halves too, #288). True when the icons on
    // screen are out of date.
    private fun applyLook(prefs: com.hypernova.launcher.data.LauncherPrefs): Boolean {
        val look = iconLook(prefs)
        val packEvicted = catalog.applyNight(isNightMode(prefs), look.systemColors)
        val themedEvicted =
            catalog.applyThemedIcons(prefs.themedIcons, look.plate, look.glyph, prefs.themedIconsAutogen)
        val outdated = look.outdates(drawnLook, prefs.themedIcons, prefs.iconPack.isNotBlank())
        drawnLook = look
        return packEvicted || themedEvicted || outdated
    }

    private fun iconLook(prefs: com.hypernova.launcher.data.LauncherPrefs): com.hypernova.launcher.ui.theme.IconLook {
        val (plate, glyph) = themedIconColors(prefs)
        return com.hypernova.launcher.ui.theme.IconLook(
            plate, glyph, com.hypernova.launcher.ui.theme.SystemColors.key(getApplication())
        )
    }

    // Android's themed-icon colors from the palette (ThemedColors): a tonal
    // plate with a contrasting tinted glyph, flipped for dark mode. The
    // palette is read in the launcher's own dark or light, not the phone's.
    private fun themedIconColors(prefs: com.hypernova.launcher.data.LauncherPrefs): Pair<Int, Int> {
        val app = getApplication<Application>()
        val night = isNightMode(prefs)
        val palette = com.hypernova.launcher.ui.theme.PaletteFactory.resolve(
            com.hypernova.launcher.ui.theme.ThemedColors.inMode(app, night),
            prefs.paletteSource,
            prefs.paletteSeed,
            fallbackSeed = com.hypernova.launcher.ui.theme.ThemeEngine.accentColor(app, prefs.accentColor)
        )
        val themed = com.hypernova.launcher.ui.theme.ThemedColors
        return themed.plate(night).of(palette) to themed.glyph(night).of(palette)
    }

    fun folderMembers(folderId: String): List<LauncherItem> {
        return state.value.model.items.filter { it.container == ContainerType.FOLDER && it.folderId == folderId }.sortedBy { it.rank }
    }

    // Everything inside a folder, the folders inside it and theirs (#369).
    fun folderContents(folderId: String): List<LauncherItem> =
        com.hypernova.launcher.data.NestedFolders.contents(state.value.model.items, folderId)

    // The apps and shortcuts inside a folder at any depth: what its badge sums.
    fun folderLeaves(folderId: String): List<LauncherItem> =
        com.hypernova.launcher.data.NestedFolders.leaves(state.value.model.items, folderId)

    // The app a swipe-to-open folder's tap launches: its cover (#127), the
    // one picked in its Edit, else the first one its window shows.
    fun folderCoverMember(folder: LauncherItem): LauncherItem? =
        com.hypernova.launcher.data.FolderCover.cover(folder, folderMembers(folder.id))

    // The member whose icon and name the folder shows in place of its
    // preview, or null (FolderCover.face).
    fun folderFace(folder: LauncherItem): LauncherItem? =
        if (folder.itemType != ItemType.FOLDER || !folder.showCover) {
            null
        } else {
            com.hypernova.launcher.data.FolderCover.face(folder, folderMembers(folder.id))
        }

    fun setFolderSwipeToOpen(folderId: String, on: Boolean) = persist { repository.setFolderSwipeToOpen(folderId, on) }

    fun setFolderCover(folderId: String, coverId: String?) = persist { repository.setFolderCover(folderId, coverId) }

    fun setFolderShowCover(folderId: String, on: Boolean) = persist { repository.setFolderShowCover(folderId, on) }

    // What overlaps a placed item from below and above on its page.
    fun stacking(item: LauncherItem): WorkspaceGeometry.Stacking {
        val current = state.value
        return WorkspaceGeometry.stacking(current.model, item, current.prefs.gridCols, current.prefs.gridRows)
    }

    fun restackItem(itemId: String, toFront: Boolean) = persist { repository.restackItem(itemId, toFront) }

    // Long-press > Large icon / Normal icon. False, and nothing written,
    // when the page has no room for a large one.
    fun setIconSize(itemId: String, large: Boolean): Boolean {
        val current = state.value
        val cols = current.prefs.gridCols
        val rows = current.prefs.gridRows
        val shown = WorkspaceGeometry.fitted(current.model, cols, rows)
        if (com.hypernova.launcher.data.LargeIcons.withIconSize(shown, itemId, large, cols, rows) == null) return false
        persist { repository.setIconSize(itemId, large, cols, rows) }
        return true
    }

    // A widget's padding in dp: its own, or the Widget padding setting's.
    fun widgetPaddingDp(item: LauncherItem): Int = item.widgetPadding ?: state.value.prefs.widgetPadding

    // Null goes back to following the setting.
    fun setWidgetPadding(itemId: String, paddingDp: Int?) = persist { repository.setWidgetPadding(itemId, paddingDp) }

    // A widget's own colours (WidgetColors); null follows the setting.
    fun setWidgetColors(itemId: String, colors: String?) = persist { repository.setWidgetColors(itemId, colors) }

    // Widget stacks (#130). The next (+1) or previous (-1) widget of a stack.
    fun stepStack(itemId: String, delta: Int) {
        launchWrite { repository.changeStack(itemId) { com.hypernova.launcher.data.WidgetStacks.stepped(it, delta) } }
    }

    // The widget at `index` of the stack's order shows.
    fun showInStack(itemId: String, index: Int) {
        launchWrite { repository.changeStack(itemId) { com.hypernova.launcher.data.WidgetStacks.showing(it, index) } }
    }

    fun moveInStack(itemId: String, from: Int, to: Int) {
        launchWrite { repository.changeStack(itemId) { com.hypernova.launcher.data.WidgetStacks.moved(it, from, to) } }
    }

    // A widget taken out of a stack: onRemoved hears it once that is
    // saved, for its host id to be given back.
    fun removeFromStack(
        itemId: String,
        index: Int,
        onRemoved: (com.hypernova.launcher.data.StackedWidget) -> Unit
    ) {
        launchWrite {
            var gone: com.hypernova.launcher.data.StackedWidget? = null
            repository.changeStack(itemId) { item ->
                val (rest, member) = com.hypernova.launcher.data.WidgetStacks.removed(item, index)
                    ?: return@changeStack item
                gone = member
                rest
            }
            gone?.let(onRemoved)
        }
    }

    // A bound widget joins a stack and shows: onDone(false) when the stack
    // had gone meanwhile, for the widget to be placed elsewhere.
    fun addToStack(
        itemId: String,
        member: com.hypernova.launcher.data.StackedWidget,
        onDone: (Boolean) -> Unit
    ) {
        launchWrite {
            onDone(repository.changeStack(itemId) { com.hypernova.launcher.data.WidgetStacks.added(it, member) })
        }
    }

    // A placed widget dropped onto another of its size.
    fun mergeWidgets(targetId: String, draggedId: String) {
        launchWrite { repository.mergeWidgets(targetId, draggedId) }
    }

    fun unstackWidget(itemId: String) {
        val prefs = state.value.prefs
        launchWrite { repository.unstackWidget(itemId, prefs.gridCols, prefs.gridRows) }
    }

    // A restored stack's waiting widget, bound again without asking.
    // onDone(false): the stack changed meanwhile and the id is not used.
    fun setStackWidgetId(itemId: String, slot: Int, provider: String?, appWidgetId: Int, onDone: (Boolean) -> Unit) {
        launchWrite { onDone(repository.setStackWidgetId(itemId, slot, provider, appWidgetId)) }
    }

    fun addAppToWorkspace(
        app: LaunchableApp,
        page: Int,
        cellX: Int,
        cellY: Int,
        workspaceX: Float? = null,
        workspaceY: Float? = null,
        displace: List<WorkspaceGeometry.ReorderMove> = emptyList(),
        mergeFolders: Boolean = true,
        mergeTargetId: String? = null
    ) {
        val prefs = state.value.prefs
        launchWrite {
            repository.addAppToWorkspace(
                app, page, cellX, cellY, prefs.gridCols, prefs.gridRows,
                workspaceX, workspaceY, displace, mergeFolders, mergeTargetId
            )
        }
    }

    fun addShortcutToWorkspace(
        app: LaunchableApp,
        shortcutId: String,
        label: String,
        page: Int,
        cellX: Int,
        cellY: Int,
        workspaceX: Float? = null,
        workspaceY: Float? = null,
        iconBase64: String? = null,
        displace: List<WorkspaceGeometry.ReorderMove> = emptyList(),
        mergeFolders: Boolean = true,
        mergeTargetId: String? = null
    ) {
        val prefs = state.value.prefs
        launchWrite {
            repository.addShortcutToWorkspace(
                app, shortcutId, label, page, cellX, cellY, prefs.gridCols, prefs.gridRows,
                workspaceX, workspaceY, iconBase64, displace, mergeFolders, mergeTargetId
            )
        }
    }

    fun addShortcutToDock(
        app: LaunchableApp,
        shortcutId: String,
        label: String,
        iconBase64: String?,
        rank: Int,
        preferredPage: Int = 0
    ) {
        val prefs = state.value.prefs
        launchWrite {
            repository.addShortcutToDock(
                app, shortcutId, label, iconBase64, rank, prefs.gridCols, prefs.gridRows, preferredPage
            )
        }
    }

    // A drawer folder's copy on the home screen or in the dock: the apps
    // given, and the folders inside it with theirs (FolderFromDrawer).
    private fun folderCopy(group: DrawerGroup, apps: List<LaunchableApp>): List<FolderCopy> =
        FolderFromDrawer.contents(group) {
            drawerFolderContents(it, if (it.id == group.id) apps else drawerFolderApps(it))
        }

    fun addFolderToWorkspace(
        group: DrawerGroup,
        apps: List<LaunchableApp>,
        page: Int,
        cellX: Int,
        cellY: Int,
        workspaceX: Float? = null,
        workspaceY: Float? = null,
        displace: List<WorkspaceGeometry.ReorderMove> = emptyList()
    ) {
        val prefs = state.value.prefs
        val contents = folderCopy(group, apps)
        launchWrite {
            repository.addFolderToWorkspace(
                group, contents, page, cellX, cellY, prefs.gridCols, prefs.gridRows, workspaceX, workspaceY, displace
            )
        }
    }

    fun addFolderToDock(group: DrawerGroup, apps: List<LaunchableApp>, rank: Int, preferredPage: Int = 0) {
        val prefs = state.value.prefs
        val contents = folderCopy(group, apps)
        launchWrite {
            repository.addFolderToDock(group, contents, rank, prefs.gridCols, prefs.gridRows, preferredPage)
        }
    }

    fun addIntentItemToWorkspace(
        intentUri: String,
        label: String,
        iconBase64: String?,
        page: Int,
        cellX: Int,
        cellY: Int,
        workspaceX: Float? = null,
        workspaceY: Float? = null,
        displace: List<WorkspaceGeometry.ReorderMove> = emptyList()
    ) {
        val prefs = state.value.prefs
        launchWrite {
            repository.addIntentItemToWorkspace(
                intentUri, label, iconBase64, page, cellX, cellY,
                prefs.gridCols, prefs.gridRows, workspaceX, workspaceY, displace
            )
        }
    }

    fun addAppToDock(app: LaunchableApp, rank: Int, preferredPage: Int = 0) {
        val prefs = state.value.prefs
        launchWrite { repository.addAppToDock(app, rank, prefs.gridCols, prefs.gridRows, preferredPage) }
    }

    // A placed widget onto `rect` (in cells, half ones included).
    fun moveWidget(
        itemId: String,
        page: Int,
        rect: WorkspaceGeometry.CellRect,
        displace: List<WorkspaceGeometry.ReorderMove>
    ) {
        val prefs = state.value.prefs
        launchWrite { repository.moveWidget(itemId, page, rect, prefs.gridCols, prefs.gridRows, displace) }
    }

    fun moveItemToWorkspace(
        itemId: String,
        page: Int,
        cellX: Int,
        cellY: Int,
        workspaceX: Float? = null,
        workspaceY: Float? = null,
        displace: List<WorkspaceGeometry.ReorderMove> = emptyList(),
        mergeFolders: Boolean = true,
        mergeTargetId: String? = null
    ) {
        val prefs = state.value.prefs
        launchWrite {
            repository.moveItemToWorkspace(
                itemId, page, cellX, cellY, prefs.gridCols, prefs.gridRows,
                workspaceX, workspaceY, displace, mergeFolders, mergeTargetId
            )
        }
    }

    fun moveItemToDock(itemId: String, rank: Int) = persist { repository.moveItemToDock(itemId, rank) }

    fun mergeIntoDock(item: LauncherItem, rank: Int) = persist { repository.mergeIntoDock(item, rank) }

    fun moveIntoFolder(itemId: String, folderId: String) = persist { repository.moveItemIntoFolder(itemId, folderId) }

    // A drop inside a folder a drag sprang open, at its place among the
    // folder's icons.
    fun dropIntoFolder(item: LauncherItem, folderId: String, index: Int) =
        persist { repository.dropIntoFolder(item, folderId, index) }

    fun applyFolderChecklist(folderId: String, added: List<LaunchableApp>, removedIds: Set<String>) =
        persist { repository.applyFolderChecklist(folderId, added, removedIds) }

    fun removeItem(itemId: String) = persist { repository.removeItem(itemId) }

    fun renameFolder(folderId: String, name: String) = persist { repository.renameFolder(folderId, name) }

    fun sortFolder(folderId: String) = persist { repository.sortFolder(folderId) }

    fun reorderFolder(folderId: String, orderedIds: List<String>) =
        persist { repository.reorderFolder(folderId, orderedIds) }

    fun setFolderKeepSorted(folderId: String, on: Boolean) =
        persist { repository.setFolderKeepSorted(folderId, on) }

    fun addWidget(
        page: Int,
        cellX: Int,
        cellY: Int,
        appWidgetId: Int,
        provider: String,
        label: String,
        spanX: Int,
        spanY: Int,
        displace: List<WorkspaceGeometry.ReorderMove> = emptyList(),
        userSerial: Long = 0L
    ) {
        val prefs = state.value.prefs
        launchWrite {
            repository.addWidget(
                page, cellX, cellY, prefs.gridCols, prefs.gridRows, appWidgetId, provider, label, spanX, spanY,
                displace, userSerial
            )
        }
    }

    // Every host id the model still references: workspace/dock items plus
    // feed-card featured widgets. sweepOrphanWidgetIds reclaims the rest, so
    // omitting a source here would delete its live widgets.
    // Every host id something still points at: widgets on the pages, widget
    // cards, and the search bar's Replace widget, which lives in a pref. The
    // orphan sweep deletes whatever this leaves out, so it must be complete,
    // and it is null while the layout can't be read: then nobody knows.
    // The saved home profiles' widgets (#132) count too: they stay bound
    // while their profile isn't on show.
    suspend fun persistedWidgetIds(): Set<Int>? {
        if (!repository.modelReadable()) return null
        val profileWidgets = repository.homeProfileWidgetIds() ?: return null
        val model = repository.modelFlow.first()
        val searchBarWidget = preferences.snapshot().searchBarWidgetId
        return (profileWidgets + model.items.mapNotNull { it.appWidgetId } +
            // The widgets waiting in a stack (#130), out of view.
            com.hypernova.launcher.data.WidgetStacks.waitingIds(model) +
            model.feedCards.mapNotNull { it.appWidgetId } +
            com.hypernova.launcher.data.PopupWidgets.ids(model) +
            listOfNotNull(searchBarWidget.takeIf { it != 0 })).toSet()
    }

    // Widget pop-ups from icons (#129): the app's choice, kept on its drawer
    // entry's override whichever icon of it was swiped.
    fun popupWidgetOf(appKey: String): AppOverride? = state.value.model.appOverrides[appKey]

    fun setPopupWidget(appKey: String, appWidgetId: Int, provider: String) = persist {
        repository.setAppOverride(appKey) { com.hypernova.launcher.data.PopupWidgets.picked(it, appWidgetId, provider) }
    }

    // The choice cleared: the next swipe asks again. The id is given back
    // as the layout lets go of it (watchPopupWidgetIds).
    fun clearPopupWidget(appKey: String) = persist {
        repository.setAppOverride(appKey) { it.withoutPopupWidget() }
    }

    // The overrides as icons and names read them: a pop-up widget picked or
    // bound again (#129) changes no icon.
    private fun iconOverrides(model: com.hypernova.launcher.data.LauncherModel): Map<String, AppOverride> =
        model.appOverrides.mapValues { it.value.withoutPopupWidget() }

    // A pop-up widget's host id goes back to the widget host as soon as no
    // layout holds it: its choice cleared or changed, its app uninstalled
    // (PackageRemoval drops the app's override), Clean up leftovers (#108),
    // or a restore. Not while anything saved still points at it, nor while
    // the layout can't be read. Whatever a crash in between leaves is the
    // start-up sweep's.
    private fun watchPopupWidgetIds() {
        viewModelScope.launch {
            var held: Set<Int>? = null
            repository.modelFlow.map(com.hypernova.launcher.data.PopupWidgets::ids).distinctUntilChanged().collect { ids ->
                val before = held
                held = ids
                if (before == null || before.all { it in ids }) return@collect
                val referenced = persistedWidgetIds() ?: return@collect
                releaseWidgetIds(com.hypernova.launcher.data.PopupWidgets.released(before, ids, referenced))
            }
        }
    }

    // The host is addressed by id alone, so a local instance frees them.
    private fun releaseWidgetIds(ids: Collection<Int>) {
        if (ids.isEmpty()) return
        com.hypernova.launcher.runLogged("release widget ids") {
            val host = android.appwidget.AppWidgetHost(
                getApplication(), com.hypernova.launcher.widget.HypernovaWidgetHost.HOST_ID
            )
            ids.forEach(host::deleteAppWidgetId)
        }
    }

    // Home profiles (#132): Settings > Home screen > Home profiles and the
    // Switch home profile action. Each throws when it couldn't be saved,
    // for the caller to say so.
    suspend fun homeProfiles(): com.hypernova.launcher.data.HomeProfilesState? = repository.homeProfiles()

    suspend fun homeProfileWidgetIds(): Set<Int>? = repository.homeProfileWidgetIds()

    suspend fun saveHomeProfile(name: String) = repository.saveHomeProfile(name)

    suspend fun renameHomeProfile(id: String, name: String) = repository.renameHomeProfile(id, name)

    suspend fun updateHomeProfile(id: String) = repository.updateHomeProfile(id)

    // A deleted profile's widgets go back to the host unless the layout on
    // show or another profile still holds them.
    suspend fun deleteHomeProfile(id: String) {
        val gone = repository.deleteHomeProfile(id)
        if (gone.isEmpty()) return
        val referenced = persistedWidgetIds() ?: return
        releaseWidgetIds(gone - referenced)
    }

    // The layout now on show, or null when the profile already was. An app
    // that may come back (a paused work profile) keeps its icon live.
    suspend fun switchHomeProfile(id: String): com.hypernova.launcher.data.LauncherModel? =
        withContext(Dispatchers.IO) {
            repository.switchHomeProfile(
                id,
                { pkg, serial -> !catalog.isUninstalled(pkg, serial) },
                widgetBoundCheck()
            )
        }

    // Where the Switch home profile action goes: the profile after the one
    // on show; none with none to go to (no profiles, or only that one), and
    // not from a layout no profile holds (HomeProfiles.actionTarget).
    internal suspend fun nextHomeProfile(): com.hypernova.launcher.data.HomeProfiles.ActionTarget {
        val state = homeProfiles() ?: return com.hypernova.launcher.data.HomeProfiles.ActionTarget.None
        return com.hypernova.launcher.data.HomeProfiles.actionTarget(
            com.hypernova.launcher.data.HomeProfileList(profiles = state.profiles), state.activeId
        )
    }

    // The Switch home profile action, seen through once begun: onDone on
    // the main thread with where it went (or why it didn't) and whether it
    // failed.
    internal fun switchToNextHomeProfile(
        onDone: (target: com.hypernova.launcher.data.HomeProfiles.ActionTarget, failed: Boolean) -> Unit
    ) {
        viewModelScope.launch {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                val next = com.hypernova.launcher.runLogged("read home profiles") { nextHomeProfile() }
                val target = next.getOrNull()
                if (target !is com.hypernova.launcher.data.HomeProfiles.ActionTarget.To) {
                    onDone(target ?: com.hypernova.launcher.data.HomeProfiles.ActionTarget.None, next.isFailure)
                    return@withContext
                }
                val switched = com.hypernova.launcher.runLogged("switch home profile") {
                    switchHomeProfile(target.profile.id)
                }
                onDone(target, switched.isFailure)
            }
        }
    }

    // How many home profile switches this process has seen (#132): an Undo
    // bar made before one would put its item into the other layout.
    val homeProfileSwitches: Int get() = repository.homeProfileSwitches

    // The widgets Android's own restore re-bound under fresh ids: the layout
    // and the search bar's replaced widget follow the map, and come up live
    // with the settings their apps kept. False while the layout can't be
    // read - the map then waits for a later start instead of being dropped.
    suspend fun adoptRestoredWidgetIds(oldToNew: Map<Int, Int>): Boolean {
        val bound = widgetBoundCheck()
        if (!repository.adoptRestoredWidgetIds(oldToNew, bound)) return false
        val prefs = preferences.snapshot()
        val moved = oldToNew[prefs.searchBarWidgetId]
        if (moved != null && bound(moved, prefs.searchBarWidgetProvider)) {
            preferences.setSearchBarWidget(moved, prefs.searchBarWidgetProvider)
        }
        return true
    }

    fun setWidgetId(itemId: String, appWidgetId: Int) = persist { repository.setWidgetId(itemId, appWidgetId) }

    fun resizeWidget(
        itemId: String,
        rect: WorkspaceGeometry.CellRect,
        onRefused: () -> Unit = {},
        onSaved: () -> Unit = {}
    ) {
        val prefs = state.value.prefs
        launchWrite {
            if (repository.resizeWidget(itemId, rect, prefs.gridCols, prefs.gridRows)) onSaved() else onRefused()
        }
    }

    // A dead widget's replacement: onDone(true) once the new widget holds
    // the old item's place, onDone(false) when the old item had gone.
    fun replaceWidget(
        oldItemId: String,
        appWidgetId: Int,
        provider: String,
        label: String,
        minSpanX: Int,
        minSpanY: Int,
        userSerial: Long,
        onDone: (Boolean) -> Unit
    ) {
        val prefs = state.value.prefs
        launchWrite {
            onDone(
                repository.replaceWidget(
                    oldItemId, prefs.gridCols, prefs.gridRows, appWidgetId, provider, label, minSpanX, minSpanY,
                    userSerial
                )
            )
        }
    }

    fun setDesktopPadding(horizontal: Int, vertical: Int) = persist { preferences.setDesktopPadding(horizontal, vertical) }

    // Ids this run has put in the search bar: the start-up sweep may have
    // read the store before their save landed, and must not free them.
    private val searchBarWidgetCommitIds = mutableSetOf<Int>()

    internal fun isSearchBarWidgetCommittedHere(id: Int): Boolean = id in searchBarWidgetCommitIds

    // The search bar's widget, or 0 for the built-in bar. The id it held is
    // given back to the host only once the new one is saved, and a new id
    // that couldn't be saved is given back instead: either way the bar is
    // never left pointing at a freed widget. expectedId: see
    // LauncherPreferences.setSearchBarWidget.
    fun setSearchBarWidget(id: Int, provider: String, expectedId: Int? = null) {
        if (id != 0) searchBarWidgetCommitIds += id
        viewModelScope.launch {
            withContext(kotlinx.coroutines.NonCancellable) {
                val saved = com.hypernova.launcher.runLogged("save search bar widget") {
                    preferences.setSearchBarWidget(id, provider, expectedId)
                }
                releaseWidgetIds(
                    listOfNotNull(
                        com.hypernova.launcher.data.SearchBarWidgetSave.unusedId(
                            id, saved, state.value.prefs.searchBarWidgetId
                        )
                    )
                )
                if (saved.isFailure) {
                    if (id != 0) {
                        android.widget.Toast.makeText(
                            getApplication(), R.string.widget_bind_failed, android.widget.Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        tellSaveFailed()
                    }
                }
            }
        }
    }

    // Rewrites one context's slice of the labelConfig document. The transform
    // sees the stored override (values kept while switched off); an all-null
    // or switched-off one inherits the desktop labels.
    fun updateLabelOverride(context: LabelContext, transform: (LabelOverride) -> LabelOverride) {
        launchWrite {
            preferences.update(Pref.labelConfig) { stored ->
                val config = LabelConfig.decode(stored.labelConfig)
                config.with(context, transform(config.stored(context))).encode()
            }
        }
    }

    // Custom font... (#122): the label font file now in use, its older files
    // deleted. Null is Remove custom font: the file goes and every label
    // that drew with it is Default again. Each write reads the stored value
    // in its own edit, so the font choice written next to it isn't lost.
    fun setCustomLabelFont(name: String?) = persist {
        preferences.update(Pref.labelConfig) { LabelConfig.decode(it.labelConfig).withCustomFont(name).encode() }
        if (name == null) {
            preferences.update(Pref.labelFont) {
                if (it.labelFont == LabelFont.CUSTOM) LabelFont.DEFAULT else it.labelFont
            }
        }
        withContext(Dispatchers.IO) { CustomLabelFont.removeExcept(getApplication(), name) }
    }

    // Custom font... (#122): copies the picked file in and, once it loads as
    // a font, makes it the custom font and chooses it, for every label
    // (target null) or for one surface's own labels. Run here rather than
    // by the settings screen, and to the end once started, so a rotation or
    // Back while a large file copies neither loses the choice nor leaves the
    // file in unused.
    fun importLabelFont(uri: android.net.Uri, target: LabelContext?) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                val name = withContext(Dispatchers.IO) { CustomLabelFont.import(app, uri) }
                if (name == null) {
                    android.widget.Toast.makeText(app, R.string.font_custom_failed, android.widget.Toast.LENGTH_LONG).show()
                    return@withContext
                }
                com.hypernova.launcher.runLogged("save to the settings store") {
                    preferences.update(Pref.labelConfig) { stored ->
                        val config = LabelConfig.decode(stored.labelConfig).withCustomFont(name)
                        val chosen = target?.let { config.with(it, config.stored(it).copy(font = LabelFont.CUSTOM.name)) }
                        (chosen ?: config).encode()
                    }
                    if (target == null) preferences.set(Pref.labelFont, LabelFont.CUSTOM)
                    withContext(Dispatchers.IO) { CustomLabelFont.removeExcept(app, name) }
                }.onFailure { tellSaveFailed() }
            }
        }
    }

    // A setting changed from its stored value, in one edit (LauncherPreferences.update).
    fun <T : Any> update(spec: com.hypernova.launcher.data.PrefSpec<T>, transform: (LauncherPrefs) -> T) =
        persist { preferences.update(spec, transform) }

    fun setFolderShowCount(value: Boolean) = persist { preferences.setFolderShowCount(value) }

    fun setThemeSchedule(startMinute: Int, endMinute: Int) = persist { preferences.setThemeSchedule(startMinute, endMinute) }

    fun setPopupActionIcons(value: Boolean) = persist { preferences.setPopupActionIcons(value) }

    fun clearIconCache() = persist { preferences.requestIconCacheClear() }

    // Labs' Reload app list (#112): every app, its name and its icon read
    // again, as a restart would, without force-stopping the launcher. The
    // shared catalog's apps and icons are read afresh first, then every view
    // model lists the apps again; onDone runs on the main thread once a
    // scan begun after that has finished. Nothing is saved. In the process's
    // scope, not this view model's: leaving Settings soon after the tap
    // cleared it, which stopped the reload part way, the launcher never
    // told, or dropped the toast.
    fun reloadAppList(onDone: () -> Unit) {
        val catalog = catalog
        reloadScope.launch {
            catalog.forgetApps()
            val ticket = scans.current()
            // With no view model alive no scan follows, and none is needed:
            // the next one to start lists the apps anyway.
            val heard = appListReloads.subscriptionCount.value > 0
            appListReloads.emit(Unit)
            if (heard) scans.awaitAfter(ticket)
            withContext(Dispatchers.Main) { onDone() }
        }
    }

    // Labs' Export PNG: the drawn item, held across a recreate while the
    // file picker is open (LauncherActivity.exportPngLauncher).
    var pendingExportPng: android.graphics.Bitmap? = null

    // A picked backup waiting for its Restore confirmation, with the file's
    // name; and an import that finished while no screen was there to hear
    // it. Here, not in the screen, so a recreate (a rotation, a dark-mode
    // switch while a cloud file downloads) neither drops the pick nor
    // leaves the first run on its welcome page after a restore (B27).
    internal val pendingImport =
        MutableStateFlow<Pair<com.hypernova.launcher.data.imports.PickedBackup, String?>?>(null)

    // What the waiting pick is to bring back, as last chosen in its dialog
    // (#110), with the pick it was chosen for: a recreate asks again with
    // the same choice, not Home screen and settings.
    internal var pendingImportParts: Pair<
        Pair<com.hypernova.launcher.data.imports.PickedBackup, String?>,
        com.hypernova.launcher.data.RestoreParts
        >? = null
    val importDone = MutableStateFlow(false)

    // Save APK's source while the save picker is up: kept here, not in the
    // screen, so a recreate meanwhile still writes the file (B39). The APK
    // paths: the base, then a split app's splits (saved as one archive).
    var pendingApk: List<String>? = null

    // The same for the phone permission's Direct dial (the call to place
    // once it is answered) and for an icon swipe set from an app's shortcut
    // screen (the item, and whether it is the swipe down): in the screen,
    // a recreate under the other screen dropped them (B39).
    var pendingCall: android.content.Intent? = null
    var pendingSwipeShortcut: Pair<String, Boolean>? = null

    // An app checklist open in Settings (Hidden apps, Badged apps): which
    // one, and its ticks by app as they stand, unsaved. A recreate closes
    // the dialog with the screen; the new screen opens it again with these
    // ticks (B126). Cleared when it is saved, cancelled or left.
    class OpenChecklist(val kind: String, val keys: List<String>, val ticks: BooleanArray)
    var openChecklist: OpenChecklist? = null

    // A settings page's reset still offering its Undo (#89): the page, and
    // the settings as they were. A reset that changes the accent recreates
    // the screen, which drops the snackbar; the new screen offers it again
    // from this. Held in memory only, and cleared once the snackbar goes.
    class PageUndo(@androidx.annotation.StringRes val title: Int, val before: LauncherPrefs)
    var pageUndo: PageUndo? = null

    // As PageUndo, for one setting a long press put back (#91): the page
    // and row it was on, and the value it had (SettingReset.valueOf).
    class SettingUndo(
        @androidx.annotation.StringRes val page: Int,
        @androidx.annotation.StringRes val row: Int,
        val before: Any?
    )
    var settingUndo: SettingUndo? = null

    // A widget part way through being added (LauncherActivity's
    // PendingWidget), held across a recreate while the system's bind or the
    // widget's own setup screen is up.
    var pendingWidgetAdd: Any? = null

    // Where a shortcut row dragged out of the add sheet was dropped, held
    // across a recreate while the app's shortcut screen is up
    // (ShortcutPlacer).
    var pendingShortcutCell: ShortcutPlacer.DropCell? = null
    // The app whose shortcut screen is open: whether it may place calls
    // decides whether its direct-call shortcut stays one (StoredIntents).
    var pendingShortcutCreator: String? = null

    fun feedCards(): List<com.hypernova.launcher.feed.FeedCard> = state.value.model.feedCards

    fun upsertFeedCard(card: com.hypernova.launcher.feed.FeedCard) = persist { repository.upsertFeedCard(card) }

    fun updateFeedCard(
        cardId: String,
        transform: (com.hypernova.launcher.feed.FeedCard) -> com.hypernova.launcher.feed.FeedCard
    ) = persist { repository.updateFeedCard(cardId, transform) }

    fun removeFeedCard(cardId: String) = persist { repository.removeFeedCard(cardId) }

    fun restoreFeedCard(card: com.hypernova.launcher.feed.FeedCard, index: Int) =
        persist { repository.restoreFeedCard(card, index) }

    // A removed widget card whose Undo has gone gives its host id back then,
    // rather than at the next start's sweep (B47). Not while anything saved
    // still points at the id: an Undo that raced the bar, or a store that
    // can't be read, keeps it. The host is addressed by id alone, so a local
    // instance frees it.
    fun releaseRemovedCardWidget(card: com.hypernova.launcher.feed.FeedCard) {
        val id = card.appWidgetId ?: return
        viewModelScope.launch {
            val referenced = persistedWidgetIds() ?: return@launch
            if (id in referenced) return@launch
            com.hypernova.launcher.runLogged("release removed card widget") {
                android.appwidget.AppWidgetHost(
                    getApplication(), com.hypernova.launcher.widget.HypernovaWidgetHost.HOST_ID
                ).deleteAppWidgetId(id)
            }
        }
    }

    fun feedOrder(): List<String> = state.value.model.feedOrder

    fun setFeedOrder(keys: List<String>) = persist { repository.setFeedOrder(keys) }

    fun setCardWidget(cardId: String, appWidgetId: Int, provider: String) = persist { repository.setCardWidget(cardId, appWidgetId, provider) }

    // Undo-remove: puts the captured item (plus folder members) back.
    fun restoreItems(items: List<LauncherItem>) {
        val prefs = state.value.prefs
        launchWrite {
            repository.restoreItems(items, prefs.gridCols, prefs.gridRows, prefs.dockCount * prefs.dockPages.coerceAtLeast(1))
        }
    }

    // Undo of an app's removal from a two-app folder, which dissolved it:
    // the app left behind gives way, and the folder comes back whole.
    fun restoreFolder(items: List<LauncherItem>) {
        val prefs = state.value.prefs
        launchWrite {
            val dockSlots = prefs.dockCount * prefs.dockPages.coerceAtLeast(1)
            repository.replaceItems(items, prefs.gridCols, prefs.gridRows, dockSlots)
        }
    }

    // A home or dock folder moved into the drawer (FolderToDrawer), with
    // the folders inside it at any depth (#420). onMoved hears it once it is
    // saved; not when the folder holds no app a drawer group can, and
    // nothing moved.
    fun moveFolderToDrawer(folderId: String, target: DrawerTarget, onMoved: (FolderMove) -> Unit) {
        val prefs = state.value.prefs
        launchWrite {
            repository.moveFolderToDrawer(folderId, target, prefs.gridCols, prefs.gridRows)?.let(onMoved)
        }
    }

    // The move's Undo: the groups go (and their places in a tab), and the
    // home screen comes back as it was, in one write.
    fun undoFolderMove(move: FolderMove) {
        val prefs = state.value.prefs
        launchWrite {
            val dockSlots = prefs.dockCount * prefs.dockPages.coerceAtLeast(1)
            repository.undoFolderMove(move, prefs.gridCols, prefs.gridRows, dockSlots)
        }
    }

    // Snapshot for search ranking and the frequent-apps strip.
    fun launchCounts(): Map<String, Int> = launchCounts

    suspend fun recentSearches(): List<String> = preferences.recentSearches()

    fun recordSearch(query: String) = persist { preferences.recordSearch(query) }

    suspend fun removeRecentSearch(query: String) = preferences.removeRecentSearch(query)

    // Pinned search results (#119): read, and changed from what is stored.
    suspend fun searchPins(): List<com.hypernova.launcher.data.SearchPin> = preferences.searchPins()

    suspend fun updateSearchPins(
        transform: (List<com.hypernova.launcher.data.SearchPin>) -> List<com.hypernova.launcher.data.SearchPin>
    ): List<com.hypernova.launcher.data.SearchPin> = preferences.updateSearchPins(transform)

    fun persistDockPage(page: Int) = persist { preferences.setDockPageState(page) }

    suspend fun restoredDockPage(): Int = preferences.restoredDockPage()

    fun setGestureBinding(gesture: Gesture, binding: GestureBinding) {
        launchWrite {
            preferences.setGestureBinding(gesture.name, GestureDefaults.encode(gesture, binding))
        }
    }

    // The Open App Drawer row's pick. It writes the swipe-up gesture and, for
    // Icon, adds one dock icon; nothing else. The icon goes in first and the
    // swipe is freed after it, so a refusal (the dock is off, or its main
    // page has no free slot) leaves everything as it was and is reported.
    // No icon is ever removed: Other with a drawer icon in the dock frees
    // the swipe and says the icon still opens it.
    fun setDrawerOpenMode(
        mode: DrawerOpenMode,
        iconLabel: String,
        onNote: (DrawerOpenNote) -> Unit = {}
    ) {
        val current = state.value
        val prefs = current.prefs
        // With the dock off, a drawer icon in it opens nothing: Icon can't
        // rely on one already placed there (B7).
        if (mode == DrawerOpenMode.ICON && !prefs.dockEnabled) {
            onNote(DrawerOpenNote.DOCK_OFF)
            return
        }
        val needsIcon = mode == DrawerOpenMode.ICON &&
            !DrawerOpening.hasDockIcon(current.model.items)
        var rank: Int? = null
        if (needsIcon) {
            if (!prefs.dockEnabled) {
                onNote(DrawerOpenNote.DOCK_OFF)
                return
            }
            rank = DrawerOpening.freeDockRank(current.model.items, prefs.dockCount)
            if (rank == null) {
                onNote(DrawerOpenNote.DOCK_FULL)
                return
            }
        }
        launchWrite {
            if (rank != null) {
                repository.addIntentItemToDock(
                    DrawerOpening.iconUri, iconLabel, rank,
                    prefs.gridCols, prefs.gridRows
                )
            }
            DrawerOpening.swipeUpFor(mode, prefs.gestureBindings)?.let {
                preferences.setGestureBinding(Gesture.SWIPE_UP.name, GestureDefaults.encode(Gesture.SWIPE_UP, it))
            }
            if (mode == DrawerOpenMode.OTHER && prefs.dockEnabled && DrawerOpening.hasDockIcon(current.model.items)) {
                onNote(DrawerOpenNote.ICON_KEPT)
            }
        }
    }

    fun gestureBindings(): Map<Gesture, GestureBinding> =
        GestureDefaults.decode(state.value.prefs.gestureBindings)

    // What the Nova-style preset would change in the gestures now.
    fun novaGestureChanges(): List<NovaGestures.Change> {
        val prefs = state.value.prefs
        return NovaGestures.changes(prefs.gestureBindings, prefs.homeButtonAction, prefs.homeSearch)
    }

    // Applies the Nova-style preset: every gesture and the Home button, in one
    // write. onApplied gets what was there before, for restoreGestures.
    fun applyNovaGestures(onApplied: (com.hypernova.launcher.data.LauncherPreferences.GestureSnapshot) -> Unit) {
        launchWrite {
            val before = preferences.setGestures(
                NovaGestures.bindings.map { (gesture, binding) -> gesture.name to GestureDefaults.encode(gesture, binding) }.toMap(),
                GestureDefaults.encodeBinding(NovaGestures.homeButton),
                NovaGestures.homeSearch
            )
            onApplied(before)
        }
    }

    // Undoes applyNovaGestures: the gestures and the Home button as they were.
    fun restoreGestures(snapshot: com.hypernova.launcher.data.LauncherPreferences.GestureSnapshot) =
        persist { preferences.restoreGestures(snapshot) }

    // What a fresh install on this screen starts with (resetToDefaults, and
    // a settings page's Reset this page).
    fun freshSettings(): LauncherPrefs =
        com.hypernova.launcher.ui.settings.PageDefaults.fresh(DeviceProfile.forDevice(getApplication()))

    // A settings page's options back to their defaults, in one write (#89).
    // onReset gets the settings as they were, for restorePage.
    fun resetPage(page: com.hypernova.launcher.ui.settings.PageDefaults.Page, onReset: (LauncherPrefs) -> Unit) {
        val defaults = freshSettings()
        launchWrite {
            val before = preferences.rewrite(page.written) {
                com.hypernova.launcher.ui.settings.PageDefaults.applied(it, page, defaults)
            }
            onReset(before)
        }
    }

    // Undoes resetPage: the page's options as they were, the rest as they are now.
    fun restorePage(page: com.hypernova.launcher.ui.settings.PageDefaults.Page, before: LauncherPrefs) = persist {
        preferences.rewrite(page.written) { com.hypernova.launcher.ui.settings.PageDefaults.applied(it, page, before) }
    }

    fun shortcutsFor(packageName: String, userSerial: Long): List<android.content.pm.ShortcutInfo> =
        catalog.shortcutsFor(packageName, userSerial)

    fun setIconShape(shape: IconShape) = persist { preferences.set(Pref.iconShape, shape) }

    fun setScrollEffect(effect: ScrollEffect) = persist { preferences.set(Pref.scrollEffect, effect) }

    // An app hidden while Keep hidden apps out of history is on (#105) has
    // its launch counts and recent entry forgotten as well.
    fun setAppHidden(app: LaunchableApp, hidden: Boolean) = persist {
        val key = hiddenKey(app)
        preferences.setAppHidden(key, hidden)
        if (hidden && preferences.keepHiddenOutOfUsage()) preferences.forgetLaunches { it == key }
    }

    fun isAppHidden(app: LaunchableApp): Boolean = hiddenKey(app) in state.value.prefs.hiddenApps

    // Drawer visibility is per launchable activity, not per package: some apps
    // ship several entries and users hide them individually.
    fun hiddenKey(app: LaunchableApp): String = "${app.userSerial}/${app.packageName}/${app.className}"

    // Every list but the private space's own tab and search leaves its apps
    // out: they can't go home, into folders or onto gestures, which would
    // still show or open them once the space is locked.
    fun visibleApps(): List<LaunchableApp> {
        val current = state.value
        val hidden = current.prefs.hiddenApps
        // Launch counts only order the usage sorts: keyed on them always,
        // every app launch re-sorted the whole list at the next open.
        val sort = current.prefs.drawerSort
        val byUsage = sort == com.hypernova.launcher.ui.DrawerSort.MOST_USED ||
            sort == com.hypernova.launcher.ui.DrawerSort.RECENTLY_USED
        val inputs = listOf(
            current.apps, hidden, current.model.appOverrides, sort,
            launchCounts.takeIf { byUsage }, recentLaunches.takeIf { byUsage },
            java.util.Locale.getDefault()
        )
        visibleAppsMemo?.takeIf { it.matches(inputs) }?.let { return it.value.first }
        val apps = sortedApps(withOverrides(current.apps.filterNot { it.privateSpace || hiddenKey(it) in hidden }))
        visibleAppsMemo = Memo(inputs, apps to apps.map(::hiddenKey))
        return apps
    }

    // visibleApps() with each app's key beside it, by position.
    private fun visibleAppKeys(): Pair<List<LaunchableApp>, List<String>> {
        val apps = visibleApps()
        return visibleAppsMemo?.value?.takeIf { it.first === apps } ?: (apps to apps.map(::hiddenKey))
    }

    // A drawer tab switch asks for the visible apps once per folder and tab
    // (#278), and each answer sorted every app with a Collator: kept while
    // what it is made from is the same objects.
    private class Memo<T>(val inputs: List<Any?>, val value: T) {
        fun matches(now: List<Any?>): Boolean =
            inputs.size == now.size && inputs.indices.all { inputs[it] === now[it] }
    }

    @Volatile private var visibleAppsMemo: Memo<Pair<List<LaunchableApp>, List<String>>>? = null
    @Volatile private var drawerGroupsMemo: Memo<List<DrawerGroup>>? = null

    // Listed only while the space is unlocked (AppCatalog).
    fun privateApps(): List<LaunchableApp> {
        val hidden = state.value.prefs.hiddenApps
        return sortedApps(withOverrides(state.value.apps.filter { it.privateSpace && hiddenKey(it) !in hidden }))
    }

    // Search's Unlock to show hidden apps row (#117): Search hidden apps
    // on, apps hidden, and Require unlock to show hidden apps keeping them
    // out of search until the screen lock is confirmed.
    fun hiddenAppsSearchLocked(): Boolean {
        val prefs = state.value.prefs
        return com.hypernova.launcher.data.HiddenAppsLock.searchAsks(
            prefs.searchHiddenApps, prefs.hiddenApps.isNotEmpty(), hiddenAppsLockState.value, HiddenAppsGate.unlocked
        ) { HiddenAppsGate.deviceSecure(getApplication()) }
    }

    // The apps search matches: the drawer's and the unlocked private
    // space's, plus the hidden ones when the user wants them found, and,
    // while Require unlock to show hidden apps is on (#117), once they
    // have been unlocked.
    fun searchableApps(): List<LaunchableApp> {
        val hidden = state.value.prefs.searchHiddenApps &&
            com.hypernova.launcher.data.HiddenAppsLock.searchFindsHidden(
                hiddenAppsLockState.value, HiddenAppsGate.unlocked
            ) { HiddenAppsGate.deviceSecure(getApplication()) }
        return (if (hidden) appsForPicking() else visibleApps()) + privateApps()
    }

    // Every app, hidden ones too, under the names the user gave them: what a
    // gesture or icon swipe can open.
    fun appsForPicking(): List<LaunchableApp> =
        sortedApps(withOverrides(state.value.apps.filterNot { it.privateSpace }))

    private fun withOverrides(apps: List<LaunchableApp>): List<LaunchableApp> {
        val overrides = state.value.model.appOverrides
        return apps.map { app ->
            val override = overrides[hiddenKey(app)] ?: return@map app
            app.copy(
                label = override.customLabel ?: app.label,
                hideLabel = override.hideLabel,
                keywords = com.hypernova.launcher.data.AppKeywords.parse(override.searchKeywords)
            )
        }
    }

    // What a placed item shows: a shortcut's own edit, or an app copy's own
    // name and hidden label with its own icon or else the drawer's
    // (AppItemEdits).
    fun overrideFor(item: LauncherItem): AppOverride? {
        if (item.itemType == ItemType.SHORTCUT) return item.shortcutEdit
        return AppItemEdits.effective(item, state.value.model.appOverrides)
    }

    // An app copy's Edit: saved on the item, the drawer's icon left out
    // when it is unchanged so the copy keeps following it. Reset (null)
    // gives the copy back the app's own name and the drawer's icon.
    fun setItemAppEdit(item: LauncherItem, app: LaunchableApp, edit: AppOverride?) {
        val drawer = state.value.model.appOverrides[hiddenKey(app)]
        val stored = edit?.let { AppItemEdits.stored(it, drawer) }
        persist { repository.setItemAppEdit(item.id, rawLabelOf(app), stored) }
    }

    fun overrideFor(app: LaunchableApp): AppOverride =
        state.value.model.appOverrides[hiddenKey(app)] ?: AppOverride()

    // The catalog's label, ignoring any rename override.
    fun rawLabelOf(app: LaunchableApp): String =
        state.value.apps.firstOrNull {
            it.packageName == app.packageName && it.className == app.className &&
                it.userSerial == app.userSerial
        }?.label ?: app.label

    fun renameShortcut(itemId: String, label: String) = persist { repository.renameShortcut(itemId, label) }

    fun editShortcut(itemId: String, label: String, edit: AppOverride) =
        persist { repository.editShortcut(itemId, label, edit) }

    fun setAppOverride(app: LaunchableApp, transform: (AppOverride) -> AppOverride) {
        val key = hiddenKey(app)
        launchWrite {
            // The drawer entry's edit. Placed copies keep their own names
            // and hidden labels; those with no icon of their own draw its icon.
            val after = transform(state.value.model.appOverrides[key] ?: AppOverride())
            repository.setAppOverride(key) { after }
        }
    }

    fun setFolderIcon(folderId: String, pack: String?, drawableName: String?, base64: String? = null) = persist { repository.setFolderIcon(folderId, pack, drawableName, base64) }

    fun setFolderIconRaw(folderId: String, raw: Boolean) = persist { repository.setFolderIconRaw(folderId, raw) }

    fun customIcons(): CustomIcons.Count {
        val count = CustomIcons.count(state.value.model)
        return count.copy(folders = count.folders + drawerGroups().count { it.hasCustomIcon })
    }

    // Drawer folders and tabs go with the placed folders (FOLDERS).
    fun resetCustomIcons(kinds: Set<CustomIcons.Kind>) = persist {
        repository.resetCustomIcons(kinds)
        if (CustomIcons.Kind.FOLDERS !in kinds) return@persist
        preferences.updateDrawerGroups { groups ->
            groups.map {
                if (!it.hasCustomIcon) return@map it
                it.copy(iconPack = null, iconName = null, iconBase64 = null, iconRaw = false)
            }
        }
    }

    fun setFolderHideLabel(folderId: String, hide: Boolean) =
        persist { repository.setFolderHideLabel(folderId, hide) }

    // As a custom icon does, this makes a smart folder the user's.
    fun setGroupHideLabel(id: String, hide: Boolean) = editGroup(id) { it.copy(hideLabel = hide, smart = false) }

    fun hiddenLabels(): HiddenLabels.Count {
        val count = HiddenLabels.count(state.value.model)
        return count.copy(folders = count.folders + drawerGroups().count { it.hideLabel })
    }

    // Drawer folders go with the placed ones.
    fun resetHiddenLabels() = persist {
        repository.resetHiddenLabels()
        preferences.updateDrawerGroups { groups -> groups.map { it.copy(hideLabel = false) } }
    }

    // As a rename does, a custom icon makes a smart folder the user's, or the
    // next regeneration would drop it.
    fun setGroupIcon(id: String, icon: DrawerGroup) = persist {
        preferences.updateDrawerGroups { groups ->
            groups.map {
                if (it.id == id) {
                    it.copy(
                        smart = false, iconPack = icon.iconPack, iconName = icon.iconName,
                        iconBase64 = icon.iconBase64, iconRaw = icon.iconRaw
                    )
                } else {
                    it
                }
            }
        }
    }

    suspend fun packDrawableNames(packPackage: String): List<String> =
        withContext(Dispatchers.Default) { catalog.listPackDrawables(packPackage) }

    // Icons > Pack coverage (#83): of `apps`, those `packPackage` has an
    // icon for, worked out off the main thread from the pack on the phone.
    suspend fun iconPackCoverage(packPackage: String, apps: List<LaunchableApp>): IconPackCoverage.Result? =
        withContext(Dispatchers.Default) { catalog.packCoverage(packPackage, apps) }

    // By the label the drawer shows. The catalog comes A-Z by the apps' own
    // labels, which left a renamed app filed under its old name - and out
    // of the A-Z rail's reach.
    private fun sortedApps(apps: List<LaunchableApp>): List<LaunchableApp> =
        DrawerOrder.sorted(apps, state.value.prefs.drawerSort, usage())

    private fun usage(): AppUsage =
        AppUsage(
            launchCounts, recentLaunches, lastOpenedDay = lastOpenedDays, recentDay = recentLaunchDays,
            keyOf = ::hiddenKey
        )

    // What the usage orders were sorted by, for the drawer's fast scroll
    // sections (DrawerSections).
    fun appUsage(): AppUsage = usage()

    // The apps opened most recently (search's row of them, and the drawer's
    // top row). Until there is any recency to go on, the most-launched stand
    // in.
    fun recentApps(limit: Int): List<LaunchableApp> = DrawerOrder.recentRow(visibleApps(), usage(), limit)

    // The feed's Your week card (#131): this week's opens from the launcher,
    // against last week's, the busiest day, and the apps opened most. Only
    // apps the drawer shows are named: a hidden or uninstalled one is
    // counted, never listed.
    fun yourWeek(): com.hypernova.launcher.feed.YourWeek.Summary {
        val listed = visibleAppKeys().second.toHashSet()
        return com.hypernova.launcher.feed.YourWeek.summary(
            launchHistory, java.time.LocalDate.now().toEpochDay(), listed = { it in listed }
        )
    }

    // The most launched apps, the most first: the feed's Frequently used apps row.
    fun mostUsedApps(limit: Int): List<LaunchableApp> = DrawerOrder.mostUsed(visibleApps(), usage(), limit)

    // The games on the phone for the feed's Games card, the most played first.
    // Work apps are left out: the card is the personal side of the phone.
    fun gameApps(limit: Int): List<LaunchableApp> {
        val games = gameKeys()
        return com.hypernova.launcher.feed.FeedGames.pick(
            personalApps().filter { hiddenKey(it) in games },
            { launchCounts()[hiddenKey(it)] ?: 0 },
            limit
        )
    }

    // Which installed apps are games, worked out once per app list: asking
    // each app's category is a binder call, and the feed asks for its games
    // on every rebuild (each card source update, each card edit).
    private fun gameKeys(): Set<String> {
        val apps = state.value.apps
        val inputs = listOf<Any?>(apps)
        gameKeysMemo?.takeIf { it.matches(inputs) }?.let { return it.value }
        val keys = apps.filter {
            com.hypernova.launcher.data.AppCategories.categoryOf(it.packageName, catalog.appCategory(it.packageName)) ==
                com.hypernova.launcher.data.SmartCategory.GAMES
        }.mapTo(HashSet()) { hiddenKey(it) }
        gameKeysMemo = Memo(inputs, keys)
        return keys
    }

    @Volatile private var gameKeysMemo: Memo<Set<String>>? = null

    // Private space apps are not counted: the usage store stays readable (and
    // in backups) while the space is locked, which would give them away.
    // Hidden apps aren't either while Data and privacy's Keep hidden apps
    // out of history is on (#105).
    fun noteLaunch(app: LaunchableApp) {
        if (app.privateSpace) return
        val hidden = isAppHidden(app)
        persist {
            if (UsagePrivacy.records(app.privateSpace, hidden, preferences.keepHiddenOutOfUsage())) {
                preferences.recordLaunch(hiddenKey(app))
            }
        }
    }

    // How many times the app was opened from the launcher today, for the
    // pause before opening (#123); null when its launches aren't counted
    // (as noteLaunch decides), so the pause doesn't claim none.
    suspend fun launchesToday(app: LaunchableApp): Int? {
        if (!UsagePrivacy.records(app.privateSpace, isAppHidden(app), preferences.keepHiddenOutOfUsage())) return null
        return preferences.launchesToday(hiddenKey(app))
    }

    // Whether opening the app from the launcher first shows the pause
    // (#123): the drawer entry's pick, wherever this copy is.
    fun pausesBeforeOpening(app: LaunchableApp): Boolean = overrideFor(app).pauseBeforeOpening

    // The app as a launch opens it (AppCatalog.launchFollowing): one named by
    // a launcher activity it has since switched off, as a gesture or a swipe
    // action set before the switch names it, is the activity on now, so its
    // pause and today's opens are looked up under the right key. Asked of
    // the system only for an activity the app list doesn't have.
    fun launchedAs(app: LaunchableApp): LaunchableApp {
        if (state.value.apps.any {
                it.packageName == app.packageName && it.className == app.className && it.userSerial == app.userSerial
            }
        ) return app
        val now = com.hypernova.launcher.runLogged("find an app's launcher activity") {
            catalog.launchActivity(app.packageName, app.className, app.userSerial)
        }.getOrNull()
        return if (now == null || now == app.className) app else app.copy(className = now)
    }

    // The switch as the usage store holds it, for Settings' row to read
    // without touching the disk: null until the store has been read.
    val keepHiddenOutOfUsageState: StateFlow<Boolean?> = preferences.keepHiddenOutOfUsageFlow
        .catch { com.hypernova.launcher.Diagnostics.caught("read Keep hidden apps out of history", it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun keepHiddenOutOfUsage(): Boolean =
        keepHiddenOutOfUsageState.value ?: UsagePrivacy.DEFAULT_KEEP_HIDDEN_OUT

    // Turned on, what was kept of the hidden apps goes as well, in the same
    // write.
    fun setKeepHiddenOutOfUsage(on: Boolean) {
        val hidden = state.value.prefs.hiddenApps
        persist { preferences.setKeepHiddenOutOfUsage(on, hidden) }
    }

    // App drawer's Require unlock to show hidden apps (#117) as the usage
    // store holds it: null until the store has been read.
    val hiddenAppsLockState: StateFlow<Boolean?> = preferences.hiddenAppsLockFlow
        .catch { com.hypernova.launcher.Diagnostics.caught("read Require unlock to show hidden apps", it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // For Settings' row, without touching the disk.
    fun hiddenAppsLock(): Boolean =
        hiddenAppsLockState.value ?: com.hypernova.launcher.data.HiddenAppsLock.DEFAULT_REQUIRE_UNLOCK

    // For a gate about to show hidden apps: read from the store when not
    // yet known, and counted as on when it can't be read.
    suspend fun hiddenAppsLockNow(): Boolean = hiddenAppsLockState.value
        ?: runCatching { preferences.hiddenAppsLock() }.getOrDefault(true)

    fun setHiddenAppsLock(on: Boolean) {
        persist { preferences.setHiddenAppsLock(on) }
    }

    // Backup's Include usage data (#111) as the usage store holds it, for
    // Settings' row to read without touching the disk: null until the store
    // has been read.
    val includeUsageInBackupsState: StateFlow<Boolean?> = preferences.includeUsageInBackupsFlow
        .catch { com.hypernova.launcher.Diagnostics.caught("read Include usage data", it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun includeUsageInBackups(): Boolean =
        includeUsageInBackupsState.value ?: com.hypernova.launcher.data.BackupOptions.DEFAULT_INCLUDE_USAGE

    fun setIncludeUsageInBackups(on: Boolean) {
        persist { preferences.setIncludeUsageInBackups(on) }
    }

    // Data and privacy > Clear usage history (#105): launch counts, recent
    // apps and recent searches in one go.
    suspend fun clearUsageHistory(): Boolean = withContext(Dispatchers.IO) {
        preferences.clearUsageHistory()
        true
    }

    // At start, what the usage history shouldn't hold: the private space's
    // launches from before they stopped being recorded (B135), and the
    // hidden apps' while Keep hidden apps out of history is on (#105).
    private suspend fun forgetUnkeptUsage() {
        val privateSerial = privateSpaceFlow.value?.userSerial
        com.hypernova.launcher.runLogged("forget usage history that is not kept") {
            val keepHiddenOut = preferences.keepHiddenOutOfUsage()
            if (privateSerial == null && !keepHiddenOut) return@runLogged
            val hidden = preferences.snapshot().hiddenApps
            preferences.forgetLaunches { UsagePrivacy.forgets(it, privateSerial, hidden, keepHiddenOut) }
        }
    }

    fun personalApps(): List<LaunchableApp> = visibleApps().filterNot { it.work }

    fun workApps(): List<LaunchableApp> = visibleApps().filter { it.work }

    // A paused work profile counts too, so its tab stays to turn it back on.
    fun hasWorkApps(): Boolean =
        workPaused() || state.value.apps.any { it.work }

    fun drawerGroups(): List<DrawerGroup> {
        val stored = listOf(state.value.prefs.drawerGroups)
        drawerGroupsMemo?.takeIf { it.matches(stored) }?.let { return it.value }
        val groups = state.value.prefs.drawerGroups.mapNotNull(DrawerGroup::decode)
            .sortedWith(compareBy<DrawerGroup> { it.order }.then(LabelOrder.by { it.name }))
        drawerGroupsMemo = Memo(stored, groups)
        return groups
    }

    // TAB groups drive the tab bar; FOLDER groups render as drawer folders.
    fun drawerTabGroups(): List<DrawerGroup> =
        drawerGroups().filter { it.type == DrawerGroupType.TAB }

    fun drawerFolderGroups(): List<DrawerGroup> =
        drawerGroups().filter { it.type == DrawerGroupType.FOLDER }

    // Whether a group's apps leave the All/Personal list: the group's own
    // Keep apps in main app tab choice, else the old rule - a folder's apps
    // always left, a tab's only with the old global Isolate tabs switch on.
    fun leavesMainList(group: DrawerGroup): Boolean =
        group.keepInMain?.not() ?: when (group.type) {
            DrawerGroupType.FOLDER -> true
            DrawerGroupType.TAB -> state.value.prefs.drawerIsolateTabs
        }

    // Every key a TAB-type group takes out of the All/Personal list: its
    // apps', and its drawer folders' (TabFolders).
    // None while the tab bar is hidden: those tabs can't be opened (#327).
    fun isolatedTabKeys(): Set<String> {
        if (!drawerTabBarShown()) return emptySet()
        return drawerGroups()
            .filter { it.type == DrawerGroupType.TAB && leavesMainList(it) }
            .flatMapTo(mutableSetOf()) { it.members }
    }

    // The drawer folders a list shows: a tab's own, or for the main list
    // (null) every folder no tab took out of it.
    // A folder inside another folder (#229) shows there, not on the main list.
    fun drawerFoldersFor(tab: DrawerGroup?): List<DrawerGroup> {
        val folders = drawerFolderGroups()
        return if (tab == null) {
            TabFolders.onMainList(folders, isolatedTabKeys() + TabFolders.nestedKeys(folders, ::leavesMainList))
        } else {
            TabFolders.inTab(tab, folders)
        }
    }

    // The drawer folders a drawer folder holds that have something to show.
    fun drawerFolderFolders(group: DrawerGroup): List<DrawerGroup> {
        val folders = drawerFolderGroups()
        return TabFolders.heldBy(group, folders).filter { hasFolderContent(it, folders) }
    }

    // Whether a drawer folder shows: an app of its own, or a folder inside
    // it that has one.
    fun drawerFolderHasContent(group: DrawerGroup): Boolean = hasFolderContent(group, drawerFolderGroups())

    private fun hasFolderContent(group: DrawerGroup, folders: List<DrawerGroup>): Boolean =
        TabFolders.hasContent(group, folders) { drawerFolderApps(it).isNotEmpty() }

    // A drawer folder's card and preview: its folders and apps, in A-Z
    // together as the drawer lists them, or its folders first where the
    // drawer puts folders first or isn't sorted by name.
    // A folder in an order of its own (#76) mixes them in that order.
    fun drawerFolderContents(group: DrawerGroup, apps: List<LaunchableApp>): List<GroupPick> {
        val folders = drawerFolderFolders(group).map(GroupPick::Folder)
        if (group.manualOrder) return DrawerFolderOrder.sorted(folders + apps.map(GroupPick::App), group, ::memberKey)
        if (folders.isEmpty()) return apps.map(GroupPick::App)
        val prefs = state.value.prefs
        val byName = prefs.drawerSort == DrawerSort.ALPHA || prefs.drawerSort == DrawerSort.ALPHA_REVERSE
        return if (byName && !prefs.drawerFoldersFirst) {
            val descending = prefs.drawerSort == DrawerSort.ALPHA_REVERSE
            LabelOrder.sorted(folders + apps.map(GroupPick::App), descending) { it.label }
        } else {
            LabelOrder.sorted(folders) { it.label } + apps.map(GroupPick::App)
        }
    }

    // Like any edit, it makes a smart folder the user's: regenerating the
    // smart ones would otherwise put the folder back without the choice.
    fun setGroupKeepInMain(group: DrawerGroup, keep: Boolean) {
        editGroup(group.id) { it.copy(keepInMain = keep, smart = false) }
    }

    fun setGroupType(group: DrawerGroup, type: DrawerGroupType) {
        // A user retype of a smart group takes ownership of it, so the smart
        // toggle can no longer silently delete their customization. A group
        // that never chose whether its apps stay in the main list keeps what
        // it did before, which its old type decided.
        editGroup(group.id) { retyped(it, type) }
    }

    private fun retyped(group: DrawerGroup, type: DrawerGroupType): DrawerGroup =
        group.copy(
            type = type, smart = false, keepInMain = group.keepInMain ?: !leavesMainList(group),
            // A tab always shows its name.
            hideLabel = group.hideLabel && type == DrawerGroupType.FOLDER
        )

    // One group changed against what is stored, not against the caller's
    // copy of it; see LauncherPreferences.updateDrawerGroups.
    private fun editGroup(id: String, change: (DrawerGroup) -> DrawerGroup) {
        launchWrite {
            preferences.updateDrawerGroups { groups -> groups.map { if (it.id == id) change(it) else it } }
        }
    }

    // Storage separates a group's fields with '|'; a name holding one would
    // lose the group's apps.
    private fun groupName(raw: String): String = raw.trim().replace('|', '/')

    // The name the group goes by afterwards (unchanged for an empty or same
    // name). Another group may have it too: groups are found by id.
    // keepInMain, when given, is the group's Keep apps in main app tab
    // choice, saved with the name (a tab's Edit dialog).
    fun renameGroup(group: DrawerGroup, newName: String, keepInMain: Boolean? = null): String {
        val name = groupName(newName).ifEmpty { group.name }
        val keptNow = !leavesMainList(group)
        val keep = keepInMain?.takeIf { it != keptNow }
        if (name != group.name || keep != null) {
            launchWrite {
                // One edit, so the group is never briefly missing (the
                // drawer's tabs would rebuild without it).
                preferences.updateDrawerGroups { groups -> DrawerGroupEdit.apply(groups, group.id, name, keep) }
            }
        }
        return name
    }

    // Swaps the group with the next one of its own type in that direction,
    // then reassigns sequential orders: tabs and folders are separate lists
    // (the tab bar, the drawer's folders, the Drawer groups page), and a move
    // across one of the other type changed nothing anyone could see.
    fun moveGroup(id: String, delta: Int) {
        launchWrite {
            preferences.updateDrawerGroups { stored ->
                val groups = stored.sortedWith(compareBy<DrawerGroup> { it.order }.then(LabelOrder.by { it.name }))
                    .toMutableList()
                val index = groups.indexOfFirst { it.id == id }
                val target = if (index < 0) null else generateSequence(index + delta) { it + delta }
                    .takeWhile { it in groups.indices }
                    .firstOrNull { groups[it].type == groups[index].type }
                if (target == null) return@updateDrawerGroups stored
                groups[index] = groups[target].also { groups[target] = groups[index] }
                groups.mapIndexed { position, group -> group.copy(order = position) }
            }
        }
    }

    // A drag on the Drawer groups page: one type's groups (their ids) in a
    // new order.
    fun setGroupOrder(type: DrawerGroupType, ids: List<String>) {
        launchWrite {
            preferences.updateDrawerGroups { DrawerGroupOrder.reordered(it, type, ids) }
        }
    }

    // A drag on the Drawer groups page that may carry a group from one card
    // to the other (#267): both kinds' order, any group in the other list
    // retyped as the group page's Show as does. A tab turned folder is no
    // tab to open the drawer on.
    fun arrangeGroups(tabs: List<String>, folders: List<String>) {
        launchWrite {
            preferences.updateDrawerGroups { DrawerGroupOrder.arranged(it, tabs, folders, ::retyped) }
        }
        if (state.value.prefs.drawerDefaultTab in folders) set(Pref.drawerDefaultTab, "")
    }

    // The Drawer groups page's Sort A to Z: one type's groups by name. Its
    // Undo is setGroupOrder with the ids as they stood.
    fun sortGroupsByName(type: DrawerGroupType) {
        launchWrite {
            preferences.updateDrawerGroups { DrawerGroupOrder.byName(it, type) }
        }
    }

    // The Drawer groups page's Duplicate: the group copied under name, just
    // after it and wherever it is held (DrawerGroupCopy). The copy, as it
    // will be stored; its Undo is removeGroup.
    fun duplicateGroup(group: DrawerGroup, name: String): DrawerGroup {
        val copy = group.copy(name = groupName(name).ifEmpty { group.name }, id = DrawerGroup.newId(), smart = false)
        launchWrite {
            preferences.updateDrawerGroups { DrawerGroupCopy.duplicated(it, group.id, copy.id, copy.name) }
        }
        return copy
    }

    // Undo of a delete on the Drawer groups page: the group back out of
    // before, the list as it stood when it was deleted.
    fun restoreGroup(before: List<DrawerGroup>, id: String) {
        launchWrite {
            preferences.updateDrawerGroups { DrawerGroupOrder.restored(it, before, id) }
        }
    }

    fun appsInGroup(group: DrawerGroup?): List<LaunchableApp> {
        if (group == null) return visibleApps()
        val (visible, keys) = visibleAppKeys()
        return visible.filterIndexed { index, _ -> keys[index] in group.members }
    }

    // A group's Select apps rows: [apps], and first the drawer folders it
    // can hold - each one with something to show, and any it already holds,
    // so an emptied one can still be let go. A folder can hold folders too
    // (#229), but never itself or one it sits inside.
    fun groupPicks(group: DrawerGroup, apps: List<LaunchableApp>): List<GroupPick> {
        val all = drawerFolderGroups()
        val folders = all.filter { folder ->
            val fits = group.type == DrawerGroupType.TAB || TabFolders.canHold(group, folder, all)
            fits && (hasFolderContent(folder, all) || isPicked(GroupPick.Folder(folder), group))
        }
        return folders.map(GroupPick::Folder) + apps.map(GroupPick::App)
    }

    fun isPicked(pick: GroupPick, group: DrawerGroup): Boolean = memberKey(pick) in group.members

    private fun memberKey(pick: GroupPick): String = when (pick) {
        is GroupPick.App -> hiddenKey(pick.app)
        is GroupPick.Folder -> TabFolders.keyOf(pick.group.id)
    }

    // With the tab bar hidden there is no Work tab to hold the work apps:
    // they stay on the drawer's one list (#327).
    fun workTabActive(): Boolean =
        state.value.prefs.drawerWorkTab && hasWorkApps() && drawerTabBarShown()

    // Hidden, the bar leaves the drawer one list of every app: no tab, the
    // Work tab included, can take apps out of it where nobody can reach them.
    fun drawerTabBarShown(): Boolean = state.value.prefs.drawerTabBar != DrawerTabBar.NONE

    // A drawer folder's apps as the All list shows them: with the Work tab
    // on, a work app stays in that tab, out of the personal folders. In the
    // folder's own order when it has one (#76).
    fun drawerFolderApps(group: DrawerGroup): List<LaunchableApp> {
        val apps = appsInGroup(group)
        val shown = if (workTabActive()) apps.filterNot { it.work } else apps
        return DrawerFolderOrder.sorted(shown, group, ::hiddenKey)
    }

    // A drawer folder's card rearranged (#76): the member keys it shows, in
    // their new order.
    fun reorderDrawerFolder(groupId: String, shownKeys: List<String>) {
        editGroup(groupId) { DrawerFolderOrder.reordered(it, shownKeys) }
    }

    // Its Sort: back to the drawer's order. The members keep the order they
    // were dragged into, so its Undo (restoreDrawerFolderOrder) has only to
    // mark it again.
    fun clearDrawerFolderOrder(groupId: String) {
        editGroup(groupId) { it.copy(manualOrder = false) }
    }

    fun restoreDrawerFolderOrder(groupId: String) {
        editGroup(groupId) { it.copy(manualOrder = true) }
    }

    // A drawer folder card's entry by its member key, as reorderDrawerFolder
    // takes it.
    fun drawerMemberKey(pick: GroupPick): String = memberKey(pick)

    // A checklist's Save: every changed tick in one write. Picking a smart
    // folder's apps makes it the user's, as a retype does.
    fun setGroupMembership(groupId: String, changes: Map<GroupPick, Boolean>) {
        val add = changes.filterValues { it }.keys.map(::memberKey).toSet()
        val remove = changes.filterValues { !it }.keys.map(::memberKey).toSet()
        editGroup(groupId) { it.copy(members = it.members - remove + add, smart = false) }
    }

    // The new group ('|' can't be in its name), or null, and nothing
    // created, when the name is empty. Another group may have the name.
    fun createGroup(
        name: String,
        type: DrawerGroupType = DrawerGroupType.TAB,
        keepInMain: Boolean = false
    ): DrawerGroup? {
        val clean = groupName(name)
        if (clean.isEmpty()) return null
        val group = DrawerGroup(clean, emptySet(), type = type, keepInMain = keepInMain, id = DrawerGroup.newId())
        launchWrite { preferences.saveDrawerGroup(group) }
        return group
    }

    fun removeGroup(group: DrawerGroup) {
        val id = group.id
        launchWrite {
            // One edit: the group goes, and so does its place in any tab.
            preferences.updateDrawerGroups { groups -> TabFolders.forgotten(groups.filterNot { it.id == id }, id) }
            // A smart folder the user deleted stays deleted as apps install
            // (smart folders are generated, and dismissed, by name).
            if (group.smart) preferences.dismissSmartGroup(group.name)
        }
    }

    // Smart Folders: FOLDER groups generated from on-device categories. The
    // toggle owns the whole lifecycle - on generates, off removes only groups
    // carrying the smart marker. Turning them on again brings back the ones
    // the user deleted, too.
    fun setSmartFolders(value: Boolean) {
        launchWrite {
            preferences.set(Pref.smartFolders, value)
            if (value) {
                preferences.clearDismissedSmartGroups()
                regenerateSmartFolders()
            } else {
                preferences.removeSmartGroups()
            }
        }
    }

    // An app's smart-folder category from its Edit sheet: one of the
    // categories, or null for Automatic. With Smart folders on, the folders
    // are sorted again at once, so the app moves to its new folder. A picked
    // category whose folder was dismissed (deleted by the user, or left out
    // as too big on a fresh install) gets that folder back: the user asked
    // for it, and otherwise the app would leave its folder for none.
    fun setSmartCategory(app: LaunchableApp, category: com.hypernova.launcher.data.SmartCategory?) {
        val key = hiddenKey(app)
        val folderName = category?.let {
            getApplication<Application>().getString(com.hypernova.launcher.ui.settings.EnumLabels.of(it))
        }
        launchWrite {
            preferences.update(Pref.smartCategoryApps) {
                com.hypernova.launcher.data.SmartCategoryPicks.with(it.smartCategoryApps, key, category)
            }
            if (folderName != null) preferences.undismissSmartGroup(folderName)
            val prefs = preferences.snapshot()
            if (prefs.smartFolders) regenerateSmartFolders(pickEntries = prefs.smartCategoryApps)
        }
    }

    // Whether smart folders sort this app at all, so its Edit sheet offers a
    // category only where the pick can take effect.
    fun smartCategoryApplies(app: LaunchableApp): Boolean =
        sortedIntoSmartFolders(app, state.value.prefs, userFolderMembers())

    // Apps the user already placed in a folder group stay theirs.
    private fun userFolderMembers(): Set<String> = drawerGroups()
        .filter { it.type == DrawerGroupType.FOLDER && !it.smart }
        .flatMap { it.members }
        .toSet()

    // The apps a regeneration sorts: not private-space or hidden ones, not
    // work apps while the Work tab holds them, and not apps in the user's
    // own folders.
    private fun sortedIntoSmartFolders(app: LaunchableApp, prefs: LauncherPrefs, claimed: Set<String>): Boolean {
        val key = hiddenKey(app)
        return !app.privateSpace && key !in prefs.hiddenApps &&
            // With the Work tab on, work apps live there and stay out of
            // the folders on the personal list.
            !(prefs.drawerWorkTab && app.work) &&
            key !in claimed
    }

    // The category the user picked for the app, or null for Automatic.
    fun smartCategoryPick(app: LaunchableApp): com.hypernova.launcher.data.SmartCategory? =
        com.hypernova.launcher.data.SmartCategoryPicks.pickOf(state.value.prefs.smartCategoryApps, hiddenKey(app))

    // The category the app would have with no pick (a binder call: off the
    // main thread).
    suspend fun automaticSmartCategory(app: LaunchableApp): com.hypernova.launcher.data.SmartCategory? =
        withContext(Dispatchers.Default) {
            com.hypernova.launcher.data.AppCategories.categoryOf(app.packageName, catalog.appCategory(app.packageName))
        }

    // freshInstall: the one pass a new install makes as the wizard opens (see
    // seedDefaultLayout). It creates only the folders that start small; the
    // bigger categories are dismissed, as if the user had deleted them, so
    // no later pass brings them back. After that the folders are the user's:
    // they grow as apps install, and turning Smart Folders on again brings
    // the big ones back too.
    // listed: the apps as just enumerated, when the caller has them.
    // An app's picked category (its Edit sheet) wins over the automatic one,
    // and a category holding a picked app gets its folder however few apps
    // it has: the user asked for that folder.
    private suspend fun regenerateSmartFolders(
        freshInstall: Boolean = false,
        listed: List<LaunchableApp>? = null,
        pickEntries: Set<String> = state.value.prefs.smartCategoryApps
    ) {
        val generated = withContext(Dispatchers.Default) {
            val picks = com.hypernova.launcher.data.SmartCategoryPicks.decode(pickEntries)
            val prefs = state.value.prefs
            val claimed = userFolderMembers()
            // Fresh enumeration: the install hook fires before appsFlow updates.
            val apps = (listed ?: catalog.listLaunchableApps()).filter { sortedIntoSmartFolders(it, prefs, claimed) }
            val byCategory = linkedMapOf<com.hypernova.launcher.data.SmartCategory, MutableSet<String>>()
            apps.forEach { app ->
                val key = hiddenKey(app)
                val category = com.hypernova.launcher.data.SmartCategoryPicks.resolve(picks, key) {
                    com.hypernova.launcher.data.AppCategories.categoryOf(app.packageName, catalog.appCategory(app.packageName))
                } ?: return@forEach
                byCategory.getOrPut(category) { mutableSetOf() }.add(key)
            }
            byCategory.filter { (category, members) ->
                members.size >= SMART_FOLDER_MIN_APPS || members.any { picks[it] == category }
            }.map { (category, members) ->
                DrawerGroup(
                    name = getApplication<Application>()
                        .getString(com.hypernova.launcher.ui.settings.EnumLabels.of(category)),
                    members = members,
                    type = DrawerGroupType.FOLDER,
                    smart = true
                )
            }
        }
        val (kept, tooBig) = generated.partition {
            !freshInstall || it.members.size <= SMART_FOLDER_FRESH_INSTALL_MAX_APPS
        }
        // The store drops the dismissed names itself, in the same edit.
        preferences.replaceSmartGroups(kept, dismiss = tooBig.mapTo(mutableSetOf()) { it.name })
    }

    suspend fun availableIconPacks(): List<IconPack> =
        withContext(Dispatchers.Default) { catalog.availableIconPacks() }

    fun setSwipeAction(itemId: String, component: String?, label: String?, down: Boolean = false) = persist { repository.setSwipeAction(itemId, component, label, down) }

    fun addPage() = persist { repository.addPage() }

    fun addPageFirst() = persist { repository.addPageFirst() }

    fun insertPage(at: Int) = persist { repository.insertPage(at) }

    fun removePage(page: Int, onRemoved: (() -> Unit)? = null) {
        launchWrite { if (repository.removePage(page)) onRemoved?.invoke() }
    }

    // A page with its content (#215); onRemoved hears what went, for Undo.
    fun removePageWithItems(page: Int, onRemoved: (com.hypernova.launcher.data.RemovedPage) -> Unit) {
        launchWrite { repository.removePageWithItems(page)?.let(onRemoved) }
    }

    fun restorePage(removed: com.hypernova.launcher.data.RemovedPage) =
        persist { repository.restorePage(removed) }

    // onRemoved hears the pages that went (old numbers), when any did.
    fun removeEmptyPages(keep: Set<Int>, onRemoved: (List<Int>) -> Unit) {
        launchWrite {
            val removed = repository.removeEmptyPages(keep)
            if (removed.isNotEmpty()) onRemoved(removed)
        }
    }

    fun movePage(from: Int, to: Int) = persist { repository.movePage(from, to) }

    fun setDefaultPage(page: Int) = persist { repository.setDefaultPage(page) }

    suspend fun homePromptShown(): Boolean = preferences.homePromptShown()

    suspend fun markHomePromptShown() = preferences.markHomePromptShown()

    // Onboarding gate (device-local, like homePromptShown).
    suspend fun onboardingDone(): Boolean = preferences.onboardingDone()

    suspend fun markOnboardingDone() = preferences.markOnboardingDone()

    suspend fun markOnboardingComplete() = preferences.markOnboardingComplete()

    // Grandfathering check for the onboarding gate: any persisted layout item
    // marks this install as pre-onboarding. Reads the store directly because
    // the state snapshot may not have loaded yet at activity onCreate.
    suspend fun hasModelItems(): Boolean = repository.modelFlow.first().items.isNotEmpty()

    // The wizard plants the fresh-install layout as it opens; items it
    // planted don't make an install older than onboarding.
    suspend fun defaultLayoutSeeded(): Boolean = preferences.defaultLayoutSeeded()

    // The home screen a fresh install starts with (see
    // DefaultLayoutBuilder): on a phone, the device's phone, messages, maps,
    // browser and camera apps in the dock with the search bar under them,
    // and a few apps and Hypernova Settings on the first page; on a tablet,
    // the default tablet dock. The first-run wizard plants it as it opens. Planted once per install, and only over a layout that
    // is still empty: an import brought its own arrangement. The drawer's
    // first smart folders come with it, the small ones only.
    // True only for the one call that plants the layout. The first-run wizard
    // keeps that answer: only the run that planted may plant it again.
    suspend fun seedDefaultLayout(): Boolean {
        if (!preferences.claimDefaultLayoutSeed()) return false
        if (repository.modelFlow.first().items.isNotEmpty()) return false
        val prefs = preferences.snapshot()
        val items = withContext(Dispatchers.Default) {
            DefaultLayoutBuilder.buildItems(getApplication(), catalog, prefs.gridCols, prefs.gridRows, prefs.dockCount)
        }
        repository.seedDefaultLayout(items)
        placeDefaultSearchBar()
        if (prefs.smartFolders) regenerateSmartFolders(freshInstall = true)
        return true
    }

    // The default home-screen bar: the pill under the dock
    // icons, in the fresh style (DesktopSearchBarConfig.FRESH). Never touches a
    // bar the user has already placed. Reads the store rather than the state
    // snapshot, which may not have loaded yet on the wizard's first frame.
    suspend fun placeDefaultSearchBar() {
        val config = SearchBarConfig.decode(preferences.snapshot().searchBarConfig)
        if (SearchBarPlacement.fromName(config.desktop.placement) != SearchBarPlacement.NONE) return
        preferences.set(Pref.searchBarConfig, config.copy(desktop = DesktopSearchBarConfig.FRESH).encode())
    }

    // Back to what a fresh install on this screen starts with: its grid, the
    // default search bar and, with Smart folders on, the smart folders a
    // fresh install makes, over an empty home screen. Without them the
    // drawer had none until the next start, which then made the full set.
    suspend fun resetToDefaults() {
        val fresh = freshSettings()
        repository.resetToDefaults(fresh)
        if (!fresh.smartFolders) return
        // regenerateSmartFolders reads the groups and hidden apps from the
        // state, which follows the store a moment later.
        withTimeoutOrNull(RESET_SETTLE_MS) { state.first { it.prefs == fresh } }
        regenerateSmartFolders(freshInstall = true)
    }

    // With the usage history when Include usage data is on (#111).
    suspend fun exportBackup(): String = repository.exportBackup(preferences.usageForExport())

    fun autoBackups(): List<java.io.File> = repository.autoBackups()

    suspend fun deleteAutoBackup(file: java.io.File): Boolean = repository.deleteAutoBackup(file)

    internal suspend fun autoBackupEntries(): List<com.hypernova.launcher.data.AutoBackupEntry> =
        repository.autoBackupEntries()

    // Automatic backups > Create restore point now: a snapshot of the layout
    // and settings as they are, in the same rolling set, even when nothing
    // changed since the newest. Whether it was written.
    suspend fun createRestorePoint(): Boolean = repository.writeAutoBackup()

    // Settings > Data and privacy, all off the main thread: what each kind
    // amounts to, and clearing one. Nothing here reaches the layout or a
    // setting.
    private val localDataFiles by lazy { com.hypernova.launcher.data.LocalDataFiles(getApplication()) }

    suspend fun measureLocalData(): Map<com.hypernova.launcher.data.LocalData, com.hypernova.launcher.data.LocalDataAmount> =
        withContext(Dispatchers.IO) {
            preferences.usageAmounts() + com.hypernova.launcher.data.LocalData.entries.mapNotNull { kind ->
                localDataFiles.amount(kind)?.let { kind to it }
            }
        }

    // Whether it all went.
    suspend fun clearLocalData(kind: com.hypernova.launcher.data.LocalData): Boolean {
        val cleared = withContext(Dispatchers.IO) {
            if (kind.inUsageStore) {
                preferences.clearUsage(kind)
                true
            } else {
                // The picker's memory is held in memory as well as on disk.
                if (kind == com.hypernova.launcher.data.LocalData.ICON_PICKS) IconPickerMemory(getApplication()).forget()
                localDataFiles.clear(kind)
            }
        }
        // The icons held in memory go too, in every open screen, as Labs'
        // Clear icon cache does.
        if (kind == com.hypernova.launcher.data.LocalData.ICON_CACHE) clearIconCache()
        return cleared
    }

    // parts: the layout, the settings or both (#110).
    suspend fun restoreAutoBackup(
        file: java.io.File,
        parts: com.hypernova.launcher.data.RestoreParts = com.hypernova.launcher.data.RestoreParts.BOTH
    ): LauncherRepository.ImportResult =
        importBackup(withContext(Dispatchers.IO) { file.readText() }, parts)

    // One snapshot per session, taken once the real layout has loaded. A
    // failed write gets one more try, on a later change, not one on every
    // change after it: each failure is a crash-log entry.
    fun writeAutoBackupOnce() {
        if (autoBackupWritten || autoBackupTries >= AUTO_BACKUP_TRIES) return
        autoBackupWritten = true
        autoBackupTries++
        viewModelScope.launch {
            autoBackupWritten = repository.writeAutoBackup(skipIfUnchanged = true)
        }
    }

    // Once per session, with the real layout loaded: the home screen's app
    // shortcuts pinned again where a pin went missing - a layout restored
    // before this launcher held the home role couldn't pin them then.
    fun repinShortcutsOnce() {
        if (shortcutsRepinned) return
        shortcutsRepinned = true
        val items = state.value.model.items
        viewModelScope.launch(Dispatchers.IO) {
            com.hypernova.launcher.data.ShortcutPins.repin(getApplication(), items)
        }
    }

    // Preview mode (ChangePreview), from the top of Settings. Started: the
    // settings and layout now, kept to restore.
    private val changePreview get() = getApplication<Application>().appGraph.changePreview

    suspend fun startChangePreview() = changePreview.start(repository.exportBackup())

    // The settings the preview started from; null when none runs.
    suspend fun previewBaseline(): LauncherPrefs? = changePreview.snapshot()?.let(repository::backupPrefs)

    // Ended. Restoring brings the settings from then back the way an
    // automatic backup's restore does, with an automatic backup of these
    // first, so the restore can itself be undone; withLayout brings the
    // home screen layout back too, and so does a grid size changed since,
    // as the layout was laid out on that grid. Keeping just forgets the
    // record.
    suspend fun endChangePreview(restore: Boolean, withLayout: Boolean): LauncherRepository.ImportResult? {
        if (!restore) {
            changePreview.clear()
            return null
        }
        val raw = checkNotNull(changePreview.snapshot()) { "the previous settings are gone" }
        val before = checkNotNull(repository.backupPrefs(raw)) { "the previous settings can't be read" }
        val now = preferences.snapshot()
        val gridChanged = com.hypernova.launcher.data.RestoreParts.withGrid(now, before) != now
        val parts = if (withLayout || gridChanged) {
            com.hypernova.launcher.data.RestoreParts.BOTH
        } else {
            com.hypernova.launcher.data.RestoreParts.SETTINGS
        }
        val result = importBackup(raw, parts)
        changePreview.clear()
        return result
    }

    // The prefs for the snapshot come from the store: onboarding can import
    // before this view model's state has loaded them.
    // Off the main thread: the decode, an install check per item and the
    // snapshot write are no work for it.
    suspend fun importBackup(
        raw: String,
        parts: com.hypernova.launcher.data.RestoreParts = com.hypernova.launcher.data.RestoreParts.BOTH
    ): LauncherRepository.ImportResult = withContext(Dispatchers.IO) {
        val result = repository.importBackup(raw, preferences.snapshot(), ::isInstalled, widgetBoundCheck(), parts = parts)
        result.copy(usage = result.usage?.takeIf { mergeRestoredUsage(it) })
    }

    // A backup's usage history (#111) added to this phone's, after its
    // settings have been written: the private space's entries never go in,
    // nor the hidden apps' (the restored list) while Keep hidden apps out of
    // history is on (#105), nor searches the restored settings keep no
    // history of. A failure here leaves the restore itself standing; the
    // toast then doesn't speak of usage data.
    private suspend fun mergeRestoredUsage(usage: com.hypernova.launcher.data.BackupUsage): Boolean =
        com.hypernova.launcher.runLogged("restore usage data") {
            val privateSerial = privateSpaceFlow.value?.userSerial
            val keepHiddenOut = preferences.keepHiddenOutOfUsage()
            val restored = preferences.snapshot()
            preferences.mergeUsage(usage, searches = com.hypernova.launcher.search.RecentSearches.keeps(restored)) {
                UsagePrivacy.forgets(it, privateSerial, restored.hiddenApps, keepHiddenOut)
            }
        }.isSuccess

    // A backup file the user picked: Hypernova's own, or another launcher's,
    // whose home screen is brought over.
    // Read first, import after: the user confirms in between, told whether the
    // file replaces settings too or only the home screen.
    // Another launcher's backup comes with what it holds counted, and its
    // apps looked up here, for the dialog that asks before restoring it.
    // Hypernova's own comes with what it holds too, and what of it would be
    // held to range (#104); text that is no backup is refused here, before
    // anyone is asked about it.
    internal suspend fun readBackupFile(uri: android.net.Uri): PickedBackup = withContext(Dispatchers.IO) {
        when (val picked = BackupFiles.read(getApplication(), uri)) {
            is PickedBackup.Own -> PickedBackup.Own(picked.json, ownPreview(picked.json))
            is PickedBackup.Other -> PickedBackup.Other(
                picked.layout,
                runCatching {
                    com.hypernova.launcher.data.imports.ImportSummary.of(
                        picked.layout, catalog.ownUserSerial(), ::isInstalled
                    )
                }.getOrNull()
            )
        }
    }

    // Null when the file reads as a backup but couldn't be counted: the
    // dialog then asks without the counts, as it did before.
    private fun ownPreview(raw: String): com.hypernova.launcher.data.BackupPreview? =
        runCatching { com.hypernova.launcher.data.BackupPreview.of(raw) }.getOrElse { failure ->
            if (failure is com.hypernova.launcher.data.imports.UnreadableBackupException) throw failure
            com.hypernova.launcher.Diagnostics.caught("preview backup", failure)
            null
        }

    // parts applies to Hypernova's own backup (#110); another launcher's
    // brings its home screen only, as it always has.
    internal suspend fun importPicked(
        picked: PickedBackup,
        parts: com.hypernova.launcher.data.RestoreParts = com.hypernova.launcher.data.RestoreParts.BOTH
    ): LauncherRepository.ImportResult =
        withContext(Dispatchers.IO) { importPickedNow(picked, parts) }

    private suspend fun importPickedNow(
        picked: PickedBackup,
        parts: com.hypernova.launcher.data.RestoreParts
    ): LauncherRepository.ImportResult =
        when (picked) {
            is PickedBackup.Own -> importBackup(picked.json, parts)
            is PickedBackup.Other -> repository.importLayout(
                picked.layout,
                preferences.snapshot(),
                LayoutConverter.Phone(
                    activityFor = catalog::launchActivity,
                    encodeIcon = { bytes ->
                        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            ?.let(com.hypernova.launcher.data.GalleryIconCodec::encode)
                    },
                    widgetName = ::widgetName,
                    installed = ::isInstalled
                ),
                ::isInstalled,
                widgetBoundCheck()
            )
        }

    private fun isInstalled(packageName: String, userSerial: Long): Boolean =
        catalog.isInstalled(packageName, userSerial)

    // The name of an installed widget, by its provider's "package/class".
    private fun widgetName(provider: String, userSerial: Long): String? {
        val component = android.content.ComponentName.unflattenFromString(provider)
        val app = getApplication<Application>()
        return catalog.userForSerial(userSerial)
            ?.let { android.appwidget.AppWidgetManager.getInstance(app).getInstalledProvidersForProfile(it) }
            ?.firstOrNull { it.provider == component }
            ?.loadLabel(app.packageManager)
    }

    // Whether a widget id is still bound here, to that provider.
    private fun widgetBoundCheck(): (Int, String?) -> Boolean {
        val manager = android.appwidget.AppWidgetManager.getInstance(getApplication())
        val hostIds = com.hypernova.launcher.widget.HypernovaWidgetHost(
            getApplication(), com.hypernova.launcher.widget.HypernovaWidgetHost.HOST_ID
        ).appWidgetIds.toSet()
        return { id, provider ->
            id in hostIds && provider != null &&
                manager.getAppWidgetInfo(id)?.provider?.flattenToString() == provider
        }
    }

    data class FreeSpot(val page: Int, val cellX: Int, val cellY: Int)

    // Where a tapped "Add to Home" puts something (WorkspaceGeometry.firstRoomFrom):
    // this page, else the next with room, else a new page after the last,
    // which the pager shows once the item is on it. Null when there is none.
    fun freeSpotFrom(page: Int, spanX: Int = 1, spanY: Int = 1): FreeSpot? {
        val current = state.value
        return WorkspaceGeometry.firstRoomFrom(
            current.model, page, spanX, spanY, current.prefs.gridCols, current.prefs.gridRows
        )?.let { FreeSpot(it.page, it.cellX, it.cellY) }
    }

    // Null when the page has no free area of the requested size.
    fun firstFreeWorkspaceCell(page: Int, spanX: Int = 1, spanY: Int = 1): Pair<Int, Int>? {
        val current = state.value
        return WorkspaceGeometry.findFreeCell(
            model = current.model,
            page = page,
            spanX = spanX,
            spanY = spanY,
            cols = current.prefs.gridCols,
            rows = current.prefs.gridRows
        )
    }

    private companion object {
        // The session's automatic backup: the first write and one retry.
        const val AUTO_BACKUP_TRIES = 2

        // Whether a failed save has been told this run (tellSaveFailed).
        @Volatile
        private var saveFailureTold = false

        // Labs' Reload app list, heard by every activity's view model.
        // In memory only: an ask with no view model alive has nothing to
        // reload, and the next one to start lists the apps anyway.
        private val appListReloads = MutableSharedFlow<Unit>()

        // Every view model's scans, numbered as one, so a reload asked in
        // Settings can wait for the launcher's once Settings is gone.
        private val scans = ScanTickets()

        // Where a reload runs: it outlives the screen that asked for it.
        private val reloadScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        // The icon size settings' top.
        const val MAX_ICON_RESOLUTION = 2f
        // A large icon fills its 2x2 block (largeIconBoxPx), about two and a
        // half to three times the desktop size: rendered at 2.5, it stays
        // sharp without every icon in the cache growing past that.
        const val LARGE_ICON_RESOLUTION = 2.5f
        // How long a package-callback rescan waits for its burst to settle.
        const val REFRESH_COALESCE_MS = 300L
        // How long the first frame may wait for the startup warm before the
        // workspace is allowed to draw regardless.
        const val STARTUP_VALVE_MS = 1500L
        // How long a reset waits for the state to show the fresh settings.
        const val RESET_SETTLE_MS = 2_000L
        // ...and how much longer it then waits for the icon configuration
        // itself, before drawing with whatever the catalog has.
        const val STARTUP_VALVE_GIVE_UP_MS = 3500L
        // Categories with fewer apps than this don't earn a smart folder.
        const val SMART_FOLDER_MIN_APPS = 3
        // ...and on a fresh install, nor do ones with more than this.
        const val SMART_FOLDER_FRESH_INSTALL_MAX_APPS = 4
    }
}
