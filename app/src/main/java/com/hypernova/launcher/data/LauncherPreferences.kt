package com.hypernova.launcher.data

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.mutablePreferencesOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

class LauncherPreferences(private val context: Context) {

    // A plain setting is one key written. The setters that read first or
    // write several keys keep their own edit block.
    private suspend fun <T> put(key: Preferences.Key<T>, value: T) {
        context.hypernovaStore.edit { it[key] = value }
    }

    // Any one setting, held to its range: LauncherPreferences.set(Pref.gridRows, 7).
    suspend fun <T : Any> set(spec: PrefSpec<T>, value: T) {
        context.hypernovaStore.edit { spec.write(it, value) }
    }

    // A setting worked out from its stored value inside one edit: built from
    // a view model's state instead, two quick changes (or one from another
    // screen) could each start from the same old value and one was lost
    // (B141).
    suspend fun <T : Any> update(spec: PrefSpec<T>, transform: (LauncherPrefs) -> T) {
        context.hypernovaStore.edit { spec.write(it, transform(decode(it))) }
    }

    // Several settings in one edit, as the first run's looks write them.
    suspend fun setAll(writes: List<PrefWrite<*>>) {
        if (writes.isEmpty()) return
        context.hypernovaStore.edit { target -> writes.forEach { it.into(target) } }
    }

    companion object {
        // Enough to put most of a phone's apps in Recently used order.
        internal const val RECENT_LAUNCHES_MAX = 100
        private const val SMART_ID_PREFIX = "smart:"
        const val MAX_RECENT_SEARCHES = 8

        // Every LauncherPrefs field to its key (see Pref), so a setting that
        // reads also restores. homePromptShown and the other gate flags are
        // device-local state, not settings, and stay out of both.
        fun writeAll(target: MutablePreferences, prefs: LauncherPrefs) = PrefStoreFormat.write(target, prefs)

        // updateDrawerGroups inside an edit that writes more than the groups:
        // a home folder moved into the drawer saves the layout and its groups
        // together. Entries that don't decode are kept.
        internal fun editDrawerGroups(
            prefs: MutablePreferences,
            transform: (List<DrawerGroup>) -> List<DrawerGroup>
        ) {
            val stored = prefs[Pref.drawerGroups.key].orEmpty()
            val undecodable = stored.filter { DrawerGroup.decode(it) == null }
            val groups = stored.mapNotNull { DrawerGroup.decode(it) }
            prefs[Pref.drawerGroups.key] = (undecodable + transform(groups).map { it.encode() }).toSet()
        }

        // The read-side twin: what the store holds, on LauncherPrefs' defaults.
        fun decode(values: Preferences): LauncherPrefs = PrefStoreFormat.read(values)

        // What the settings come to once `writes` land, worked out the way
        // the store reads them back, so it compares equal to what the store
        // then holds.
        fun applied(prefs: LauncherPrefs, writes: List<PrefWrite<*>>): LauncherPrefs {
            val target = mutablePreferencesOf()
            writeAll(target, prefs)
            writes.forEach { it.into(target) }
            return decode(target)
        }

        // `prefs` with the settings `specs` names taken from `source`, worked
        // out the way the store reads them back.
        fun copied(prefs: LauncherPrefs, source: LauncherPrefs, specs: Collection<PrefSpec<*>>): LauncherPrefs {
            val target = mutablePreferencesOf()
            writeAll(target, prefs)
            copyInto(target, source, specs)
            return decode(target)
        }

        // The settings `specs` names, as `source` holds them, written over
        // what `target` holds.
        fun copyInto(target: MutablePreferences, source: LauncherPrefs, specs: Collection<PrefSpec<*>>) {
            val from = mutablePreferencesOf()
            writeAll(from, source)
            specs.forEach { copyKey(it.key, from, target) }
        }

        @Suppress("UNCHECKED_CAST")
        private fun copyKey(key: Preferences.Key<*>, from: Preferences, to: MutablePreferences) {
            val typed = key as Preferences.Key<Any>
            val value = from[typed]
            if (value == null) to.remove(typed) else to[typed] = value
        }

        // setGestures' write: the named gestures replaced, the others kept.
        fun writeGestures(
            target: MutablePreferences,
            gestures: Map<String, String>,
            homeButtonAction: String,
            homeSearch: Boolean
        ) {
            val kept = target[Pref.gestureBindings.key].orEmpty()
                .filterNot { entry -> gestures.keys.any { entry.startsWith("$it:") } }
            target[Pref.gestureBindings.key] = kept.toSet() + gestures.values
            target[Pref.homeButtonAction.key] = homeButtonAction
            target[Pref.homeSearch.key] = homeSearch
        }

        fun gestureSnapshot(values: Preferences) = GestureSnapshot(
            values[Pref.gestureBindings.key],
            values[Pref.homeButtonAction.key],
            values[Pref.homeSearch.key]
        )

        fun restoreGestures(target: MutablePreferences, snapshot: GestureSnapshot) {
            snapshot.bindings?.let { target[Pref.gestureBindings.key] = it } ?: target.remove(Pref.gestureBindings.key)
            snapshot.homeButtonAction?.let { target[Pref.homeButtonAction.key] = it }
                ?: target.remove(Pref.homeButtonAction.key)
            snapshot.homeSearch?.let { target[Pref.homeSearch.key] = it } ?: target.remove(Pref.homeSearch.key)
        }

        // The stored drawer groups once a smart-folder regeneration lands:
        // the user's own groups as they were, plus the generated folders.
        fun withSmartGroups(stored: Set<String>, generated: List<DrawerGroup>, dismissed: Set<String>): Set<String> {
            val userGroups = stored.filterNot { DrawerGroup.decode(it)?.smart == true }.toSet()
            val userDecoded = userGroups.mapNotNull { DrawerGroup.decode(it) }
            val userNames = userDecoded.map { it.name }.toSet()
            val userIds = userDecoded.map { it.id }.toSet()
            // A smart folder moved in the list keeps its place when it's
            // generated again.
            val smartOrder = stored.mapNotNull { DrawerGroup.decode(it) }
                .filter { it.smart }
                .associate { it.name to it.order }
            return userGroups + generated
                // Never shadow a user-created group of the same name, or bring
                // back a dismissed one.
                .filterNot { it.name in userNames || it.name in dismissed }
                // A generated folder's id is its name, unless a user group
                // holds that id (one from before ids, renamed since).
                .map {
                    val id = if (it.id in userIds) SMART_ID_PREFIX + it.name else it.id
                    it.copy(smart = true, order = smartOrder[it.name] ?: it.order, id = id).encode()
                }
        }
    }

    suspend fun writeAll(prefs: LauncherPrefs) {
        context.hypernovaStore.edit { writeAll(it, prefs) }
    }

    // Some settings worked out from what the store holds, in one edit, and
    // only `specs` written: a settings page's reset and its Undo (#89).
    // Returns the settings as they were before it.
    suspend fun rewrite(specs: Collection<PrefSpec<*>>, next: (LauncherPrefs) -> LauncherPrefs): LauncherPrefs {
        var before = LauncherPrefs()
        context.hypernovaStore.edit { target ->
            before = decode(target)
            copyInto(target, next(before), specs)
        }
        return before
    }

    // distinctUntilChanged: unrelated store writes (the model document, a
    // gate flag) otherwise re-emit an equal snapshot and re-render the UI.
    // Decoded off the main thread: every store write (a layout edit too)
    // re-reads the whole store, and the collectors are on the main thread.
    val flow: Flow<LauncherPrefs> = context.hypernovaStore.data.map(::decode).distinctUntilChanged()
        .onEach { latest = it }
        .flowOn(kotlinx.coroutines.Dispatchers.Default)

    // The settings as last read, for whoever can't wait for the flow: a
    // screen picks its accent color before it inflates anything, and its
    // view model has no state of its own yet. The process reads them once
    // at start (snapshot), so there is always an answer by then.
    @Volatile
    var latest: LauncherPrefs? = null
        private set

    suspend fun saveDrawerGroup(group: DrawerGroup) {
        context.hypernovaStore.edit { prefs ->
            val others = prefs[Pref.drawerGroups.key].orEmpty()
                .filterNot { DrawerGroup.decode(it)?.id == group.id }
                .toSet()
            // Empty groups are kept: a group is created before its apps are
            // picked, and only explicit deletion removes one.
            prefs[Pref.drawerGroups.key] = others + group.encode()
        }
    }

    // Every group edit as one read-modify-write of the stored set. Callers
    // used to save a whole group copied from the list the screen was drawn
    // from, which trails the store by a write: tick two apps in a group's
    // checklist quickly and the second save, built on a copy without the
    // first app, took it back out. Entries that don't decode are kept.
    suspend fun updateDrawerGroups(transform: (List<DrawerGroup>) -> List<DrawerGroup>) {
        context.hypernovaStore.edit { prefs -> editDrawerGroups(prefs, transform) }
    }

    suspend fun setGestureBinding(gesture: String, encoded: String) {
        context.hypernovaStore.edit { prefs ->
            val current = prefs[Pref.gestureBindings.key].orEmpty()
                .filterNot { it.startsWith("$gesture:") }
                .toSet()
            prefs[Pref.gestureBindings.key] = current + encoded
        }
    }

    // Several gestures and the Home button's action in one write, so a preset
    // is never seen half applied. gestures: each gesture's name to its stored
    // "GESTURE:ACTION" entry; gestures not named are left as they are.
    // Returns what was stored before, read in that same write, for an Undo.
    suspend fun setGestures(gestures: Map<String, String>, homeButtonAction: String, homeSearch: Boolean): GestureSnapshot {
        var before = GestureSnapshot(null, null, null)
        context.hypernovaStore.edit { prefs ->
            before = gestureSnapshot(prefs)
            writeGestures(prefs, gestures, homeButtonAction, homeSearch)
        }
        return before
    }

    // An Undo of setGestures: the gestures and the Home button put back
    // exactly as they were stored.
    suspend fun restoreGestures(snapshot: GestureSnapshot) {
        context.hypernovaStore.edit { restoreGestures(it, snapshot) }
    }

    // The gestures and the Home button as stored, with a key that was never
    // written kept as null, so putting them back leaves it unwritten again
    // and it reads its default as before. Held only in memory for an Undo.
    data class GestureSnapshot(val bindings: Set<String>?, val homeButtonAction: String?, val homeSearch: Boolean?)

    suspend fun setAppHidden(key: String, hidden: Boolean) {
        context.hypernovaStore.edit { prefs ->
            val current = prefs[Pref.hiddenApps.key].orEmpty()
            prefs[Pref.hiddenApps.key] = if (hidden) current + key else current - key
        }
    }

    // Clean up leftovers (#108): these hidden-app entries go in one write.
    suspend fun forgetHiddenApps(keys: Set<String>) {
        if (keys.isEmpty()) return
        context.hypernovaStore.edit { prefs ->
            val current = prefs[Pref.hiddenApps.key] ?: return@edit
            prefs[Pref.hiddenApps.key] = current - keys
        }
    }

    suspend fun setDesktopPadding(horizontal: Int, vertical: Int) {
        context.hypernovaStore.edit {
            it[Pref.desktopPaddingH.key] = Pref.desktopPaddingH.clamped(horizontal)
            it[Pref.desktopPaddingV.key] = Pref.desktopPaddingV.clamped(vertical)
        }
    }

    // The search bar's Replace widget. With expectedId, a compare-and-set:
    // written only while the store still holds that id, so a stale caller
    // (a dead widget's fallback, Restore built-in bar) can't wipe a widget
    // picked meanwhile. Returns the id it replaced, or null when nothing
    // was written.
    suspend fun setSearchBarWidget(id: Int, provider: String, expectedId: Int? = null): Int? {
        var previous: Int? = null
        context.hypernovaStore.edit {
            val current = it[Pref.searchBarWidgetId.key] ?: 0
            if (!SearchBarWidgetSave.writes(current, expectedId, id)) return@edit
            previous = current
            it[Pref.searchBarWidgetId.key] = id
            it[Pref.searchBarWidgetProvider.key] = provider
        }
        return previous
    }

    // Smart Folders bookkeeping: one atomic edit replaces every smart-marked
    // group so a regeneration can never interleave with a user edit. The
    // dismissed names are read (and [dismiss] joins them) in that same edit:
    // on a fresh install the launcher's own first pass can land after the
    // wizard's, and must still leave out the folders that one left out. A
    // pass that started before Smart Folders went off (an import turns them
    // off) writes nothing.
    suspend fun replaceSmartGroups(groups: List<DrawerGroup>, dismiss: Set<String> = emptySet()) {
        context.hypernovaStore.edit { prefs ->
            if (prefs[Pref.smartFolders.key] == false) return@edit
            val dismissed = prefs[Pref.smartFoldersDismissed.key].orEmpty() + dismiss
            if (dismiss.isNotEmpty()) prefs[Pref.smartFoldersDismissed.key] = dismissed
            prefs[Pref.drawerGroups.key] =
                withSmartGroups(prefs[Pref.drawerGroups.key].orEmpty(), groups, dismissed)
        }
    }

    suspend fun dismissSmartGroup(name: String) {
        context.hypernovaStore.edit {
            it[Pref.smartFoldersDismissed.key] = it[Pref.smartFoldersDismissed.key].orEmpty() + name
        }
    }

    // A dismissed smart folder the user asked for again (an app's Edit sheet
    // picked its category): the next regeneration brings it back.
    suspend fun undismissSmartGroup(name: String) {
        context.hypernovaStore.edit { prefs ->
            val dismissed = prefs[Pref.smartFoldersDismissed.key] ?: return@edit
            if (name in dismissed) prefs[Pref.smartFoldersDismissed.key] = dismissed - name
        }
    }

    suspend fun clearDismissedSmartGroups() {
        context.hypernovaStore.edit { it.remove(Pref.smartFoldersDismissed.key) }
    }

    suspend fun removeSmartGroups() {
        context.hypernovaStore.edit { prefs ->
            prefs[Pref.drawerGroups.key] = prefs[Pref.drawerGroups.key].orEmpty()
                .filterNot { DrawerGroup.decode(it)?.smart == true }
                .toSet()
        }
    }

    suspend fun setFolderShowCount(value: Boolean) = put(Pref.folderShowCount.key, value)

    suspend fun setThemeSchedule(startMinute: Int, endMinute: Int) {
        context.hypernovaStore.edit {
            it[Pref.themeScheduleStart.key] = Pref.themeScheduleStart.clamped(startMinute)
            it[Pref.themeScheduleEnd.key] = Pref.themeScheduleEnd.clamped(endMinute)
        }
    }

    suspend fun setPopupActionIcons(value: Boolean) = put(Pref.popupActionIcons.key, value)

    // Recent search queries: device-local usage data like launchCounts,
    // newest first, deduplicated case-insensitively, capped at 8.
    suspend fun recentSearches(): List<String> =
        decodeRecents(context.hypernovaUsageStore.data.first()[UsageKeys.searchRecents])

    suspend fun recordSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        context.hypernovaUsageStore.edit { prefs ->
            val current = decodeRecents(prefs[UsageKeys.searchRecents])
            prefs[UsageKeys.searchRecents] =
                (listOf(trimmed) + current.filterNot { it.equals(trimmed, ignoreCase = true) })
                    .take(MAX_RECENT_SEARCHES)
                    .joinToString("\n")
        }
    }

    suspend fun removeRecentSearch(query: String) {
        context.hypernovaUsageStore.edit { prefs ->
            prefs[UsageKeys.searchRecents] = decodeRecents(prefs[UsageKeys.searchRecents])
                .filterNot { it == query }
                .joinToString("\n")
        }
    }

    // Pinned search results (#119), in pin order. A store without them reads
    // as none.
    suspend fun searchPins(): List<SearchPin> =
        SearchPins.decode(context.hypernovaUsageStore.data.first()[UsageKeys.searchPins])

    // The list worked out from what the store holds, inside one edit; none
    // left removes the key.
    suspend fun updateSearchPins(transform: (List<SearchPin>) -> List<SearchPin>): List<SearchPin> {
        var result = emptyList<SearchPin>()
        context.hypernovaUsageStore.edit { prefs ->
            result = transform(SearchPins.decode(prefs[UsageKeys.searchPins]))
            if (result.isEmpty()) prefs.remove(UsageKeys.searchPins) else prefs[UsageKeys.searchPins] = SearchPins.encode(result)
        }
        return result
    }

    // Settings > Data and privacy: how much of each usage kind is kept, and
    // clearing one. Only the usage store is touched.
    suspend fun usageAmounts(): Map<LocalData, LocalDataAmount> {
        val values = context.hypernovaUsageStore.data.first()
        return LocalData.entries.mapNotNull { kind -> UsageData.amount(values, kind)?.let { kind to it } }.toMap()
    }

    suspend fun clearUsage(kind: LocalData) {
        context.hypernovaUsageStore.edit { UsageData.clear(it, kind) }
    }

    // Clear usage history (#105): every usage kind in one write.
    suspend fun clearUsageHistory() {
        context.hypernovaUsageStore.edit { UsageData.clearAll(it) }
    }

    // Data and privacy's Keep hidden apps out of history (#105), read from
    // the usage store it governs: off the main thread, as DataStore reads.
    suspend fun keepHiddenOutOfUsage(): Boolean =
        UsagePrivacy.keepHiddenOut(context.hypernovaUsageStore.data.first())

    val keepHiddenOutOfUsageFlow: Flow<Boolean> = context.hypernovaUsageStore.data
        .map { UsagePrivacy.keepHiddenOut(it) }
        .distinctUntilChanged()

    // Turned on, the launch counts and recent apps of `hidden` go in the
    // same write, so whoever sees the switch on also sees them gone.
    suspend fun setKeepHiddenOutOfUsage(on: Boolean, hidden: Set<String>) {
        context.hypernovaUsageStore.edit { values ->
            values[UsageKeys.keepHiddenOut] = on
            if (on) UsageData.forget(values) { it in hidden }
        }
    }

    // App drawer's Require unlock to show hidden apps (#117), read from the
    // usage store beside Keep hidden apps out of history.
    suspend fun hiddenAppsLock(): Boolean =
        HiddenAppsLock.requireUnlock(context.hypernovaUsageStore.data.first())

    val hiddenAppsLockFlow: Flow<Boolean> = context.hypernovaUsageStore.data
        .map { HiddenAppsLock.requireUnlock(it) }
        .distinctUntilChanged()

    suspend fun setHiddenAppsLock(on: Boolean) {
        context.hypernovaUsageStore.edit { it[UsageKeys.hiddenAppsLock] = on }
    }

    // The launch counts and recent apps of the app keys `drop` picks go.
    suspend fun forgetLaunches(drop: (String) -> Boolean) {
        context.hypernovaUsageStore.edit { UsageData.forget(it, drop) }
    }

    // Include usage data (#111): the usage history an export carries, or
    // null while the export's tick is off. One read of the usage store,
    // which holds both.
    suspend fun usageForExport(): BackupUsage? {
        val values = context.hypernovaUsageStore.data.first()
        return if (BackupOptions.includeUsage(values)) UsageBackup.read(values) else null
    }

    val includeUsageInBackupsFlow: Flow<Boolean> = context.hypernovaUsageStore.data
        .map { BackupOptions.includeUsage(it) }
        .distinctUntilChanged()

    suspend fun setIncludeUsageInBackups(on: Boolean) {
        context.hypernovaUsageStore.edit { it[UsageKeys.includeUsage] = on }
    }

    // A restored backup's usage history merged into this phone's (#111).
    suspend fun mergeUsage(usage: BackupUsage, searches: Boolean, drop: (String) -> Boolean) {
        context.hypernovaUsageStore.edit { UsageBackup.merge(it, usage, searches, today(), drop) }
    }

    // The app keys the launch counts and recent apps hold.
    suspend fun launchKeys(): Set<String> =
        UsageData.appKeys(context.hypernovaUsageStore.data.first())

    private fun decodeRecents(raw: String?): List<String> =
        raw.orEmpty().split('\n').filter { it.isNotBlank() }

    // Device-local dock page state for dockRememberPosition.
    suspend fun setDockPageState(value: Int) {
        context.hypernovaUsageStore.edit { it[UsageKeys.dockPageState] = value.coerceAtLeast(0) }
    }

    // 0 unless the remember pref is on, so a stale saved page can't leak.
    suspend fun restoredDockPage(): Int {
        if (context.hypernovaStore.data.first()[Pref.dockRememberPosition.key] != true) return 0
        return (context.hypernovaUsageStore.data.first()[UsageKeys.dockPageState] ?: 0).coerceAtLeast(0)
    }

    // Read once at process start so the theme is set before any inflation.
    suspend fun snapshot(): LauncherPrefs = flow.first()

    // Labs' Clear icon cache: every catalog listening drops its icons.
    val iconCacheClearsFlow: Flow<Long> = context.hypernovaStore.data
        .map { it[StoreKeys.iconCacheCleared] ?: 0L }
        .distinctUntilChanged()

    suspend fun requestIconCacheClear() = put(StoreKeys.iconCacheCleared, System.currentTimeMillis())

    // Launch-count bookkeeping for most-used sort. Encoded "key=count"; one
    // set rewrite per launch, in the usage store's own small file.
    val launchCountsFlow: Flow<Map<String, Int>> = context.hypernovaUsageStore.data.map { values ->
        values[UsageKeys.launchCounts].orEmpty().mapNotNull { entry ->
            val key = entry.substringBeforeLast('=')
            val count = entry.substringAfterLast('=').toIntOrNull() ?: return@mapNotNull null
            key to count
        }.toMap()
    }

    // App keys, most recently opened first.
    val recentLaunchesFlow: Flow<List<String>> = context.hypernovaUsageStore.data.map { values ->
        values[UsageKeys.recentLaunches].orEmpty()
            .sortedByDescending { it.substringAfterLast('=').toLongOrNull() ?: 0L }
            .map { it.substringBeforeLast('=') }
    }

    // The day each recent app was last opened on, from the exact times the
    // recent apps keep (#131): the Recently used order's sections, for an
    // app opened before the opens by day were kept or since Clear launch
    // counts took them.
    val recentLaunchDaysFlow: Flow<Map<String, Long>> = context.hypernovaUsageStore.data.map { values ->
        LaunchHistory.recentDays(values[UsageKeys.recentLaunches].orEmpty(), java.time.ZoneId.systemDefault())
    }.distinctUntilChanged()

    suspend fun recordLaunch(key: String) {
        context.hypernovaUsageStore.edit { prefs ->
            val current = prefs[UsageKeys.launchCounts].orEmpty()
            val existing = current.firstOrNull { it.substringBeforeLast('=') == key }
            val count = existing?.substringAfterLast('=')?.toIntOrNull() ?: 0
            prefs[UsageKeys.launchCounts] = (current - setOfNotNull(existing)) + "$key=${count + 1}"
            val recents = prefs[UsageKeys.recentLaunches].orEmpty()
                .filterNot { it.substringBeforeLast('=') == key } + "$key=${System.currentTimeMillis()}"
            prefs[UsageKeys.recentLaunches] = recents
                .sortedByDescending { it.substringAfterLast('=').toLongOrNull() ?: 0L }
                .take(RECENT_LAUNCHES_MAX)
                .toSet()
            val day = today()
            DailyLaunches.record(prefs, key, day)
            LaunchHistory.record(prefs, key, day)
        }
    }

    // Opens per app per day, the last 14 days (#131): the Your week card and
    // the Recently used order's sections. A store from before it has none.
    val launchHistoryFlow: Flow<Map<String, Map<Long, Int>>> = context.hypernovaUsageStore.data
        .map { LaunchHistory.read(it, today()) }
        .distinctUntilChanged()

    // The pause before opening's "opened N times today" (#123).
    suspend fun launchesToday(key: String): Int =
        DailyLaunches.count(context.hypernovaUsageStore.data.first(), key, today())

    private fun today(): Long = java.time.LocalDate.now().toEpochDay()

    suspend fun homePromptShown(): Boolean {
        return context.hypernovaStore.data.first()[StoreKeys.homePromptShown] ?: false
    }

    suspend fun markHomePromptShown() = put(StoreKeys.homePromptShown, true)

    // Writes the screen's starting grid into any grid key that has never
    // been set, once per install. Keys the user (or a restored backup) has
    // already written are left alone, and a second call is a no-op, so an
    // upgrade on a phone changes nothing: the phone profile is the default
    // the store already fell back to.
    suspend fun applyDeviceProfileOnce(profile: DeviceProfile) {
        context.hypernovaStore.edit { values ->
            if (values[StoreKeys.deviceProfileApplied] == true) return@edit
            if (values[Pref.gridCols.key] == null) values[Pref.gridCols.key] = profile.gridCols
            if (values[Pref.gridRows.key] == null) values[Pref.gridRows.key] = profile.gridRows
            if (values[Pref.dockCount.key] == null) values[Pref.dockCount.key] = profile.dockCount
            listOf(
                Pref.iconScale.key, Pref.dockIconScale.key,
                Pref.drawerIconScale.key, Pref.folderIconScale.key
            ).forEach { key ->
                if (values[key] == null) values[key] = profile.iconScale
            }
            values[StoreKeys.deviceProfileApplied] = true
        }
    }

    // Onboarding gate twin of homePromptShown: device-local, never backed up.
    suspend fun onboardingDone(): Boolean {
        return context.hypernovaStore.data.first()[StoreKeys.onboardingDone] ?: false
    }

    suspend fun markOnboardingDone() = put(StoreKeys.onboardingDone, true)

    // Whether the fresh-install home screen has been planted (or its one
    // shot spent).
    suspend fun defaultLayoutSeeded(): Boolean =
        context.hypernovaStore.data.first()[StoreKeys.defaultLayoutSeeded] == true

    suspend fun smartFoldersFirstPassDone(): Boolean =
        context.hypernovaStore.data.first()[StoreKeys.smartFoldersFirstPass] == true

    suspend fun markSmartFoldersFirstPassDone() {
        context.hypernovaStore.edit { it[StoreKeys.smartFoldersFirstPass] = true }
    }

    // One-shot claim on the fresh-install layout, true only for the call that
    // took it. A single DataStore edit does the check and the write, so two
    // racing callers (the wizard opening and the wizard finishing, say) can
    // never both plant a copy.
    suspend fun claimDefaultLayoutSeed(): Boolean {
        var claimed = false
        context.hypernovaStore.edit { values ->
            if (values[StoreKeys.defaultLayoutSeeded] == true) return@edit
            values[StoreKeys.defaultLayoutSeeded] = true
            claimed = true
        }
        return claimed
    }

    // Wizard completion writes both gate flags in ONE edit: two sequential
    // writes leave a half-finished gate (onboarding done, home prompt not
    // marked) if the scope is cancelled between them - observed in the wild
    // from an interrupted first run.
    suspend fun markOnboardingComplete() {
        context.hypernovaStore.edit {
            it[StoreKeys.onboardingDone] = true
            it[StoreKeys.homePromptShown] = true
        }
    }
}
