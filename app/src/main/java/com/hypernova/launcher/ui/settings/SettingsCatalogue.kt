package com.hypernova.launcher.ui.settings

import androidx.core.graphics.toColorInt
import android.content.Context
import android.widget.Toast
import com.hypernova.launcher.R
import com.hypernova.launcher.HypernovaApp
import com.hypernova.launcher.data.CustomGlass
import com.hypernova.launcher.data.DrawerGridOrientation
import com.hypernova.launcher.data.IconGlass
import com.hypernova.launcher.data.IconShape
import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.data.LockMethod
import com.hypernova.launcher.data.Pref
import com.hypernova.launcher.data.PrefWrite
import com.hypernova.launcher.data.SearchWindowMode
import com.hypernova.launcher.data.WidgetColorMode
import com.hypernova.launcher.data.autoBackupStamp
import kotlin.math.roundToInt
import com.hypernova.launcher.ui.BadgePosition
import com.hypernova.launcher.ui.BadgeStyle
import com.hypernova.launcher.ui.DockBgStyle
import com.hypernova.launcher.ui.DockShadow
import com.hypernova.launcher.ui.FolderPreviewStyle
import com.hypernova.launcher.ui.GreyIcons
import com.hypernova.launcher.ui.LaunchPause
import androidx.annotation.StringRes
import com.hypernova.launcher.gesture.DrawerOpenMode
import com.hypernova.launcher.gesture.DrawerOpenNote
import com.hypernova.launcher.gesture.DrawerOpening
import com.hypernova.launcher.gesture.Gesture
import com.hypernova.launcher.gesture.GestureAction
import com.hypernova.launcher.gesture.GestureBinding
import com.hypernova.launcher.gesture.GestureDefaults
import com.hypernova.launcher.gesture.BackButtonAction
import com.hypernova.launcher.gesture.HomeButtonAction
import com.hypernova.launcher.search.WebProvider
import com.hypernova.launcher.ui.DrawerSort
import com.hypernova.launcher.ui.DrawerTabAlign
import com.hypernova.launcher.ui.DrawerTabBar
import com.hypernova.launcher.ui.DrawerTabContent
import com.hypernova.launcher.ui.DrawerTabStyle
import com.hypernova.launcher.ui.FolderMode
import com.hypernova.launcher.ui.FolderScroll
import com.hypernova.launcher.ui.DesktopSearchBarConfig
import com.hypernova.launcher.ui.DrawerBarPlacement
import com.hypernova.launcher.ui.DrawerSearchBarConfig
import com.hypernova.launcher.ui.FeedSearchBarConfig
import com.hypernova.launcher.ui.SearchBarButtons
import com.hypernova.launcher.ui.SearchBarChip
import com.hypernova.launcher.ui.SearchBarConfig
import com.hypernova.launcher.ui.SearchBarPlacement
import com.hypernova.launcher.ui.DrawerStyle
import com.hypernova.launcher.ui.IndicatorStyle
import com.hypernova.launcher.ui.CustomLabelFont
import com.hypernova.launcher.ui.LabelFont
import com.hypernova.launcher.ui.LabelConfig
import com.hypernova.launcher.ui.LabelContext
import com.hypernova.launcher.ui.LabelOverride
import com.hypernova.launcher.ui.LabelStyler
import com.hypernova.launcher.ui.LaunchAnimation
import com.hypernova.launcher.ui.NavBarButtons
import com.hypernova.launcher.ui.StatusBarIcons
import com.hypernova.launcher.ui.theme.AccentColor
import com.hypernova.launcher.ui.theme.NightLocation
import com.hypernova.launcher.ui.theme.NightWindow
import com.hypernova.launcher.ui.theme.PaletteSourceMode
import com.hypernova.launcher.ui.theme.PureBlack
import com.hypernova.launcher.ui.theme.SurfaceId
import com.hypernova.launcher.ui.theme.ThemeEngine
import com.hypernova.launcher.ui.theme.ThemeMode
import com.hypernova.launcher.ui.LauncherViewModel
import com.hypernova.launcher.ui.settings.groups.GroupListBuilder
import com.hypernova.launcher.ui.ScrollEffect

// The single registry of every setting, grouped into sections. Adding a
// setting means adding one entry here once its pref field and setter exist.
object SettingsCatalogue {

    // Dialogs and system flows live in SettingsActivity; the catalogue only
    // needs to trigger them. Every hook defaults to a no-op so the settings
    // search index can instantiate the catalogue purely for its titles.
    class Actions(
        // Every plain single-choice setting: the catalogue builds the Choice
        // (its values, labels and setter) and the activity only shows it.
        val pickChoice: (Choice) -> Unit = {},
        // Any color and its opacity (ColorSheet): the setting's title, its
        // stored value ("" = Default), Default's color, and the write.
        val pickColor: (Int, String, Int, (String) -> Unit) -> Unit = { _, _, _, _ -> },
        val pickIconPack: () -> Unit = {},
        // Label font > Custom font... (#122): the font file picker; the
        // picked file, once in and loading as a font, is chosen for every
        // label (null) or for that surface's own labels.
        val pickLabelFont: (target: LabelContext?) -> Unit = {},
        // Icons > Pack coverage (#83): the applied pack's coverage as last
        // worked out off the main thread (null while it is, or when the
        // pack couldn't be read: iconPackCoverageFailed), and its list.
        val iconPackCoverage: () -> com.hypernova.launcher.data.IconPackCoverage.Result? = { null },
        val iconPackCoverageFailed: () -> Boolean = { false },
        val showIconPackCoverage: () -> Unit = {},
        val pickIconShape: () -> Unit = {},
        val resetCustomIcons: () -> Unit = {},
        val resetHiddenLabels: () -> Unit = {},
        val clearIconCache: () -> Unit = {},
        // Labs > Reload app list (#112): every app read again, then a toast.
        val reloadAppList: () -> Unit = {},
        val exportIcons: () -> Unit = {},
        val managePermission: (LabsPermission) -> Unit = {},
        val pickDesktopGrid: () -> Unit = {},
        val editThemeSchedule: () -> Unit = {},
        // Icons > Greyscale icons' hours (#121): two time pickers.
        val editGreyIconHours: () -> Unit = {},
        val editThemeLocation: () -> Unit = {},
        val showLicense: () -> Unit = {},
        val showForkCredits: () -> Unit = {},
        // Modes' Try-out mode (data/TryOut): kept beside the settings.
        val tryOutActive: () -> Boolean = { false },
        val setTryOut: (Boolean) -> Unit = {},
        val showWhatsNew: () -> Unit = {},
        val editGesture: (Gesture) -> Unit = {},
        val editHomeButton: () -> Unit = {},
        val editBackButton: () -> Unit = {},
        val pickLockMethod: () -> Unit = {},
        // Gestures page: confirm, then set every gesture like Nova's defaults.
        val applyNovaGestures: () -> Unit = {},
        val editHiddenApps: () -> Unit = {},
        // Require unlock to show hidden apps (#117), kept beside the
        // settings in the usage store (HiddenAppsLock); turning it on or off
        // is the activity's (a screen lock to check, an unlock to ask for).
        val hiddenAppsLock: () -> Boolean = { com.hypernova.launcher.data.HiddenAppsLock.DEFAULT_REQUIRE_UNLOCK },
        val setHiddenAppsLock: (Boolean) -> Unit = {},
        // App drawer > Pause before opening (#123): the app checklist.
        val editPausedApps: () -> Unit = {},
        val editSearchChips: () -> Unit = {},
        val editSearchSectionOrder: () -> Unit = {},
        val pickDrawerGrid: () -> Unit = {},
        val pickDrawerGridLandscape: () -> Unit = {},
        val editFolderIcon: () -> Unit = {},
        val editBadgedApps: () -> Unit = {},
        val postTestBadge: () -> Unit = {},
        val openPaletteDialog: () -> Unit = {},
        // The Custom engine's URL; select: Custom becomes the engine on Save.
        val editSearchUrl: (select: Boolean) -> Unit = {},
        val openStylePicker: (SurfaceId) -> Unit = {},
        val showAutoBackups: () -> Unit = {},
        val exportBackup: () -> Unit = {},
        val importBackup: () -> Unit = {},
        // Remove missing apps (#103): confirm, then every placeholder goes.
        val removeMissingApps: () -> Unit = {},
        // Phase 8 backup extras: ACTION_SEND a fresh export, factory-reset
        // the layout and prefs, re-run the onboarding wizard, and the
        // exit-and-relaunch process restart.
        val shareBackup: () -> Unit = {},
        // Include usage data (#111): the export option, kept beside the
        // settings in the usage store (BackupOptions).
        val includeUsageInBackups: () -> Boolean = { com.hypernova.launcher.data.BackupOptions.DEFAULT_INCLUDE_USAGE },
        val setIncludeUsageInBackups: (Boolean) -> Unit = {},
        // Scheduled export: its state as last read, the system's folder
        // picker, the schedule and count, and an export now.
        val scheduledExport: () -> com.hypernova.launcher.data.ScheduledExport = {
            com.hypernova.launcher.data.ScheduledExport()
        },
        val pickExportFolder: () -> Unit = {},
        val setExportFrequency: (com.hypernova.launcher.data.ExportFrequency) -> Unit = {},
        val setExportKeep: (Int) -> Unit = {},
        val exportToFolderNow: () -> Unit = {},
        // About > Check for updates (Updater): whether this build is offered
        // updates at all, the switch, the state as last read, and the
        // status row's tap (the notes of an update found, else a check now).
        // True by default so the settings search index lists the rows.
        val updatesOffered: () -> Boolean = { true },
        val updateCheck: () -> com.hypernova.launcher.data.UpdateCheck = { com.hypernova.launcher.data.UpdateCheck() },
        val updateChecking: () -> Boolean = { false },
        val setUpdateCheck: (Boolean) -> Unit = {},
        val openUpdate: () -> Unit = {},
        // Home screen > Rotate wallpaper (#126): its state as last read, the
        // switch, the system's folder picker, how often, the order, where
        // the pictures go, and the next one now.
        val wallpaperRotation: () -> com.hypernova.launcher.data.WallpaperRotation = {
            com.hypernova.launcher.data.WallpaperRotation()
        },
        val setWallpaperRotation: (Boolean) -> Unit = {},
        val pickWallpaperFolder: () -> Unit = {},
        val setRotationFrequency: (com.hypernova.launcher.data.RotationFrequency) -> Unit = {},
        val setRotationOrder: (com.hypernova.launcher.data.RotationOrder) -> Unit = {},
        val setRotationTarget: (com.hypernova.launcher.data.RotationTarget) -> Unit = {},
        val nextWallpaperNow: () -> Unit = {},
        // Home screen > Home profiles (#132): the profile on show as last
        // read (null: none, or not read yet), and the list of profiles.
        val homeProfileShowing: () -> String? = { null },
        val showHomeProfiles: () -> Unit = {},
        // Home screen > Guest mode (#133): how many apps are picked, and its
        // page (start it, pick its apps). Kept in a file of its own.
        val guestModeApps: () -> Int = { 0 },
        val showGuestMode: () -> Unit = {},
        val resetToDefaults: () -> Unit = {},
        val quickStart: () -> Unit = {},
        val restartLauncher: () -> Unit = {},
        // About > Crash log: share the crash handler's log, or clear it.
        val showCrashLog: () -> Unit = {},
        // About > Problems and performance (#113): the log's newest entries
        // as last read, off the main thread (null while it is), and Copy.
        val recentProblems: () -> com.hypernova.launcher.ProblemLog.Recent? = { null },
        val copyProblemReport: () -> Unit = {},
        // Data and privacy: how much of a kind is kept (null until it has
        // been measured, off the main thread), and its Clear, confirmed.
        val localDataAmount: (com.hypernova.launcher.data.LocalData) -> com.hypernova.launcher.data.LocalDataAmount? =
            { null },
        val clearLocalData: (com.hypernova.launcher.data.LocalData) -> Unit = {},
        // Clear usage history (#105): every usage kind at once, confirmed;
        // and Keep hidden apps out of history, kept beside the settings
        // (UsagePrivacy).
        val clearUsageHistory: () -> Unit = {},
        val keepHiddenOutOfUsage: () -> Boolean = { com.hypernova.launcher.data.UsagePrivacy.DEFAULT_KEEP_HIDDEN_OUT },
        val setKeepHiddenOutOfUsage: (Boolean) -> Unit = {},
        // Clean up leftovers (#108): counted, then confirmed and removed.
        val cleanUpLeftovers: () -> Unit = {},
        // Fired only on a genuine user enable, so the activity can route to
        // the notification-access screen when permission is missing.
        val onBadgesEnabled: () -> Unit = {},
        val onPopupNotificationsEnabled: () -> Unit = {},
        // Gestures that need the accessibility service, and the device-admin
        // lock method: why, then the system screen.
        val explainAccessibility: () -> Unit = {},
        val requestDeviceAdmin: () -> Unit = {},
        // Fired on a genuine user enable, so the activity can run the
        // READ_CONTACTS runtime request when it isn't granted yet.
        val onSearchContactsEnabled: () -> Unit = {},
        // Fired on a genuine user enable of calendar events in search, so the
        // activity can run the READ_CALENDAR runtime request.
        val onSearchCalendarEnabled: () -> Unit = {},
        // The checklist of the phone's calendars calendar search looks in.
        val editSearchCalendars: () -> Unit = {},
        // A feed picture card (photos or screenshots) turned on: asks for the images permission.
        val onFeedPicturesEnabled: () -> Unit = {},
        // The checklist of albums the Latest photos card shows.
        val editFeedPhotoAlbums: () -> Unit = {},
        val editPopupRows: () -> Unit = {},
        // Feed page: contextual permission requests on genuine enables (the
        // contacts-search pattern), the custom-cards manager, and the
        // notification-access deep link for the media card note row.
        val onFeedCalendarEnabled: () -> Unit = {},
        val onFeedContactsEnabled: () -> Unit = {},
        val editCard: (com.hypernova.launcher.feed.FeedCard) -> Unit = {},
        // Add card: the add sheet.
        val addCard: () -> Unit = {},
        val openNotificationAccess: () -> Unit = {},
        // Opens a section by title (a built-in card's own settings page,
        // the Desktop search bar page).
        val openSection: (Int) -> Unit = {},
        // Search bar Placement > Widget with no search widget picked yet:
        // the launcher's search widget picker.
        val pickSearchBarWidget: () -> Unit = {},
        // A page's Reset this page to defaults, by the page's title: confirm,
        // then reset with an Undo (PageDefaults).
        val resetPage: (Int) -> Unit = {}
    )

    // Builds the rows whose tap offers one value out of a list. The pick
    // itself is the activity's (Actions.pickChoice), shown as a menu under
    // the row; what the row offers, what it shows as current and what a
    // pick writes all live here with the row.
    private class Rows(
        private val context: Context,
        private val viewModel: LauncherViewModel,
        private val actions: Actions
    ) {
        // Under a switch that needs notification access: shown while the
        // switch is on and the access is missing, and a tap goes to grant it.
        fun needsNotificationAccess(
            @StringRes summary: Int,
            on: (LauncherPrefs) -> Boolean
        ): SettingItem.Row =
            warningRow(context, R.string.feed_media_needs_access, summary, actions.openNotificationAccess) {
                on(it) && !com.hypernova.launcher.notification.HypernovaNotificationListener.isEnabled(context)
            }

        // One of `values`, each named by a string resource; the subtitle is
        // the current value's name unless given.
        fun <T> choice(
            @StringRes title: Int,
            values: List<T>,
            current: (LauncherPrefs) -> T,
            label: (T) -> Int,
            subtitle: (LauncherPrefs) -> CharSequence? = { context.getString(label(current(it))) },
            visibleIf: (LauncherPrefs) -> Boolean = { true },
            onPick: (T) -> Unit
        ): SettingItem.Row = choiceText(title, values, current, { context.getString(label(it)) }, subtitle, visibleIf, onPick)

        // As choice, for values that name themselves.
        fun <T> choiceText(
            @StringRes title: Int,
            values: List<T>,
            current: (LauncherPrefs) -> T,
            label: (T) -> CharSequence,
            subtitle: (LauncherPrefs) -> CharSequence? = { label(current(it)) },
            visibleIf: (LauncherPrefs) -> Boolean = { true },
            onPick: (T) -> Unit
        ): SettingItem.Row = SettingItem.Row(
            title,
            subtitle = subtitle,
            onClick = { pick(title, values, values.indexOf(current(viewModel.state.value.prefs)), label, onPick) },
            visibleIf = visibleIf
        ).holding(current, onPick)

        // Custom glass's tint, sheen and grain, under a glass choice while it
        // is Custom. Icons, folders and the search bars share the one set.
        fun customGlass(isCustom: (LauncherPrefs) -> Boolean): List<SettingItem> {
            val notCustom: (LauncherPrefs) -> SettingItem.HiddenBy? = {
                dependsOn(R.string.icon_glass, !isCustom(it))
            }
            return listOf(
                SettingItem.Slider(
                    R.string.icon_glass_tint, min = 0, max = CustomGlass.MAX, step = 5,
                    get = { it.iconGlassCustomTint },
                    set = { viewModel.set(Pref.iconGlassCustomTint, it) },
                    display = { context.getString(R.string.opacity_percent, it) },
                    preview = { p, v -> p.copy(iconGlassCustomTint = v) },
                    note = { context.getString(R.string.icon_glass_custom_note) }
                ).hiddenWhen(notCustom).nested(),
                SettingItem.Slider(
                    R.string.icon_glass_sheen, min = 0, max = CustomGlass.MAX, step = 5,
                    get = { it.iconGlassCustomSheen },
                    set = { viewModel.set(Pref.iconGlassCustomSheen, it) },
                    display = { context.getString(R.string.opacity_percent, it) },
                    preview = { p, v -> p.copy(iconGlassCustomSheen = v) }
                ).hiddenWhen(notCustom).nested(),
                SettingItem.Toggle(
                    R.string.icon_glass_grain,
                    get = { it.iconGlassCustomGrain },
                    set = { viewModel.set(Pref.iconGlassCustomGrain, it) },
                    subtitle = R.string.icon_glass_grain_summary
                ).hiddenWhen(notCustom).nested()
            )
        }

        // Any color and opacity, in the color sheet the folder plate and the
        // style surfaces use (it had nine fixed colors). The row shows the
        // color in force, its dot and its name: a curated one by name, any
        // other by hex. `default` is Default's color in the sheet.
        fun color(
            @StringRes title: Int,
            current: (LauncherPrefs) -> String,
            subtitle: (LauncherPrefs) -> CharSequence? = {
                colorLabel(context, current(it), android.graphics.Color.WHITE)
            },
            default: Int = android.graphics.Color.WHITE,
            onPick: (String) -> Unit
        ): SettingItem.Row = SettingItem.Row(
            title,
            subtitle = subtitle,
            onClick = { actions.pickColor(title, current(viewModel.state.value.prefs), default, onPick) },
            look = SettingItem.RowLook(swatch = { swatchOf(current(it)) })
        ).holding(current, onPick)

        // Shows the choice now: for rows built by hand and for controls that
        // are not rows (the Label card's font).
        fun <T> pick(
            @StringRes title: Int,
            values: List<T>,
            selected: Int,
            label: (T) -> CharSequence,
            onPick: (T) -> Unit
        ) {
            actions.pickChoice(Choice(title, values.map(label), selected, { onPick(values[it]) }))
        }

        // A gesture's row: its name, what it does now (a launch shows its
        // target), and the action picker on tap.
        fun gestureRow(gesture: Gesture): SettingItem.Row = SettingItem.Row(
            EnumLabels.of(gesture),
            subtitle = { prefs ->
                val binding = GestureDefaults.decode(prefs.gestureBindings)[gesture]
                    ?: GestureBinding(GestureAction.NONE)
                bindingLabel(context, binding)
            },
            onClick = { actions.editGesture(gesture) }
        )

        // Every row on a search bar's page edits one field of its slice of
        // the searchBarConfig JSON (SearchBarPrefs), written back whole.
        fun editDesktopBar(change: (DesktopSearchBarConfig) -> DesktopSearchBarConfig) {
            viewModel.set(
                Pref.searchBarConfig,
                SearchBarPrefs.withDesktopBar(viewModel.state.value.prefs, change).searchBarConfig
            )
        }

        fun editDrawerBar(change: (DrawerSearchBarConfig) -> DrawerSearchBarConfig) {
            viewModel.set(
                Pref.searchBarConfig,
                SearchBarPrefs.withDrawerBar(viewModel.state.value.prefs, change).searchBarConfig
            )
        }

        fun editFeedBar(change: (FeedSearchBarConfig) -> FeedSearchBarConfig) {
            viewModel.set(
                Pref.searchBarConfig,
                SearchBarPrefs.withFeedBar(viewModel.state.value.prefs, change).searchBarConfig
            )
        }

        // The feed's radius: one equal to the home bar's it follows leaves
        // it following (SearchBarConfig.withFeedRadius).
        fun setFeedRadius(radius: Int) {
            val full = SearchBarConfig.decode(viewModel.state.value.prefs.searchBarConfig)
            val next = full.withFeedRadius(radius)
            if (next != full) viewModel.set(Pref.searchBarConfig, next.encode())
        }

        // A button on the bar. Turning one on adds it after the others, so
        // they show in the order they were turned on.
        fun barChip(chip: SearchBarChip) = SettingItem.Toggle(
            SearchBarButtons.label(chip),
            get = { prefs -> SearchBarPrefs.desktopBar(prefs).chips.any { SearchBarChip.fromName(it) == chip } },
            set = { on ->
                editDesktopBar { bar ->
                    val without = bar.chips.filterNot { SearchBarChip.fromName(it) == chip }
                    bar.copy(chips = if (on) without + chip.name else without)
                }
            }
        ).foundByOldName(chip)

        // A label font's name on its row: Custom without its file draws,
        // and so reads, Default (#122).
        fun fontLabel(font: LabelFont, prefs: LauncherPrefs): String =
            context.getString(EnumLabels.of(CustomLabelFont.shown(font, CustomLabelFont.installed(context, prefs))))

        // The fonts, then Custom font... (the file picker; the font is
        // chosen once its file is in, for `target` as pickLabelFont says),
        // and Remove custom font while one is.
        fun fontPick(current: LabelFont, target: LabelContext?, onPick: (LabelFont) -> Unit) {
            val installed = CustomLabelFont.installed(context, viewModel.state.value.prefs)
            val fonts = LabelFont.entries
            val labels = fonts.map {
                context.getString(if (it == LabelFont.CUSTOM) R.string.font_custom_pick else EnumLabels.of(it))
            } + listOfNotNull(context.getString(R.string.font_custom_remove).takeIf { installed })
            val selected = fonts.indexOf(CustomLabelFont.shown(current, installed))
            actions.pickChoice(
                Choice(R.string.label_font, labels, selected, { index ->
                    when (fonts.getOrNull(index)) {
                        null -> viewModel.setCustomLabelFont(null)
                        LabelFont.CUSTOM -> actions.pickLabelFont(target)
                        else -> onPick(fonts[index])
                    }
                })
            )
        }
    }

    // The accent: its dot on the row, and every option's dot in the menu.
    private fun accentRow(context: Context, viewModel: LauncherViewModel, actions: Actions): SettingItem.Row {
        val accents = AccentColor.entries
        return SettingItem.Row(
            R.string.accent_color,
            subtitle = { context.getString(EnumLabels.of(it.accentColor)) },
            onClick = {
                actions.pickChoice(
                    Choice(
                        R.string.accent_color, accents.map { context.getString(EnumLabels.of(it)) },
                        accents.indexOf(viewModel.state.value.prefs.accentColor),
                        { viewModel.set(Pref.accentColor, accents[it]) },
                        swatches = accents.map { context.getColor(it.colorRes) }
                    )
                )
            },
            look = SettingItem.RowLook(
                R.drawable.ic_style_accent, swatch = { context.getColor(it.accentColor.colorRes) }
            )
        ).holding({ it.accentColor }) { viewModel.set(Pref.accentColor, it) }
    }

    // The widgets' preset: the accents, then the widget-only presets. An
    // accent is the Accent colour mode's; a widget-only preset is a named
    // Custom colour, so picking one switches the mode to that.
    private fun widgetPresetRow(context: Context, viewModel: LauncherViewModel, actions: Actions): SettingItem.Row {
        val accents = AccentColor.entries
        val extras = com.hypernova.launcher.widget.WidgetColors.EXTRA_PRESETS
        fun selected(prefs: LauncherPrefs): Int = when (prefs.widgetColorMode) {
            WidgetColorMode.ACCENT -> accents.indexOf(prefs.widgetColorAccent)
            else -> extras.indexOfFirst {
                it.second == com.hypernova.launcher.widget.WidgetColors.parseColor(prefs.widgetColorCustom)
            }.takeIf { it >= 0 }?.let { accents.size + it } ?: -1
        }
        return SettingItem.Row(
            R.string.widget_color_accent,
            subtitle = { prefs ->
                selected(prefs).takeIf { it >= 0 }?.let {
                    com.hypernova.launcher.widget.WidgetColors.presets(context)[it].first
                }
            },
            onClick = {
                val presets = com.hypernova.launcher.widget.WidgetColors.presets(context)
                actions.pickChoice(
                    Choice(
                        R.string.widget_color_accent, presets.map { it.first },
                        selected(viewModel.state.value.prefs),
                        { index ->
                            val accent = accents.getOrNull(index)
                            viewModel.setAll(
                                if (accent != null) {
                                    listOf(
                                        PrefWrite(Pref.widgetColorMode, WidgetColorMode.ACCENT),
                                        PrefWrite(Pref.widgetColorAccent, accent)
                                    )
                                } else {
                                    listOf(
                                        PrefWrite(Pref.widgetColorMode, WidgetColorMode.CUSTOM),
                                        PrefWrite(
                                            Pref.widgetColorCustom,
                                            com.hypernova.launcher.widget.WidgetColors.format(presets[index].second)
                                        )
                                    )
                                }
                            )
                        },
                        swatches = presets.map { it.second }
                    )
                )
            },
            visibleIf = {
                com.hypernova.launcher.widget.WidgetColors.supported() &&
                    (it.widgetColorMode == WidgetColorMode.ACCENT || it.widgetColorMode == WidgetColorMode.CUSTOM)
            }
        ).holding(
            // The mode with its accent, or with its colour: what a pick
            // writes. A long press (#91) puts back the default accent.
            value = { prefs ->
                prefs.widgetColorMode to
                    (if (prefs.widgetColorMode == WidgetColorMode.ACCENT) prefs.widgetColorAccent else prefs.widgetColorCustom)
            },
            set = { (mode, color) ->
                viewModel.setAll(
                    listOf(
                        PrefWrite(Pref.widgetColorMode, mode),
                        if (color is AccentColor) {
                            PrefWrite(Pref.widgetColorAccent, color)
                        } else {
                            PrefWrite(Pref.widgetColorCustom, color as String)
                        }
                    )
                )
            },
            default = { WidgetColorMode.ACCENT to it.widgetColorAccent }
        )
    }

    // The Custom colour mode's colour, any colour in the colour sheet; its
    // Default wears the preset accent.
    private fun widgetCustomColorRow(context: Context, viewModel: LauncherViewModel, actions: Actions): SettingItem.Row {
        val accentOf = { prefs: LauncherPrefs -> ThemeEngine.accentColor(context, prefs.widgetColorAccent) }
        return SettingItem.Row(
            R.string.widget_color_custom,
            subtitle = { prefs ->
                val custom = com.hypernova.launcher.widget.WidgetColors.parseColor(prefs.widgetColorCustom)
                com.hypernova.launcher.widget.WidgetColors.EXTRA_PRESETS.firstOrNull { it.second == custom }
                    ?.let { context.getString(it.first) }
                    ?: colorLabel(context, prefs.widgetColorCustom, accentOf(prefs))
            },
            onClick = {
                val prefs = viewModel.state.value.prefs
                actions.pickColor(R.string.widget_color_custom, prefs.widgetColorCustom, accentOf(prefs)) {
                    viewModel.set(Pref.widgetColorCustom, it)
                }
            },
            visibleIf = {
                com.hypernova.launcher.widget.WidgetColors.supported() &&
                    it.widgetColorMode == WidgetColorMode.CUSTOM
            },
            look = SettingItem.RowLook(
                swatch = { com.hypernova.launcher.widget.WidgetColors.parseColor(it.widgetColorCustom) ?: accentOf(it) }
            )
        ).holding({ it.widgetColorCustom }) { viewModel.set(Pref.widgetColorCustom, it) }
    }

    // A stored colour's curated entry; one not in the list reads as Default.
    private const val ANDROID_16 = 36

    // The reasons rows on other pages are greyed (SettingItem.blockedWhen).
    private val animationsOff: (LauncherPrefs) -> Int? = {
        when {
            com.hypernova.launcher.ui.LauncherModes.still(it) -> com.hypernova.launcher.ui.LauncherModes.stillReason(it)
            it.disableAnimations -> R.string.needs_animations
            else -> null
        }
    }

    // The settings rows hide behind (SettingItem.hiddenWhen), shared by
    // every row that waits on them.
    private val dockBgHidden: (LauncherPrefs) -> SettingItem.HiddenBy? = {
        needsOn(R.string.dock_bg_style, it.dockBgStyle == DockBgStyle.NONE)
    }

    // A page's master switch off: the rows it governs stay listed, greyed,
    // and a tap on one leads to it (SettingItem.waitsOn).
    private val noAnimations: (LauncherPrefs) -> Boolean = { it.disableAnimations }
    // Low-spec and E-ink mode (Modes) hold the animations off whatever
    // their rows say.
    private val lowSpecHolds: (LauncherPrefs) -> Int? = { com.hypernova.launcher.ui.LauncherModes.stillReason(it) }
    private val dockOff: (LauncherPrefs) -> Boolean = { !it.dockEnabled }
    private val feedOff: (LauncherPrefs) -> Boolean = { !it.feedEnabled }
    private val badgesOff: (LauncherPrefs) -> Boolean = { !it.badges }
    // Home's Infinite scroll, on its own page, stands in for swipe left and right.
    private val infiniteScrollHidden: (LauncherPrefs) -> SettingItem.HiddenBy? = {
        needsOff(R.string.infinite_scroll, it.infiniteScroll, R.string.settings_section_home)
    }
    private val desktopGlassHidden: (LauncherPrefs) -> SettingItem.HiddenBy? = {
        dependsOn(R.string.icon_glass, IconGlass.fromName(SearchBarPrefs.desktopBar(it).glass) != IconGlass.OFF)
    }
    private val drawerGlassHidden: (LauncherPrefs) -> SettingItem.HiddenBy? = {
        dependsOn(R.string.icon_glass, IconGlass.fromName(SearchBarPrefs.drawerBar(it).glass) != IconGlass.OFF)
    }

    // A stored color's name: Default, a curated color by name, any other by
    // hex, with its opacity when it isn't solid ("Red, 50%", "#3F51B5").
    fun colorLabel(context: Context, stored: String, default: Int): String {
        if (stored.isEmpty()) return context.getString(R.string.color_default)
        val color = com.hypernova.launcher.ui.LabelStyler.parseColor(stored, default)
        val rgb = color or OPAQUE
        val named = CURATED_COLORS.firstOrNull { it.second.isNotEmpty() && it.second.toColorInt() == rgb }
        val name = named?.let { context.getString(it.first) }
            ?: String.format(java.util.Locale.ROOT, "#%06X", rgb and RGB)
        val opacity = ColorSheet.percent(color)
        return if (color == rgb) name else context.getString(R.string.color_with_opacity, name, opacity)
    }

    private const val OPAQUE = 0xFF000000.toInt()
    private const val RGB = 0xFFFFFF

    // Its dot; none for Default.
    private fun swatchOf(hex: String): Int? =
        hex.takeIf { it.isNotEmpty() }?.let { runCatching { it.toColorInt() }.getOrNull() }

    val CURATED_COLORS = listOf(
        R.string.color_default to "",
        R.string.color_white to "#FFFFFFFF",
        R.string.color_black to "#FF000000",
        R.string.color_red to "#FFE53935",
        R.string.color_orange to "#FFFB8C00",
        R.string.color_yellow to "#FFFDD835",
        R.string.color_green to "#FF43A047",
        R.string.color_cyan to "#FF00ACC1",
        R.string.color_blue to "#FF1E88E5",
        R.string.color_purple to "#FF8E24AA"
    )

    fun sections(
        context: Context,
        viewModel: LauncherViewModel,
        actions: Actions
    ): List<SettingsSection> {
        val rows = Rows(context, viewModel, actions)
        val motionRows = MotionChoiceSheet.Rows(context, viewModel, actions.pickChoice)
        // The drawer field's Top/Bottom/None, on its own page and on the
        // App drawer page.
        val drawerBarLabel = { placement: DrawerBarPlacement ->
            when (placement) {
                DrawerBarPlacement.TOP -> R.string.tab_bar_top
                DrawerBarPlacement.BOTTOM -> R.string.tab_bar_bottom
                DrawerBarPlacement.HIDDEN -> R.string.search_bar_none
            }
        }
        val drawerBarPlacement = { title: Int ->
            rows.choice(
                title, DrawerBarPlacement.entries,
                { DrawerBarPlacement.fromConfig(SearchBarPrefs.drawerBar(it)) },
                drawerBarLabel
            ) { placement ->
                rows.editDrawerBar {
                    it.copy(placement = placement.name, enabled = placement != DrawerBarPlacement.HIDDEN)
                }
            }
        }
        // The desktop bar's placement, on its own page and on Home screen.
        // Widget puts a search widget in the bar's place: with none picked
        // yet, the pick follows on the home screen.
        val desktopBarPlacement = { title: Int ->
            rows.choice(
                title,
                SearchBarPlacement.entries,
                { SearchBarPlacement.fromName(SearchBarPrefs.desktopBar(it).placement) }, { EnumLabels.of(it) }
            ) { placement ->
                rows.editDesktopBar { it.copy(placement = placement.name) }
                if (SearchBarPrefs.widgetPickNeeded(placement, viewModel.state.value.prefs)) {
                    actions.pickSearchBarWidget()
                }
            }
        }
        // A bar's own page, opened from the Home screen or App drawer page.
        // Its summary is the bar's placement, set on that page (#242).
        val barPageLink = { page: Int, placement: (LauncherPrefs) -> Int ->
            SettingItem.Row(
                page,
                subtitle = { context.getString(placement(it)) },
                onClick = { actions.openSection(page) }
            )
        }
        val fitHint = IconFitHint(context)
        // Rotate wallpaper's rows wait on its switch, which is kept beside
        // the settings rather than in them (#126).
        val rotationOff: (LauncherPrefs) -> SettingItem.HiddenBy? = {
            needsOn(R.string.wallpaper_rotation, !actions.wallpaperRotation().enabled)
        }
        return listOf(
        SettingsSection(
            R.string.settings_section_home,
            listOfNotNull(
                SettingItem.Preview(PreviewKind.HOME),
                SettingItem.Header(R.string.group_layout),
                // Grid, the pages, or List (#134): the favourite apps by
                // name where the pages stand, the pages kept as they are.
                // Kept in the style settings, as LauncherPrefs has no room
                // left (ListHome).
                rows.choice(
                    R.string.home_style, com.hypernova.launcher.ui.HomeStyle.entries,
                    { com.hypernova.launcher.ui.ListHome.style(it) }, { EnumLabels.of(it) }
                ) {
                    viewModel.set(
                        Pref.styleConfig,
                        com.hypernova.launcher.ui.ListHome.styleInto(viewModel.state.value.prefs.styleConfig, it)
                    )
                }.describedBy(R.string.home_style_summary).searchableBy(R.string.home_style_keywords),
                SettingItem.Toggle(
                    R.string.list_home_icons,
                    get = { com.hypernova.launcher.ui.ListHome.icons(it) },
                    set = {
                        viewModel.set(
                            Pref.styleConfig,
                            com.hypernova.launcher.ui.ListHome.iconsInto(viewModel.state.value.prefs.styleConfig, it)
                        )
                    },
                    subtitle = R.string.list_home_icons_summary
                ).hiddenWhen {
                    dependsOn(
                        R.string.home_style,
                        com.hypernova.launcher.ui.ListHome.style(it) != com.hypernova.launcher.ui.HomeStyle.LIST
                    )
                },
                // The Home screen's Layout group opens with the desktop's
                // icon size and its Label card. The dock, drawer and folders
                // follow both unless they are given their own.
                SettingItem.Slider(
                    R.string.icon_size,
                    min = 70, max = 200,
                    step = 5,
                    get = { (it.iconScale * 100f).roundToInt() },
                    set = { viewModel.set(Pref.iconScale, it / 100f) },
                    display = { context.getString(R.string.opacity_percent, it) },
                    preview = { p, v -> p.copy(iconScale = v / 100f) },
                    note = { fitHint.desktop(it) }
                ),
                SettingItem.LabelGroup(
                    R.string.label_group,
                    shown = { it.showLabels },
                    setShown = { viewModel.set(Pref.showLabels, it) },
                    sizeMin = 9, sizeMax = 18,
                    size = { it.labelSize },
                    setSize = { viewModel.set(Pref.labelSize, it) },
                    sizeDisplay = { context.getString(R.string.label_size_value, it) },
                    font = { rows.fontLabel(it.labelFont, it) },
                    pickFont = {
                        rows.fontPick(viewModel.state.value.prefs.labelFont, target = null) {
                            viewModel.set(Pref.labelFont, it)
                        }
                    },
                    shadow = { it.labelShadow },
                    setShadow = { viewModel.set(Pref.labelShadow, it) },
                    singleLine = { it.labelSingleLine },
                    setSingleLine = { viewModel.set(Pref.labelSingleLine, it) },
                    previewSize = { p, v -> p.copy(labelSize = v) },
                    searchTitles = listOf(
                        R.string.show_labels, R.string.label_size, R.string.label_font,
                        R.string.label_shadow, R.string.label_single_line
                    )
                ),
                SettingItem.Row(
                    R.string.desktop_grid,
                    subtitle = { context.getString(R.string.grid_value, it.gridRows, it.gridCols) },
                    onClick = actions.pickDesktopGrid
                ),
                barPageLink(R.string.desktop_search_bar) {
                    EnumLabels.of(SearchBarPlacement.fromName(SearchBarPrefs.desktopBar(it).placement))
                },
                // At a glance (#128): a band at the top, where a top widget
                // would sit. Kept in the style settings, as LauncherPrefs has
                // no room left (GlanceHeader).
                SettingItem.Toggle(
                    R.string.glance_header,
                    get = { com.hypernova.launcher.ui.GlanceHeader.enabled(it) },
                    set = {
                        viewModel.set(
                            Pref.styleConfig,
                            com.hypernova.launcher.ui.GlanceHeader.into(viewModel.state.value.prefs.styleConfig, it)
                        )
                    },
                    subtitle = R.string.glance_header_summary
                ).searchableBy(R.string.glance_header_keywords),
                SettingItem.Slider(
                    R.string.glance_event_hours,
                    min = com.hypernova.launcher.ui.GlanceHeader.HOURS_MIN,
                    max = com.hypernova.launcher.ui.GlanceHeader.HOURS_MAX,
                    get = { com.hypernova.launcher.ui.GlanceHeader.hours(it) },
                    set = {
                        viewModel.set(
                            Pref.styleConfig,
                            com.hypernova.launcher.ui.GlanceHeader.hoursInto(
                                viewModel.state.value.prefs.styleConfig, it
                            )
                        )
                    },
                    display = { context.resources.getQuantityString(R.plurals.glance_event_hours_value, it, it) }
                ).hiddenWhen {
                    needsOn(R.string.glance_header, !com.hypernova.launcher.ui.GlanceHeader.enabled(it))
                }.nested(),
                rows.choice(
                    R.string.wallpaper_scroll, com.hypernova.launcher.ui.WallpaperScrollMode.entries,
                    { com.hypernova.launcher.ui.WallpaperScrollMode.stored(it) }, { EnumLabels.of(it) }
                ) { viewModel.set(Pref.wallpaperScrollMode, it.name) },
                // Left out, not hidden, where the phone blocks the zoom call:
                // that never changes, so search shouldn't find it either.
                SettingItem.Toggle(
                    R.string.wallpaper_zoom,
                    get = { it.wallpaperZoom },
                    set = { viewModel.set(Pref.wallpaperZoom, it) }
                ).takeIf { com.hypernova.launcher.ui.WallpaperZoom.supported },
                // Rotate wallpaper (#126): kept beside the settings
                // (WallpaperRotation), with its folder, how often, the order,
                // where the pictures go and the next one now under it.
                SettingItem.Toggle(
                    R.string.wallpaper_rotation,
                    get = { actions.wallpaperRotation().enabled },
                    set = actions.setWallpaperRotation,
                    subtitle = R.string.wallpaper_rotation_summary
                ).keptOutside(com.hypernova.launcher.data.WallpaperRotation().enabled),
                SettingItem.Row(
                    R.string.wallpaper_rotation_folder,
                    subtitle = { _ -> rotationFolderText(context, actions.wallpaperRotation()) },
                    onClick = actions.pickWallpaperFolder
                ).hiddenWhen(rotationOff).nested(),
                rows.choice(
                    R.string.wallpaper_rotation_frequency,
                    com.hypernova.launcher.data.RotationFrequency.entries,
                    current = { actions.wallpaperRotation().frequency },
                    label = ::rotationFrequencyLabel
                ) { actions.setRotationFrequency(it) }
                    // Kept outside the settings: a long press (#91) compares
                    // with, and puts back, a fresh WallpaperRotation's.
                    .holding(
                        { actions.wallpaperRotation().frequency },
                        { actions.setRotationFrequency(it) },
                        default = { com.hypernova.launcher.data.WallpaperRotation().frequency }
                    )
                    .hiddenWhen(rotationOff).nested(),
                rows.choice(
                    R.string.wallpaper_rotation_order,
                    com.hypernova.launcher.data.RotationOrder.entries,
                    current = { actions.wallpaperRotation().order },
                    label = ::rotationOrderLabel
                ) { actions.setRotationOrder(it) }
                    .holding(
                        { actions.wallpaperRotation().order },
                        { actions.setRotationOrder(it) },
                        default = { com.hypernova.launcher.data.WallpaperRotation().order }
                    )
                    .hiddenWhen(rotationOff).nested(),
                rows.choice(
                    R.string.wallpaper_rotation_target,
                    com.hypernova.launcher.data.RotationTarget.entries,
                    current = { actions.wallpaperRotation().target },
                    label = ::rotationTargetLabel
                ) { actions.setRotationTarget(it) }
                    .holding(
                        { actions.wallpaperRotation().target },
                        { actions.setRotationTarget(it) },
                        default = { com.hypernova.launcher.data.WallpaperRotation().target }
                    )
                    .hiddenWhen(rotationOff).nested(),
                SettingItem.Row(
                    R.string.wallpaper_rotation_next,
                    subtitle = { rotationStatus(context, actions.wallpaperRotation()) },
                    onClick = actions.nextWallpaperNow,
                    look = SettingItem.RowLook(status = true)
                ).hiddenWhen(rotationOff).nested(),
                // Two switches; the dock's follows the status bar's until
                // either is used, as the one switch did (DockShadow).
                SettingItem.Toggle(
                    R.string.show_scrims,
                    get = { it.showScrims },
                    set = { viewModel.setAll(DockShadow.statusBarWrites(it, viewModel.state.value.prefs)) },
                    subtitle = R.string.show_scrims_summary
                ),
                SettingItem.Toggle(
                    R.string.dock_shadow,
                    get = { DockShadow.shown(it) },
                    set = { viewModel.setAll(listOf(DockShadow.write(it))) },
                    subtitle = R.string.dock_shadow_summary
                ),
                SettingItem.Toggle(
                    R.string.auto_add_apps,
                    get = { it.autoAddApps },
                    set = { viewModel.set(Pref.autoAddApps, it) }
                ),
                // Where new installs land, and whose: under the switch, which
                // they wait on.
                rows.choice(
                    R.string.auto_add_place, com.hypernova.launcher.data.AutoAddPlace.entries,
                    { it.autoAddPlace }, { EnumLabels.of(it) }
                ) { viewModel.set(Pref.autoAddPlace, it) }
                    .hiddenWhen { needsOn(R.string.auto_add_apps, !it.autoAddApps) }.nested(),
                // Pages count from 1 here, from 0 in the store.
                SettingItem.Slider(
                    R.string.auto_add_page,
                    min = 1, max = com.hypernova.launcher.data.LauncherRepository.MAX_PAGES,
                    get = { it.autoAddPage + 1 },
                    set = { viewModel.set(Pref.autoAddPage, it - 1) },
                    display = { it.toString() },
                    note = { context.getString(R.string.auto_add_page_note) }
                ).hiddenWhen {
                    needsOn(R.string.auto_add_apps, !it.autoAddApps) ?: dependsOn(
                        R.string.auto_add_place,
                        it.autoAddPlace != com.hypernova.launcher.data.AutoAddPlace.PAGE
                    )
                }.nested(),
                SettingItem.Toggle(
                    R.string.auto_add_work_apps,
                    get = { it.autoAddWorkApps },
                    set = { viewModel.set(Pref.autoAddWorkApps, it) },
                    visibleIf = { viewModel.hasWorkApps() },
                    subtitle = R.string.auto_add_work_apps_summary
                ).hiddenWhen { needsOn(R.string.auto_add_apps, !it.autoAddApps) }.nested(),
                SettingItem.Header(R.string.group_animations),
                // The switch first, with what it turns off right under it:
                // none of the rows under it does anything while animations
                // are off.
                SettingItem.Toggle(
                    R.string.disable_animations,
                    get = { it.disableAnimations },
                    set = { viewModel.set(Pref.disableAnimations, it) }
                ).blockedWhen(lowSpecHolds),
                // Kept in the style settings, as LauncherPrefs has no room
                // left (#114, Animations.followsSystem).
                SettingItem.Toggle(
                    R.string.follow_system_animations,
                    get = { com.hypernova.launcher.ui.Animations.followsSystem(it) },
                    set = {
                        viewModel.set(
                            Pref.styleConfig,
                            com.hypernova.launcher.ui.Animations.followSystemInto(
                                viewModel.state.value.prefs.styleConfig, it
                            )
                        )
                    },
                    subtitle = R.string.follow_system_animations_summary
                ).waitsOn(R.string.disable_animations, noAnimations).blockedWhen(lowSpecHolds)
                    .searchableBy(R.string.follow_system_animations_keywords),
                rows.choice(
                    R.string.animation_speed, com.hypernova.launcher.ui.AnimationSpeed.entries,
                    { it.animationSpeed }, { EnumLabels.of(it) }
                ) { viewModel.set(Pref.animationSpeed, it) }.waitsOn(R.string.disable_animations, noAnimations)
                    .blockedWhen(lowSpecHolds),
                motionRows.choice(
                    R.string.scroll_effect, ChoicePreview.PageEffect,
                    { it.scrollEffect }, { EnumLabels.of(it) }
                ) { viewModel.setScrollEffect(it) }.waitsOn(R.string.disable_animations, noAnimations)
                    .blockedWhen(lowSpecHolds),
                motionRows.choice(
                    R.string.launch_animation, ChoicePreview.Launch,
                    { it.launchAnimation }, { EnumLabels.of(it) }
                ) { viewModel.set(Pref.launchAnimation, it) }.waitsOn(R.string.disable_animations, noAnimations)
                    .blockedWhen(lowSpecHolds),
                rows.choice(
                    R.string.press_effect, com.hypernova.launcher.ui.PressEffect.entries,
                    // As chosen: E-ink mode's none is drawn, not stored.
                    { com.hypernova.launcher.ui.LauncherModes.extras(it).pressEffect },
                    {
                        when (it) {
                            com.hypernova.launcher.ui.PressEffect.RIPPLE -> R.string.press_effect_ripple
                            com.hypernova.launcher.ui.PressEffect.SHRINK -> R.string.press_effect_shrink
                            com.hypernova.launcher.ui.PressEffect.NONE -> R.string.press_effect_none
                        }
                    }
                ) { effect -> editExtras(viewModel) { it.copy(pressEffect = effect) } }
                    .searchableBy(R.string.press_effect_keywords),
                SettingItem.Header(R.string.group_system),
                // Notification bar / system chrome group (Part E).
                SettingItem.Toggle(
                    R.string.hide_status_bar,
                    get = { it.hideStatusBar },
                    set = { viewModel.set(Pref.hideStatusBar, it) }
                ),
                rows.choice(
                    R.string.status_bar_icons, StatusBarIcons.entries,
                    { it.darkStatusIcons }, { EnumLabels.of(it) }
                ) { viewModel.set(Pref.darkStatusIcons, it) }.hiddenWhen {
                    needsOff(R.string.hide_status_bar, it.hideStatusBar)
                },
                SettingItem.Toggle(
                    R.string.bars_follow_drawer,
                    subtitle = R.string.bars_follow_drawer_summary,
                    get = { com.hypernova.launcher.ui.LauncherModes.extras(it).barsFollowDrawer },
                    set = { on -> editExtras(viewModel) { it.copy(barsFollowDrawer = on) } }
                ),
                rows.choice(
                    R.string.nav_bar_buttons, NavBarButtons.entries,
                    { it.navBarButtons }, { EnumLabels.of(it) }
                ) { viewModel.set(Pref.navBarButtons, it) },
                SettingItem.Toggle(
                    R.string.transparent_status,
                    get = { it.transparentStatus },
                    set = { viewModel.set(Pref.transparentStatus, it) }
                ),
                SettingItem.Toggle(
                    R.string.transparent_nav,
                    get = { it.transparentNav },
                    set = { viewModel.set(Pref.transparentNav, it) }
                ),
                rows.choice(
                    R.string.home_orientation, com.hypernova.launcher.ui.HomeOrientation.entries,
                    { com.hypernova.launcher.ui.HomeOrientation.fromPrefs(it) },
                    // Default is portrait on a phone and rotates on a tablet.
                    { EnumLabels.of(it, com.hypernova.launcher.data.DeviceProfile.isWide(context)) }
                ) { viewModel.set(Pref.homeOrientation, it.name) }.blockedWhen {
                    // Android 16 turns a large screen with the system's
                    // rotation and ignores what an app asks for.
                    R.string.orientation_system_owned.takeIf { _ ->
                        android.os.Build.VERSION.SDK_INT >= ANDROID_16 &&
                            com.hypernova.launcher.data.DeviceProfile.isWide(context)
                    }
                }.searchableBy(R.string.home_orientation_keywords),
                // Only Auto-rotate leaves the turn to the sensor; the forced
                // axes already flip both ways.
                SettingItem.Toggle(
                    R.string.home_upside_down,
                    get = { it.homeUpsideDown },
                    set = { viewModel.set(Pref.homeUpsideDown, it) },
                    subtitle = R.string.home_upside_down_summary
                ).hiddenWhen {
                    dependsOn(
                        R.string.home_orientation,
                        com.hypernova.launcher.ui.HomeOrientation.fromPrefs(it) !=
                            com.hypernova.launcher.ui.HomeOrientation.AUTO_ROTATE
                    )
                }.blockedWhen {
                    R.string.orientation_system_owned.takeIf { _ ->
                        android.os.Build.VERSION.SDK_INT >= ANDROID_16 &&
                            com.hypernova.launcher.data.DeviceProfile.isWide(context)
                    }
                }.searchableBy(R.string.home_upside_down_keywords),
                SettingItem.Header(R.string.group_pages),
                rows.choice(
                    R.string.page_indicator, IndicatorStyle.entries,
                    { it.pageIndicatorStyle }, { EnumLabels.of(it) }
                ) { viewModel.set(Pref.pageIndicatorStyle, it) },
                // Default follows the labels' color.
                rows.color(
                    R.string.page_indicator_color, { it.pageIndicatorColor }
                ) { viewModel.set(Pref.pageIndicatorColor, it) }.hiddenWhen {
                    dependsOn(R.string.page_indicator, it.pageIndicatorStyle == IndicatorStyle.NONE)
                },
                SettingItem.Toggle(
                    R.string.page_indicator_auto_hide,
                    get = { it.pageIndicatorAutoHide },
                    set = { viewModel.set(Pref.pageIndicatorAutoHide, it) },
                    subtitle = R.string.page_indicator_auto_hide_summary
                ).hiddenWhen { dependsOn(R.string.page_indicator, it.pageIndicatorStyle == IndicatorStyle.NONE) },
                SettingItem.Toggle(
                    R.string.page_indicator_touch,
                    get = { it.pageIndicatorTouch },
                    set = { viewModel.set(Pref.pageIndicatorTouch, it) },
                    subtitle = R.string.page_indicator_touch_summary
                ).hiddenWhen {
                    dependsOn(R.string.page_indicator, it.pageIndicatorStyle == IndicatorStyle.NONE)
                }.searchableBy(R.string.page_indicator_touch_keywords),
                SettingItem.Toggle(
                    R.string.infinite_scroll,
                    get = { it.infiniteScroll },
                    set = { viewModel.set(Pref.infiniteScroll, it) },
                    subtitle = R.string.infinite_scroll_summary
                ),
                SettingItem.Toggle(
                    R.string.remove_empty_pages,
                    get = { it.removeEmptyPages },
                    set = { viewModel.set(Pref.removeEmptyPages, it) },
                    subtitle = R.string.remove_empty_pages_summary
                ),
                // Kept in the style settings, as LauncherPrefs has no room
                // left (#115, HomePreload).
                SettingItem.Toggle(
                    R.string.load_all_pages,
                    get = { com.hypernova.launcher.ui.HomePreload.enabled(it) },
                    set = {
                        viewModel.set(
                            Pref.styleConfig,
                            com.hypernova.launcher.ui.HomePreload.into(viewModel.state.value.prefs.styleConfig, it)
                        )
                    },
                    subtitle = R.string.load_all_pages_summary
                ).searchableBy(R.string.load_all_pages_keywords),
                // Named home layouts to switch between (#132), kept in a
                // file of their own: no setting.
                SettingItem.Row(
                    R.string.home_profiles,
                    subtitle = { _ ->
                        actions.homeProfileShowing()?.let { context.getString(R.string.home_profiles_active, it) }
                            ?: context.getString(R.string.home_profiles_summary)
                    },
                    onClick = actions.showHomeProfiles
                ).describedBy(R.string.home_profiles_summary).searchableBy(R.string.home_profiles_keywords),
                // A plain, locked home screen of picked apps (#133), kept in a
                // file of its own: no setting.
                SettingItem.Row(
                    R.string.guest_mode,
                    subtitle = { _ ->
                        val count = actions.guestModeApps()
                        if (count == 0) {
                            context.getString(R.string.guest_mode_summary)
                        } else {
                            context.resources.getQuantityString(R.plurals.guest_mode_apps_picked, count, count)
                        }
                    },
                    onClick = actions.showGuestMode
                ).describedBy(R.string.guest_mode_summary).searchableBy(R.string.guest_mode_keywords),
                SettingItem.Slider(
                    R.string.desktop_padding_h,
                    min = 0, max = 48,
                    get = { it.desktopPaddingH },
                    set = { viewModel.setDesktopPadding(it, viewModel.state.value.prefs.desktopPaddingV) },
                    display = { context.getString(R.string.padding_dp_value, it) }
                ),
                SettingItem.Slider(
                    R.string.desktop_padding_v,
                    min = 0, max = 48,
                    get = { it.desktopPaddingV },
                    set = { viewModel.setDesktopPadding(viewModel.state.value.prefs.desktopPaddingH, it) },
                    display = { context.getString(R.string.padding_dp_value, it) }
                ),
                // Moving and removing things on the home screen.
                SettingItem.Header(R.string.group_editing),
                SettingItem.Toggle(
                    R.string.drop_targets,
                    get = { it.dropTargets },
                    set = { viewModel.set(Pref.dropTargets, it) },
                    subtitle = R.string.drop_targets_summary
                ),
                // hiddenWhen, not visibleIf: search still finds it, and names
                // the setting it needs (B150).
                SettingItem.Toggle(
                    R.string.drop_targets_zoom,
                    get = { it.dropTargetsZoom },
                    set = { viewModel.set(Pref.dropTargetsZoom, it) },
                    subtitle = R.string.drop_targets_zoom_summary
                ).hiddenWhen { needsOn(R.string.drop_targets, !it.dropTargets) },
                SettingItem.Toggle(
                    R.string.drag_wiggle,
                    get = { it.dragWiggle },
                    set = { viewModel.set(Pref.dragWiggle, it) },
                    subtitle = R.string.drag_wiggle_summary
                ).waitsOn(R.string.disable_animations, noAnimations),
                SettingItem.Toggle(
                    R.string.drop_to_next_page,
                    get = { it.dropToNextPage },
                    set = { viewModel.set(Pref.dropToNextPage, it) },
                    subtitle = R.string.drop_to_next_page_summary
                ),
                SettingItem.Toggle(
                    R.string.undo_remove,
                    get = { it.undoRemove },
                    set = { viewModel.set(Pref.undoRemove, it) }
                ),
                SettingItem.Accordion(R.string.advanced),
                SettingItem.Toggle(
                    R.string.desktop_locked,
                    get = { it.desktopLocked },
                    set = { viewModel.set(Pref.desktopLocked, it) }
                ),
                SettingItem.Toggle(
                    R.string.widget_overlap,
                    get = { it.widgetOverlap },
                    set = { viewModel.set(Pref.widgetOverlap, it) },
                    subtitle = R.string.widget_overlap_summary
                ),
                SettingItem.Toggle(
                    R.string.overlap_when_placing,
                    get = { it.overlapWhenPlacing },
                    set = { viewModel.set(Pref.overlapWhenPlacing, it) },
                    subtitle = R.string.overlap_when_placing_summary
                ),
                SettingItem.Slider(
                    R.string.widget_padding,
                    min = 0, max = 24,
                    get = { it.widgetPadding },
                    set = { viewModel.set(Pref.widgetPadding, it) },
                    display = { context.getString(R.string.padding_dp_value, it) }
                ),
                SettingItem.Slider(
                    R.string.widget_corner_radius,
                    min = 0, max = 32,
                    step = 2,
                    get = { it.widgetCornerRadius },
                    set = { viewModel.set(Pref.widgetCornerRadius, it) },
                    display = { context.getString(R.string.padding_dp_value, it) }
                ),
                // Only Android 14 lets a host answer a widget's colour resources.
                rows.choice(
                    R.string.widget_colors, com.hypernova.launcher.data.WidgetColorMode.entries,
                    { it.widgetColorMode }, { EnumLabels.of(it) },
                    subtitle = {
                        context.getString(R.string.widget_colors_subtitle, context.getString(EnumLabels.of(it.widgetColorMode)))
                    },
                    visibleIf = { com.hypernova.launcher.widget.WidgetColors.supported() }
                ) { viewModel.set(Pref.widgetColorMode, it) },
                widgetPresetRow(context, viewModel, actions),
                widgetCustomColorRow(context, viewModel, actions)
            )
        ),
        SettingsSection(
            R.string.settings_section_dock,
            listOf(
                SettingItem.Preview(PreviewKind.DOCK, visibleIf = { it.dockEnabled }),
                SettingItem.Toggle(
                    R.string.dock_enabled,
                    get = { it.dockEnabled },
                    set = { viewModel.set(Pref.dockEnabled, it) }
                ),
                SettingItem.Slider(
                    R.string.dock_count,
                    min = Pref.DOCK_COUNT_MIN, max = com.hypernova.launcher.data.GridLimits.DOCK,
                    bigGridMax = com.hypernova.launcher.data.GridLimits.DOCK_BIG,
                    get = { it.dockCount },
                    set = { viewModel.set(Pref.dockCount, it) },
                    display = { it.toString() },
                    preview = { p, v -> p.copy(dockCount = v) }
                ).waitsOn(R.string.dock_enabled, dockOff),
                SettingItem.Slider(
                    R.string.dock_pages,
                    min = 1, max = Pref.DOCK_PAGES_MAX,
                    get = { it.dockPages },
                    set = { viewModel.set(Pref.dockPages, it) },
                    display = { it.toString() }
                ).waitsOn(R.string.dock_enabled, dockOff),
                SettingItem.Toggle(
                    R.string.dock_bg_style,
                    get = { it.dockBgStyle != DockBgStyle.NONE },
                    set = { viewModel.set(Pref.dockBgStyle, if (it) DockBgStyle.ROUNDED else DockBgStyle.NONE) }
                ).waitsOn(R.string.dock_enabled, dockOff),
                SettingItem.Slider(
                    R.string.dock_bg_opacity,
                    min = 0, max = 100,
                    step = 5,
                    get = { SurfaceOpacity.effective(it, SurfaceId.DOCK) },
                    set = { SurfaceOpacity.set(viewModel, SurfaceId.DOCK, it) },
                    display = { context.getString(R.string.opacity_percent, it) },
                    preview = { p, v -> SurfaceOpacity.preview(p, SurfaceId.DOCK, v) }
                ).hiddenWhen(dockBgHidden).waitsOn(R.string.dock_enabled, dockOff).nested(),
                SettingItem.Slider(
                    R.string.dock_bg_radius,
                    min = 0, max = 24,
                    get = { if (it.dockBgStyle == DockBgStyle.SQUARE) 0 else it.dockBgRadius },
                    // A square dock from before the switch becomes a rounded
                    // one at the radius picked.
                    set = {
                        viewModel.setAll(
                            listOf(
                                com.hypernova.launcher.data.PrefWrite(Pref.dockBgRadius, it),
                                com.hypernova.launcher.data.PrefWrite(Pref.dockBgStyle, DockBgStyle.ROUNDED)
                            )
                        )
                    },
                    display = { context.getString(R.string.padding_dp_value, it) },
                    preview = { p, v -> p.copy(dockBgRadius = v, dockBgStyle = DockBgStyle.ROUNDED) }
                ).hiddenWhen(dockBgHidden).waitsOn(R.string.dock_enabled, dockOff).nested(),
                SettingItem.Toggle(
                    R.string.dock_bg_behind_nav,
                    get = { it.dockBgBehindNav },
                    set = { viewModel.set(Pref.dockBgBehindNav, it) }
                ).hiddenWhen(dockBgHidden).waitsOn(R.string.dock_enabled, dockOff).nested(),
                SettingItem.Toggle(
                    R.string.dock_bg_padding,
                    get = { it.dockBgPadding },
                    set = { viewModel.set(Pref.dockBgPadding, it) },
                    // Behind-nav already forces the slab full-bleed, so the
                    // inset choice only means something without it.
                ).hiddenWhen { dockBgHidden(it) ?: needsOff(R.string.dock_bg_behind_nav, it.dockBgBehindNav) }
                    .waitsOn(R.string.dock_enabled, dockOff).nested(),
                // Size before labels, as the other pages have them (#269).
                SettingItem.Toggle(
                    R.string.dock_match_desktop,
                    get = { it.dockMatchDesktop },
                    set = { viewModel.set(Pref.dockMatchDesktop, it) }
                ).waitsOn(R.string.dock_enabled, dockOff),
                SettingItem.Slider(
                    R.string.dock_icon_scale,
                    min = 70, max = 200,
                    step = 5,
                    get = { (it.dockIconScale * 100f).roundToInt() },
                    set = { viewModel.set(Pref.dockIconScale, it / 100f) },
                    display = { context.getString(R.string.opacity_percent, it) },
                    preview = { p, v -> p.copy(dockIconScale = v / 100f) }
                ).hiddenWhen { needsOff(R.string.dock_match_desktop, it.dockMatchDesktop) }
                    .waitsOn(R.string.dock_enabled, dockOff).nested(),
                SettingItem.Toggle(
                    R.string.dock_labels,
                    get = { it.dockLabels },
                    set = { viewModel.set(Pref.dockLabels, it) },
                    // Not tied to the desktop's labels: the dock shows its
                    // own whatever those are, and hiding the switch with
                    // them left no way to turn the dock's off.
                ).waitsOn(R.string.dock_enabled, dockOff),
                *labelOverrideItems(context, viewModel, actions, LabelContext.DOCK) {
                    needsOn(R.string.dock_labels, !it.dockLabels)
                }.map { it.waitsOn(R.string.dock_enabled, dockOff) }.toTypedArray(),
                SettingItem.Slider(
                    R.string.dock_padding_h,
                    min = 0, max = 48,
                    step = 2,
                    get = { it.dockPaddingH },
                    set = { viewModel.set(Pref.dockPaddingH, it) },
                    display = { context.getString(R.string.padding_dp_value, it) }
                ).waitsOn(R.string.dock_enabled, dockOff),
                SettingItem.Slider(
                    R.string.dock_padding_v,
                    min = 0, max = 48,
                    step = 2,
                    get = { it.dockPaddingV },
                    set = { viewModel.set(Pref.dockPaddingV, it) },
                    display = { context.getString(R.string.padding_dp_value, it) }
                ).waitsOn(R.string.dock_enabled, dockOff),
                // Only a large screen (600dp and up) has the upright column:
                // a phone's portrait dock is a row. It comes before the
                // landscape switch because the nested rows below fold under
                // the switch just above them, and a phone never shows this
                // one: under it the edge and search rows could not be opened.
                SettingItem.Toggle(
                    R.string.dock_side_large_portrait,
                    get = { it.dockSideLargePortrait },
                    set = { viewModel.set(Pref.dockSideLargePortrait, it) },
                    visibleIf = { com.hypernova.launcher.data.DeviceProfile.isWide(context) },
                    subtitle = R.string.dock_side_large_portrait_summary
                ).waitsOn(R.string.dock_enabled, dockOff),
                SettingItem.Toggle(
                    R.string.dock_side_landscape,
                    get = { it.dockSideLandscape },
                    set = { viewModel.set(Pref.dockSideLandscape, it) },
                    subtitle = R.string.dock_side_landscape_summary
                ).waitsOn(R.string.dock_enabled, dockOff),
                rows.choice(
                    R.string.dock_side_edge, com.hypernova.launcher.ui.SideDockEdge.entries,
                    { it.dockSideEdge }, { EnumLabels.of(it) }
                ) { viewModel.set(Pref.dockSideEdge, it) }.hiddenWhen {
                    needsOn(R.string.dock_side_landscape, !it.dockSideLandscape && !it.dockSideLargePortrait)
                }.waitsOn(R.string.dock_enabled, dockOff).nested(),
                SettingItem.Toggle(
                    R.string.dock_side_search_pill,
                    get = { it.dockSideSearchPill },
                    set = { viewModel.set(Pref.dockSideSearchPill, it) },
                    subtitle = R.string.dock_side_search_pill_summary
                ).hiddenWhen {
                    needsOn(R.string.dock_side_landscape, !it.dockSideLandscape && !it.dockSideLargePortrait)
                }.waitsOn(R.string.dock_enabled, dockOff).nested(),
                SettingItem.Accordion(R.string.advanced),
                SettingItem.Toggle(
                    R.string.dock_infinite_scroll,
                    get = { it.dockInfiniteScroll },
                    set = { viewModel.set(Pref.dockInfiniteScroll, it) }
                ).hiddenWhen { dependsOn(R.string.dock_pages, it.dockPages <= 1) }
                    .waitsOn(R.string.dock_enabled, dockOff),
                SettingItem.Toggle(
                    R.string.dock_remember_position,
                    get = { it.dockRememberPosition },
                    set = { viewModel.set(Pref.dockRememberPosition, it) }
                ).hiddenWhen { dependsOn(R.string.dock_pages, it.dockPages <= 1) }
                    .waitsOn(R.string.dock_enabled, dockOff),
                SettingItem.Toggle(
                    R.string.dock_overlay,
                    get = { it.dockOverlay },
                    set = { viewModel.set(Pref.dockOverlay, it) },
                    subtitle = R.string.dock_overlay_summary
                ).waitsOn(R.string.dock_enabled, dockOff),
                SettingItem.Toggle(
                    R.string.dock_auto_close,
                    get = { it.dockAutoClose },
                    set = { viewModel.set(Pref.dockAutoClose, it) }
                ).hiddenWhen { needsOn(R.string.dock_overlay, !it.dockOverlay) }
                    .waitsOn(R.string.dock_enabled, dockOff).nested()
            )
        ),
        SettingsSection(
            R.string.settings_section_drawer,
            listOf(
                SettingItem.Preview(PreviewKind.DRAWER),
                rows.choice(
                    R.string.drawer_style, DrawerStyle.entries,
                    { it.drawerStyle }, { EnumLabels.of(it) }
                ) { viewModel.set(Pref.drawerStyle, it) },
                rows.choice(
                    R.string.drawer_sort, DrawerSort.entries,
                    { it.drawerSort }, { EnumLabels.of(it) }
                ) { viewModel.set(Pref.drawerSort, it) },
                SettingItem.Toggle(
                    R.string.drawer_sort_buttons,
                    get = { it.drawerSortButtons },
                    set = { viewModel.set(Pref.drawerSortButtons, it) },
                    subtitle = R.string.drawer_sort_buttons_summary
                ),
                motionRows.choice(
                    R.string.drawer_transition, ChoicePreview.Drawer,
                    { it.drawerTransition }, { EnumLabels.of(it) }
                ) { viewModel.set(Pref.drawerTransition, it) }.blockedWhen(animationsOff),
                SettingItem.Row(
                    R.string.drawer_grid,
                    subtitle = { prefs ->
                        val auto = context.getString(R.string.drawer_columns_auto)
                        context.getString(
                            R.string.drawer_grid_value,
                            prefs.drawerRows.takeIf { it > 0 }?.toString() ?: auto,
                            prefs.drawerColumns.takeIf { it > 0 }?.toString() ?: auto
                        )
                    },
                    onClick = actions.pickDrawerGrid
                ).hiddenWhen { dependsOn(R.string.drawer_style, it.drawerStyle == DrawerStyle.VERTICAL_LIST) },
                // Drawer grid's landscape twin (DrawerGridOrientation): Same
                // as portrait until set.
                SettingItem.Row(
                    R.string.drawer_grid_landscape,
                    subtitle = { prefs ->
                        if (DrawerGridOrientation.followsPortrait(prefs)) {
                            context.getString(R.string.drawer_grid_follow_portrait)
                        } else {
                            val auto = context.getString(R.string.drawer_columns_auto)
                            context.getString(
                                R.string.drawer_grid_value,
                                DrawerGridOrientation.rows(prefs, landscape = true).takeIf { it > 0 }?.toString() ?: auto,
                                DrawerGridOrientation.columns(prefs, landscape = true).takeIf { it > 0 }?.toString()
                                    ?: auto
                            )
                        }
                    },
                    onClick = actions.pickDrawerGridLandscape
                ).hiddenWhen { dependsOn(R.string.drawer_style, it.drawerStyle == DrawerStyle.VERTICAL_LIST) },
                SettingItem.Toggle(
                    R.string.drawer_auto_keyboard,
                    get = { it.drawerAutoKeyboard },
                    set = { viewModel.set(Pref.drawerAutoKeyboard, it) }
                ).blockedWhen {
                    R.string.needs_drawer_search_bar.takeUnless { _ ->
                        SearchBarConfig.decode(it.searchBarConfig).drawer.enabled
                    }
                },
                // How the drawer opens: a swipe up, a dock icon (the pick adds
                // it) or neither. Read off the swipe-up gesture and the dock,
                // so nothing of its own is stored (DrawerOpening).
                rows.choice(
                    R.string.drawer_open_trigger,
                    DrawerOpenMode.entries,
                    current = { DrawerOpening.modeOf(it.gestureBindings, viewModel.state.value.model.items) },
                    label = { EnumLabels.of(it) },
                    onPick = { mode ->
                        viewModel.setDrawerOpenMode(mode, context.getString(R.string.drawer_open_icon_label)) {
                            Toast.makeText(
                                context,
                                when (it) {
                                    DrawerOpenNote.DOCK_OFF -> R.string.drawer_open_dock_off
                                    DrawerOpenNote.DOCK_FULL -> R.string.drawer_open_dock_full
                                    DrawerOpenNote.ICON_KEPT -> R.string.drawer_open_icon_kept
                                },
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                ),
                // Open App Drawer options, live only while a swipe opens the
                // drawer (and, for the arrow, a dock to draw it on).
                SettingItem.Toggle(
                    R.string.drawer_swipe_indicator,
                    get = { it.drawerSwipeIndicator },
                    set = { viewModel.set(Pref.drawerSwipeIndicator, it) },
                    subtitle = R.string.drawer_swipe_indicator_summary
                ).blockedWhen {
                    when {
                        !GestureDefaults.swipeUpOpensDrawer(it.gestureBindings) -> R.string.needs_swipe_up_drawer
                        !it.dockEnabled -> R.string.needs_dock
                        else -> null
                    }
                },
                SettingItem.Toggle(
                    R.string.drawer_swipe_haptic,
                    get = { it.drawerSwipeHaptic },
                    set = { viewModel.set(Pref.drawerSwipeHaptic, it) },
                    subtitle = R.string.drawer_swipe_haptic_summary
                ).blockedWhen {
                    R.string.needs_swipe_up_drawer.takeUnless { _ ->
                        GestureDefaults.swipeUpOpensDrawer(it.gestureBindings)
                    }
                },
                SettingItem.Toggle(
                    R.string.drawer_frequent_row,
                    get = { it.drawerFrequentRow },
                    set = { viewModel.set(Pref.drawerFrequentRow, it) },
                    subtitle = R.string.drawer_frequent_row_summary
                ),
                SettingItem.Toggle(
                    R.string.drawer_frequent_shortcuts,
                    get = { it.drawerFrequentShortcuts },
                    set = { viewModel.set(Pref.drawerFrequentShortcuts, it) },
                    subtitle = R.string.drawer_frequent_shortcuts_summary
                ),
                // The shortcuts told Don't suggest (in the drawer's row or
                // the feed's): shown while there are any, and a tap lets
                // them all be suggested again.
                SettingItem.Row(
                    R.string.frequent_shortcuts_hidden,
                    subtitle = {
                        val count = it.frequentShortcutsHidden.size
                        context.resources.getQuantityString(R.plurals.frequent_shortcuts_hidden_count, count, count)
                    },
                    onClick = { viewModel.set(Pref.frequentShortcutsHidden, emptySet()) },
                    visibleIf = { it.frequentShortcutsHidden.isNotEmpty() },
                    look = SettingItem.RowLook(end = R.drawable.glyph_clear, clickLabel = R.string.data_clear)
                ),
                SettingItem.Toggle(
                    R.string.drawer_media_card,
                    get = { it.drawerMediaCard },
                    set = { viewModel.set(Pref.drawerMediaCard, it) },
                    subtitle = R.string.drawer_media_card_summary
                ),
                // Horizontal Scroll group: paged style only.
                SettingItem.Toggle(
                    R.string.drawer_infinite_scroll,
                    get = { it.drawerInfiniteScroll },
                    set = { viewModel.set(Pref.drawerInfiniteScroll, it) }
                ).hiddenWhen { dependsOn(R.string.drawer_style, it.drawerStyle != DrawerStyle.PAGED_GRID) },
                motionRows.choice(
                    R.string.drawer_page_effect, ChoicePreview.PageEffect,
                    { it.drawerPageEffect }, { EnumLabels.of(it) }
                ) { viewModel.set(Pref.drawerPageEffect, it) }.blockedWhen(animationsOff).hiddenWhen {
                    dependsOn(R.string.drawer_style, it.drawerStyle != DrawerStyle.PAGED_GRID)
                },
                SettingItem.Header(R.string.group_layout),
                SettingItem.Toggle(
                    R.string.dock_match_desktop,
                    get = { it.drawerMatchDesktop },
                    set = { viewModel.set(Pref.drawerMatchDesktop, it) }
                ),
                SettingItem.Slider(
                    R.string.drawer_icon_scale,
                    min = 70, max = 200,
                    step = 5,
                    get = { (it.drawerIconScale * 100f).roundToInt() },
                    set = { viewModel.set(Pref.drawerIconScale, it / 100f) },
                    display = { context.getString(R.string.opacity_percent, it) },
                    preview = { p, v -> p.copy(drawerIconScale = v / 100f) },
                    note = { fitHint.drawer(it) }
                ).hiddenWhen { needsOff(R.string.dock_match_desktop, it.drawerMatchDesktop) }.nested(),
                SettingItem.Slider(
                    R.string.drawer_padding_h,
                    min = 0, max = 48,
                    step = 2,
                    get = { it.drawerPaddingH },
                    set = { viewModel.set(Pref.drawerPaddingH, it) },
                    display = { context.getString(R.string.padding_dp_value, it) },
                    preview = { p, v -> p.copy(drawerPaddingH = v) }
                ),
                SettingItem.Slider(
                    R.string.drawer_padding_v,
                    min = 0, max = 48,
                    step = 2,
                    get = { it.drawerPaddingV },
                    set = { viewModel.set(Pref.drawerPaddingV, it) },
                    display = { context.getString(R.string.padding_dp_value, it) }
                ),
                SettingItem.Slider(
                    R.string.drawer_bg_opacity,
                    min = 0, max = 100,
                    step = 5,
                    get = { SurfaceOpacity.effective(it, SurfaceId.DRAWER) },
                    set = { SurfaceOpacity.set(viewModel, SurfaceId.DRAWER, it) },
                    display = { context.getString(R.string.opacity_percent, it) },
                    preview = { p, v -> SurfaceOpacity.preview(p, SurfaceId.DRAWER, v) }
                ),
                SettingItem.Toggle(
                    R.string.drawer_labels,
                    get = { it.drawerLabels },
                    set = { viewModel.set(Pref.drawerLabels, it) }
                ).hiddenWhen { dependsOn(R.string.drawer_style, it.drawerStyle == DrawerStyle.VERTICAL_LIST) },
                // The list style always shows labels, and hides the Labels
                // switch: its label rows stay reachable there (B107).
                *labelOverrideItems(context, viewModel, actions, LabelContext.DRAWER) {
                    needsOn(R.string.drawer_labels, !it.drawerLabels && it.drawerStyle != DrawerStyle.VERTICAL_LIST)
                }.toTypedArray(),
                evenRowsItem(viewModel, LabelContext.DRAWER) { needsOn(R.string.drawer_labels, !it.drawerLabels) },
                SettingItem.Slider(
                    R.string.drawer_reach,
                    min = 0, max = 50,
                    step = 5,
                    get = { com.hypernova.launcher.ui.LauncherModes.extras(it).drawerReach },
                    set = { reach -> editExtras(viewModel) { it.copy(drawerReach = reach) } },
                    display = { if (it == 0) context.getString(R.string.drawer_reach_off) else context.getString(R.string.opacity_percent, it) }
                ).hiddenWhen { dependsOn(R.string.drawer_style, it.drawerStyle == DrawerStyle.PAGED_GRID) }
                    .searchableBy(R.string.one_handed_keywords),
                SettingItem.Toggle(
                    R.string.drawer_fast_scroller,
                    get = { it.drawerFastScroller },
                    set = { viewModel.set(Pref.drawerFastScroller, it) }
                ).hiddenWhen { dependsOn(R.string.drawer_style, it.drawerStyle == DrawerStyle.PAGED_GRID) },
                rows.color(
                    R.string.drawer_scrubber_color, { it.drawerScrubberColor },
                    // As the scroller's own switch, none in the paged style.
                ) { viewModel.set(Pref.drawerScrubberColor, it) }.hiddenWhen {
                    dependsOn(R.string.drawer_style, it.drawerStyle == DrawerStyle.PAGED_GRID)
                        ?: needsOn(R.string.drawer_fast_scroller, !it.drawerFastScroller)
                }.nested(),
                SettingItem.Toggle(
                    R.string.scroller_left,
                    get = { com.hypernova.launcher.ui.LauncherModes.extras(it).scrollerLeft },
                    set = { on -> editExtras(viewModel) { it.copy(scrollerLeft = on) } }
                ).hiddenWhen {
                    dependsOn(R.string.drawer_style, it.drawerStyle == DrawerStyle.PAGED_GRID)
                        ?: needsOn(R.string.drawer_fast_scroller, !it.drawerFastScroller)
                }.nested().searchableBy(R.string.one_handed_keywords),
                SettingItem.Toggle(
                    R.string.drawer_pull_to_search,
                    get = { it.drawerPullToSearch },
                    set = { viewModel.set(Pref.drawerPullToSearch, it) }
                ),
                barPageLink(R.string.drawer_search_bar) {
                    drawerBarLabel(DrawerBarPlacement.fromConfig(SearchBarPrefs.drawerBar(it)))
                },
                SettingItem.Header(R.string.group_tabs),
                rows.choice(
                    R.string.drawer_tab_bar, DrawerTabBar.entries,
                    { it.drawerTabBar }, { EnumLabels.of(it) },
                    // Always listed, as the bar's place can be set before any
                    // tab exists; until one does, the row says where tabs
                    // come from.
                    subtitle = { prefs ->
                        val bar = prefs.drawerTabBar
                        when {
                            viewModel.drawerTabGroups().isEmpty() && !viewModel.hasWorkApps() -> context.getString(
                                R.string.drawer_tab_bar_no_tabs, context.getString(EnumLabels.of(bar))
                            )
                            bar == DrawerTabBar.NONE -> context.getString(R.string.drawer_tab_bar_hidden_note)
                            else -> context.getString(EnumLabels.of(bar))
                        }
                    }
                ) { viewModel.set(Pref.drawerTabBar, it) },
                rows.choice(
                    R.string.drawer_tab_style, DrawerTabStyle.entries,
                    { it.drawerTabStyle }, { EnumLabels.of(it) },
                    visibleIf = { viewModel.drawerTabGroups().isNotEmpty() || viewModel.hasWorkApps() }
                ) { viewModel.set(Pref.drawerTabStyle, it) }.hiddenWhen {
                    dependsOn(R.string.drawer_tab_bar, it.drawerTabBar == DrawerTabBar.NONE)
                },
                rows.choice(
                    R.string.drawer_tab_content, DrawerTabContent.entries,
                    { it.drawerTabContent }, { EnumLabels.of(it) },
                    visibleIf = { viewModel.drawerTabGroups().isNotEmpty() || viewModel.hasWorkApps() }
                ) { viewModel.set(Pref.drawerTabContent, it) }.hiddenWhen {
                    dependsOn(R.string.drawer_tab_bar, it.drawerTabBar == DrawerTabBar.NONE)
                },
                rows.choice(
                    R.string.drawer_tab_align, DrawerTabAlign.entries,
                    { it.drawerTabAlign }, { EnumLabels.of(it) },
                    visibleIf = { viewModel.drawerTabGroups().isNotEmpty() || viewModel.hasWorkApps() }
                ) { viewModel.set(Pref.drawerTabAlign, it) }.hiddenWhen {
                    dependsOn(R.string.drawer_tab_bar, it.drawerTabBar == DrawerTabBar.NONE)
                },
                SettingItem.Toggle(
                    R.string.drawer_work_tab,
                    get = { it.drawerWorkTab },
                    set = { viewModel.set(Pref.drawerWorkTab, it) },
                    // Only the work profile decides: a pref clause here showed the switch
                    // on phones without one, where turning it off hid it for good.
                    visibleIf = { viewModel.hasWorkApps() }
                ),
                SettingItem.Row(
                    R.string.drawer_default_tab,
                    // Stored by the tab's group id; shown by its name.
                    subtitle = { prefs ->
                        viewModel.drawerTabGroups().firstOrNull { it.id == prefs.drawerDefaultTab }?.name
                            ?: com.hypernova.launcher.ui.AllTab.name(context, prefs)
                    },
                    onClick = {
                        // FOLDER-type groups have no tab to default to.
                        val tabs = viewModel.drawerTabGroups()
                        val ids = listOf("") + tabs.map { it.id }
                        val names = tabs.associate { it.id to it.name }
                        rows.pick(
                            R.string.drawer_default_tab, ids,
                            ids.indexOf(viewModel.state.value.prefs.drawerDefaultTab).coerceAtLeast(0),
                            { names[it] ?: com.hypernova.launcher.ui.AllTab.name(context, viewModel.state.value.prefs) }
                        ) { viewModel.set(Pref.drawerDefaultTab, it) }
                    },
                    visibleIf = { viewModel.drawerTabGroups().isNotEmpty() }
                ).holding({ it.drawerDefaultTab }) { viewModel.set(Pref.drawerDefaultTab, it) },
                SettingItem.Toggle(
                    R.string.drawer_hide_all_tab,
                    get = { it.drawerHideAllTab },
                    set = { viewModel.set(Pref.drawerHideAllTab, it) },
                    visibleIf = { viewModel.drawerTabGroups().isNotEmpty() }
                ),
                // The All tab's name and place, and the bar's text size,
                // kept in the style settings' extras (AllTab).
                SettingItem.Row(
                    R.string.all_tab_name,
                    subtitle = { com.hypernova.launcher.ui.AllTab.name(context, it) },
                    onClick = {
                        com.hypernova.launcher.ui.AllTab.rename(context, viewModel.state.value.prefs) { name ->
                            editExtras(viewModel) { it.copy(allTabName = name) }
                        }
                    },
                    visibleIf = { viewModel.drawerTabGroups().isNotEmpty() }
                ).hiddenWhen { needsOff(R.string.drawer_hide_all_tab, it.drawerHideAllTab) }
                    .searchableBy(R.string.all_tab_keywords),
                rows.choice(
                    R.string.all_tab_place, listOf(false, true),
                    { com.hypernova.launcher.ui.AllTab.last(it) },
                    { if (it) R.string.all_tab_place_last else R.string.all_tab_place_first },
                    visibleIf = { viewModel.drawerTabGroups().isNotEmpty() }
                ) { last -> editExtras(viewModel) { it.copy(allTabLast = last) } }
                    .hiddenWhen { needsOff(R.string.drawer_hide_all_tab, it.drawerHideAllTab) },
                SettingItem.Slider(
                    R.string.tab_text_size,
                    min = com.hypernova.launcher.ui.AllTab.TEXT_SIZE_MIN,
                    max = com.hypernova.launcher.ui.AllTab.TEXT_SIZE_MAX,
                    get = {
                        com.hypernova.launcher.ui.AllTab.textSize(it)
                            .takeIf { size -> size > 0 } ?: com.hypernova.launcher.ui.AllTab.TEXT_SIZE_DEFAULT
                    },
                    set = { size ->
                        val stored = if (size == com.hypernova.launcher.ui.AllTab.TEXT_SIZE_DEFAULT) 0 else size
                        editExtras(viewModel) { it.copy(tabTextSize = stored) }
                    },
                    display = { context.getString(R.string.label_size_value, it) },
                    visibleIf = { viewModel.drawerTabGroups().isNotEmpty() || viewModel.workTabActive() }
                ),
                // All's recent apps, shortcuts and cards, which go with it,
                // on the default tab instead. hiddenWhen, not visibleIf, for
                // Hide the All tab: search still finds it and names that
                // switch (#133).
                SettingItem.Toggle(
                    R.string.drawer_top_rows_on_default_tab,
                    get = { it.drawerTopRowsOnDefaultTab },
                    set = { viewModel.set(Pref.drawerTopRowsOnDefaultTab, it) },
                    visibleIf = { viewModel.drawerTabGroups().isNotEmpty() },
                    subtitle = R.string.drawer_top_rows_on_default_tab_summary
                ).hiddenWhen { needsOn(R.string.drawer_hide_all_tab, !it.drawerHideAllTab) },
                SettingItem.Row(
                    R.string.hidden_apps,
                    subtitle = { _ ->
                        val count = viewModel.state.value.apps.count(viewModel::isAppHidden)
                        if (count == 0) {
                            context.getString(R.string.option_none)
                        } else {
                            context.resources.getQuantityString(R.plurals.custom_icon_apps, count, count)
                        }
                    },
                    onClick = actions.editHiddenApps
                ),
                // The list above, the All tab's Show hidden apps and search's
                // hidden apps ask for the phone's screen lock first (#117).
                SettingItem.Toggle(
                    R.string.hidden_apps_lock,
                    get = { actions.hiddenAppsLock() },
                    set = actions.setHiddenAppsLock,
                    subtitle = R.string.hidden_apps_lock_summary
                ).keptOutside(com.hypernova.launcher.data.HiddenAppsLock.DEFAULT_REQUIRE_UNLOCK),
                // The apps that first show a short pause when opened from
                // the launcher (#123), each app's own pick, and how long
                // the pause lasts, kept in the style settings (LaunchPause).
                SettingItem.Row(
                    R.string.pause_before_opening,
                    subtitle = { _ ->
                        val count = viewModel.state.value.apps.count { viewModel.pausesBeforeOpening(it) }
                        if (count == 0) {
                            context.getString(R.string.pause_before_opening_summary)
                        } else {
                            context.resources.getQuantityString(R.plurals.custom_icon_apps, count, count)
                        }
                    },
                    onClick = actions.editPausedApps
                ),
                SettingItem.Slider(
                    R.string.pause_length,
                    min = LaunchPause.MIN_SECONDS, max = LaunchPause.MAX_SECONDS,
                    get = { LaunchPause.seconds(it) },
                    set = {
                        viewModel.set(Pref.styleConfig, LaunchPause.into(viewModel.state.value.prefs.styleConfig, it))
                    },
                    display = { context.resources.getQuantityString(R.plurals.launch_pause_seconds, it, it) }
                ).nested(),
                // A page of its own (ui/settings/groups); the row counts
                // what it holds.
                SettingItem.Row(
                    R.string.drawer_groups,
                    subtitle = { GroupListBuilder(context, viewModel).summary() },
                    onClick = { actions.openSection(R.string.drawer_groups) }
                ),
                // Isolate tabs. Whether a group's apps also stay in
                // All is the group's own choice now (Keep apps in main app
                // tab); the old switch of that name only still decides it
                // for tabs made before, which never chose.
                SettingItem.Toggle(
                    R.string.drawer_isolate_tabs,
                    get = { it.drawerTabsNoSwipe },
                    set = { viewModel.set(Pref.drawerTabsNoSwipe, it) },
                    visibleIf = { viewModel.drawerTabGroups().isNotEmpty() || viewModel.hasWorkApps() },
                    subtitle = R.string.drawer_isolate_tabs_summary
                ),
                // Swiping past the last tab lands on the first (#234). Tab
                // swipes are off with Isolate tabs and in the paged style.
                SettingItem.Toggle(
                    R.string.drawer_tabs_loop,
                    get = { it.drawerTabsLoop },
                    set = { viewModel.set(Pref.drawerTabsLoop, it) },
                    visibleIf = { viewModel.drawerTabGroups().isNotEmpty() || viewModel.hasWorkApps() },
                    subtitle = R.string.drawer_tabs_loop_summary
                ).hiddenWhen {
                    needsOff(R.string.drawer_isolate_tabs, it.drawerTabsNoSwipe)
                        ?: dependsOn(R.string.drawer_style, it.drawerStyle == DrawerStyle.PAGED_GRID)
                },
                SettingItem.Toggle(
                    R.string.smart_folders,
                    get = { it.smartFolders },
                    set = { viewModel.setSmartFolders(it) },
                    subtitle = R.string.smart_folders_summary
                ),
                SettingItem.Toggle(
                    R.string.drawer_folders_first,
                    get = { it.drawerFoldersFirst },
                    set = { viewModel.set(Pref.drawerFoldersFirst, it) }
                ).hiddenWhen {
                    needsOn(R.string.smart_folders, !it.smartFolders && viewModel.drawerFolderGroups().isEmpty())
                },
                // Last, as on the other pages: an accordion's rows run to the
                // next header, and in the middle it held only these two.
                SettingItem.Accordion(R.string.advanced),
                SettingItem.Toggle(
                    R.string.drawer_remember_position,
                    get = { it.drawerRememberPosition },
                    set = { viewModel.set(Pref.drawerRememberPosition, it) }
                ),
                SettingItem.Toggle(
                    R.string.drawer_auto_close,
                    get = { it.drawerAutoClose },
                    set = { viewModel.set(Pref.drawerAutoClose, it) }
                )
            )
        ),
        SettingsSection(
            R.string.settings_section_search,
            listOf(
                SettingItem.Preview(PreviewKind.SEARCH),
                SettingItem.Header(R.string.group_providers),
                // Custom asks for its URL first, and stays as it was on Cancel.
                rows.choiceText(
                    R.string.search_web_provider, WebProvider.entries,
                    { it.searchWebProvider }, { it.displayName }
                ) {
                    if (it == WebProvider.CUSTOM) {
                        actions.editSearchUrl(true)
                    } else {
                        viewModel.set(Pref.searchWebProvider, it)
                    }
                }
                    // A long press's Undo (#91) puts Custom back as it was,
                    // its URL kept, with no dialog.
                    .holding({ it.searchWebProvider }) { viewModel.set(Pref.searchWebProvider, it) },
                SettingItem.Row(
                    R.string.search_web_custom_url,
                    subtitle = { it.searchWebCustomUrl },
                    onClick = { actions.editSearchUrl(false) }
                ).hiddenWhen { dependsOn(R.string.search_web_provider, it.searchWebProvider != WebProvider.CUSTOM) },
                SettingItem.Toggle(
                    R.string.search_contacts,
                    // Off while the permission is missing (revoked, or never
                    // given after a restore), so a tap asks for it (B18).
                    get = { it.searchContacts && granted(context, android.Manifest.permission.READ_CONTACTS) },
                    set = { enabled ->
                        viewModel.set(Pref.searchContacts, enabled)
                        if (enabled) actions.onSearchContactsEnabled()
                    }
                ),
                SettingItem.Toggle(
                    R.string.search_calendar,
                    get = { it.searchCalendar && granted(context, android.Manifest.permission.READ_CALENDAR) },
                    set = { enabled ->
                        viewModel.set(Pref.searchCalendar, enabled)
                        if (enabled) actions.onSearchCalendarEnabled()
                    },
                    subtitle = R.string.search_calendar_summary
                ),
                // How far ahead it looks, and which of the phone's calendars.
                // Hidden while the switch reads off, calendar access missing too.
                rows.choice(
                    R.string.search_calendar_range, com.hypernova.launcher.search.CalendarSearchRange.entries,
                    { it.searchCalendarRange }, { EnumLabels.of(it) }
                ) { viewModel.set(Pref.searchCalendarRange, it) }
                    .hiddenWhen { searchCalendarOff(context, it) }.nested(),
                SettingItem.Row(
                    R.string.search_calendar_calendars,
                    subtitle = {
                        val out = it.searchCalendarExcluded.size
                        if (out == 0) {
                            context.getString(R.string.search_calendar_calendars_all)
                        } else {
                            context.resources.getQuantityString(R.plurals.search_calendar_calendars_left_out, out, out)
                        }
                    },
                    onClick = actions.editSearchCalendars
                ).hiddenWhen { searchCalendarOff(context, it) }.nested(),
                SettingItem.Toggle(
                    R.string.search_shortcuts,
                    get = { it.searchShortcuts },
                    set = { viewModel.set(Pref.searchShortcuts, it) }
                ),
                SettingItem.Toggle(
                    R.string.search_folders,
                    get = { it.searchFolders },
                    set = { viewModel.set(Pref.searchFolders, it) }
                ),
                SettingItem.Toggle(
                    R.string.search_cards,
                    get = { it.searchCards },
                    set = { viewModel.set(Pref.searchCards, it) }
                ),
                SettingItem.Toggle(
                    R.string.search_calculator,
                    get = { it.searchCalculator },
                    set = { viewModel.set(Pref.searchCalculator, it) }
                ),
                SettingItem.Toggle(
                    R.string.search_addresses,
                    get = { it.searchAddresses },
                    set = { viewModel.set(Pref.searchAddresses, it) },
                    subtitle = R.string.search_addresses_summary
                ),
                SettingItem.Toggle(
                    R.string.search_hidden_apps,
                    get = { it.searchHiddenApps },
                    set = { viewModel.set(Pref.searchHiddenApps, it) },
                    subtitle = R.string.search_hidden_apps_summary
                ),
                SettingItem.Row(
                    R.string.search_chips,
                    subtitle = {
                        val chips = com.hypernova.launcher.search.SearchChip.decode(it.searchChips)
                        if (chips.isEmpty()) {
                            context.getString(R.string.option_none)
                        } else {
                            chips.joinToString(", ") { chip -> context.getString(EnumLabels.of(chip)) }
                        }
                    },
                    onClick = actions.editSearchChips
                ),
                // The results' groups in the user's order (#73).
                SettingItem.Row(
                    R.string.search_section_order,
                    subtitle = {
                        val order = com.hypernova.launcher.search.SearchSection.decode(it.searchSectionOrder)
                        if (order == com.hypernova.launcher.search.SearchSection.entries) {
                            context.getString(R.string.search_section_order_default)
                        } else {
                            order.joinToString(", ") { section -> context.getString(EnumLabels.of(section)) }
                        }
                    },
                    onClick = actions.editSearchSectionOrder
                ),
                // How the window looks and behaves, apart from what it finds.
                SettingItem.Header(R.string.group_search_window),
                rows.choice(
                    R.string.search_window_mode, SearchWindowMode.entries,
                    { it.searchWindowMode },
                    {
                        if (it == SearchWindowMode.WINDOW) {
                            R.string.search_window_window
                        } else {
                            R.string.search_window_immersive
                        }
                    }
                ) { viewModel.set(Pref.searchWindowMode, it) },
                SettingItem.Toggle(
                    R.string.search_apps_one_row,
                    get = { it.searchAppsOneRow },
                    set = { viewModel.set(Pref.searchAppsOneRow, it) },
                    subtitle = R.string.search_apps_one_row_summary
                ),
                SettingItem.Toggle(
                    R.string.search_window_hint_text,
                    get = { it.searchWindowHint },
                    set = { viewModel.set(Pref.searchWindowHint, it) }
                ),
                SettingItem.Toggle(
                    R.string.search_contact_cards,
                    get = { it.searchContactCards },
                    set = { viewModel.set(Pref.searchContactCards, it) }
                ).hiddenWhen { needsOn(R.string.search_contacts, !it.searchContacts) },
                SettingItem.Toggle(
                    R.string.search_private_keyboard,
                    get = { it.searchPrivateKeyboard },
                    set = { viewModel.set(Pref.searchPrivateKeyboard, it) },
                    subtitle = R.string.search_private_keyboard_summary
                ),
                // Recent searches in the empty window, kept and shown or not.
                SettingItem.Toggle(
                    R.string.search_history,
                    get = { it.searchHistory },
                    set = { viewModel.set(Pref.searchHistory, it) },
                    subtitle = R.string.search_history_summary
                )
            )
        ),
        // The Drawer groups page, opened from the App drawer page's row;
        // back returns there. It has no rows of its own: SettingsActivity
        // shows DrawerGroupsPane in the list's place.
        SettingsSection(R.string.drawer_groups, emptyList()),
        // The Desktop search bar's own page, opened from the Home screen
        // page (and the bar's long-press menu); back returns there.
        SettingsSection(
            R.string.desktop_search_bar,
            listOf(
                SettingItem.Preview(PreviewKind.SEARCH_BAR),
                desktopBarPlacement(R.string.search_bar_placement),
                SettingItem.Header(R.string.group_appearance),
                SettingItem.Slider(
                    R.string.style_corner_radius, min = 0, max = DesktopSearchBarConfig.MAX_RADIUS, step = 2,
                    get = { SearchBarPrefs.desktopBar(it).radius.coerceIn(0, DesktopSearchBarConfig.MAX_RADIUS) },
                    set = { v -> rows.editDesktopBar { it.copy(radius = v) } },
                    display = { context.getString(R.string.padding_dp_value, it) },
                    preview = { p, v -> SearchBarPrefs.withDesktopBar(p) { it.copy(radius = v) } }
                ).waitsOnDesktopBar(),
                SettingItem.Slider(
                    R.string.style_opacity, min = 0, max = 100, step = 5,
                    get = { (SearchBarPrefs.desktopBar(it).alpha.coerceIn(0f, 1f) * 100f).roundToInt() },
                    set = { v -> rows.editDesktopBar { it.copy(alpha = v / 100f) } },
                    display = { context.getString(R.string.opacity_percent, it) },
                    preview = { p, v -> SearchBarPrefs.withDesktopBar(p) { it.copy(alpha = v / 100f) } }
                ).waitsOnDesktopBar(),
                rows.choice(
                    R.string.icon_glass, IconGlass.entries,
                    { IconGlass.fromName(SearchBarPrefs.desktopBar(it).glass) },
                    { EnumLabels.of(it) }
                ) { glass -> rows.editDesktopBar { it.copy(glass = glass.name) } }.waitsOnDesktopBar(),
                *rows.customGlass { IconGlass.fromName(SearchBarPrefs.desktopBar(it).glass) == IconGlass.CUSTOM }
                    .map { it.waitsOnDesktopBar() }.toTypedArray(),
                // Glass takes the place of wireframe and shadow; they keep
                // their settings, out of sight, while it is on.
                SettingItem.Toggle(
                    R.string.search_bar_wireframe,
                    get = { SearchBarPrefs.desktopBar(it).wireframe },
                    set = { on -> rows.editDesktopBar { it.copy(wireframe = on) } },
                    subtitle = R.string.search_bar_wireframe_summary
                ).hiddenWhen(desktopGlassHidden).waitsOnDesktopBar(),
                SettingItem.Toggle(
                    R.string.search_bar_shadow,
                    get = { SearchBarPrefs.desktopBar(it).shadow },
                    set = { on -> rows.editDesktopBar { it.copy(shadow = on) } }
                ).hiddenWhen(desktopGlassHidden).waitsOnDesktopBar(),
                SettingItem.Toggle(
                    R.string.search_bar_hint_text,
                    get = { SearchBarPrefs.desktopBar(it).hint },
                    set = { on -> rows.editDesktopBar { it.copy(hint = on) } }
                ).waitsOnDesktopBar(),
                SettingItem.Header(R.string.search_bar_chips)
                // The same buttons as the drawer field's, in the same order.
            ) + SearchBarButtons.ROWS.map { rows.barChip(it).waitsOnDesktopBar() }
        ),
        // The drawer field's own page, opened from the App drawer page.
        SettingsSection(
            R.string.drawer_search_bar,
            listOf(
                SettingItem.Preview(PreviewKind.DRAWER_SEARCH_BAR),
                drawerBarPlacement(R.string.search_bar_placement),
                SettingItem.Toggle(
                    R.string.drawer_search_global,
                    get = { SearchBarPrefs.drawerBar(it).globalOnTap },
                    set = { on -> rows.editDrawerBar { it.copy(globalOnTap = on) } }
                ).waitsOnDrawerField(),
                SettingItem.Header(R.string.group_appearance),
                rows.choice(
                    R.string.icon_glass, IconGlass.entries,
                    { IconGlass.fromName(SearchBarPrefs.drawerBar(it).glass) },
                    { EnumLabels.of(it) }
                ) { glass -> rows.editDrawerBar { it.copy(glass = glass.name) } }.waitsOnDrawerField(),
                *rows.customGlass { IconGlass.fromName(SearchBarPrefs.drawerBar(it).glass) == IconGlass.CUSTOM }
                    .map { it.waitsOnDrawerField() }.toTypedArray(),
                // Glass takes the place of the filled box and the outline.
                SettingItem.Toggle(
                    R.string.drawer_bar_filled,
                    get = { SearchBarPrefs.drawerBar(it).filled },
                    set = { on -> rows.editDrawerBar { it.copy(filled = on) } }
                ).hiddenWhen(drawerGlassHidden).waitsOnDrawerField(),
                // An unset radius draws as the full pill, so it reads as one.
                SettingItem.Slider(
                    R.string.style_corner_radius, min = 0, max = DrawerSearchBarConfig.MAX_RADIUS, step = 2,
                    get = {
                        (SearchBarPrefs.drawerBar(it).radius ?: DrawerSearchBarConfig.MAX_RADIUS)
                            .coerceIn(0, DrawerSearchBarConfig.MAX_RADIUS)
                    },
                    set = { v -> rows.editDrawerBar { it.copy(radius = v) } },
                    display = { context.getString(R.string.padding_dp_value, it) },
                    preview = { p, v -> SearchBarPrefs.withDrawerBar(p) { it.copy(radius = v) } }
                ).waitsOnDrawerField(),
                SettingItem.Toggle(
                    R.string.drawer_bar_hint_text,
                    get = { SearchBarPrefs.drawerBar(it).hint },
                    set = { on -> rows.editDrawerBar { it.copy(hint = on) } }
                ).waitsOnDrawerField(),
                // The buttons inside the field, at its right end; gone with it.
                SettingItem.Header(R.string.search_bar_chips),
            ) + SearchBarButtons.ROWS.map { drawerButton(viewModel, it) }
        ),
        // Feed: the page and how it opens, the search bar, then every card
        // (the user's and the ready-made ones) with a switch each; a tap on
        // one of the user's opens its editor. Rebuilt by SettingsActivity
        // whenever the card list changes, since those rows are the cards.
        SettingsSection(
            R.string.settings_section_feed,
            buildList {
                add(
                    SettingItem.Toggle(
                        R.string.feed_enabled,
                        subtitle = R.string.feed_enabled_subtitle,
                        get = { it.feedEnabled },
                        set = { viewModel.set(Pref.feedEnabled, it) }
                    )
                )
                add(
                    SettingItem.Toggle(
                        R.string.feed_edge_swipe,
                        get = { it.feedEdgeSwipe },
                        set = { viewModel.set(Pref.feedEdgeSwipe, it) }
                    ).waitsOn(R.string.feed_enabled, feedOff)
                )
                // Over the desktop (Overlay, as it always was) or pushing it
                // aside like a page.
                add(
                    rows.choice(
                        R.string.feed_transition, com.hypernova.launcher.ui.FeedTransition.entries,
                        { it.feedTransition }, { EnumLabels.of(it) }
                    ) { viewModel.set(Pref.feedTransition, it) }.waitsOn(R.string.feed_enabled, feedOff)
                )
                // Light or dark for the feed alone; Follow is the launcher's.
                add(
                    rows.choice(
                        R.string.feed_theme, com.hypernova.launcher.ui.FeedTheme.entries,
                        { it.feedTheme }, { EnumLabels.of(it) }
                    ) { viewModel.set(Pref.feedTheme, it) }.waitsOn(R.string.feed_enabled, feedOff)
                )
                add(
                    SettingItem.Toggle(
                        R.string.feed_show_search,
                        get = { it.feedShowSearch },
                        set = { viewModel.set(Pref.feedShowSearch, it) }
                    ).waitsOn(R.string.feed_enabled, feedOff)
                )
                add(
                    SettingItem.Toggle(
                        R.string.feed_auto_keyboard,
                        get = { it.feedAutoKeyboard },
                        set = { viewModel.set(Pref.feedAutoKeyboard, it) },
                        subtitle = R.string.feed_auto_keyboard_summary
                    ).hiddenWhen { needsOn(R.string.feed_show_search, !it.feedShowSearch) }
                        .waitsOn(R.string.feed_enabled, feedOff)
                )
                // The bar's own colors: the Style tab's Feed search bar row.
                add(
                    SettingItem.StyleTarget(
                        R.string.feed_search_bar_colors, SurfaceId.FEED_SEARCH_BAR,
                        { actions.openStylePicker(SurfaceId.FEED_SEARCH_BAR) }
                    ).hiddenWhen { needsOn(R.string.feed_show_search, !it.feedShowSearch) }
                        .waitsOn(R.string.feed_enabled, feedOff)
                )
                // Its own radius and shadow, beside its colors: the home
                // bar's until moved, so the bar looks as it always did.
                add(
                    SettingItem.Slider(
                        R.string.style_corner_radius, min = 0, max = DesktopSearchBarConfig.MAX_RADIUS, step = 2,
                        get = { SearchBarPrefs.feedBar(it).radius.coerceIn(0, DesktopSearchBarConfig.MAX_RADIUS) },
                        set = { v -> rows.setFeedRadius(v) },
                        display = { context.getString(R.string.padding_dp_value, it) }
                    ).hiddenWhen { needsOn(R.string.feed_show_search, !it.feedShowSearch) }
                        .waitsOn(R.string.feed_enabled, feedOff)
                )
                // The feed's bar wears the home bar's glass, which takes the
                // place of a shadow, as on the home bar's page.
                add(
                    SettingItem.Toggle(
                        R.string.search_bar_shadow,
                        get = { SearchBarPrefs.feedBar(it).shadow },
                        set = { on -> rows.editFeedBar { it.copy(shadow = on) } }
                    ).hiddenWhen {
                        needsOn(R.string.feed_show_search, !it.feedShowSearch) ?: SettingItem.HiddenBy(
                            R.string.icon_glass, SettingItem.HiddenBy.Needs.OTHER, R.string.desktop_search_bar
                        ).takeIf { _ -> IconGlass.fromName(SearchBarPrefs.desktopBar(it).glass) != IconGlass.OFF }
                    }.waitsOn(R.string.feed_enabled, feedOff)
                )
                // The feed bar's own buttons; gone with the bar.
                add(SettingItem.Header(R.string.search_bar_chips))
                SearchBarButtons.ROWS.forEach { add(feedBarButton(viewModel, it)) }
                add(SettingItem.Header(R.string.settings_section_cards))
                // The most launched apps in a row above every card.
                add(
                    SettingItem.Toggle(
                        R.string.feed_show_frequent,
                        subtitle = R.string.feed_show_frequent_summary,
                        get = { it.feedShowFrequent },
                        set = { viewModel.set(Pref.feedShowFrequent, it) }
                    ).waitsOn(R.string.feed_enabled, feedOff)
                )
                // Suggested shortcuts: pills under that row, on 1 to 3 lines.
                add(
                    SettingItem.Toggle(
                        R.string.feed_show_shortcuts,
                        subtitle = R.string.feed_show_shortcuts_summary,
                        get = { it.feedShowShortcuts },
                        set = { viewModel.set(Pref.feedShowShortcuts, it) }
                    ).waitsOn(R.string.feed_enabled, feedOff)
                )
                add(
                    SettingItem.Slider(
                        R.string.feed_shortcut_rows,
                        min = 1, max = Pref.FEED_SHORTCUT_ROWS_MAX,
                        get = { it.feedShortcutRows },
                        set = { viewModel.set(Pref.feedShortcutRows, it) },
                        display = { context.resources.getQuantityString(R.plurals.feed_shortcut_rows_value, it, it) }
                    ).hiddenWhen { needsOn(R.string.feed_show_shortcuts, !it.feedShowShortcuts) }
                        .waitsOn(R.string.feed_enabled, feedOff)
                )
                viewModel.feedCards().forEach { card ->
                    add(
                        SettingItem.Toggle(
                            0,
                            get = { viewModel.feedCards().firstOrNull { it.id == card.id }?.enabled ?: false },
                            set = { on -> viewModel.upsertFeedCard(card.copy(enabled = on)) },
                            titleText = card.name.ifBlank { cardFallbackName(context, card) },
                            subtitleText = { cardSummary(context, card) },
                            onOpen = { actions.editCard(card) }
                        ).waitsOn(R.string.feed_enabled, feedOff)
                    )
                }
                add(
                    SettingItem.Toggle(
                        R.string.cards_media_title,
                        subtitle = R.string.feed_show_media,
                        get = { it.feedShowMedia },
                        set = { viewModel.set(Pref.feedShowMedia, it) }
                    ).waitsOn(R.string.feed_enabled, feedOff)
                )
                // Honest note when the media card can't work: notification
                // access gates getActiveSessions, same as badges.
                add(
                    rows.needsNotificationAccess(R.string.feed_media_needs_access_summary) {
                        it.feedEnabled && it.feedShowMedia
                    }
                )
                add(
                    SettingItem.Toggle(
                        R.string.feed_calendar_title,
                        subtitle = R.string.feed_show_calendar,
                        get = { it.feedShowCalendar },
                        set = { enabled ->
                            viewModel.set(Pref.feedShowCalendar, enabled)
                            if (enabled) actions.onFeedCalendarEnabled()
                        }
                    ).waitsOn(R.string.feed_enabled, feedOff)
                )
                // The calendar card's look-ahead, its most events and its
                // declined invitations (#87); a week, five and shown until
                // changed.
                add(
                    SettingItem.Slider(
                        R.string.feed_calendar_days,
                        min = 1, max = Pref.FEED_CALENDAR_DAYS_MAX,
                        get = { it.feedCalendarDays },
                        set = { viewModel.set(Pref.feedCalendarDays, it) },
                        display = { context.resources.getQuantityString(R.plurals.feed_calendar_days_value, it, it) }
                    ).hiddenWhen { needsOn(R.string.feed_calendar_title, !it.feedShowCalendar) }
                        .waitsOn(R.string.feed_enabled, feedOff).nested()
                )
                add(
                    SettingItem.Slider(
                        R.string.feed_calendar_events,
                        min = 1, max = Pref.FEED_CALENDAR_EVENTS_MAX,
                        get = { it.feedCalendarEvents },
                        set = { viewModel.set(Pref.feedCalendarEvents, it) },
                        display = { context.resources.getQuantityString(R.plurals.feed_calendar_events_value, it, it) }
                    ).hiddenWhen { needsOn(R.string.feed_calendar_title, !it.feedShowCalendar) }
                        .waitsOn(R.string.feed_enabled, feedOff).nested()
                )
                add(
                    SettingItem.Toggle(
                        R.string.feed_calendar_hide_declined,
                        subtitle = R.string.feed_calendar_hide_declined_summary,
                        get = { it.feedCalendarHideDeclined },
                        set = { viewModel.set(Pref.feedCalendarHideDeclined, it) }
                    ).hiddenWhen { needsOn(R.string.feed_calendar_title, !it.feedShowCalendar) }
                        .waitsOn(R.string.feed_enabled, feedOff).nested()
                )
                add(
                    SettingItem.Toggle(
                        R.string.feed_contacts_title,
                        subtitle = R.string.feed_show_contacts,
                        get = { it.feedShowContacts },
                        set = { enabled ->
                            viewModel.set(Pref.feedShowContacts, enabled)
                            if (enabled) actions.onFeedContactsEnabled()
                        }
                    ).waitsOn(R.string.feed_enabled, feedOff)
                )
                // How many starred contacts the card shows; eight until changed.
                add(
                    SettingItem.Slider(
                        R.string.feed_contacts_count,
                        min = 1, max = Pref.FEED_CONTACTS_MAX,
                        get = { it.feedContactsCount },
                        set = { viewModel.set(Pref.feedContactsCount, it) },
                        display = { context.resources.getQuantityString(R.plurals.feed_contacts_count_value, it, it) }
                    ).hiddenWhen { needsOn(R.string.feed_contacts_title, !it.feedShowContacts) }
                        .waitsOn(R.string.feed_enabled, feedOff).nested()
                )
                add(
                    SettingItem.Toggle(
                        R.string.feed_photos_title,
                        subtitle = R.string.feed_show_photos,
                        get = { it.feedShowPhotos },
                        set = { enabled ->
                            viewModel.set(Pref.feedShowPhotos, enabled)
                            if (enabled) actions.onFeedPicturesEnabled()
                        }
                    ).waitsOn(R.string.feed_enabled, feedOff)
                )
                // Which albums it shows: all but Screenshots until chosen.
                add(
                    SettingItem.Row(
                        R.string.feed_photos_albums,
                        subtitle = {
                            val albums = it.feedPhotosAlbums
                            when {
                                albums.isEmpty() -> context.getString(R.string.feed_photos_albums_all)
                                albums.size <= 3 -> albums.sortedWith(String.CASE_INSENSITIVE_ORDER).joinToString(", ")
                                else -> context.resources.getQuantityString(
                                    R.plurals.feed_photos_albums_count, albums.size, albums.size
                                )
                            }
                        },
                        onClick = actions.editFeedPhotoAlbums
                    ).hiddenWhen { needsOn(R.string.feed_photos_title, !it.feedShowPhotos) }
                        .waitsOn(R.string.feed_enabled, feedOff).nested()
                )
                add(
                    SettingItem.Toggle(
                        R.string.feed_screenshots_title,
                        subtitle = R.string.feed_show_screenshots,
                        get = { it.feedShowScreenshots },
                        set = { enabled ->
                            viewModel.set(Pref.feedShowScreenshots, enabled)
                            if (enabled) actions.onFeedPicturesEnabled()
                        }
                    ).waitsOn(R.string.feed_enabled, feedOff)
                )
                add(
                    SettingItem.Toggle(
                        R.string.feed_games_title,
                        subtitle = R.string.feed_show_games,
                        get = { it.feedShowGames },
                        set = { viewModel.set(Pref.feedShowGames, it) }
                    ).waitsOn(R.string.feed_enabled, feedOff)
                )
                add(
                    SettingItem.Toggle(
                        R.string.feed_shortcuts_title,
                        subtitle = R.string.feed_show_shortcuts_row,
                        get = { it.feedShowFrequentShortcuts },
                        set = { viewModel.set(Pref.feedShowFrequentShortcuts, it) }
                    ).waitsOn(R.string.feed_enabled, feedOff)
                )
                add(SettingItem.Row(R.string.cards_add, onClick = actions.addCard)
                    .waitsOn(R.string.feed_enabled, feedOff))
                // The cards' color and opacity: the Style tab's Cards row.
                add(
                    SettingItem.StyleTarget(
                        R.string.feed_card_colors, SurfaceId.CARDS, { actions.openStylePicker(SurfaceId.CARDS) }
                    ).waitsOn(R.string.feed_enabled, feedOff)
                )
                // The page behind the cards: the Style tab's Feed page row.
                add(
                    SettingItem.StyleTarget(
                        R.string.feed_page_colors, SurfaceId.FEED, { actions.openStylePicker(SurfaceId.FEED) }
                    ).waitsOn(R.string.feed_enabled, feedOff)
                )
            }
        ),
        SettingsSection(
            R.string.settings_section_folders,
            listOf(
                SettingItem.Preview(PreviewKind.FOLDER),
                SettingItem.Header(R.string.group_folder_icon),
                rows.choice(
                    R.string.folder_preview_style, FolderPreviewStyle.entries,
                    { it.folderPreviewStyle }, { EnumLabels.of(it) },
                    onPick = { viewModel.set(Pref.folderPreviewStyle, it) }
                ),
                SettingItem.Toggle(
                    R.string.folder_prioritize_first,
                    get = { it.folderPrioritizeFirst },
                    set = { viewModel.set(Pref.folderPrioritizeFirst, it) },
                    subtitle = R.string.folder_prioritize_first_summary
                ),
                SettingItem.Row(
                    R.string.folder_icon_appearance,
                    onClick = actions.editFolderIcon
                ),
                SettingItem.Toggle(
                    R.string.folder_badges,
                    get = { it.folderBadges },
                    set = { viewModel.set(Pref.folderBadges, it) }
                ).blockedWhen { R.string.needs_badges.takeUnless { _ -> it.badges } },
                // The open folder.
                SettingItem.Header(R.string.group_folder_window),
                SettingItem.Slider(
                    R.string.folder_columns,
                    min = 0, max = com.hypernova.launcher.data.GridLimits.FOLDER_COLUMNS,
                    bigGridMax = com.hypernova.launcher.data.GridLimits.FOLDER_COLUMNS_BIG,
                    get = { it.folderColumns },
                    set = { viewModel.set(Pref.folderColumns, it) },
                    display = { if (it == 0) context.getString(R.string.folder_columns_auto) else it.toString() }
                ),
                // The most rows shown before a folder scrolls (or pages); Auto is as many as fit.
                SettingItem.Slider(
                    R.string.folder_rows,
                    min = 0, max = com.hypernova.launcher.data.GridLimits.FOLDER_ROWS,
                    get = { it.folderRows },
                    set = { viewModel.set(Pref.folderRows, it) },
                    display = { if (it == 0) context.getString(R.string.folder_columns_auto) else it.toString() }
                ),
                SettingItem.Toggle(
                    R.string.dock_match_desktop,
                    get = { it.folderMatchDesktop },
                    set = { viewModel.set(Pref.folderMatchDesktop, it) }
                ),
                SettingItem.Slider(
                    R.string.folder_icon_scale,
                    min = 70, max = 200,
                    step = 5,
                    get = { (it.folderIconScale * 100f).roundToInt() },
                    set = { viewModel.set(Pref.folderIconScale, it / 100f) },
                    display = { context.getString(R.string.opacity_percent, it) },
                    preview = { p, v -> p.copy(folderIconScale = v / 100f) }
                ).hiddenWhen { needsOff(R.string.dock_match_desktop, it.folderMatchDesktop) }.nested(),
                SettingItem.Toggle(
                    R.string.folder_labels,
                    get = { it.folderLabels },
                    set = { viewModel.set(Pref.folderLabels, it) }
                ),
                *labelOverrideItems(context, viewModel, actions, LabelContext.FOLDER) {
                    needsOn(R.string.folder_labels, !it.folderLabels)
                }.toTypedArray(),
                evenRowsItem(viewModel, LabelContext.FOLDER) { needsOn(R.string.folder_labels, !it.folderLabels) },
                SettingItem.Toggle(
                    R.string.folder_close_on_launch,
                    get = { it.folderCloseOnLaunch },
                    set = { viewModel.set(Pref.folderCloseOnLaunch, it) }
                ),
                SettingItem.Toggle(
                    R.string.folder_show_name,
                    get = { it.folderShowName },
                    set = { viewModel.set(Pref.folderShowName, it) }
                ),
                // It sits in the name's row, which goes with the name.
                SettingItem.Toggle(
                    R.string.folder_show_count,
                    get = { it.folderShowCount },
                    set = { viewModel.setFolderShowCount(it) }
                ).hiddenWhen { needsOn(R.string.folder_show_name, !it.folderShowName) }.nested(),
                SettingItem.Slider(
                    R.string.folder_window_radius,
                    min = 0, max = 32,
                    step = 2,
                    get = {
                        com.hypernova.launcher.ui.theme.StyleConfig.decode(it.styleConfig)
                            .styleFor(com.hypernova.launcher.ui.theme.SurfaceId.FOLDER)
                            .cornerRadii?.firstOrNull()?.roundToInt() ?: 24
                    },
                    set = { v ->
                        val prefs = viewModel.state.value.prefs
                        val config = com.hypernova.launcher.ui.theme.StyleConfig.decode(prefs.styleConfig)
                        val style = config.styleFor(com.hypernova.launcher.ui.theme.SurfaceId.FOLDER)
                        viewModel.set(
                            Pref.styleConfig,
                            config.with(
                                com.hypernova.launcher.ui.theme.SurfaceId.FOLDER,
                                style.copy(cornerRadii = List(4) { v.toFloat() })
                            ).encode()
                        )
                    },
                    display = { context.getString(R.string.padding_dp_value, it) },
                    preview = { p, v ->
                        val config = com.hypernova.launcher.ui.theme.StyleConfig.decode(p.styleConfig)
                        val folder = com.hypernova.launcher.ui.theme.SurfaceId.FOLDER
                        p.copy(
                            styleConfig = config.with(
                                folder, config.styleFor(folder).copy(cornerRadii = List(4) { v.toFloat() })
                            ).encode()
                        )
                    }
                ),
                rows.choice(
                    R.string.folder_mode, FolderMode.entries,
                    { it.folderMode }, { EnumLabels.of(it) }
                ) { viewModel.set(Pref.folderMode, it) },
                SettingItem.Toggle(
                    R.string.folder_align_bottom,
                    get = { it.folderAlignBottom },
                    set = { viewModel.set(Pref.folderAlignBottom, it) },
                    subtitle = R.string.folder_align_bottom_summary
                ).hiddenWhen { dependsOn(R.string.folder_mode, it.folderMode != FolderMode.IMMERSIVE) },
                // How the folder animates in and out, in either open style
                // (#39), kept in the style settings (FolderOpenAnimation).
                rows.choice(
                    R.string.folder_open_animation, com.hypernova.launcher.ui.FolderOpenAnimation.entries,
                    { com.hypernova.launcher.ui.FolderOpenAnimation.of(it) }, { EnumLabels.of(it) }
                ) {
                    viewModel.set(
                        Pref.styleConfig,
                        com.hypernova.launcher.ui.FolderOpenAnimation.into(viewModel.state.value.prefs.styleConfig, it)
                    )
                }.blockedWhen(animationsOff),
                SettingItem.Toggle(
                    R.string.folder_shadow,
                    get = { it.folderShadow },
                    set = { viewModel.set(Pref.folderShadow, it) }
                ),
                rows.choice(
                    R.string.folder_scroll, FolderScroll.entries,
                    { it.folderScroll }, { EnumLabels.of(it) }
                ) { viewModel.set(Pref.folderScroll, it) }
            )
        ),
        SettingsSection(
            R.string.settings_section_icons,
            listOf(
                SettingItem.Preview(PreviewKind.ICON_ROW),
                // The desktop's icon size and label look are the Home screen
                // page's; this page holds what applies
                // to every icon wherever it is.
                SettingItem.Header(R.string.group_icons),
                rows.choice(
                    R.string.reshape_legacy, com.hypernova.launcher.data.ReshapeLegacy.entries,
                    { com.hypernova.launcher.data.ReshapeLegacy.fromPrefs(it) }, { EnumLabels.of(it) },
                    onPick = { viewModel.set(Pref.reshapeLegacy, it.name) }
                ),
                // Reshape legacy's own resizing stands in for it otherwise.
                SettingItem.Toggle(
                    R.string.normalize_icon_size,
                    get = { it.iconNormalization },
                    set = { viewModel.set(Pref.iconNormalization, it) },
                    subtitle = R.string.normalize_icon_size_summary
                ).hiddenWhen {
                    val reshape = com.hypernova.launcher.data.ReshapeLegacy.fromPrefs(it)
                    dependsOn(R.string.reshape_legacy, reshape != com.hypernova.launcher.data.ReshapeLegacy.OFF)
                },
                SettingItem.Toggle(
                    R.string.work_badge,
                    get = { it.workBadge },
                    set = { viewModel.set(Pref.workBadge, it) },
                    subtitle = R.string.work_badge_summary,
                    // Only a work profile decides, as for the work tab: a pref
                    // clause would hide the switch for good once it is off.
                    visibleIf = { viewModel.hasWorkApps() }
                ),
                SettingItem.Toggle(
                    R.string.icon_shadow,
                    get = { it.iconShadow },
                    set = { viewModel.set(Pref.iconShadow, it) }
                ),
                SettingItem.Toggle(
                    R.string.legacy_icons,
                    get = { it.legacyIcons },
                    set = { viewModel.set(Pref.legacyIcons, it) },
                    subtitle = R.string.legacy_icons_summary
                ),
                // Each app's icon read from its own package, without the
                // plate a phone's skin adds (#41). Kept in the style
                // settings, as LauncherPrefs has no room left
                // (OriginalAppIcons).
                SettingItem.Toggle(
                    R.string.original_icons,
                    get = { com.hypernova.launcher.data.OriginalAppIcons.enabled(it) },
                    set = {
                        viewModel.set(
                            Pref.styleConfig,
                            com.hypernova.launcher.data.OriginalAppIcons.into(viewModel.state.value.prefs.styleConfig, it)
                        )
                    },
                    subtitle = R.string.original_icons_summary
                ).searchableBy(R.string.original_icons_keywords),
                SettingItem.Toggle(
                    R.string.icon_swipe_indicator,
                    get = { it.iconSwipeIndicator },
                    set = { viewModel.set(Pref.iconSwipeIndicator, it) }
                ),
                SettingItem.Toggle(
                    R.string.themed_icons,
                    get = { it.themedIcons },
                    set = { viewModel.set(Pref.themedIcons, it) },
                    // System monochrome layers exist only on Android 13+.
                    visibleIf = { android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU }
                ),
                SettingItem.Toggle(
                    R.string.themed_icons_autogen,
                    get = { it.themedIconsAutogen },
                    set = { viewModel.set(Pref.themedIconsAutogen, it) },
                    visibleIf = { android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU }
                ).hiddenWhen { needsOn(R.string.themed_icons, !it.themedIcons) }.nested(),
                // Every icon drawn grey (#121), all day or during set hours.
                // Kept in the style settings, as LauncherPrefs has no room
                // left (GreyIcons).
                SettingItem.Toggle(
                    R.string.grey_icons,
                    get = { GreyIcons.setting(it).on },
                    set = {
                        viewModel.set(Pref.styleConfig, GreyIcons.into(viewModel.state.value.prefs.styleConfig, it))
                    },
                    subtitle = R.string.grey_icons_summary
                ).searchableBy(R.string.grey_icons_keywords),
                SettingItem.Toggle(
                    R.string.grey_icons_timed,
                    get = { GreyIcons.setting(it).timed },
                    set = {
                        viewModel.set(
                            Pref.styleConfig, GreyIcons.timedInto(viewModel.state.value.prefs.styleConfig, it)
                        )
                    }
                ).hiddenWhen { needsOn(R.string.grey_icons, !GreyIcons.setting(it).on) }.nested(),
                SettingItem.Row(
                    R.string.grey_icons_hours,
                    subtitle = {
                        val setting = GreyIcons.setting(it)
                        context.getString(
                            R.string.theme_schedule_range,
                            formatMinute(context, setting.start), formatMinute(context, setting.end)
                        )
                    },
                    onClick = actions.editGreyIconHours
                ).hiddenWhen {
                    val setting = GreyIcons.setting(it)
                    needsOn(R.string.grey_icons, !setting.on) ?: needsOn(R.string.grey_icons_timed, !setting.timed)
                }.nested(2),
                SettingItem.Row(
                    R.string.icon_pack,
                    // The pack's own label, not the package name the pref
                    // stores - "Simply Minimal Icons", not
                    // "com.italiano.simplyminimal".
                    subtitle = { prefs ->
                        prefs.iconPack.ifEmpty { null }
                            ?.let { viewModel.appCatalog().iconPackLabel(it) }
                            ?: context.getString(R.string.icon_pack_system)
                    },
                    onClick = actions.pickIconPack
                ),
                // How many of the apps the pack has an icon for; a tap lists
                // the rest, each a way into the pack's grid for it (#83).
                SettingItem.Row(
                    R.string.icon_pack_coverage,
                    subtitle = { _ ->
                        val coverage = actions.iconPackCoverage()
                        when {
                            coverage != null -> context.resources.getQuantityString(
                                R.plurals.icon_pack_coverage_of, coverage.total, coverage.covered, coverage.total
                            )
                            actions.iconPackCoverageFailed() -> context.getString(R.string.icon_pack_coverage_unknown)
                            else -> context.getString(R.string.icon_pack_coverage_counting)
                        }
                    },
                    onClick = actions.showIconPackCoverage,
                    visibleIf = { it.iconPack.isNotEmpty() }
                ).nested(),
                SettingItem.Row(
                    R.string.icon_shape,
                    subtitle = { context.getString(EnumLabels.of(it.iconShape)) },
                    onClick = actions.pickIconShape
                ),
                rows.choice(
                    R.string.icon_glass, com.hypernova.launcher.data.IconGlass.entries,
                    { it.iconGlass }, { EnumLabels.of(it) },
                    onPick = { viewModel.set(Pref.iconGlass, it) }
                ),
                *rows.customGlass { it.iconGlass == IconGlass.CUSTOM }.toTypedArray(),
                // Bulk undo for per-app and per-folder icon picks.
                SettingItem.Row(
                    R.string.reset_custom_icons,
                    subtitle = { _ ->
                        val count = viewModel.customIcons()
                        if (count.total == 0) {
                            context.getString(R.string.reset_custom_icons_none)
                        } else {
                            listOfNotNull(
                                // The drawer's and those given to home screen copies.
                                (count.apps + count.placedApps).takeIf { it > 0 }?.let {
                                    context.resources.getQuantityString(R.plurals.custom_icon_apps, it, it)
                                },
                                count.folders.takeIf { it > 0 }?.let {
                                    context.resources.getQuantityString(R.plurals.custom_icon_folders, it, it)
                                },
                                count.shortcuts.takeIf { it > 0 }?.let {
                                    context.resources.getQuantityString(R.plurals.custom_icon_shortcuts, it, it)
                                }
                            ).joinToString(", ")
                        }
                    },
                    onClick = actions.resetCustomIcons
                ),
                SettingItem.Header(R.string.group_label_rows),
                rows.color(R.string.label_color, { it.labelColor }) { viewModel.set(Pref.labelColor, it) },
                // Bulk undo for labels hidden one app, folder or shortcut at a time.
                SettingItem.Row(
                    R.string.reset_hidden_labels,
                    subtitle = { _ ->
                        val count = viewModel.hiddenLabels()
                        if (count.total == 0) {
                            context.getString(R.string.reset_hidden_labels_none)
                        } else {
                            listOfNotNull(
                                count.apps.takeIf { it > 0 }?.let {
                                    context.resources.getQuantityString(R.plurals.custom_icon_apps, it, it)
                                },
                                count.folders.takeIf { it > 0 }?.let {
                                    context.resources.getQuantityString(R.plurals.custom_icon_folders, it, it)
                                },
                                count.shortcuts.takeIf { it > 0 }?.let {
                                    context.resources.getQuantityString(R.plurals.custom_icon_shortcuts, it, it)
                                }
                            ).joinToString(", ")
                        }
                    },
                    onClick = actions.resetHiddenLabels
                ),
                SettingItem.Toggle(
                    R.string.notification_labels,
                    subtitle = R.string.notification_labels_summary,
                    get = { com.hypernova.launcher.ui.NotificationLabels.on(it) },
                    set = { on -> editExtras(viewModel) { it.copy(notificationLabels = on) } }
                ),
                rows.needsNotificationAccess(R.string.notification_labels_need_access) {
                    com.hypernova.launcher.ui.NotificationLabels.on(it)
                },
                SettingItem.Header(R.string.group_badges),
                SettingItem.Toggle(
                    R.string.badges,
                    get = { it.badges },
                    set = { enabled ->
                        viewModel.set(Pref.badges, enabled)
                        if (enabled) actions.onBadgesEnabled()
                    }
                ),
                rows.needsNotificationAccess(R.string.badges_need_access_summary) { it.badges },
                rows.choice(
                    R.string.badge_style, listOf(BadgeStyle.DYNAMIC, BadgeStyle.DOTS, BadgeStyle.NUMERIC),
                    { BadgeStyle.effective(it) }, { EnumLabels.of(it) }
                ) { style ->
                    viewModel.set(Pref.badgeStyle, style.name)
                    // Keep the legacy pref in sync so old builds and backups still
                    // derive the same style.
                    viewModel.set(Pref.badgeCounts, style == BadgeStyle.NUMERIC)
                }.waitsOn(R.string.badges, badgesOff),
                SettingItem.Row(
                    R.string.badged_apps,
                    // An empty store means every app.
                    subtitle = { prefs ->
                        val count = prefs.badgeApps.size
                        if (count == 0) {
                            context.getString(R.string.badged_apps_all)
                        } else {
                            context.resources.getQuantityString(R.plurals.custom_icon_apps, count, count)
                        }
                    },
                    onClick = actions.editBadgedApps
                ).waitsOn(R.string.badges, badgesOff),
                rows.color(
                    R.string.badge_color, { it.badgeColor },
                    // Unset, Dots take the app icon's color.
                    subtitle = { prefs ->
                        if (prefs.badgeColor.isBlank() && BadgeStyle.effective(prefs) == BadgeStyle.DOTS) {
                            context.getString(R.string.badge_color_icon)
                        } else {
                            colorLabel(
                                context, prefs.badgeColor, com.hypernova.launcher.ui.BadgeDrawable.DEFAULT_BADGE_COLOR
                            )
                        }
                    },
                    default = com.hypernova.launcher.ui.BadgeDrawable.DEFAULT_BADGE_COLOR
                ) { viewModel.set(Pref.badgeColor, it) }.hiddenWhen {
                    dependsOn(R.string.badge_style, BadgeStyle.effective(it) == BadgeStyle.DYNAMIC)
                }.waitsOn(R.string.badges, badgesOff),
                // Numeric dots' own look, laid out under the style.
                rows.color(
                    R.string.badge_text_color, { it.badgeTextColor }
                ) { viewModel.set(Pref.badgeTextColor, it) }.hiddenWhen {
                    dependsOn(R.string.badge_style, BadgeStyle.effective(it) != BadgeStyle.NUMERIC)
                }.waitsOn(R.string.badges, badgesOff),
                SettingItem.Slider(
                    R.string.badge_corner_radius,
                    min = 0, max = com.hypernova.launcher.data.BadgeLimits.CORNER_ROUND,
                    step = 5,
                    get = { it.badgeCornerRadius },
                    set = { viewModel.set(Pref.badgeCornerRadius, it) },
                    display = { context.getString(R.string.opacity_percent, it) },
                    preview = { prefs, value -> prefs.copy(badgeCornerRadius = value) }
                ).hiddenWhen {
                    dependsOn(R.string.badge_style, BadgeStyle.effective(it) != BadgeStyle.NUMERIC)
                }.waitsOn(R.string.badges, badgesOff),
                SettingItem.Toggle(
                    R.string.badge_outline,
                    get = { it.badgeOutline },
                    set = { viewModel.set(Pref.badgeOutline, it) }
                ).waitsOn(R.string.badges, badgesOff),
                rows.choice(
                    R.string.badge_position, BadgePosition.entries,
                    { it.badgePosition }, { EnumLabels.of(it) }
                ) { viewModel.set(Pref.badgePosition, it) }.waitsOn(R.string.badges, badgesOff),
                SettingItem.Toggle(
                    R.string.badge_on_corner,
                    get = { it.badgeOnCorner },
                    set = { viewModel.set(Pref.badgeOnCorner, it) },
                    subtitle = R.string.badge_on_corner_summary
                ).waitsOn(R.string.badges, badgesOff),
                SettingItem.Slider(
                    R.string.badge_size,
                    min = 60, max = 160,
                    step = 5,
                    get = { (it.badgeScale * 100f).roundToInt() },
                    set = { viewModel.set(Pref.badgeScale, it / 100f) },
                    display = { context.getString(R.string.opacity_percent, it) },
                    preview = { p, v -> p.copy(badgeScale = v / 100f) }
                ).waitsOn(R.string.badges, badgesOff),
                // Test notification badge: a badge to look at without
                // waiting for a message.
                SettingItem.Row(
                    R.string.badge_test,
                    subtitle = { context.getString(R.string.badge_test_summary) },
                    onClick = actions.postTestBadge
                ).describedBy(R.string.badge_test_summary),
                // Popup menu (Part A): row configuration dialog + the
                // notification-lines toggle. Lives here because the popup is
                // an icon-level surface; its colors live in the Style tab.
                SettingItem.Header(R.string.group_popup),
                SettingItem.Row(
                    R.string.popup_menu_rows,
                    subtitle = { prefs ->
                        val popupRows = com.hypernova.launcher.ui.PopupRows
                        context.getString(
                            R.string.popup_rows_summary,
                            popupRows.decode(prefs.popupItemsHome, popupRows.homeDefaults).size,
                            popupRows.decode(prefs.popupItemsDrawer, popupRows.drawerDefaults).size
                        )
                    },
                    onClick = actions.editPopupRows
                ),
                SettingItem.Toggle(
                    R.string.popup_action_icons,
                    get = { it.popupActionIcons },
                    set = { viewModel.setPopupActionIcons(it) },
                    subtitle = R.string.popup_action_icons_summary
                ),
                SettingItem.Toggle(
                    R.string.popup_notifications,
                    get = { it.popupNotifications },
                    set = { enabled ->
                        viewModel.set(Pref.popupNotifications, enabled)
                        if (enabled) actions.onPopupNotificationsEnabled()
                    }
                ),
                // How many of the app's latest notifications the menu lists
                // (#32), kept in the style settings (PopupNotificationLines).
                SettingItem.Slider(
                    R.string.popup_notification_lines,
                    min = com.hypernova.launcher.ui.PopupNotificationLines.MIN,
                    max = com.hypernova.launcher.ui.PopupNotificationLines.MAX,
                    get = { com.hypernova.launcher.ui.PopupNotificationLines.lines(it) },
                    set = {
                        viewModel.set(
                            Pref.styleConfig,
                            com.hypernova.launcher.ui.PopupNotificationLines.into(viewModel.state.value.prefs.styleConfig, it)
                        )
                    },
                    display = { context.resources.getQuantityString(R.plurals.popup_notification_lines_value, it, it) }
                ).hiddenWhen { needsOn(R.string.popup_notifications, !it.popupNotifications) }.nested(),
                rows.needsNotificationAccess(R.string.popup_needs_access_summary) { it.popupNotifications },
                rows.choice(
                    R.string.popup_style, com.hypernova.launcher.ui.PopupMenuStyle.entries,
                    { it.popupStyle }, { EnumLabels.of(it) },
                    onPick = { viewModel.set(Pref.popupStyle, it) }
                ),
                // Stored in the popup's style like the folder window's radius;
                // unset it is the style's own (Block 20, Android 12 28). Pills
                // float every row as its own pill, so it has nothing to round.
                SettingItem.Slider(
                    R.string.popup_corner_radius,
                    min = 0, max = 32,
                    step = 2,
                    get = {
                        com.hypernova.launcher.ui.theme.StyleConfig.decode(it.styleConfig)
                            .styleFor(com.hypernova.launcher.ui.theme.SurfaceId.POPUP)
                            .cornerRadii?.firstOrNull()?.roundToInt()
                            ?: if (it.popupStyle == com.hypernova.launcher.ui.PopupMenuStyle.ANDROID12) 28 else 20
                    },
                    set = { v ->
                        val prefs = viewModel.state.value.prefs
                        val config = com.hypernova.launcher.ui.theme.StyleConfig.decode(prefs.styleConfig)
                        val popup = com.hypernova.launcher.ui.theme.SurfaceId.POPUP
                        viewModel.set(
                            Pref.styleConfig,
                            config.with(popup, config.styleFor(popup).copy(cornerRadii = List(4) { v.toFloat() })).encode()
                        )
                    },
                    display = { context.getString(R.string.padding_dp_value, it) },
                    preview = { p, v ->
                        val config = com.hypernova.launcher.ui.theme.StyleConfig.decode(p.styleConfig)
                        val popup = com.hypernova.launcher.ui.theme.SurfaceId.POPUP
                        p.copy(
                            styleConfig = config.with(popup, config.styleFor(popup).copy(cornerRadii = List(4) { v.toFloat() })).encode()
                        )
                    }
                ).hiddenWhen { dependsOn(R.string.popup_style, it.popupStyle == com.hypernova.launcher.ui.PopupMenuStyle.PILLS) },
                SettingItem.Toggle(
                    R.string.popup_group_shortcuts,
                    get = { it.popupGroupShortcuts },
                    set = { viewModel.set(Pref.popupGroupShortcuts, it) },
                    subtitle = R.string.popup_group_shortcuts_summary
                ).hiddenWhen { dependsOn(R.string.popup_style, !it.popupStyle.canGroup) },
                SettingItem.Toggle(
                    R.string.popup_card_bg,
                    get = { it.popupCardBg },
                    set = { viewModel.set(Pref.popupCardBg, it) },
                    // Grouping draws the shortcuts on tiles of their own.
                ).hiddenWhen {
                    needsOff(R.string.popup_group_shortcuts, it.popupGroupShortcuts && it.popupStyle.canGroup)
                }
            )
        ),
        SettingsSection(
            R.string.gestures,
            listOf(
                // One row per gesture, its action as the subtitle: a
                // single "Gestures" row opening a list of
                // "gesture - action" lines read as a menu, not settings.
                warningRow(
                    context,
                    R.string.gestures_need_accessibility,
                    R.string.gestures_need_accessibility_summary,
                    actions.explainAccessibility
                ) {
                    com.hypernova.launcher.ui.PermissionPrompts.gesturesNeedAccessibility(it) &&
                        !com.hypernova.launcher.HypernovaAccessibilityService.isEnabled(context)
                },
                SettingItem.Header(R.string.group_one_finger),
                rows.gestureRow(Gesture.SWIPE_UP),
                rows.gestureRow(Gesture.SWIPE_DOWN),
                // Gear by Swipe down: shown while it opens the shade.
                SettingItem.Toggle(
                    R.string.swipe_down_haptic,
                    get = { it.swipeDownHaptic },
                    set = { viewModel.set(Pref.swipeDownHaptic, it) },
                    subtitle = R.string.swipe_down_haptic_summary
                ).hiddenWhen {
                    val down = GestureDefaults.decode(it.gestureBindings)[Gesture.SWIPE_DOWN]?.action
                    dependsOn(R.string.gesture_swipe_down, down != GestureAction.EXPAND_NOTIFICATIONS)
                },
                // Every sideways swipe turns the page with infinite scroll
                // on, so these never fire: one notice stands in for both
                // rows (#122). Their bindings stay for when it's off.
                rows.gestureRow(Gesture.SWIPE_LEFT).hiddenWhen(infiniteScrollHidden),
                rows.gestureRow(Gesture.SWIPE_RIGHT).hiddenWhen(infiniteScrollHidden),
                SettingItem.Row(
                    0,
                    subtitle = { context.getString(R.string.gesture_left_right_conflict_summary) },
                    onClick = {},
                    visibleIf = { it.infiniteScroll },
                    titleText = context.getString(R.string.gesture_left_right_conflict),
                    look = SettingItem.RowLook(tappable = false)
                ),
                rows.gestureRow(Gesture.DOUBLE_TAP),
                rows.gestureRow(Gesture.DOUBLE_TAP_SWIPE_UP),
                rows.gestureRow(Gesture.DOUBLE_TAP_SWIPE_DOWN),
                SettingItem.Header(R.string.group_two_fingers),
                rows.gestureRow(Gesture.PINCH_IN),
                rows.gestureRow(Gesture.PINCH_OUT),
                rows.gestureRow(Gesture.TWO_FINGER_SWIPE_UP),
                rows.gestureRow(Gesture.TWO_FINGER_SWIPE_DOWN),
                rows.gestureRow(Gesture.TWO_FINGER_ROTATE_CW),
                rows.gestureRow(Gesture.TWO_FINGER_ROTATE_CCW),
                SettingItem.Header(R.string.group_three_fingers),
                rows.gestureRow(Gesture.THREE_FINGER_SWIPE_UP),
                rows.gestureRow(Gesture.THREE_FINGER_SWIPE_DOWN),
                // The Home button pressed while home shows.
                SettingItem.Header(R.string.group_home_button),
                // Supersedes the legacy homeSearch toggle; the pref remains
                // underneath as the "" fallback.
                SettingItem.Row(
                    R.string.home_button_action,
                    subtitle = {
                        bindingLabel(context, HomeButtonAction.effective(it.homeButtonAction, it.homeSearch))
                    },
                    onClick = { actions.editHomeButton() }
                ),
                SettingItem.Toggle(
                    R.string.home_button_main_page_only,
                    get = { it.homeButtonOnMainPage },
                    set = { viewModel.set(Pref.homeButtonOnMainPage, it) }
                ).hiddenWhen {
                    val action = HomeButtonAction.effective(it.homeButtonAction, it.homeSearch).action
                    dependsOn(R.string.home_button_action, action == GestureAction.NONE)
                },
                SettingItem.Toggle(
                    R.string.home_return_default_page,
                    get = { it.homeReturnToDefaultPage },
                    set = { viewModel.set(Pref.homeReturnToDefaultPage, it) },
                    subtitle = R.string.home_return_default_page_summary
                ),
                // The Back button pressed on the home screen with nothing
                // open for it to close (#59). None by default.
                SettingItem.Header(R.string.group_back_button),
                SettingItem.Row(
                    R.string.back_button_action,
                    subtitle = { bindingLabel(context, BackButtonAction.effective(it.backButtonAction)) },
                    onClick = { actions.editBackButton() }
                ),
                SettingItem.Header(R.string.action_lock_screen),
                SettingItem.Row(
                    R.string.lock_method,
                    subtitle = {
                        context.getString(
                            if (it.lockMethod == LockMethod.DEVICE_ADMIN)
                                R.string.lock_method_device_admin
                            else R.string.lock_method_accessibility
                        )
                    },
                    onClick = actions.pickLockMethod
                ),
                warningRow(
                    context,
                    R.string.device_admin_inactive,
                    R.string.device_admin_inactive_summary,
                    actions.requestDeviceAdmin
                ) {
                    it.lockMethod == LockMethod.DEVICE_ADMIN &&
                        !com.hypernova.launcher.HypernovaDeviceAdmin.isActive(context)
                },
                SettingItem.Header(R.string.group_gesture_presets),
                SettingItem.Row(
                    R.string.nova_gestures,
                    subtitle = { context.getString(R.string.nova_gestures_subtitle) },
                    onClick = actions.applyNovaGestures
                ).describedBy(R.string.nova_gestures_subtitle)
            )
        ),
        SettingsSection(
            R.string.settings_section_backup,
            listOf(
                SettingItem.Row(R.string.export_backup, onClick = actions.exportBackup),
                SettingItem.Row(
                    R.string.import_backup,
                    subtitle = { context.getString(R.string.import_backup_subtitle) },
                    onClick = actions.importBackup
                ).describedBy(R.string.import_backup_subtitle),
                // The greyed icons a backup or a new phone's restore left
                // for apps not installed here yet (#103), all at once.
                SettingItem.Row(
                    R.string.remove_missing_apps,
                    subtitle = { _ ->
                        val count = viewModel.placeholderCount()
                        if (count == 0) {
                            context.getString(R.string.remove_missing_apps_none)
                        } else {
                            context.resources.getQuantityString(R.plurals.remove_missing_apps_count, count, count)
                        }
                    },
                    onClick = actions.removeMissingApps
                ),
                SettingItem.Row(R.string.share_backup, onClick = actions.shareBackup),
                // Launch counts and recents in the exports above and below
                // (#111), off unless turned on; they come back with the
                // settings.
                SettingItem.Toggle(
                    R.string.backup_include_usage,
                    get = { actions.includeUsageInBackups() },
                    set = actions.setIncludeUsageInBackups,
                    subtitle = R.string.backup_include_usage_summary
                ).keptOutside(com.hypernova.launcher.data.BackupOptions.DEFAULT_INCLUDE_USAGE),
                // A backup written into a folder of the user's on a
                // schedule (ScheduledExport): how often, where, how many
                // are kept there, and how the last one went.
                rows.choice(
                    R.string.scheduled_export,
                    com.hypernova.launcher.data.ExportFrequency.entries,
                    current = { actions.scheduledExport().frequency },
                    label = ::exportFrequencyLabel,
                    subtitle = { scheduledExportSummary(context, actions.scheduledExport()) }
                ) { actions.setExportFrequency(it) }
                    // Kept outside the settings: a long press (#91) compares
                    // with, and puts back, a fresh ScheduledExport's.
                    .holding(
                        { actions.scheduledExport().frequency },
                        { actions.setExportFrequency(it) },
                        default = { com.hypernova.launcher.data.ScheduledExport().frequency }
                    )
                    .describedBy(R.string.scheduled_export_description),
                SettingItem.Row(
                    R.string.scheduled_export_folder,
                    subtitle = { _ -> exportFolderText(context, actions.scheduledExport()) },
                    onClick = actions.pickExportFolder
                ),
                rows.choiceText(
                    R.string.scheduled_export_keep,
                    com.hypernova.launcher.data.ScheduledExport.KEEP_CHOICES,
                    current = { actions.scheduledExport().keep },
                    label = {
                        context.resources.getQuantityString(R.plurals.scheduled_export_keep_count, it, it)
                    }
                ) { actions.setExportKeep(it) }.holding(
                    { actions.scheduledExport().keep },
                    { actions.setExportKeep(it) },
                    default = { com.hypernova.launcher.data.ScheduledExport().keep }
                ),
                SettingItem.Row(
                    R.string.scheduled_export_now,
                    subtitle = { scheduledExportStatus(context, actions.scheduledExport()) },
                    onClick = actions.exportToFolderNow,
                    look = SettingItem.RowLook(status = true)
                ),
                SettingItem.Row(
                    R.string.auto_backups,
                    // The newest one's date, as the list names them.
                    subtitle = { _ ->
                        viewModel.autoBackups().firstOrNull()
                            ?.name?.let(::autoBackupStamp)
                            ?.let {
                                context.getString(
                                    R.string.auto_backups_latest,
                                    java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it))
                                )
                            }
                            ?: context.getString(R.string.no_auto_backups)
                    },
                    onClick = actions.showAutoBackups,
                    look = SettingItem.RowLook(status = true)
                ),
                SettingItem.Row(
                    R.string.reset_to_default,
                    subtitle = { context.getString(R.string.reset_to_default_subtitle) },
                    onClick = actions.resetToDefaults
                ).describedBy(R.string.reset_to_default_subtitle),
                // Maintenance rows kept in Backup rather than a one-off
                // "Advanced" section: they're recovery/setup tools like the
                // rows above, and a two-row section wouldn't earn its header.
                SettingItem.Row(
                    R.string.quick_start,
                    subtitle = { context.getString(R.string.quick_start_subtitle) },
                    onClick = actions.quickStart
                ).describedBy(R.string.quick_start_subtitle),
                SettingItem.Row(R.string.restart_hypernova, onClick = actions.restartLauncher)
            )
        ),
        // What the launcher keeps on the phone besides the layout and the
        // settings: each row says what it is for and how much is kept, and a
        // tap clears it after a confirmation.
        SettingsSection(
            R.string.data_privacy,
            buildList {
                add(SettingItem.Header(R.string.data_group_usage))
                DataPrivacy.usage.forEach { add(localDataRow(context, actions, it)) }
                // The three above in one go (#105), and the switch keeping
                // hidden apps out of them; private space apps never go in.
                add(
                    SettingItem.Row(
                        R.string.data_clear_usage_history,
                        subtitle = { context.getString(R.string.data_clear_usage_history_summary) },
                        onClick = actions.clearUsageHistory,
                        look = SettingItem.RowLook(end = R.drawable.glyph_clear, clickLabel = R.string.data_clear)
                    ).describedBy(R.string.data_clear_usage_history_summary)
                )
                add(
                    SettingItem.Toggle(
                        R.string.data_keep_hidden_out,
                        get = { actions.keepHiddenOutOfUsage() },
                        set = actions.setKeepHiddenOutOfUsage,
                        subtitle = R.string.data_keep_hidden_out_summary
                    ).keptOutside(com.hypernova.launcher.data.UsagePrivacy.DEFAULT_KEEP_HIDDEN_OUT)
                )
                add(SettingItem.Header(R.string.data_group_files))
                DataPrivacy.files.forEach { add(localDataRow(context, actions, it)) }
                // What is still kept for apps or profiles that are gone
                // (#108): counted, then removed after a confirmation.
                add(SettingItem.Header(R.string.data_group_leftovers))
                add(
                    SettingItem.Row(
                        R.string.leftovers_clean_up,
                        subtitle = { context.getString(R.string.leftovers_clean_up_summary) },
                        onClick = actions.cleanUpLeftovers
                    ).describedBy(R.string.leftovers_clean_up_summary)
                )
            }
        ),
        SettingsSection(
            R.string.about,
            listOf(
                SettingItem.Row(
                    R.string.about_version,
                    subtitle = { HypernovaApp.versionLabel(context) },
                    // The version and the phone's details on the clipboard,
                    // for a report started on GitHub (#279): a tap or a long
                    // press, with a copy glyph where a chevron would be.
                    onClick = { AboutLinks.copyDeviceDetails(context) },
                    look = SettingItem.RowLook(end = R.drawable.glyph_copy, status = true)
                ).onLongPress { AboutLinks.copyDeviceDetails(context) },
                SettingItem.Row(
                    R.string.about_whats_new,
                    subtitle = { context.getString(R.string.about_whats_new_summary) },
                    onClick = actions.showWhatsNew
                ).describedBy(R.string.about_whats_new_summary),
            ) + updateRows(context, actions) + listOf(
                SettingItem.Row(
                    R.string.about_license,
                    subtitle = { context.getString(R.string.about_licenses_summary) },
                    onClick = actions.showLicense
                ).describedBy(R.string.about_licenses_summary),
                SettingItem.Row(
                    R.string.about_source,
                    subtitle = { context.getString(R.string.about_source_url).removePrefix("https://") },
                    onClick = { AboutLinks.open(context, context.getString(R.string.about_source_url)) }
                ),
                // The project Hypernova is based on, credited with a link.
                SettingItem.Row(
                    R.string.about_based_on,
                    subtitle = { context.getString(R.string.about_based_on_summary) },
                    onClick = { AboutLinks.open(context, context.getString(R.string.about_based_on_url)) }
                ).describedBy(R.string.about_based_on_summary),
                // The other forks whose ideas Hypernova took up, each credited
                // with its author and a link (ForkCredits).
                SettingItem.Row(
                    R.string.about_fork_credits,
                    subtitle = { context.getString(R.string.about_fork_credits_summary) },
                    onClick = actions.showForkCredits
                ).describedBy(R.string.about_fork_credits_summary),
                SettingItem.Row(
                    R.string.about_privacy,
                    subtitle = { context.getString(R.string.about_privacy_summary) },
                    onClick = { AboutLinks.open(context, context.getString(R.string.about_privacy_url)) }
                ).describedBy(R.string.about_privacy_summary),
                SettingItem.Row(
                    R.string.about_report_issue,
                    subtitle = { context.getString(R.string.about_report_issue_summary) },
                    onClick = { AboutLinks.open(context, AboutLinks.newIssueUrl(context)) }
                ).describedBy(R.string.about_report_issue_summary),
                // A mail draft holding the phone's details (#36); the person
                // sends it, or not.
                SettingItem.Row(
                    R.string.device_info_send,
                    subtitle = { context.getString(R.string.device_info_send_summary) },
                    onClick = {
                        DeviceInfoMail.send(context, viewModel.state.value.prefs) {
                            viewModel.appCatalog().iconPackLabel(it)
                        }
                    }
                ).describedBy(R.string.device_info_send_summary),
                SettingItem.Row(
                    R.string.crash_log,
                    subtitle = {
                        val count = HypernovaApp.crashCount(context)
                        if (count == 0) {
                            context.getString(R.string.crash_log_none)
                        } else {
                            context.resources.getQuantityString(R.plurals.crash_log_count, count, count)
                        }
                    },
                    onClick = actions.showCrashLog,
                    look = SettingItem.RowLook(status = true)
                ),
                SettingItem.Row(
                    R.string.problems_page,
                    subtitle = { context.getString(R.string.problems_page_summary) },
                    onClick = { actions.openSection(R.string.problems_page) }
                ).describedBy(R.string.problems_page_summary)
            )
        ),
        problemsSection(context, actions),
        modesSection(context, viewModel, actions),
        // Labs: switches for unusual setups and icon theme makers.
        SettingsSection(
            R.string.labs,
            listOf(
                SettingItem.Toggle(
                    R.string.labs_show_component,
                    get = { it.labsShowComponent },
                    set = { viewModel.set(Pref.labsShowComponent, it) },
                    subtitle = R.string.labs_show_component_summary
                ),
                SettingItem.Toggle(
                    R.string.labs_big_grid,
                    get = { it.labsBigGrid },
                    set = { viewModel.set(Pref.labsBigGrid, it) },
                    subtitle = R.string.labs_big_grid_summary
                ),
                SettingItem.Toggle(
                    R.string.labs_export_png,
                    get = { it.labsExportPng },
                    set = { viewModel.set(Pref.labsExportPng, it) },
                    subtitle = R.string.labs_export_png_summary
                ),
                // Both run on the tap, so neither leads anywhere.
                SettingItem.Row(
                    R.string.labs_export_icons,
                    subtitle = { context.getString(R.string.labs_export_icons_summary) },
                    onClick = actions.exportIcons,
                    look = SettingItem.RowLook(end = 0)
                ).describedBy(R.string.labs_export_icons_summary),
                SettingItem.Toggle(
                    R.string.labs_export_as_shown,
                    get = { it.labsExportAsShown },
                    set = { viewModel.set(Pref.labsExportAsShown, it) },
                    subtitle = R.string.labs_export_as_shown_summary
                ),
                SettingItem.Row(
                    R.string.labs_clear_icon_cache,
                    subtitle = { context.getString(R.string.labs_clear_icon_cache_summary) },
                    onClick = actions.clearIconCache,
                    look = SettingItem.RowLook(end = 0)
                ).describedBy(R.string.labs_clear_icon_cache_summary),
                SettingItem.Row(
                    R.string.labs_reload_app_list,
                    subtitle = { context.getString(R.string.labs_reload_app_list_summary) },
                    onClick = actions.reloadAppList,
                    look = SettingItem.RowLook(end = 0)
                ).describedBy(R.string.labs_reload_app_list_summary)
            )
        ),
        // Every access Hypernova can ask for, each with its state; a tap
        // grants it or opens the system screen that does.
        SettingsSection(
            R.string.permissions,
            LabsPermission.entries.filter { it.applies }.map { permission ->
                SettingItem.Row(
                    permission.title,
                    subtitle = { permission.status(context) },
                    onClick = { actions.managePermission(permission) },
                    look = SettingItem.RowLook(positive = { permission.granted(context) }, status = true)
                )
            }
        )
    ).map { withResetRow(context, it, actions) }
    }

    // A page with options of its own ends with Reset this page to defaults
    // (#89), in a group of its own so no accordion folds it away. Its title
    // is text, not a resource, which keeps the one row per page out of the
    // settings search.
    private fun withResetRow(context: Context, section: SettingsSection, actions: Actions): SettingsSection {
        if (PageDefaults.of(section.title) == null) return section
        return SettingsSection(
            section.title,
            section.items + listOf(
                SettingItem.Header(R.string.group_page_defaults),
                SettingItem.Row(
                    0,
                    subtitle = { context.getString(R.string.reset_page_summary) },
                    onClick = { actions.resetPage(section.title) },
                    titleText = context.getString(R.string.reset_page),
                    look = SettingItem.RowLook(end = 0)
                )
            )
        )
    }

    // The Style bottom tab. Theme and accent moved here from Look & feel; the
    // legacy drawer/folder background color rows are superseded by the
    // per-surface pickers (their prefs still back the resolver's defaults).
    fun styleSection(
        context: Context,
        viewModel: LauncherViewModel,
        actions: Actions
    ): SettingsSection {
        val rows = Rows(context, viewModel, actions)
        return SettingsSection(
        R.string.style_tab,
        listOf(
            // A grouped page: Theme and Surfaces cards, each under its label.
            SettingItem.Header(R.string.style_group_theme),
            SettingItem.Row(
                R.string.color_palette,
                subtitle = {
                    context.getString(EnumLabels.of(it.paletteSource))
                },
                onClick = actions.openPaletteDialog,
                look = SettingItem.RowLook(R.drawable.ic_tab_style)
            ),
            rows.choice(
                R.string.theme_mode, ThemeMode.entries,
                { it.themeMode }, { EnumLabels.of(it) }
            ) { viewModel.set(Pref.themeMode, it) }.withLook(SettingItem.RowLook(R.drawable.ic_style_theme)),
            SettingItem.Row(
                R.string.theme_schedule_times,
                subtitle = {
                    context.getString(
                        R.string.theme_schedule_range,
                        formatMinute(context, it.themeScheduleStart), formatMinute(context, it.themeScheduleEnd)
                    )
                },
                onClick = actions.editThemeSchedule,
                look = SettingItem.RowLook(R.drawable.ic_style_schedule)
            ).hiddenWhen { dependsOn(R.string.theme_mode, it.themeMode != ThemeMode.SCHEDULE) },
            // Where Auto's sunset and sunrise are for (#98); a long press
            // goes back to the time zone's estimate.
            SettingItem.Row(
                R.string.theme_location,
                subtitle = { themeLocationSummary(context, NightLocation.storedIn(it)) },
                onClick = actions.editThemeLocation,
                look = SettingItem.RowLook(R.drawable.ic_place)
            ).holding({ NightLocation.storedIn(it) }) {
                viewModel.set(Pref.styleConfig, NightLocation.into(viewModel.state.value.prefs.styleConfig, it))
            }.hiddenWhen { dependsOn(R.string.theme_mode, it.themeMode != ThemeMode.AUTO) },
            // Only dark shades turn black (PureBlack), so a Light theme has
            // nothing for it to do - unless the feed is held Dark, whose
            // cards and bar it still reaches (PureBlack.reachable).
            SettingItem.Toggle(
                R.string.pure_black,
                get = { it.pureBlack },
                set = { viewModel.set(Pref.pureBlack, it) },
                subtitle = R.string.pure_black_summary
            ).hiddenWhen { dependsOn(R.string.theme_mode, !PureBlack.reachable(it)) },
            accentRow(context, viewModel, actions),
            SettingItem.Header(R.string.style_group_surfaces),
            SettingItem.StyleTarget(
                R.string.settings_section_home, SurfaceId.HOME, { actions.openStylePicker(SurfaceId.HOME) }
            ),
            SettingItem.StyleTarget(R.string.settings_section_drawer, SurfaceId.DRAWER, { actions.openStylePicker(SurfaceId.DRAWER) }),
            SettingItem.StyleTarget(R.string.settings_section_dock, SurfaceId.DOCK, { actions.openStylePicker(SurfaceId.DOCK) }),
            SettingItem.StyleTarget(R.string.settings_section_folders, SurfaceId.FOLDER, { actions.openStylePicker(SurfaceId.FOLDER) }),
            SettingItem.StyleTarget(R.string.style_popup, SurfaceId.POPUP, { actions.openStylePicker(SurfaceId.POPUP) }),
            SettingItem.StyleTarget(
                R.string.style_cards, SurfaceId.CARDS, { actions.openStylePicker(SurfaceId.CARDS) }
            ),
            SettingItem.StyleTarget(
                R.string.style_feed, SurfaceId.FEED, { actions.openStylePicker(SurfaceId.FEED) }
            ),
            SettingItem.StyleTarget(
                R.string.desktop_search_bar, SurfaceId.SEARCH_BAR,
                { actions.openStylePicker(SurfaceId.SEARCH_BAR) }
            ),
            SettingItem.StyleTarget(
                R.string.drawer_search_bar, SurfaceId.DRAWER_SEARCH_BAR,
                { actions.openStylePicker(SurfaceId.DRAWER_SEARCH_BAR) }
            ),
            SettingItem.StyleTarget(
                R.string.style_feed_search_bar, SurfaceId.FEED_SEARCH_BAR,
                { actions.openStylePicker(SurfaceId.FEED_SEARCH_BAR) }
            ),
            SettingItem.StyleTarget(R.string.settings, SurfaceId.SETTINGS, { actions.openStylePicker(SurfaceId.SETTINGS) })
        )
    ).let { withResetRow(context, it, actions) }
    }

    // A row saying what a setting still needs (a permission, a service):
    // shown while it is missing, and a tap goes to grant it.
    private fun warningRow(
        context: Context,
        @StringRes title: Int,
        @StringRes summary: Int,
        onClick: () -> Unit,
        visibleIf: (LauncherPrefs) -> Boolean
    ): SettingItem.Row = SettingItem.Row(
        title,
        subtitle = { context.getString(summary) },
        onClick = onClick,
        look = SettingItem.RowLook(icon = R.drawable.ic_settings_warn, warn = true),
        visibleIf = visibleIf
    ).apply { describedBy(summary) }

    // The style settings' extras (StyleExtras) with a change, all else kept.
    private fun editExtras(
        viewModel: LauncherViewModel,
        change: (com.hypernova.launcher.ui.theme.StyleExtras) -> com.hypernova.launcher.ui.theme.StyleExtras
    ) {
        viewModel.set(
            Pref.styleConfig,
            com.hypernova.launcher.ui.LauncherModes.extrasInto(viewModel.state.value.prefs.styleConfig, change)
        )
    }

    // Settings > Modes (ui/LauncherModes): whole-launcher switches that
    // override other settings while they are on, without changing them.
    // Kept in the style settings' extras (StyleExtras), as LauncherPrefs has
    // no room left.
    private fun modesSection(context: Context, viewModel: LauncherViewModel, actions: Actions): SettingsSection {
        val setExtras = { change: (com.hypernova.launcher.ui.theme.StyleExtras) -> com.hypernova.launcher.ui.theme.StyleExtras ->
            viewModel.set(
                Pref.styleConfig,
                com.hypernova.launcher.ui.LauncherModes.extrasInto(viewModel.state.value.prefs.styleConfig, change)
            )
        }
        return SettingsSection(
            R.string.modes,
            listOf(
                SettingItem.Row(
                    0,
                    subtitle = { null },
                    onClick = {},
                    titleText = context.getString(R.string.modes_note),
                    look = SettingItem.RowLook(end = 0, tappable = false, status = true)
                ),
                SettingItem.Toggle(
                    R.string.try_out_mode,
                    get = { actions.tryOutActive() },
                    set = actions.setTryOut,
                    subtitle = R.string.try_out_mode_summary
                ).keptOutside(false).searchableBy(R.string.try_out_mode_keywords),
                SettingItem.Toggle(
                    R.string.low_spec_mode,
                    get = { com.hypernova.launcher.ui.LauncherModes.lowSpec(it) },
                    set = { on -> setExtras { it.copy(lowSpec = on) } },
                    subtitle = R.string.low_spec_mode_summary
                ).searchableBy(R.string.low_spec_mode_keywords),
                SettingItem.Toggle(
                    R.string.eink_mode,
                    get = { com.hypernova.launcher.ui.LauncherModes.eink(it) },
                    set = { on -> setExtras { it.copy(eink = on) } },
                    subtitle = R.string.eink_mode_summary
                ).searchableBy(R.string.eink_mode_keywords),
                SettingItem.Toggle(
                    R.string.easy_mode,
                    get = { com.hypernova.launcher.ui.LauncherModes.easy(it) },
                    set = { on -> setExtras { it.copy(easy = on) } },
                    subtitle = R.string.easy_mode_summary
                ).searchableBy(R.string.easy_mode_keywords)
            )
        )
    }

    // About > Problems and performance (#113), read-only: Copy, the home
    // screen's last start-up time, then the newest freezes and problems in
    // the crash log. Its rows are the log's entries, so the activity builds
    // the page again once it has read the log (Actions.recentProblems).
    fun problemsSection(context: Context, actions: Actions): SettingsSection {
        val recent = actions.recentProblems()
        // A line of text, not a setting: its title is text, which keeps it
        // out of the settings search, and it takes no taps.
        fun line(title: String, subtitle: String? = null) = SettingItem.Row(
            0,
            subtitle = { subtitle },
            onClick = {},
            titleText = title,
            look = SettingItem.RowLook(end = 0, tappable = false, status = true)
        )
        fun group(
            entries: List<com.hypernova.launcher.ProblemLog.Entry>?,
            row: (com.hypernova.launcher.ProblemLog.Entry) -> SettingItem
        ): List<SettingItem> = when {
            entries == null -> listOf(line(context.getString(R.string.problems_reading)))
            entries.isEmpty() -> listOf(line(context.getString(R.string.problems_none)))
            else -> entries.map(row)
        }
        return SettingsSection(
            R.string.problems_page,
            buildList {
                add(
                    SettingItem.Row(
                        R.string.problems_copy,
                        subtitle = { context.getString(R.string.problems_copy_summary) },
                        onClick = actions.copyProblemReport,
                        look = SettingItem.RowLook(end = R.drawable.glyph_copy)
                    ).describedBy(R.string.problems_copy_summary)
                )
                add(SettingItem.Header(R.string.problems_group_performance))
                add(
                    SettingItem.Row(
                        R.string.problems_startup,
                        subtitle = { problemsStartupText(context) },
                        onClick = {},
                        look = SettingItem.RowLook(end = 0, tappable = false, status = true)
                    )
                )
                add(SettingItem.Header(R.string.problems_group_stalls))
                addAll(group(recent?.stalls) { stall -> line(problemTime(context, stall), stall.detail) })
                add(SettingItem.Header(R.string.problems_group_problems))
                addAll(
                    group(recent?.problems) { problem ->
                        val title = problem.what.ifEmpty { context.getString(R.string.problems_crash) }
                        val subtitle = listOf(problemTime(context, problem), problem.detail)
                            .filter { it.isNotEmpty() }
                            .joinToString("\n")
                        line(title, subtitle)
                    }
                )
            }
        )
    }

    // "640 ms", or why there is no time to show.
    fun problemsStartupText(context: Context): String =
        com.hypernova.launcher.ProblemLog.lastStartupMs
            ?.let { context.getString(R.string.problems_startup_ms, it) }
            ?: context.getString(R.string.problems_startup_none)

    // When an entry was written, in the phone's own date and time format.
    private fun problemTime(context: Context, entry: com.hypernova.launcher.ProblemLog.Entry): String =
        entry.at?.let {
            android.text.format.DateUtils.formatDateTime(
                context,
                it.toEpochMilli(),
                android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_SHOW_TIME or
                    android.text.format.DateUtils.FORMAT_ABBREV_MONTH
            )
        } ?: context.getString(R.string.problems_time_unknown)

    // A Data and privacy row: what the data is for, then how much is kept
    // once measured; the bin at its end says a tap clears it, and TalkBack
    // says so in words ("double-tap to Clear").
    private fun localDataRow(
        context: Context,
        actions: Actions,
        kind: com.hypernova.launcher.data.LocalData
    ): SettingItem = SettingItem.Row(
        DataPrivacy.title(kind),
        subtitle = { _ ->
            val summary = context.getString(DataPrivacy.summary(kind))
            actions.localDataAmount(kind)
                ?.let { "$summary\n${DataPrivacy.amountText(context, kind, it)}" }
                ?: summary
        },
        onClick = { actions.clearLocalData(kind) },
        look = SettingItem.RowLook(end = R.drawable.glyph_clear, clickLabel = R.string.data_clear)
    ).describedBy(DataPrivacy.summary(kind))

    // The place Auto uses and tonight's dark hours there: the city, the
    // coordinates typed in, or the time zone's estimate.
    private fun themeLocationSummary(context: Context, stored: String): String {
        val place = NightLocation.parse(stored)
        val name = when {
            place == null -> context.getString(R.string.theme_location_estimate)
            else -> NightLocation.cityOf(stored)?.label
                ?: NightLocation.coordinates(place).let { (lat, lon) ->
                    context.getString(R.string.theme_location_coordinates, lat, lon)
                }
        }
        val tonight = NightWindow.today(place)
        if (tonight !is NightWindow.Tonight.Window) return name
        return context.getString(
            R.string.theme_location_summary,
            name, formatMinute(context, tonight.sunset), formatMinute(context, tonight.sunrise)
        )
    }

    // In the phone's 12- or 24-hour style.
    private fun formatMinute(context: Context, minute: Int): String {
        val time = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, minute / 60)
            set(java.util.Calendar.MINUTE, minute % 60)
        }
        return android.text.format.DateFormat.getTimeFormat(context).format(time.time)
    }

    // The per-context label block (B3/B4): a customize toggle plus the four
    // override fields, spliced into the Dock / App drawer / Folders sections.
    // Enabling seeds the override from the current desktop values so nothing
    // visibly changes until a field is edited; disabling goes back to inherit
    // but keeps the values, which the next enable brings back.
    // It follows each page's labels switch, so it nests a level under it.
    private fun labelOverrideItems(
        context: Context,
        viewModel: LauncherViewModel,
        actions: Actions,
        labelContext: LabelContext,
        sectionHidden: (LauncherPrefs) -> SettingItem.HiddenBy?
    ): List<SettingItem> {
        fun override(prefs: LauncherPrefs): LabelOverride =
            LabelConfig.decode(prefs.labelConfig).stored(labelContext)

        fun customized(prefs: LauncherPrefs): Boolean = override(prefs).active()
        val rows = Rows(context, viewModel, actions)

        return listOf(
            SettingItem.Toggle(
                R.string.label_customize,
                get = ::customized,
                set = { on ->
                    // Off keeps the values for the next time it goes on (#254).
                    viewModel.updateLabelOverride(labelContext) {
                        when {
                            !on -> it.copy(off = true)
                            !it.isEmpty() -> it.copy(off = false)
                            else -> {
                                val p = viewModel.state.value.prefs
                                LabelOverride(p.labelSize, p.labelFont.name, p.labelShadow, p.labelSingleLine)
                            }
                        }
                    }
                }
            ).hiddenWhen(sectionHidden).nested(),
            SettingItem.Slider(
                R.string.label_size,
                min = 9, max = 18,
                get = { override(it).size ?: it.labelSize },
                set = { v -> viewModel.updateLabelOverride(labelContext) { it.copy(size = v) } },
                display = { context.getString(R.string.label_size_value, it) }
            ).hiddenWhen { sectionHidden(it) ?: needsOn(R.string.label_customize, !customized(it)) }.nested(2),
            SettingItem.Row(
                R.string.label_font,
                subtitle = {
                    rows.fontLabel(override(it).font?.let(LabelFont::fromName) ?: it.labelFont, it)
                },
                onClick = {
                    val prefs = viewModel.state.value.prefs
                    rows.fontPick(override(prefs).font?.let(LabelFont::fromName) ?: prefs.labelFont, labelContext) { font ->
                        viewModel.updateLabelOverride(labelContext) { it.copy(font = font.name) }
                    }
                }
            ).hiddenWhen { sectionHidden(it) ?: needsOn(R.string.label_customize, !customized(it)) }.nested(2),
            SettingItem.Toggle(
                R.string.label_shadow,
                get = { override(it).shadow ?: it.labelShadow },
                set = { v -> viewModel.updateLabelOverride(labelContext) { it.copy(shadow = v) } }
            ).hiddenWhen { sectionHidden(it) ?: needsOn(R.string.label_customize, !customized(it)) }.nested(2),
            SettingItem.Toggle(
                R.string.label_single_line,
                get = { LabelStyler.singleLineFor(labelContext, it) },
                set = { v -> viewModel.updateLabelOverride(labelContext) { it.copy(singleLine = v) } }
            ).hiddenWhen { sectionHidden(it) ?: needsOn(R.string.label_customize, !customized(it)) }.nested(2)
        )
    }

    // One-line description of a custom card for its settings row: what it
    // holds, then whether it is pinned.
    fun cardSummary(context: Context, card: com.hypernova.launcher.feed.FeedCard): CharSequence {
        val parts = ArrayList<String>()
        val widget = com.hypernova.launcher.feed.CardItems.isWidget(card)
        parts.add(
            when {
                widget && card.fillPage -> context.getString(R.string.card_summary_fills)
                widget -> context.getString(R.string.card_summary_widget)
                com.hypernova.launcher.feed.CardPlaces.isPlaces(card) -> card.places.size.let {
                    context.resources.getQuantityString(R.plurals.card_places_summary, it, it)
                }
                // Dates whose day is over no longer count: the card hides them.
                com.hypernova.launcher.feed.CardCountdowns.isCountdowns(card) ->
                    com.hypernova.launcher.feed.CardCountdowns.current(card.countdowns, java.time.LocalDate.now()).size.let {
                        context.resources.getQuantityString(R.plurals.card_countdowns_summary, it, it)
                    }
                com.hypernova.launcher.feed.CardNotes.isNotes(card) -> notesSummary(context, card)
                // The buttons this phone shows: no Flashlight without a
                // flash, no NFC without NFC. The flash as the card finds it
                // (Torch); until that lookup has answered, what the phone
                // says it has.
                com.hypernova.launcher.feed.CardToggles.isToggles(card) ->
                    com.hypernova.launcher.feed.CardToggles.shown(
                        card,
                        com.hypernova.launcher.ui.Torch.availableIfKnown(context)
                            ?: context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_FLASH),
                        com.hypernova.launcher.ui.CardViewBinder.hasNfc(context)
                    ).size.let { context.resources.getQuantityString(R.plurals.card_toggles_summary, it, it) }
                com.hypernova.launcher.feed.YourWeek.isWeek(card) -> context.getString(R.string.card_week_summary)
                else -> com.hypernova.launcher.feed.CardItems.of(card).size.let {
                    context.resources.getQuantityString(R.plurals.card_items_summary, it, it)
                }
            }
        )
        return parts.joinToString(" \u00b7 ")
    }

    // A notes card's row: its to-dos when it has a checklist, else "Note",
    // or "Empty note" with nothing written.
    private fun notesSummary(context: Context, card: com.hypernova.launcher.feed.FeedCard): String {
        val note = com.hypernova.launcher.feed.CardNotes.of(card)
        val items = com.hypernova.launcher.feed.CardNotes.shownItems(note).size
        return when {
            items > 0 -> context.resources.getQuantityString(R.plurals.card_notes_items_summary, items, items)
            note.text.isNotBlank() -> context.getString(R.string.card_notes_summary_text)
            else -> context.getString(R.string.card_notes_summary_empty)
        }
    }

    // An unnamed card's row: its featured app or widget, "Places" for a
    // places card, "Countdowns" for a countdowns card, "Note" for a notes
    // card, "Quick toggles" for a quick toggles card, "Your week" for a Your
    // week card, else "Card".
    private fun cardFallbackName(context: Context, card: com.hypernova.launcher.feed.FeedCard): String {
        val widgetId = card.appWidgetId
        val label = if (com.hypernova.launcher.feed.CardItems.isWidget(card) && widgetId != null) {
            runCatching {
                android.appwidget.AppWidgetManager.getInstance(context).getAppWidgetInfo(widgetId)
                    ?.loadLabel(context.packageManager)
            }.getOrNull()
        } else {
            null
        }
        if (label == null && com.hypernova.launcher.feed.CardPlaces.isPlaces(card)) {
            return context.getString(R.string.card_places_label)
        }
        if (label == null && com.hypernova.launcher.feed.CardCountdowns.isCountdowns(card)) {
            return context.getString(R.string.card_countdowns_label)
        }
        if (label == null && com.hypernova.launcher.feed.CardNotes.isNotes(card)) {
            return context.getString(R.string.card_notes_label)
        }
        if (label == null && com.hypernova.launcher.feed.CardToggles.isToggles(card)) {
            return context.getString(R.string.card_toggles_label)
        }
        if (label == null && com.hypernova.launcher.feed.YourWeek.isWeek(card)) {
            return context.getString(R.string.card_week_label)
        }
        return label ?: context.getString(R.string.card_untitled)
    }

    // What hides the calendar search rows: the Calendar events switch as it
    // reads, off while calendar access is missing even with the pref on.
    private fun searchCalendarOff(context: Context, prefs: LauncherPrefs): SettingItem.HiddenBy? = needsOn(
        R.string.search_calendar,
        !(prefs.searchCalendar && granted(context, android.Manifest.permission.READ_CALENDAR))
    )

    private fun granted(context: Context, permission: String): Boolean =
        context.checkSelfPermission(permission) == android.content.pm.PackageManager.PERMISSION_GRANTED
}

// What brings back a row its page hides, for the settings search's hint
// (SettingItem.hiddenWhen, #133): the setting, which way it needs to go, and
// null while nothing hides the row.
private fun needsOn(@StringRes setting: Int, missing: Boolean, @StringRes page: Int = 0) =
    SettingItem.HiddenBy(setting, SettingItem.HiddenBy.Needs.ON, page).takeIf { missing }

private fun needsOff(@StringRes setting: Int, set: Boolean, @StringRes page: Int = 0) =
    SettingItem.HiddenBy(setting, SettingItem.HiddenBy.Needs.OFF, page).takeIf { set }

private fun dependsOn(@StringRes setting: Int, unmet: Boolean) =
    SettingItem.HiddenBy(setting, SettingItem.HiddenBy.Needs.OTHER).takeIf { unmet }

// A bar's own rows grey out while its placement is None, and a tap on one
// leads to Placement (#323).
private val drawerFieldOff: (LauncherPrefs) -> Boolean = { !SearchBarPrefs.drawerFieldShown(it) }
private val desktopBarOff: (LauncherPrefs) -> Boolean = {
    SearchBarPlacement.fromName(SearchBarPrefs.desktopBar(it).placement) == SearchBarPlacement.NONE
}

// The page's even row spacing (#347), under its labels: it only does
// something where labels may take two lines, so it greys while they are
// single-line - led to this page's own switch when its labels are
// customized, else told it's the Home screen's.
private fun evenRowsItem(
    viewModel: LauncherViewModel,
    labelContext: LabelContext,
    sectionHidden: (LauncherPrefs) -> SettingItem.HiddenBy?
): SettingItem {
    fun customized(prefs: LauncherPrefs) = LabelConfig.decode(prefs.labelConfig).stored(labelContext).active()
    return SettingItem.Toggle(
        R.string.label_even_rows,
        get = { LabelStyler.evenRows(labelContext, it) },
        set = { on ->
            viewModel.setAll(LabelStyler.evenRowsWrites(labelContext, on, viewModel.state.value.prefs))
        },
        subtitle = R.string.label_even_rows_summary
    ).hiddenWhen(sectionHidden).nested().waitsOn(R.string.label_single_line) {
        customized(it) && LabelStyler.singleLineFor(labelContext, it)
    }.blockedWhen {
        R.string.needs_two_line_labels.takeIf { _ ->
            !customized(it) && LabelStyler.singleLineFor(labelContext, it)
        }
    }
}

private fun SettingItem.waitsOnDrawerField() = waitsOn(R.string.search_bar_placement, drawerFieldOff)

private fun SettingItem.waitsOnDesktopBar() = waitsOn(R.string.search_bar_placement, desktopBarOff)

// One of the drawer field's buttons (drawerActionButtons), on and off. As on
// the home bar, turning one on adds it after the others.
private fun feedBarButton(viewModel: LauncherViewModel, button: SearchBarChip) = SettingItem.Toggle(
    SearchBarButtons.label(button),
    get = { button in SearchBarButtons.decode(it.feedBarButtons) },
    set = { on ->
        viewModel.update(Pref.feedBarButtons) { stored ->
            SearchBarButtons.encode(SearchBarButtons.toggled(SearchBarButtons.decode(stored.feedBarButtons), button, on))
        }
    },
    // Gone with the feed's bar; greyed with the feed.
).hiddenWhen { needsOn(R.string.feed_show_search, !it.feedShowSearch) }
    .waitsOn(R.string.feed_enabled) { !it.feedEnabled }
    .foundByOldName(button)

private fun drawerButton(viewModel: LauncherViewModel, button: SearchBarChip) = SettingItem.Toggle(
    SearchBarButtons.label(button),
    get = { button in SearchBarButtons.decode(it.drawerActionButtons) },
    set = { on ->
        viewModel.update(Pref.drawerActionButtons) { stored ->
            SearchBarButtons.encode(SearchBarButtons.toggled(SearchBarButtons.decode(stored.drawerActionButtons), button, on))
        }
    }
).waitsOnDrawerField().foundByOldName(button)

// The store button was "Play Store" until #357; search still finds it so.
internal fun SettingItem.foundByOldName(button: SearchBarChip): SettingItem =
    if (button == SearchBarChip.PLAY_STORE) searchableBy(R.string.chip_play_store) else this

// The two bars' slices of the searchBarConfig JSON, for their pages' rows
// and previews: read one, or a prefs snapshot with one changed.
internal object SearchBarPrefs {
    fun desktopBar(prefs: LauncherPrefs): DesktopSearchBarConfig =
        SearchBarConfig.decode(prefs.searchBarConfig).desktop

    fun withDesktopBar(
        prefs: LauncherPrefs,
        change: (DesktopSearchBarConfig) -> DesktopSearchBarConfig
    ): LauncherPrefs {
        val full = SearchBarConfig.decode(prefs.searchBarConfig)
        return prefs.copy(searchBarConfig = full.copy(desktop = change(full.desktop)).encode())
    }

    fun drawerBar(prefs: LauncherPrefs): DrawerSearchBarConfig =
        SearchBarConfig.decode(prefs.searchBarConfig).drawer

    // Whether choosing `placement` should lead on to picking a search widget:
    // Widget, with no widget in the bar's place yet. One already there (a
    // Replace pick) is kept, and changed from the bar's long press.
    fun widgetPickNeeded(placement: SearchBarPlacement, prefs: LauncherPrefs): Boolean =
        placement == SearchBarPlacement.WIDGET && prefs.searchBarWidgetId == 0

    // Whether the drawer has a field at all (its placement isn't Hidden).
    fun drawerFieldShown(prefs: LauncherPrefs): Boolean =
        DrawerBarPlacement.fromConfig(drawerBar(prefs)) != DrawerBarPlacement.HIDDEN

    fun withDrawerBar(
        prefs: LauncherPrefs,
        change: (DrawerSearchBarConfig) -> DrawerSearchBarConfig
    ): LauncherPrefs {
        val full = SearchBarConfig.decode(prefs.searchBarConfig)
        return prefs.copy(searchBarConfig = full.copy(drawer = change(full.drawer)).encode())
    }

    // The feed's bar as it draws (the home bar's radius and shadow until
    // its own are set), for its rows on the Feed page.
    fun feedBar(prefs: LauncherPrefs): DesktopSearchBarConfig =
        SearchBarConfig.decode(prefs.searchBarConfig).feedBar(emptyList())

    fun withFeedBar(
        prefs: LauncherPrefs,
        change: (FeedSearchBarConfig) -> FeedSearchBarConfig
    ): LauncherPrefs {
        val full = SearchBarConfig.decode(prefs.searchBarConfig)
        return prefs.copy(searchBarConfig = full.copy(feed = change(full.feed)).encode())
    }
}

// The app, shortcut or page a binding opens, else its action.
private fun bindingLabel(context: Context, binding: GestureBinding): CharSequence =
    binding.label ?: context.getString(EnumLabels.of(binding.action))

private fun exportFrequencyLabel(value: com.hypernova.launcher.data.ExportFrequency): Int = when (value) {
    com.hypernova.launcher.data.ExportFrequency.OFF -> R.string.scheduled_export_off
    com.hypernova.launcher.data.ExportFrequency.DAILY -> R.string.scheduled_export_daily
    com.hypernova.launcher.data.ExportFrequency.WEEKLY -> R.string.scheduled_export_weekly
}

private fun rotationFrequencyLabel(value: com.hypernova.launcher.data.RotationFrequency): Int = when (value) {
    com.hypernova.launcher.data.RotationFrequency.HOURLY -> R.string.wallpaper_rotation_hourly
    com.hypernova.launcher.data.RotationFrequency.TWELVE_HOURS -> R.string.wallpaper_rotation_twelve_hours
    com.hypernova.launcher.data.RotationFrequency.DAILY -> R.string.wallpaper_rotation_daily
    com.hypernova.launcher.data.RotationFrequency.SCREEN_ON -> R.string.wallpaper_rotation_screen_on
}

private fun rotationOrderLabel(value: com.hypernova.launcher.data.RotationOrder): Int = when (value) {
    com.hypernova.launcher.data.RotationOrder.SHUFFLE -> R.string.wallpaper_rotation_shuffle
    com.hypernova.launcher.data.RotationOrder.IN_ORDER -> R.string.wallpaper_rotation_in_order
}

// The same three places Image from files offers.
private fun rotationTargetLabel(value: com.hypernova.launcher.data.RotationTarget): Int = when (value) {
    com.hypernova.launcher.data.RotationTarget.HOME -> R.string.wallpaper_target_home
    com.hypernova.launcher.data.RotationTarget.LOCK -> R.string.wallpaper_target_lock
    com.hypernova.launcher.data.RotationTarget.BOTH -> R.string.wallpaper_target_both
}

// The wallpaper folder's row: its name, or that none is chosen.
private fun rotationFolderText(context: Context, state: com.hypernova.launcher.data.WallpaperRotation): String = when {
    state.folder.isEmpty() -> context.getString(R.string.wallpaper_rotation_no_folder)
    state.folderName.isNotEmpty() -> state.folderName
    else -> context.getString(R.string.wallpaper_rotation_folder_unnamed)
}

// What Rotate wallpaper's own rows show for `state`, or null for any other
// row: kept beside the settings like Scheduled export's, and compared the
// same way by Changed settings (#90).
internal fun wallpaperRotationValue(
    context: Context,
    @StringRes row: Int,
    state: com.hypernova.launcher.data.WallpaperRotation
): String? = when (row) {
    R.string.wallpaper_rotation -> context.getString(if (state.enabled) R.string.mode_on else R.string.mode_off)
    R.string.wallpaper_rotation_folder -> rotationFolderText(context, state)
    R.string.wallpaper_rotation_frequency -> context.getString(rotationFrequencyLabel(state.frequency))
    R.string.wallpaper_rotation_order -> context.getString(rotationOrderLabel(state.order))
    R.string.wallpaper_rotation_target -> context.getString(rotationTargetLabel(state.target))
    else -> null
}

// How the last change of wallpaper went, with when.
private fun rotationStatus(context: Context, state: com.hypernova.launcher.data.WallpaperRotation): CharSequence {
    val tried = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(state.lastAttemptAt))
    return when (state.outcome) {
        com.hypernova.launcher.data.RotationOutcome.NONE -> context.getString(R.string.wallpaper_rotation_never)
        com.hypernova.launcher.data.RotationOutcome.OK -> context.getString(R.string.wallpaper_rotation_last_ok, tried)
        com.hypernova.launcher.data.RotationOutcome.FOLDER_GONE ->
            context.getString(R.string.wallpaper_rotation_last_gone, tried)
        com.hypernova.launcher.data.RotationOutcome.NO_IMAGES ->
            context.getString(R.string.wallpaper_rotation_last_no_images, tried)
        com.hypernova.launcher.data.RotationOutcome.FAILED ->
            context.getString(R.string.wallpaper_rotation_last_failed, tried, state.error)
    }
}

// Scheduled export's row: Off, or how often and where ("Daily, to Backups").
private fun scheduledExportSummary(context: Context, state: com.hypernova.launcher.data.ScheduledExport): CharSequence {
    val often = context.getString(exportFrequencyLabel(state.frequency))
    return when {
        state.frequency == com.hypernova.launcher.data.ExportFrequency.OFF -> often
        state.folder.isEmpty() -> context.getString(R.string.scheduled_export_needs_folder, often)
        else -> context.getString(
            R.string.scheduled_export_to,
            often,
            state.folderName.ifEmpty { context.getString(R.string.scheduled_export_folder_unnamed) }
        )
    }
}

// The export folder's row: its name, or that none is chosen.
private fun exportFolderText(context: Context, state: com.hypernova.launcher.data.ScheduledExport): String = when {
    state.folder.isEmpty() -> context.getString(R.string.scheduled_export_no_folder)
    state.folderName.isNotEmpty() -> state.folderName
    else -> context.getString(R.string.scheduled_export_folder_unnamed)
}

// What Scheduled export's own rows (how often, where, how many kept) show
// for `state`, or null for any other row. Its state lives beside the
// settings, never in LauncherPrefs, so Changed settings (#90) compares it
// through this against a store without it.
internal fun scheduledExportValue(
    context: Context,
    @StringRes row: Int,
    state: com.hypernova.launcher.data.ScheduledExport
): String? = when (row) {
    R.string.scheduled_export -> context.getString(exportFrequencyLabel(state.frequency))
    R.string.scheduled_export_folder -> exportFolderText(context, state)
    R.string.scheduled_export_keep ->
        context.resources.getQuantityString(R.plurals.scheduled_export_keep_count, state.keep, state.keep)
    else -> null
}

// About > Check for updates (Updater): the switch, then the status row,
// whose tap shows an update found or checks at once. Not shown in builds
// that aren't offered updates (the debug one).
private fun updateRows(context: Context, actions: SettingsCatalogue.Actions): List<SettingItem> {
    if (!actions.updatesOffered()) return emptyList()
    return listOf(
        // Kept beside the settings (UpdateCheck), never in a backup: it is
        // this install's consent to go online.
        SettingItem.Toggle(
            R.string.update_check,
            get = { actions.updateCheck().enabled },
            set = actions.setUpdateCheck,
            subtitle = R.string.update_check_summary
        ).keptOutside(false).describedBy(R.string.update_check_summary),
        SettingItem.Row(
            R.string.update_status,
            subtitle = { updateStatus(context, actions.updateCheck(), actions.updateChecking()) },
            onClick = actions.openUpdate,
            look = SettingItem.RowLook(status = true)
        )
    )
}

// How the last update check went, with when.
private fun updateStatus(context: Context, state: com.hypernova.launcher.data.UpdateCheck, checking: Boolean): CharSequence {
    if (checking) return context.getString(R.string.update_status_checking)
    val tried = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
        .format(java.util.Date(state.lastCheckAt))
    val update = state.available
    return when {
        update != null -> context.getString(R.string.update_status_available, update.version)
        state.outcome == com.hypernova.launcher.data.UpdateOutcome.UP_TO_DATE ->
            context.getString(R.string.update_status_current, installedVersionName(context), tried)
        state.outcome == com.hypernova.launcher.data.UpdateOutcome.FAILED ->
            context.getString(R.string.update_status_failed, state.error, tried)
        else -> context.getString(R.string.update_status_never)
    }
}

// How the last export into the folder went, with when.
private fun scheduledExportStatus(context: Context, state: com.hypernova.launcher.data.ScheduledExport): CharSequence {
    val format = java.text.DateFormat.getDateTimeInstance()
    val tried = format.format(java.util.Date(state.lastAttemptAt))
    return when (state.outcome) {
        com.hypernova.launcher.data.ExportOutcome.NONE -> context.getString(R.string.scheduled_export_never)
        com.hypernova.launcher.data.ExportOutcome.OK -> context.getString(R.string.scheduled_export_last_ok, tried)
        com.hypernova.launcher.data.ExportOutcome.FOLDER_GONE ->
            context.getString(R.string.scheduled_export_last_gone, tried)
        com.hypernova.launcher.data.ExportOutcome.FAILED ->
            context.getString(R.string.scheduled_export_last_failed, tried, state.error)
    }
}

// "v1.0.0", the version installed, for the update status.
private fun installedVersionName(context: Context): String = runCatching {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName
}.getOrNull().orEmpty()
