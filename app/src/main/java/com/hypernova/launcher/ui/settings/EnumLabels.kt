package com.hypernova.launcher.ui.settings

import androidx.annotation.StringRes
import com.hypernova.launcher.R
import com.hypernova.launcher.data.AutoAddPlace
import com.hypernova.launcher.data.CornerCut
import com.hypernova.launcher.data.DrawerGroupType
import com.hypernova.launcher.data.IconShape
import com.hypernova.launcher.data.SmartCategory
import com.hypernova.launcher.gesture.DrawerOpenMode
import com.hypernova.launcher.gesture.Gesture
import com.hypernova.launcher.gesture.GestureAction
import com.hypernova.launcher.ui.BadgePosition
import com.hypernova.launcher.ui.BadgeStyle
import com.hypernova.launcher.ui.DockBgStyle
import com.hypernova.launcher.ui.DrawerSort
import com.hypernova.launcher.ui.DrawerTabBar
import com.hypernova.launcher.ui.FolderMode
import com.hypernova.launcher.ui.FolderPreviewStyle
import com.hypernova.launcher.ui.FolderScroll
import com.hypernova.launcher.ui.DrawerStyle
import com.hypernova.launcher.ui.HomeOrientation
import com.hypernova.launcher.ui.IndicatorStyle
import com.hypernova.launcher.ui.FeedTheme
import com.hypernova.launcher.ui.FeedTransition
import com.hypernova.launcher.ui.LabelFont
import com.hypernova.launcher.ui.AnimationSpeed
import com.hypernova.launcher.ui.LaunchAnimation
import com.hypernova.launcher.ui.PopupExtraRow
import com.hypernova.launcher.ui.ScrollEffect
import com.hypernova.launcher.ui.NavBarButtons
import com.hypernova.launcher.ui.StatusBarIcons
import com.hypernova.launcher.ui.WallpaperScrollMode
import com.hypernova.launcher.data.IconGlass
import com.hypernova.launcher.data.ReshapeLegacy
import com.hypernova.launcher.ui.SearchBarPlacement
import com.hypernova.launcher.ui.theme.AccentColor
import com.hypernova.launcher.ui.theme.PaletteSourceMode
import com.hypernova.launcher.ui.theme.SurfaceId
import com.hypernova.launcher.ui.theme.ThemeMode

// User-facing labels for data-layer enums. The whens are exhaustive on
// purpose: a new enum constant fails compilation here until it gets a
// localizable string, and the data layer stays resource-free.
object EnumLabels {

    @StringRes
    fun of(gesture: Gesture): Int = when (gesture) {
        Gesture.SWIPE_UP -> R.string.gesture_swipe_up
        Gesture.SWIPE_DOWN -> R.string.gesture_swipe_down
        Gesture.DOUBLE_TAP -> R.string.gesture_double_tap
        Gesture.PINCH_IN -> R.string.gesture_pinch_in
        Gesture.PINCH_OUT -> R.string.gesture_pinch_out
        Gesture.TWO_FINGER_SWIPE_UP -> R.string.gesture_two_finger_swipe_up
        Gesture.TWO_FINGER_SWIPE_DOWN -> R.string.gesture_two_finger_swipe_down
        Gesture.SWIPE_LEFT -> R.string.gesture_swipe_left
        Gesture.SWIPE_RIGHT -> R.string.gesture_swipe_right
        Gesture.DOUBLE_TAP_SWIPE_UP -> R.string.gesture_double_tap_swipe_up
        Gesture.DOUBLE_TAP_SWIPE_DOWN -> R.string.gesture_double_tap_swipe_down
        Gesture.TWO_FINGER_ROTATE_CW -> R.string.gesture_rotate_cw
        Gesture.TWO_FINGER_ROTATE_CCW -> R.string.gesture_rotate_ccw
        Gesture.THREE_FINGER_SWIPE_UP -> R.string.gesture_three_finger_swipe_up
        Gesture.THREE_FINGER_SWIPE_DOWN -> R.string.gesture_three_finger_swipe_down
    }

    @StringRes
    fun of(action: GestureAction): Int = when (action) {
        GestureAction.NONE -> R.string.action_none
        GestureAction.SEARCH_QUERY -> R.string.action_open_search
        GestureAction.OPEN_DRAWER -> R.string.action_open_drawer
        GestureAction.EXPAND_NOTIFICATIONS -> R.string.action_expand_notifications
        GestureAction.OPEN_SETTINGS -> R.string.action_open_settings
        GestureAction.LOCK_SCREEN -> R.string.action_lock_screen
        GestureAction.DEFAULT_PAGE -> R.string.action_default_page
        GestureAction.OPEN_SEARCH -> R.string.action_open_search
        GestureAction.RECENTS -> R.string.action_recents
        GestureAction.QUICK_SETTINGS -> R.string.action_quick_settings
        GestureAction.ASSISTANT -> R.string.action_assistant
        GestureAction.LAUNCH_APP -> R.string.action_launch_app
        GestureAction.LAUNCH_SHORTCUT -> R.string.action_launch_shortcut
        GestureAction.TOGGLE_STATUS_BAR -> R.string.action_toggle_status_bar
        GestureAction.TOGGLE_DOCK -> R.string.action_toggle_dock
        GestureAction.JUMP_TO_PAGE -> R.string.action_jump_to_page
        GestureAction.DESKTOP_PREVIEWS -> R.string.action_desktop_previews
        GestureAction.OPEN_FEED -> R.string.action_open_feed
        GestureAction.VOICE_SEARCH -> R.string.action_voice_search
        GestureAction.WEB_SEARCH -> R.string.action_web_search
        GestureAction.PRIVATE_SPACE -> R.string.action_private_space
        GestureAction.SWITCH_HOME_PROFILE -> R.string.action_switch_home_profile
        GestureAction.GUEST_MODE -> R.string.action_guest_mode
        GestureAction.LAUNCH_INTENT -> R.string.action_launch_shortcut
        GestureAction.SHOW_WIDGET -> R.string.action_show_widget
        GestureAction.LAUNCH_FOLDER_ITEM -> R.string.action_first_item_in_folder
        GestureAction.SCREENSHOT -> R.string.action_screenshot
        GestureAction.POWER_MENU -> R.string.action_power_menu
        GestureAction.SPLIT_SCREEN -> R.string.action_split_screen
    }

    // Home screen's Style (#134).
    @StringRes
    fun of(style: com.hypernova.launcher.ui.HomeStyle): Int = when (style) {
        com.hypernova.launcher.ui.HomeStyle.GRID -> R.string.home_style_grid
        com.hypernova.launcher.ui.HomeStyle.LIST -> R.string.home_style_list
        com.hypernova.launcher.ui.HomeStyle.TILES -> R.string.home_style_tiles
        com.hypernova.launcher.ui.HomeStyle.MOSAIC -> R.string.home_style_mosaic
    }

    @StringRes
    fun of(speed: AnimationSpeed): Int = when (speed) {
        AnimationSpeed.RELAXED -> R.string.anim_speed_relaxed
        AnimationSpeed.FAST -> R.string.anim_speed_fast
    }

    @StringRes
    fun of(animation: LaunchAnimation): Int = when (animation) {
        LaunchAnimation.SYSTEM -> R.string.anim_system
        LaunchAnimation.ADAPTIVE_ICON -> R.string.anim_adaptive_icon
        LaunchAnimation.CIRCLE -> R.string.anim_circle
        LaunchAnimation.REVEAL -> R.string.anim_reveal
        LaunchAnimation.SLIDE_UP -> R.string.anim_slide_up
        LaunchAnimation.ZOOM -> R.string.anim_zoom
        LaunchAnimation.BLINK -> R.string.anim_blink
        LaunchAnimation.SLIDE_LEFT -> R.string.anim_slide_left
    }

    // LIGHT means the light-bar appearance flag (dark icons) and vice versa;
    // labels speak the user's language, not the flag's.
    @StringRes
    fun of(icons: StatusBarIcons): Int = when (icons) {
        StatusBarIcons.AUTO -> R.string.status_icons_auto
        StatusBarIcons.WALLPAPER -> R.string.status_icons_wallpaper
        StatusBarIcons.LIGHT -> R.string.status_icons_dark
        StatusBarIcons.DARK -> R.string.status_icons_light
    }

    @StringRes
    fun of(buttons: NavBarButtons): Int = when (buttons) {
        NavBarButtons.STATUS_BAR -> R.string.nav_buttons_status_bar
        NavBarButtons.AUTO -> R.string.status_icons_auto
        NavBarButtons.WALLPAPER -> R.string.status_icons_wallpaper
        NavBarButtons.LIGHT -> R.string.status_icons_dark
        NavBarButtons.DARK -> R.string.status_icons_light
    }

    @StringRes
    fun of(chip: com.hypernova.launcher.search.SearchChip): Int = when (chip) {
        com.hypernova.launcher.search.SearchChip.PLAY_STORE -> R.string.chip_play_store
        com.hypernova.launcher.search.SearchChip.MAPS -> R.string.chip_maps
        com.hypernova.launcher.search.SearchChip.YOUTUBE -> R.string.chip_youtube
        com.hypernova.launcher.search.SearchChip.WIKIPEDIA -> R.string.chip_wikipedia
        com.hypernova.launcher.search.SearchChip.SPOTIFY -> R.string.chip_spotify
        com.hypernova.launcher.search.SearchChip.GOOGLE -> R.string.chip_google
    }

    @StringRes
    fun of(section: com.hypernova.launcher.search.SearchSection): Int = when (section) {
        com.hypernova.launcher.search.SearchSection.CALCULATOR -> R.string.search_section_calculator
        com.hypernova.launcher.search.SearchSection.ADDRESS -> R.string.search_section_address
        com.hypernova.launcher.search.SearchSection.ACTIONS -> R.string.search_section_actions
        com.hypernova.launcher.search.SearchSection.APPS -> R.string.search_section_apps
        com.hypernova.launcher.search.SearchSection.CARDS -> R.string.search_section_cards
        com.hypernova.launcher.search.SearchSection.FOLDERS -> R.string.search_section_folders
        com.hypernova.launcher.search.SearchSection.SHORTCUTS -> R.string.search_section_shortcuts
        com.hypernova.launcher.search.SearchSection.CONTACTS -> R.string.search_section_contacts
        com.hypernova.launcher.search.SearchSection.CALENDAR -> R.string.search_section_calendar
        com.hypernova.launcher.search.SearchSection.WEB -> R.string.search_section_web
    }

    @StringRes
    fun of(row: PopupExtraRow): Int = when (row) {
        PopupExtraRow.HIDE -> R.string.hide_app
        PopupExtraRow.UNINSTALL -> R.string.uninstall
        PopupExtraRow.PLAY_STORE -> R.string.popup_row_store
        PopupExtraRow.CLOSE_APP -> R.string.popup_row_close_app
        PopupExtraRow.RELAUNCH -> R.string.popup_row_relaunch
        PopupExtraRow.SAVE_APK -> R.string.popup_row_save_apk
    }

    @StringRes
    fun of(shape: IconShape): Int = when (shape) {
        IconShape.SYSTEM -> R.string.shape_system
        IconShape.CIRCLE -> R.string.shape_circle
        IconShape.SQUIRCLE -> R.string.shape_squircle
        IconShape.ROUNDED_SQUARE -> R.string.shape_rounded_square
        IconShape.SQUARE -> R.string.shape_square
        IconShape.TEARDROP -> R.string.shape_teardrop
        IconShape.HEXAGON -> R.string.shape_hexagon
        IconShape.PEBBLE -> R.string.shape_pebble
        IconShape.VESSEL -> R.string.shape_vessel
        IconShape.PENTAGON -> R.string.shape_pentagon
        IconShape.HEXAGON_ROUNDED -> R.string.shape_hexagon_rounded
        IconShape.HEPTAGON -> R.string.shape_heptagon
        IconShape.OCTAGON -> R.string.shape_octagon
        IconShape.CROP -> R.string.shape_crop
        IconShape.FLOWER -> R.string.shape_flower
        IconShape.PLATFORM -> R.string.shape_platform
        IconShape.CUSTOM -> R.string.shape_custom
    }

    @StringRes
    fun of(cut: CornerCut): Int = when (cut) {
        CornerCut.ROUND -> R.string.corner_round
        CornerCut.SQUIRCLE -> R.string.corner_squircle
        CornerCut.CUT -> R.string.corner_cut
    }

    @StringRes
    fun of(style: BadgeStyle): Int = when (style) {
        BadgeStyle.DOTS -> R.string.badge_style_dots
        BadgeStyle.NUMERIC -> R.string.badge_style_numeric
        BadgeStyle.DYNAMIC -> R.string.badge_style_dynamic
    }

    @StringRes
    fun of(mode: ThemeMode): Int = when (mode) {
        ThemeMode.SYSTEM -> R.string.theme_system
        ThemeMode.LIGHT -> R.string.theme_light
        ThemeMode.DARK -> R.string.theme_dark
        ThemeMode.AUTO -> R.string.theme_auto
        ThemeMode.SCHEDULE -> R.string.theme_schedule
    }

    @StringRes
    fun of(mode: com.hypernova.launcher.data.WidgetColorMode): Int = when (mode) {
        com.hypernova.launcher.data.WidgetColorMode.DEFAULT -> R.string.widget_colors_default
        com.hypernova.launcher.data.WidgetColorMode.LAUNCHER -> R.string.widget_colors_launcher
        com.hypernova.launcher.data.WidgetColorMode.ACCENT -> R.string.widget_colors_accent
        com.hypernova.launcher.data.WidgetColorMode.CUSTOM -> R.string.widget_colors_custom
    }

    fun of(accent: AccentColor): Int = when (accent) {
        AccentColor.BLUE -> R.string.accent_blue
        AccentColor.INDIGO -> R.string.accent_indigo
        AccentColor.PURPLE -> R.string.accent_purple
        AccentColor.PINK -> R.string.accent_pink
        AccentColor.RED -> R.string.accent_red
        AccentColor.ORANGE -> R.string.accent_orange
        AccentColor.AMBER -> R.string.accent_amber
        AccentColor.GREEN -> R.string.accent_green
        AccentColor.TEAL -> R.string.accent_teal
        AccentColor.CYAN -> R.string.accent_cyan
    }

    @StringRes
    fun of(position: BadgePosition): Int = when (position) {
        BadgePosition.TOP_RIGHT -> R.string.pos_top_right
        BadgePosition.TOP_LEFT -> R.string.pos_top_left
        BadgePosition.BOTTOM_RIGHT -> R.string.pos_bottom_right
        BadgePosition.BOTTOM_LEFT -> R.string.pos_bottom_left
    }

    @StringRes
    fun of(style: FolderPreviewStyle): Int = when (style) {
        FolderPreviewStyle.GRID -> R.string.preview_grid
        FolderPreviewStyle.STACK -> R.string.preview_stack
        FolderPreviewStyle.FAN -> R.string.preview_fan
        FolderPreviewStyle.LINE -> R.string.preview_line
        FolderPreviewStyle.RADIAL -> R.string.preview_radial
        FolderPreviewStyle.RADIAL_DENSE -> R.string.preview_radial_dense
        FolderPreviewStyle.GRID_3X3 -> R.string.preview_grid_3x3
    }

    @StringRes
    fun of(mode: FolderMode): Int = when (mode) {
        FolderMode.WINDOW -> R.string.folder_mode_window
        FolderMode.IMMERSIVE -> R.string.folder_mode_immersive
    }

    @StringRes
    fun of(animation: com.hypernova.launcher.ui.FolderOpenAnimation): Int = when (animation) {
        com.hypernova.launcher.ui.FolderOpenAnimation.DEFAULT -> R.string.folder_open_animation_default
        com.hypernova.launcher.ui.FolderOpenAnimation.CIRCLE -> R.string.folder_open_animation_circle
        com.hypernova.launcher.ui.FolderOpenAnimation.ZOOM -> R.string.folder_open_animation_zoom
        com.hypernova.launcher.ui.FolderOpenAnimation.FADE -> R.string.folder_open_animation_fade
        com.hypernova.launcher.ui.FolderOpenAnimation.NONE -> R.string.folder_open_animation_none
    }

    @StringRes
    fun of(scroll: FolderScroll): Int = when (scroll) {
        FolderScroll.VERTICAL -> R.string.folder_scroll_vertical
        FolderScroll.HORIZONTAL -> R.string.folder_scroll_horizontal
    }

    @StringRes
    fun of(bar: DrawerTabBar): Int = when (bar) {
        DrawerTabBar.TOP -> R.string.tab_bar_top
        DrawerTabBar.BOTTOM -> R.string.tab_bar_bottom
        DrawerTabBar.NONE -> R.string.tab_bar_none
    }

    @StringRes
    fun of(style: com.hypernova.launcher.ui.DrawerTabStyle): Int = when (style) {
        com.hypernova.launcher.ui.DrawerTabStyle.CLASSIC -> R.string.tab_style_classic
        com.hypernova.launcher.ui.DrawerTabStyle.BUBBLE -> R.string.tab_style_bubble
    }

    @StringRes
    fun of(content: com.hypernova.launcher.ui.DrawerTabContent): Int = when (content) {
        com.hypernova.launcher.ui.DrawerTabContent.LABEL -> R.string.tab_content_label
        com.hypernova.launcher.ui.DrawerTabContent.ICON -> R.string.tab_content_icon
        com.hypernova.launcher.ui.DrawerTabContent.LABEL_AND_ICON -> R.string.tab_content_both
    }

    @StringRes
    fun of(align: com.hypernova.launcher.ui.DrawerTabAlign): Int = when (align) {
        com.hypernova.launcher.ui.DrawerTabAlign.START -> R.string.tab_align_start
        com.hypernova.launcher.ui.DrawerTabAlign.CENTER -> R.string.tab_align_center
    }

    @StringRes
    fun of(category: SmartCategory): Int = when (category) {
        SmartCategory.GAMES -> R.string.category_games
        SmartCategory.ENTERTAINMENT -> R.string.category_entertainment
        SmartCategory.IMAGE -> R.string.category_image
        SmartCategory.SOCIAL -> R.string.category_social
        SmartCategory.NEWS -> R.string.category_news
        SmartCategory.MAPS -> R.string.category_maps
        SmartCategory.PRODUCTIVITY -> R.string.category_productivity
        SmartCategory.FOOD -> R.string.category_food
        SmartCategory.SHOPPING -> R.string.category_shopping
        SmartCategory.TRAVEL -> R.string.category_travel
        SmartCategory.FINANCE -> R.string.category_finance
    }

    @StringRes
    fun of(style: DrawerStyle): Int = when (style) {
        DrawerStyle.VERTICAL_GRID -> R.string.style_vertical_grid
        DrawerStyle.PAGED_GRID -> R.string.style_paged_grid
        DrawerStyle.VERTICAL_LIST -> R.string.style_vertical_list
    }

    @StringRes
    fun of(transition: com.hypernova.launcher.ui.DrawerTransition): Int = when (transition) {
        com.hypernova.launcher.ui.DrawerTransition.SLIDE_UP -> R.string.transition_slide_up
        com.hypernova.launcher.ui.DrawerTransition.ZOOM -> R.string.transition_zoom
        com.hypernova.launcher.ui.DrawerTransition.FADE -> R.string.transition_fade
    }

    fun of(sort: DrawerSort): Int = when (sort) {
        DrawerSort.ALPHA -> R.string.sort_alpha
        DrawerSort.ALPHA_REVERSE -> R.string.sort_alpha_reverse
        DrawerSort.INSTALL_DATE -> R.string.sort_install
        DrawerSort.MOST_USED -> R.string.sort_most_used
        DrawerSort.RECENTLY_USED -> R.string.sort_recently_used
    }

    @StringRes
    fun of(style: DockBgStyle): Int = when (style) {
        DockBgStyle.NONE -> R.string.dock_bg_none
        DockBgStyle.ROUNDED -> R.string.dock_bg_rounded
        DockBgStyle.SQUARE -> R.string.dock_bg_square
    }

    @StringRes
    fun of(style: IndicatorStyle): Int = when (style) {
        IndicatorStyle.NONE -> R.string.indicator_none
        IndicatorStyle.DOTS -> R.string.indicator_dots
        IndicatorStyle.CIRCLE -> R.string.indicator_circle
        IndicatorStyle.LINE -> R.string.indicator_line
    }

    @StringRes
    fun of(orientation: HomeOrientation, wide: Boolean = false): Int = when (orientation) {
        HomeOrientation.DEFAULT -> if (wide) R.string.orientation_default_tablet else R.string.orientation_default
        HomeOrientation.AUTO_ROTATE -> R.string.orientation_auto_rotate
        HomeOrientation.PORTRAIT -> R.string.orientation_portrait
        HomeOrientation.LANDSCAPE -> R.string.orientation_landscape
    }

    @StringRes
    fun of(place: AutoAddPlace): Int = when (place) {
        AutoAddPlace.FIRST_FREE -> R.string.auto_add_place_first_free
        AutoAddPlace.PAGE -> R.string.auto_add_place_page
        AutoAddPlace.FOLDER -> R.string.auto_add_place_folder
    }

    @StringRes
    fun of(mode: WallpaperScrollMode): Int = when (mode) {
        WallpaperScrollMode.ON -> R.string.mode_on
        WallpaperScrollMode.OFF -> R.string.mode_off
        WallpaperScrollMode.REVERSE -> R.string.wallpaper_scroll_reverse
    }

    @StringRes
    fun of(glass: IconGlass): Int = when (glass) {
        IconGlass.OFF -> R.string.mode_off
        IconGlass.FROSTED -> R.string.icon_glass_frosted
        IconGlass.CLEAR -> R.string.icon_glass_clear
        IconGlass.SMOKED -> R.string.icon_glass_smoked
        IconGlass.CUSTOM -> R.string.icon_glass_custom
    }

    @StringRes
    fun of(mode: ReshapeLegacy): Int = when (mode) {
        ReshapeLegacy.OFF -> R.string.mode_off
        ReshapeLegacy.AUTO -> R.string.reshape_legacy_auto
        ReshapeLegacy.ON -> R.string.reshape_legacy_on
    }

    @StringRes
    fun of(style: com.hypernova.launcher.ui.PopupMenuStyle): Int = when (style) {
        com.hypernova.launcher.ui.PopupMenuStyle.BLOCK -> R.string.popup_style_block
        com.hypernova.launcher.ui.PopupMenuStyle.PILLS -> R.string.popup_style_pills
        com.hypernova.launcher.ui.PopupMenuStyle.ANDROID12 -> R.string.popup_style_android12
    }

    @StringRes
    fun of(mode: PaletteSourceMode): Int = when (mode) {
        PaletteSourceMode.SYSTEM -> R.string.palette_system
        PaletteSourceMode.WALLPAPER -> R.string.palette_wallpaper
        PaletteSourceMode.CUSTOM -> R.string.palette_custom
    }

    @StringRes
    fun of(surface: SurfaceId): Int = when (surface) {
        SurfaceId.DRAWER -> R.string.settings_section_drawer
        SurfaceId.DOCK -> R.string.settings_section_dock
        SurfaceId.FOLDER -> R.string.settings_section_folders
        SurfaceId.POPUP -> R.string.style_popup
        SurfaceId.SEARCH_BAR -> R.string.desktop_search_bar
        SurfaceId.DRAWER_SEARCH_BAR -> R.string.drawer_search_bar
        SurfaceId.SETTINGS -> R.string.settings
        SurfaceId.HOME -> R.string.settings_section_home
        SurfaceId.CARDS -> R.string.style_cards
        SurfaceId.FEED -> R.string.style_feed
        SurfaceId.FEED_SEARCH_BAR -> R.string.style_feed_search_bar
    }

    @StringRes
    fun of(effect: ScrollEffect): Int = when (effect) {
        ScrollEffect.NONE -> R.string.effect_none
        ScrollEffect.SIMPLE -> R.string.effect_simple
        ScrollEffect.ZOOM -> R.string.effect_zoom
        ScrollEffect.ACCORDION -> R.string.effect_accordion
        ScrollEffect.FLIP -> R.string.effect_flip
        ScrollEffect.DEPTH -> R.string.effect_depth
        ScrollEffect.CUBE -> R.string.effect_cube
        ScrollEffect.CARD_STACK -> R.string.effect_card_stack
        ScrollEffect.TABLET -> R.string.effect_tablet
        ScrollEffect.REVOLVING_DOOR -> R.string.effect_revolving_door
        ScrollEffect.FLIP_VERTICAL -> R.string.effect_flip_vertical
        ScrollEffect.IN_AND_OUT -> R.string.effect_in_and_out
        ScrollEffect.GLASS -> R.string.effect_glass
        ScrollEffect.WIPE -> R.string.effect_wipe
        ScrollEffect.ZOOM_FADE -> R.string.effect_zoom_fade
        ScrollEffect.THROW -> R.string.effect_throw
        ScrollEffect.NOD -> R.string.effect_nod
        ScrollEffect.CROSSFADE -> R.string.effect_crossfade
        ScrollEffect.DRIFT -> R.string.effect_drift
        ScrollEffect.POP -> R.string.effect_pop
        ScrollEffect.LIFT -> R.string.effect_lift
        ScrollEffect.SPIN -> R.string.effect_spin
        ScrollEffect.CURTAIN -> R.string.effect_curtain
    }

    @StringRes
    fun of(placement: SearchBarPlacement): Int = when (placement) {
        SearchBarPlacement.NONE -> R.string.search_bar_none
        SearchBarPlacement.DOCK_ABOVE -> R.string.search_bar_above_dock
        SearchBarPlacement.DOCK_BELOW -> R.string.search_bar_below_dock
        SearchBarPlacement.PERSISTENT -> R.string.search_bar_persistent
        SearchBarPlacement.TOP -> R.string.search_bar_top
        SearchBarPlacement.WIDGET -> R.string.search_bar_widget
    }

    @StringRes
    fun of(font: LabelFont): Int = when (font) {
        LabelFont.DEFAULT -> R.string.font_default
        LabelFont.LIGHT -> R.string.font_light
        LabelFont.MEDIUM -> R.string.font_medium
        LabelFont.BOLD -> R.string.font_bold
        LabelFont.CONDENSED -> R.string.font_condensed
        LabelFont.SERIF -> R.string.font_serif
        LabelFont.MONOSPACE -> R.string.font_monospace
        LabelFont.CUSTOM -> R.string.font_custom
    }

    @StringRes
    fun of(theme: FeedTheme): Int = when (theme) {
        FeedTheme.FOLLOW -> R.string.feed_theme_follow
        FeedTheme.LIGHT -> R.string.feed_theme_light
        FeedTheme.DARK -> R.string.feed_theme_dark
    }

    @StringRes
    fun of(range: com.hypernova.launcher.search.CalendarSearchRange): Int = when (range) {
        com.hypernova.launcher.search.CalendarSearchRange.WEEK -> R.string.search_calendar_range_week
        com.hypernova.launcher.search.CalendarSearchRange.MONTH -> R.string.search_calendar_range_month
        com.hypernova.launcher.search.CalendarSearchRange.THREE_MONTHS -> R.string.search_calendar_range_three_months
        com.hypernova.launcher.search.CalendarSearchRange.YEAR -> R.string.search_calendar_range_year
    }

    @StringRes
    fun of(transition: FeedTransition): Int = when (transition) {
        FeedTransition.OVERLAY -> R.string.feed_transition_overlay
        FeedTransition.PAGE -> R.string.feed_transition_page
    }

    @StringRes
    fun of(mode: DrawerOpenMode): Int = when (mode) {
        DrawerOpenMode.SWIPE -> R.string.drawer_open_swipe
        DrawerOpenMode.ICON -> R.string.drawer_open_icon
        DrawerOpenMode.OTHER -> R.string.drawer_open_other
    }

    @StringRes
    fun of(edge: com.hypernova.launcher.ui.SideDockEdge): Int = when (edge) {
        com.hypernova.launcher.ui.SideDockEdge.NAV_BAR -> R.string.dock_side_edge_nav_bar
        com.hypernova.launcher.ui.SideDockEdge.LEFT -> R.string.dock_side_edge_left
        com.hypernova.launcher.ui.SideDockEdge.RIGHT -> R.string.dock_side_edge_right
    }
}
