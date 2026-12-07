# Hypernova Launcher feature inventory (read from source)

Repository: `C:\Hypernova-fork` (Kotlin, package `com.hypernova.launcher`). Read-only pass: nothing was run, built or edited.
Prepared to be compared against Nova Launcher's feature list. Only what the code shows is listed; a few gaps and legacy items are named in sections 19 and 21.

## How to read the evidence

- Paths are relative to `app/src/main/java/com/hypernova/launcher/` unless prefixed. Abbreviations:
  - `Cat:N` = `ui/settings/SettingsCatalogue.kt` line N (the single registry of settings rows; its header says "Adding a setting means adding one entry here", Cat:57-58).
  - `Pref:N` = `data/Pref.kt` line N (storage key registry; the string is the stored key and the field name is the camel-case twin).
  - `Models:N` = `data/Models.kt` line N (the default value, in `LauncherPrefs`).
  - `Str:N` = `app/src/main/res/values/strings.xml` line N (user-facing label).
  - `Manifest:N` = `app/src/main/AndroidManifest.xml` line N.
- "Control" says what the row is: switch, slider, choice menu (one value from a list), colour sheet, row/dialog (opens a dialog or sheet), page link, style sheet.
- Gating phrases come from the row's modifiers: "hidden unless on/off X" = `hiddenWhen`/`needsOn`/`needsOff`; "hidden depending on X" = `dependsOn`; "greyed via X" = `waitsOn` (the row stays listed but is greyed while X is in its blocking state, and a tap leads to X, Cat:294-299); "greyed: <text>" = `blockedWhen` with that explanation string.
- Slider ranges are in the unit the row displays (icon sizes in percent, paddings in dp).
- Defaults are the `LauncherPrefs` field defaults. A fresh install may differ: `DeviceProfile` writes the starting grid once (`data/LauncherPreferences.kt:296-310`) and the first-run wizard / default layout write more (section 17).
- Settings are grouped by the app's own pages (root list: Screens = Home screen, Dock, App drawer, Folders, Feed; Customize = Style, Icons & labels, Gestures, Search; Hypernova = About, Backup, Permissions, Labs; `SettingsActivity.kt:1021-1075`). Style is also a bottom tab (`SettingsActivity.kt:85`).

## 1. Home screen, grid, paging, scroll effects, system chrome

### 1.1 Settings rows (Settings > Home screen)

| Setting (UI name) | Control | What it does | Choices / range | Default | Stored key | Evidence |
|---|---|---|---|---|---|---|
| Desktop grid | dialog | Dialog with Rows and Columns steppers and a "Subgrid positioning (half cells)" checkbox; OK commits all three. Subgrid lets icons sit on half cells (imports from other launchers set it automatically when their icons are on half cells). | rows 2..12, columns 2..12 (2..24 with Labs Big grid); subgrid on/off | 6 rows x 5 columns on a phone (Models:159-160); MEDIUM 5 rows x 6 columns, EXPANDED 6 rows x 7 columns (data/DeviceProfile.kt:50-52); subgrid false | grid_rows, grid_cols, subgrid | Cat:436, Pref:159-160,170, SettingsActivity.kt:1633-1675, data/GridLimits.kt:7-21 |
| Icon size | slider | Desktop icon size (also drives dock/drawer/folder unless each is given its own via Match desktop icon size) | 70..200 step 5 | 1.0 (100%) | icon_scale | Cat:402, Pref:162, Models:162, Str:705 |
| Desktop search bar | page link | Opens the Desktop search bar page (section 9.3). Subtitle shows the current placement. |  | NONE for an unset config; a fresh install is seeded DOCK_BELOW + shadow + Voice button (ui/SearchBarConfig.kt:67-73) | search_bar_config (JSON, desktop part) | Cat:441 |
| Scroll wallpaper with pages | choice menu | Wallpaper scrolls with page swipes; Reverse pans against the swipe; empty value derives from legacy wallpaperScroll flag | ON=On; OFF=Off; REVERSE=Reverse | ON (empty value derives from legacy wallpaper_scroll=true) | wallpaper_scroll_mode | Cat:444, Pref:165, Models:168, Str:96 |
| Wallpaper zoom effect | switch | Wallpaper zoom-out behind an opening drawer (row omitted where the platform blocks the zoom call) |  | true | wallpaper_zoom | Cat:450, Pref:284, Models:410, Str:696 |
| Show shadow | switch | A soft shade behind the status bar and the dock. Summary text: "A soft shade behind the status bar and the dock" |  | false | show_scrims | Cat:455, Pref:283, Models:409, Str:694 |
| Add new apps to Home screen | switch | New installs are placed on the home screen (first free cell, else a new page) |  | true | auto_add_apps | Cat:461, Pref:285, Models:412, Str:697 |
| Disable animations | switch | Master kill switch for launcher-owned animations (independent of the system animation scale) |  | false | disable_animations | Cat:469, Pref:330, Models:518, Str:912 |
| Animation speed | choice menu | Playback speed for launcher animations: Relaxed 1.0x, Fast 0.5x durations. Gating: greyed via "Disable animations" | RELAXED=Relaxed; FAST=Fast | RELAXED | animation_speed | Cat:474, Pref:331, Models:520, Str:913 |
| Page scroll effect | choice menu | Home page transition effect, chosen in a live-preview sheet (ui/settings/MotionChoiceSheet.kt).. Gating: greyed via "Disable animations" | NONE=None; SIMPLE=Simple; ZOOM=Zoom; ACCORDION=Accordion; FLIP=Flip; DEPTH=Depth; CUBE=Cube; CARD_STACK=Card stack; TABLET=Tablet; REVOLVING_DOOR=Revolving door; FLIP_VERTICAL=Vertical flip; IN_AND_OUT=In and out; GLASS=Glass; WIPE=Wipe; ZOOM_FADE=Zoom fade; THROW=Throw | NONE | scroll_effect | Cat:478, Pref:167, Models:170, Str:120 |
| App animation | choice menu | App-launch transition style. Gating: greyed via "Disable animations" | SYSTEM=System default; ADAPTIVE_ICON=Adaptive icon; CIRCLE=Circle; REVEAL=Reveal; SLIDE_UP=Slide up; ZOOM=Zoom; BLINK=Blink; SLIDE_LEFT=Slide left | ADAPTIVE_ICON | launch_animation | Cat:482, Pref:332, Models:523, Str:903 |
| Page indicator | choice menu | Page indicator style | NONE=None; DOTS=Dots; CIRCLE=Circles; LINE=Line | LINE | page_indicator_style | Cat:527, Pref:178, Models:186, Str:635 |
| Indicator color | colour sheet | Indicator colour (empty = label colour). Gating: hidden depending on "Page indicator" |  | (empty string) | page_indicator_color | Cat:532, Pref:180, Models:191, Str:638 |
| Auto-hide page indicator | switch | Indicator only shows while the page moves. Summary text: "Show it only while changing pages". Gating: hidden depending on "Page indicator" |  | true | page_indicator_auto_hide | Cat:537, Pref:179, Models:188, Str:636 |
| Infinite scroll | switch | Wrap from last page to first; turns off Swipe left / Swipe right gestures. Summary text: "Swipe past the last page to reach the first; turns off left/right swipe gestures" |  | false | infinite_scroll | Cat:543, Pref:181, Models:192, Str:639 |
| Remove empty pages | switch | A page left with nothing on it is removed when a drag ends / pager leaves it (home page and page in view stay). Summary text: "A page left with nothing on it goes when you leave it" |  | true | remove_empty_pages | Cat:549, Pref:182, Models:195, Str:640 |
| Horizontal page padding | slider | Horizontal padding of each workspace page, dp | 0..48 | 0 | desktop_padding_h | Cat:555, Pref:183, Models:198, Str:628 |
| Vertical page padding | slider | Vertical padding of each workspace page, dp (scaled down in landscape) | 0..48 | 12 | desktop_padding_v | Cat:562, Pref:184, Models:199, Str:629 |
| Drag drop targets | switch | Top bar with Remove / App info / Uninstall while dragging. Summary text: "Remove, App info and Uninstall at the top while dragging" |  | false | drop_targets | Cat:571, Pref:328, Models:514, Str:918 |
| Undo bar after removing | switch | Undo snackbar after removing a home item |  | true | undo_remove | Cat:577, Pref:329, Models:516, Str:920 |

### 1.2 System chrome (same page, group System)

| Setting (UI name) | Control | What it does | Choices / range | Default | Stored key | Evidence |
|---|---|---|---|---|---|---|
| Hide status bar | switch | Hide the status bar on the launcher |  | false | hide_status_bar | Cat:488, Pref:333, Models:526, Str:940 |
| Status bar icon color | choice menu | Force status-bar icon tint (LIGHT enum value is labelled Dark icons). Gating: hidden unless "Hide status bar" is off | AUTO=Follow theme; WALLPAPER=Automatic; LIGHT=Dark icons; DARK=Light icons | AUTO | dark_status_icons | Cat:493, Pref:334, Models:527, Str:941 |
| Navigation bar button color | choice menu | Navigation bar button tint | STATUS_BAR=Same as status bar; AUTO=Follow theme; WALLPAPER=Automatic; LIGHT=Dark icons; DARK=Light icons | AUTO | nav_bar_buttons | Cat:499, Pref:336, Models:530, Str:948 |
| Transparent status bar | switch | Off paints the status bar black over the wallpaper |  | true | transparent_status | Cat:503, Pref:337, Models:533, Str:947 |
| Transparent navigation bar | switch | Transparent navigation bar |  | true | transparent_nav | Cat:508, Pref:335, Models:528, Str:946 |
| Screen orientation | choice menu | Allowed screen orientation of the launcher (greyed on Android 16 wide screens where the system owns rotation); empty value derives from legacy homeRotation. Gating: greyed with note "On tablets, Android sets this with the system's auto-rotate" | DEFAULT=Default (portrait); AUTO_ROTATE=Auto-rotate; PORTRAIT=Force portrait; LANDSCAPE=Force landscape | (empty string) | home_orientation | Cat:513, Pref:339, Models:538, Str:646 |

### 1.3 Home screen capabilities that are not settings rows

- **Pages**: up to 9 home pages (`MAX_PAGES = 9`, `data/LauncherRepository.kt:1599`). Add page / remove page (with Undo when it holds items) / move page left or right / make a page the home page are in the Desktop previews overlay (`ui/DesktopPreviewsOverlay.kt:190-226`) and in edit mode (`ui/HomeEditController.kt:14-62,358`); repository functions `addPage`, `addPageFirst`, `removePage`, `removePageWithItems`, `movePage`, `setDefaultPage` at `data/LauncherRepository.kt:594-690`. Page order can also be changed by long-press-dragging a zoomed page in edit mode (`ui/PageDragController.kt:24`).
- **Edit mode**: long-press empty home space (`LauncherActivity.kt:5196-5201`). Page zooms out under a home-page marker, "Wallpapers" and "Settings" chips float, a bottom add sheet lists widgets and shortcuts per app (swipe up to browse, search field), and a "+" add-page slot rides past the last page (`ui/HomeEditController.kt:14-23`).
- **Wallpapers chooser**: "Wallpaper apps" (system `ACTION_SET_WALLPAPER`) or "Image from files" which opens Hypernova's own crop screen that sets Home screen, Lock screen or both (`LauncherActivity.kt:5012-5026`, `WallpaperCropActivity.kt:38`, strings `wallpaper_target_*` Str:45-47). Uses `SET_WALLPAPER` (`Manifest:27`).
- **Desktop previews** (`GestureAction.DESKTOP_PREVIEWS`): full-screen page-thumbnail row with jump / set default / remove / reorder / add page (`ui/DesktopPreviewsOverlay.kt:1-27`).
- **Drag and drop**: own drag engine with the dragged item in a drag layer, page-edge hover flips pages, a push-aside reorder preview, drops on folders merge, drop-target bar (setting `Drag drop targets`), sparkle drag grid (`ui/LiveDragController.kt:1-12`, `ui/DragLayer.kt`, `ui/DragGridView.kt`, `ui/WorkspaceDrops.kt`, `data/WorkspaceGeometry.kt:390-440`). Reorder rules: neighbours pushed in whole-cell steps, blockers parked on nearest free cell (`data/WorkspaceGeometry.kt:390-525`).
- **Large icon**: home icons and folders can be made 2x2 cells with a double-size icon (menu row "Large icon" / "Normal icon"; desktop only, needs a grid of at least 2x2; `LauncherActivity.kt:3694-3707`, `data/LargeIcons.kt:1-12`).
- **Subgrid positioning** and free positioning on half cells (`Models.kt:174`, `data/WorkspaceGeometry.kt:15`, `LauncherItem.workspaceX/Y` `Models.kt:52-53`).
- **Adding things to Home**: drag from the drawer / search, "Add to Home" popup row (next free cell, else next page with room, else a new page: `ui/TappedPlacement.kt:1-6`), widgets, app shortcuts, launcher actions as icons, any activity of any app (`ui/ShortcutPlacer.kt:1-9`), pin-shortcut / pin-widget requests from other apps (`PinRequestActivity.kt:26`, `Manifest:253-262`), Add new apps automatically (`data/AutoAdd.kt:3-6`).
- **Home-edge swipes**: with gesture navigation a swipe from either side edge flips the home page (the left edge also opens the feed) (`ui/HomeEdgeSwipes.kt:1-10`).
- **Page fling feel**: fling settle time shrinks with fling speed like the classic pager (`ui/PageFlingSettle.kt:1-8`); a home swipe is a page turn or a vertical swipe, never both (`ui/PageSwipeGuard.kt:1-14`).
- **Accessibility moves**: each dock/desktop icon exposes move left/right/up/down, previous/next page, to dock, to home as screen-reader actions (`data/AccessibleMoves.kt:11`, `ui/ItemMoveActions.kt:1-9`, strings Str:`a11y_move_*`).
- **Foldable / tablet starting profile**: grid, dock count and icon size chosen once by screen width class (PHONE 5x6 dock 5 scale 1.0; MEDIUM 6x5 dock 6 scale 1.2; EXPANDED 7x6 dock 7 scale 1.35) (`data/DeviceProfile.kt:50-52`).
- **Rotation**: handled in place by the activity (`Manifest:181-200` configChanges), orientation setting above.
- **Tablet reading column**: settings, search and onboarding are capped and centred on wide screens (`ui/WideScreen.kt:1-9`).

## 2. Dock

### 2.1 Settings rows (Settings > Dock)

| Setting (UI name) | Control | What it does | Choices / range | Default | Stored key | Evidence |
|---|---|---|---|---|---|---|
| Show dock | switch | Show the dock |  | true | dock_enabled | Cat:620, Pref:186, Models:201, Str:607 |
| Dock slots | slider | Number of dock slots (per dock page). Gating: greyed via "Show dock" | 3..7 (Labs big grid: 12) | 5 | dock_count | Cat:625, Pref:161, Models:161, Str:94 |
| Dock pages | slider | Dock pages (swipeable in place). Gating: greyed via "Show dock" | 1..5 | 1 | dock_pages | Cat:634, Pref:187, Models:203, Str:608 |
| Dock background | switch | Switch: off = NONE, on = ROUNDED (legacy SQUARE draws radius 0). Gating: greyed via "Show dock" |  | NONE | dock_bg_style | Cat:641, Pref:188, Models:204, Str:609 |
| Background opacity | slider | Dock background opacity; shared with the Style sheet value (ui/settings/SurfaceOpacity.kt:10-31). Gating: greyed via "Show dock" | 0..100 step 5 | 0.3 (30%) | dock_bg_opacity | Cat:646, Pref:189, Models:205, Str:610, ui/settings/SurfaceOpacity.kt:41-47 |
| Background radius | slider | Dock background corner radius, dp (setting it turns the background on as ROUNDED). Gating: greyed via "Show dock" | 0..24 | 14 | dock_bg_radius | Cat:655, Pref:190, Models:207, Str:611 |
| Draw behind navigation bar | switch | Dock background runs flush to the bottom edge behind the nav bar. Gating: greyed via "Show dock" |  | false | dock_bg_behind_nav | Cat:672, Pref:191, Models:212, Str:431 |
| Inset background from edges | switch | Inset the background slab from the screen edges (hidden while behind-nav is on). Gating: hidden unless "Draw behind navigation bar" is off; greyed via "Show dock" |  | false | dock_bg_padding | Cat:677, Pref:192, Models:217, Str:432 |
| Match desktop icon size | switch | Dock follows desktop icon size; own slider hidden. Gating: greyed via "Show dock" |  | true | dock_match_desktop | Cat:686, Pref:292, Models:429, Str:720 |
| Icon size | slider | Dock icon size. Gating: hidden unless "Match desktop icon size" is off; greyed via "Show dock" | 70..200 step 5 | 1.0 (100%) | dock_icon_scale | Cat:691, Pref:194, Models:220, Str:613 |
| Icon labels | switch | Labels under dock icons. Gating: greyed via "Show dock" |  | false | dock_labels | Cat:701, Pref:193, Models:219, Str:612 |
| Customize labels (Dock) + Label size, Label font, Label shadow, Single-line labels | switch + slider + choice + 2 switches | Per-context label override block spliced into Dock, App drawer and Folders pages: Customize labels (seeds from the desktop values; off keeps the values for later) then Label size (9..18), Label font, Label shadow, Single-line labels; stored as JSON | size 9..18; font DEFAULT/CONDENSED/SERIF/MONOSPACE | inherit desktop labels | label_config (JSON per context DOCK/DRAWER/FOLDER) | Cat:709, Cat:2068-2128, Pref:236, Models:314, ui/LabelConfig.kt:9-14 |
| Horizontal padding | slider | Extra horizontal padding inside the dock bar, dp. Gating: greyed via "Show dock" | 0..48 step 2 | 0 | dock_padding_h | Cat:712, Pref:296, Models:435, Str:624 |
| Vertical padding | slider | Extra vertical padding inside the dock bar, dp. Gating: greyed via "Show dock" | 0..48 step 2 | 0 | dock_padding_v | Cat:720, Pref:297, Models:436, Str:625 |
| Infinite scroll | switch | Dock pages wrap around. Gating: hidden depending on "Dock pages"; greyed via "Show dock" |  | false | dock_infinite_scroll | Cat:729, Pref:291, Models:426, Str:719 |
| Remember position | switch | Dock reopens on the last dock page (position kept in the device-local usage store). Gating: hidden depending on "Dock pages"; greyed via "Show dock" |  | false | dock_remember_position | Cat:735, Pref:295, Models:433, Str:724 |
| Display as overlay | switch | Dock draws over the workspace instead of reserving bottom space. Summary text: "The dock sits over the home screen instead of below it". Gating: greyed via "Show dock" |  | false | dock_overlay | Cat:741, Pref:293, Models:431, Str:721 |
| Automatically close | switch | Overlay dock closes automatically (only with Display as overlay). Gating: hidden unless "Display as overlay" is on; greyed via "Show dock" |  | false | dock_auto_close | Cat:747, Pref:294, Models:432, Str:723 |

### 2.2 Dock capabilities that are not settings rows

- Dock holds apps, shortcuts, launcher-action icons and folders; **widgets cannot go in the dock** ("Widgets can't go in the dock", `ui/LiveDragController.kt:1285-1319`, Str:`widget_not_in_dock`). A shortcut must be on the home screen first.
- **Dock folders**: dropping an app on the middle of a dock icon puts it in that slot's folder or makes a new folder (`data/DockFolders.kt:3-5`); folders may nest in the dock and on home (`data/NestedFolders.kt:3-5`).
- **Dock pages**: rank space is `page * dockCount + slot`; page 0 is drawn in the middle, later pages go right, then left (`ui/DockPages.kt:1-6`); a paged dock claims sideways swipes from the home swipe gestures (`gesture/HomeGestureDetector.kt:249-255`).
- Home press / Go to home page returns to the main dock page (`gesture/GestureAction.kt` `DEFAULT_PAGE`, `ui/ActionRunner.kt:91-96`).
- Action **Toggle dock** (hide/show the dock) is a gesture and a home icon action (`ui/ActionRunner.kt:128-131`, `LauncherActivity.kt:2950`).
- Desktop search bar can sit above or below the dock or pinned at the bottom/top (section 9.3).
- Dock items take per-icon swipe actions like any home icon (section 8).
- Dock icon labels default off (`Models.kt:219`); dock icon size follows the desktop by default (`Models.kt:429`).
- Dock background sits behind the navigation bar when asked (`dock_bg_behind_nav`), and "Show shadow" scrims shade behind the dock (`Cat:455`).

## 3. App drawer

### 3.1 Settings rows (Settings > App drawer)

| Setting (UI name) | Control | What it does | Choices / range | Default | Stored key | Evidence |
|---|---|---|---|---|---|---|
| Drawer style | choice menu | Drawer layout | VERTICAL_GRID=Vertical grid; PAGED_GRID=Horizontal pages; VERTICAL_LIST=List | VERTICAL_GRID | drawer_style | Cat:759, Pref:198, Models:227, Str:150 |
| Sort order | choice menu | App order in the drawer | ALPHA=Alphabetical; ALPHA_REVERSE=Reverse alphabetical; INSTALL_DATE=Newest installed; MOST_USED=Most opened; RECENTLY_USED=Recently used | ALPHA | drawer_sort | Cat:763, Pref:230, Models:302, Str:191 |
| Sort buttons | switch | Sort icon at the top of the list opens the order menu. Summary text: "Change the order from the top of the app list" |  | false | drawer_sort_buttons | Cat:767, Pref:231, Models:304, Str:171 |
| Transition animation | choice menu | How the drawer arrives | SLIDE_UP=Slide up; ZOOM=Zoom; FADE=Fade | SLIDE_UP | drawer_transition | Cat:773, Pref:204, Models:240, Str:436 |
| Drawer grid | dialog | Rows and Columns steppers; 0 = Auto for each (columns derive from screen width, rows share the sheet height). Hidden for List style. Dialog message: "Rows share out the drawer's height; Auto keeps rows close together". Gating: hidden depending on "Drawer style" | columns 0..8 (0..12 Labs big grid), rows 0..12 (0..20 big) | 0 / 0 (Auto) | drawer_columns, drawer_rows | Cat:777, Pref:199-200, Models:229-231, SettingsActivity.kt:1680-1723, data/GridLimits.kt:12-15 |
| Show keyboard when opened | switch | Opening the drawer focuses its search field and shows the keyboard (needs the drawer search bar). Gating: greyed with note "Needs the drawer search bar, in Search" |  | true | drawer_auto_keyboard | Cat:789, Pref:201, Models:234, Str:158 |
| Swipe indicator | switch | Small arrow above the dock hinting the swipe up (needs Swipe up = open drawer, and the dock). Summary text: "Place a small arrow above the dock". Gating: greyed with note "Needs Swipe up set to open the app drawer, in Gestures"; greyed with note "Needs the dock, in Dock" |  | false | drawer_swipe_indicator | Cat:800, Pref:224, Models:288, Str:159 |
| Haptic feedback | switch | Vibrate when a swipe up starts pulling the drawer in (needs Swipe up = open drawer). Summary text: "Vibrate when a swipe up starts opening the drawer". Gating: greyed with note "Needs Swipe up set to open the app drawer, in Gestures" |  | true | drawer_swipe_haptic | Cat:812, Pref:225, Models:289, Str:161 |
| Top row | switch | A row of apps above the drawer list (recently opened apps). Summary text: "A row of apps above the app list" |  | true | drawer_frequent_row | Cat:822, Pref:211, Models:255, Str:169 |
| Infinite scroll | switch | Paged style only: wrap past the last page. Gating: hidden depending on "Drawer style" |  | false | drawer_infinite_scroll | Cat:829, Pref:202, Models:237, Str:434 |
| Page transition effect | choice menu | Paged style only: page transition effect. Gating: hidden depending on "Drawer style" | NONE=None; SIMPLE=Simple; ZOOM=Zoom; ACCORDION=Accordion; FLIP=Flip; DEPTH=Depth; CUBE=Cube; CARD_STACK=Card stack; TABLET=Tablet; REVOLVING_DOOR=Revolving door; FLIP_VERTICAL=Vertical flip; IN_AND_OUT=In and out; GLASS=Glass; WIPE=Wipe; ZOOM_FADE=Zoom fade; THROW=Throw | NONE | drawer_page_effect | Cat:834, Pref:203, Models:238, Str:435 |
| Match desktop icon size | switch | Drawer follows desktop icon size; own slider hidden |  | true | drawer_match_desktop | Cat:841, Pref:220, Models:278, Str:720 |
| Icon size | slider | Drawer icon size. Gating: hidden unless "Match desktop icon size" is off | 70..200 step 5 | 1.0 (100%) | drawer_icon_scale | Cat:846, Pref:217, Models:270, Str:187 |
| Horizontal padding | slider | Extra horizontal padding around the app list, dp | 0..48 step 2 | 0 | drawer_padding_h | Cat:856, Pref:218, Models:274, Str:626 |
| Vertical padding | slider | Extra vertical padding around the app list, dp | 0..48 step 2 | 0 | drawer_padding_v | Cat:865, Pref:219, Models:275, Str:627 |
| Background opacity | slider | Drawer background opacity; shared with the Style sheet value | 0..100 step 5 | 1.0 (100%) | drawer_bg_opacity | Cat:873, Pref:221, Models:279, ui/settings/SurfaceOpacity.kt:41-47 |
| Icon labels | switch | Labels in the drawer grid (not offered in list style). Gating: hidden depending on "Drawer style" |  | true | drawer_labels | Cat:882, Pref:239, Models:318, Str:190 |
| Customize labels (Drawer) + size, font, shadow, single-line | switch + slider + choice + 2 switches | Per-context label override block (see 2.1) | size 9..18 | inherit desktop labels | label_config (JSON, DRAWER) | Cat:887, Cat:2068-2128 |
| Even row spacing (Drawer) | switch | Rows keep room for a second label line so every row of icons is spaced the same (only matters while labels may take two lines); legacy single key label_even_rows is read as both until either page switch is used |  | false | drawer_even_rows (legacy label_even_rows) | Cat:890, Cat:2186-2206, Pref:288-289, Models:423-424, Str:`label_even_rows` |
| Fast scroller | switch | Fast scroller at the list edge (vertical styles only). Gating: hidden depending on "Drawer style" |  | true | drawer_fast_scroller | Cat:891, Pref:222, Models:281, Str:189 |
| Fast scroller color | colour sheet | Fast scroller active-letter colour (empty = drawer accent). Gating: hidden depending on "Drawer style"; hidden unless "Fast scroller" is on |  | (empty string) | drawer_scrubber_color | Cat:896, Pref:227, Models:294, Str:454 |
| Pull to search | switch | Overscrolling past the bottom of the list opens global search |  | false | drawer_pull_to_search | Cat:903, Pref:223, Models:283, Str:665 |
| Drawer search bar | page link | Opens the Drawer search bar page (section 9.4); subtitle shows Top / Bottom / None |  | TOP | search_bar_config (JSON, drawer part) | Cat:908, Cat:360-370 |
| Tab bar position | choice menu | Where the group tab bar draws. Row subtitle explains when no tabs exist yet ("add tabs in Drawer groups") | TOP=Top; BOTTOM=Bottom; NONE=Hidden | TOP | drawer_tab_bar | Cat:912, Pref:205, Models:243, Str:163 |
| Tab type | choice menu | Tab look: Classic bar under the label, Bubble pill behind it. Gating: hidden depending on "Tab bar position"; listed only when its condition holds | CLASSIC=Classic; BUBBLE=Bubble | CLASSIC | drawer_tab_style | Cat:929, Pref:206, Models:246, Str:459 |
| Tab content | choice menu | What each tab shows. Gating: hidden depending on "Tab bar position"; listed only when its condition holds | LABEL=Label; ICON=Icon; LABEL_AND_ICON=Label and icon | LABEL | drawer_tab_content | Cat:936, Pref:207, Models:249, Str:462 |
| Tab alignment | choice menu | Tab row alignment while tabs do not fill the row. Gating: hidden depending on "Tab bar position"; listed only when its condition holds | START=Left; CENTER=Center | START | drawer_tab_align | Cat:943, Pref:208, Models:250, Str:466 |
| Separate Work tab | switch | Work profile apps get their own tab (listed only when a work profile exists). Gating: listed only when its condition holds |  | true | drawer_work_tab | Cat:950, Pref:232, Models:306, Str:197 |
| Default tab | row/dialog | Picks the tab the drawer opens on (FOLDER-type groups are not offered); listed only when tab groups exist. Gating: listed only when its condition holds |  | (empty string) | drawer_default_tab | Cat:958, Pref:233, Models:309, Str:198 |
| Hide the All tab | switch | Suppress the implicit All tab once groups exist. Gating: listed only when its condition holds |  | false | drawer_hide_all_tab | Cat:978, Pref:234, Models:310, Str:199 |
| Hidden apps | row/dialog | App checklist (search, ticked apps first, applied on Save) that hides apps from the drawer; subtitle counts hidden apps; also see section 11 |  | empty | hidden_apps (string set of "serial/pkg/class") | Cat:984, Pref:175, Models:181, SettingsActivity.kt:2241-2248 |
| Drawer groups | page link | Opens the Drawer groups page (tabs and folders editor, 3.2); subtitle summarises counts |  | empty (Smart folders may add some) | drawer_groups (string set, encoded "Name/members/order/type/smart/keep/icon...") | Cat:998, Pref:177, Models:184, Models:588-704 |
| Isolate tabs | switch | Isolate tabs: a sideways swipe on the list does not change tab. Summary text: "Prevent changing tabs when swiping sideways". Gating: listed only when its condition holds |  | false | drawer_tabs_no_swipe | Cat:1007, Pref:209, Models:252, Str:455 |
| Loop tabs | switch | Swiping past the last tab lands on the first. Summary text: "Swipe from the last tab to the first". Gating: hidden unless "Isolate tabs" is off; hidden depending on "Drawer style"; listed only when its condition holds |  | false | drawer_tabs_loop | Cat:1016, Pref:210, Models:253, Str:457 |
| Smart folders | switch | Auto-generated drawer folders from app categories (8 categories). Summary text: "Groups apps into folders by their category" |  | true | smart_folders | Cat:1026, Pref:215, Models:265, Str:177 |
| Show folders first | switch | Folder groups draw before apps in the grid; off merges them alphabetically. Gating: hidden unless "Smart folders" is on |  | true | drawer_folders_first | Cat:1032, Pref:214, Models:263, Str:176 |
| Remember position | switch | Keep scroll position across close/reopen |  | false | drawer_remember_position | Cat:1042, Pref:212, Models:257, Str:174 |
| Automatically close | switch | Drawer closes when an app is launched from it (off keeps it open behind the app) |  | false | drawer_auto_close | Cat:1047, Pref:213, Models:260, Str:175 |

### 3.2 Drawer groups page (tabs and folders)

Opened from the App drawer page (`Cat:998-1002`, `ui/settings/groups/*`, intro string `groups_intro` Str:`groups_intro`: "Sort the app drawer your way. A group is a set of apps shown as a tab or as a folder"). Also reachable from a drawer tab's or folder's own menu (`LauncherActivity.kt:3482-3487,4612-4633`, `SettingsActivity.kt:1311-1316`).

- Two kinds of group (`data/Models.kt:578-586` `DrawerGroupType.TAB / FOLDER`): **Tabs** (pages of the drawer you swipe between, e.g. Games) and **Folders** (related apps in one tile in the app list). Lists are separate (`ui/settings/groups/GroupListBuilder.kt:22-40`).
- New tab / New folder sheet with name required (`ui/settings/groups/NewGroupSheet.kt:34-43`); delete tab/folder with Undo (`ui/settings/groups/GroupEditPage.kt:155`, `DrawerGroupsPane.kt:202-203`).
- Per group: name, Show as Tab/Folder, "Put it in" (a folder can sit inside a tab or another drawer folder: `ui/settings/groups/GroupPlacePick.kt:26-57`, `data/TabFolders.kt:3-12`), "Keep apps in main app tab" (`keepInMain`: true/false/null legacy; `Models.kt:596-601`), "Default" tab ("The drawer opens on this tab", `GroupEditPage.kt:101`), Select apps (checklist; option "Hide apps in other groups"), tab icon or folder icon (default glyph/letter, an app's icon, a pack icon or a photo; `ui/TabIconPicker.kt:1-4`, `Models.kt:603-607`).
- Rows drag-reorder (`ui/settings/groups/GroupReorder.kt:13-93`); tabs also reorder by long-press dragging the tab itself in the drawer, All/Work/Private keep their places (`ui/TabReorder.kt:1-10`).
- "Smart" tag on generated folders (`Models.kt:593-594`, Str:`group_smart_tag`).
- Smart folders categories: Games, Entertainment, Photos, Social, News, Travel, Productivity, Finance (`data/AppCategories.kt:7`, `ui/settings/EnumLabels.kt:257-267`); curated package prefix map first, then manifest category (`data/AppCategories.kt:19-22`). Dismissed smart folders are remembered (`smart_folders_dismissed`, `Pref:216`, `data/LauncherPreferences.kt:158-191`).
- Home or dock folder moved into the drawer as a drawer folder (on the main list or held by a tab) or as a tab of its own; apps only, shortcuts/contacts/activities/launcher actions stay on Home (`data/FolderToDrawer.kt:3-10`, strings `move_to_drawer*` Str:`move_to_drawer`).

### 3.3 Drawer capabilities that are not settings rows

- **Styles**: Vertical grid (default), Horizontal pages, List (`ui/DrawerConfig.kt:6-17`, Str:`style_vertical_grid`, `style_paged_grid`, `style_vertical_list`).
- **Sort orders (5)**: Alphabetical, Reverse alphabetical, Newest installed, Most opened, Recently used (`ui/DrawerConfig.kt:20-29`, launch counts and recents in the usage store, max 100 recents `data/LauncherPreferences.kt:36,253-283`). Alphabetical orders get letter sections for the fast scroller (`byName`).
- **Open gesture**: swipe up opens it by default (`gesture/GestureAction.kt:109`); open curve is tuned as a function of pull progress (`ui/DrawerOpenCurve.kt:1-10`); Zoom / Fade transitions open outright instead of following the finger (`ui/Animations.kt:92-107`).
- **Drawer search field**: filters apps with `AppMatcher` (word starts, initials across words, one typo) (`search/AppMatcher.kt:2-8`); can open global search on tap (section 9.4); Paste row in its long-press menu (`LauncherActivity.kt:3096-3123`); keyboard behaviour above; "Search with" provider marks when nothing matches (`ui/SearchMarks.kt:1-17`).
- **App long-press menu in the drawer** (`LauncherActivity.kt:3344-3439`): notification previews (when enabled), Add to Home (not on a locked layout and not for private-space apps), App info, Uninstall (default on), Edit (rename, hide label, icon, shape, style), Hide from drawer / Unhide (default on), optional extra rows chosen in Popup menu items: Show in store, Close app (kills background processes, `KILL_BACKGROUND_PROCESSES` `Manifest:24`), Relaunch, Save APK (`LauncherActivity.kt:3232-3255`, `ui/HypernovaPopupMenu.kt:28-69`), plus up to 4 of the app's own shortcuts (tap pins to home, long-press drags).
- **Drawer folder long-press menu**: Add to Home (copies the folder to Home), Select apps, Edit, Group settings (`LauncherActivity.kt:3470-3487`).
- **All tab menu**: Show hidden apps / Hide hidden apps again, Hide apps (checklist), Group settings (`LauncherActivity.kt:4612-4633`).
- **Tab features**: tab bar top/bottom, Classic or Bubble tabs, label / icon / both, alignment, loop, isolate (no swipe between tabs), default tab, hide All tab; swiping the list drags the neighbouring tab in beside it, committing past 40% width or a 500dp/s fling (`ui/TabSwipeDrag.kt:1-12`).
- **Work tab**: separate tab for a work profile; a pause/resume button on the tab and a "Work apps are paused" card with "Turn on work apps"; paused apps draw greyed (`ui/WorkTabView.kt:1-5`, `ui/PausedIcon.kt:1-6`, `ui/DrawerController.kt:2011-2040`, strings Str:`work_apps_*`). Clone-profile (dual) apps stay on the personal list (`data/WorkProfiles.kt:1-7`).
- **Private tab**: appears with the private space (Android 15+); lock/unlock controls (section 11).
- **Frequent row** above the list shows recently opened apps (`ui/DrawerController.kt:2149-2241`).
- **Fast scroller** with bubble letter (`ui/FastScrollerView.kt:19-26`); tile fitting for a set number of rows (`ui/DrawerTileFit.kt:1-12`).
- **Pull to search** (overscroll past the list end) (`ui/DrawerController.kt:484-600`).
- A "Hypernova Settings" icon is published in every launcher's drawer via an activity-alias and can be hidden like any app (`Manifest:108-123`).

## 4. Folders

### 4.1 Settings rows (Settings > Folders)

| Setting (UI name) | Control | What it does | Choices / range | Default | Stored key | Evidence |
|---|---|---|---|---|---|---|
| Folder preview | choice menu | How member icons are arranged in the folder icon | GRID=Grid; STACK=Stack; FAN=Fan; LINE=Line; RADIAL=Ring; RADIAL_DENSE=Dense ring; GRID_3X3=3 x 3 grid | GRID | folder_preview_style | Cat:1352, Pref:257, Models:357, Str:319 |
| Prioritize first icon | switch | First member drawn large in the folder icon, rest small. Summary text: "The first app large in the folder icon, the rest small" |  | false | folder_prioritize_first | Cat:1357, Pref:258, Models:359, Str:666 |
| Folder icon appearance | dialog | Dialog with a live folder-icon preview: Background shape ("Same as icons" or any icon shape except System default), Accent outline (2dp accent stroke), Match folder window colour, plate Color (any colour + opacity; shown only while not matching the window). OK commits all four. | shape: any IconShape except SYSTEM or "" (same as icons); two switches; colour | shape "", outline false, match window colour false, plate colour "" (see-through white) | folder_icon_shape, folder_icon_outline, folder_match_window_color, folder_plate_color | Cat:1363, Pref:268-271, Models:381-389, SettingsActivity.kt:1728-1823 |
| Badge folders | switch | Folder icons show the summed unread count of their members (needs Notification badges). Gating: greyed with note "Needs notification badges, in Icons & labels" |  | false | folder_badges | Cat:1367, Pref:272, Models:391, Str:1097 |
| Columns | slider | Columns in the open folder (0 = Auto, derived from member count) | 0..6 (Labs big grid: 10) | 0 (Auto) | folder_columns | Cat:1374, Pref:259, Models:361, Str:338 |
| Match desktop icon size | switch | Open-folder icons follow desktop icon size |  | false | folder_match_desktop | Cat:1382, Pref:262, Models:366, Str:720 |
| Icon size | slider | Icon size inside the open folder. Gating: hidden unless "Match desktop icon size" is off | 70..200 step 5 | 1.0 (100%) | folder_icon_scale | Cat:1387, Pref:261, Models:365, Str:669 |
| Icon labels | switch | Labels inside the open folder |  | true | folder_labels | Cat:1396, Pref:240, Models:319, Str:340 |
| Customize labels (Folders) + size, font, shadow, single-line | switch + slider + choice + 2 switches | Per-context label override block (see 2.1) | size 9..18 | inherit desktop labels | label_config (JSON, FOLDER) | Cat:1401, Cat:2068-2128 |
| Even row spacing (Folders) | switch | As the drawer switch (3.1) |  | false | folder_even_rows | Cat:1404, Pref:289, Models:425, Cat:2186-2206 |
| Close after launching | switch | Folder closes after launching a member |  | true | folder_close_on_launch | Cat:1405, Pref:260, Models:362, Str:341 |
| Show folder name | switch | Title text in the open folder window |  | true | folder_show_name | Cat:1410, Pref:263, Models:368, Str:449 |
| Show app count | switch | App count between name and menu button (hidden unless Show folder name is on). Gating: hidden unless "Show folder name" is on |  | false | folder_show_count | Cat:1416, Pref:264, Models:370, Str:450 |
| Window corner radius | slider | Folder window corner radius: edits the FOLDER surface style cornerRadii (all four corners) | 0..32 step 2 | 24 dp when unset | style_config (JSON, FOLDER cornerRadii) | Cat:1421, Pref:281, ui/theme/StyleConfig.kt:32-45 |
| Folder open style | choice menu | Open style: anchored Window card or Full screen sheet | WINDOW=Window; IMMERSIVE=Full screen | WINDOW | folder_mode | Cat:1453, Pref:265, Models:372, Str:327 |
| Window shadow | switch | Drop shadow under the folder card |  | true | folder_shadow | Cat:1457, Pref:266, Models:375, Str:433 |
| Folder scrolling | choice menu | Folder overflow: vertical scroll or horizontal pages | VERTICAL=Vertical; HORIZONTAL=Horizontal pages | HORIZONTAL | folder_scroll | Cat:1462, Pref:267, Models:378, Str:330 |

### 4.2 Folder capabilities that are not settings rows

- **Preview styles (7)**: Grid, Stack, Fan, Line, Ring, Dense ring, 3x3 grid (`ui/FolderIconDrawable.kt:31-47`).
- **Open styles**: anchored Window card or Full screen sheet; the card expands out of the tapped icon (`ui/FolderPopup.kt:29-37`); vertical scrolling or horizontal paging (`ui/PagedGridLayoutManager.kt:1-9`).
- **Nesting**: home and dock folders can hold folders to any depth; a folder never goes inside itself (`data/NestedFolders.kt:3-5`); a folder inside a folder opens in the card's place (`LauncherActivity.kt:4233-4234`). Release notes: "Folders go inside folders on home and in the dock" (`fastlane/metadata/android/en-US/changelogs/30.txt`).
- **Home folder menu** (`LauncherActivity.kt:3561-3588`): Remove (undo), Select apps, Sort (A-Z with undo, `data/FolderSort.kt:3-7`, string `folder_sorted`), Large icon / Normal icon, Move to drawer, Edit, Export PNG (Labs).
- **Folder Edit sheet** (`ui/FolderEditSheet.kt`): name, icon (default / any icon-pack drawable / photo from gallery or files, with Reshape on or off so the picture is drawn as it is), "Swipe to open folder" (tap launches the first app, swipe up opens the folder) and swipe up/down actions (rows hidden on a locked layout, `ui/FolderEditSheet.kt:59-81,130`).
- **Member menu** (`LauncherActivity.kt:4130-4186`): Remove, Widgets, App info, Edit, Move to Home, extra rows, Export PNG, app shortcuts.
- **Reorder inside a folder** by dragging (others shift to make room); dragging past the card edge continues onto the home screen (`ui/FolderReorderDrag.kt:1-28`).
- Apps with swipe actions inside an open folder keep their swipes (`ui/FolderTileSwipeHold.kt:1-14`).
- A folder is removed when it ends up empty; one of two members leaves the other in its place (`LauncherActivity.kt:4144-4155`, `data/LauncherRepository.kt` restore uses `NestedFolders.withEmptyFoldersRemoved`).
- **Folder badges**: sum of unread counts of members (setting above).
- **Private space** opens in a folder-style card styled by the folder settings (`ui/PrivateSpaceCard.kt:1-10`).
- Search can match folder names (setting `Search folders`, section 9).
- Folders have no "hide label" flag; "Folders and launcher actions have no per-item hidden label" (`data/HiddenLabels.kt:7-8`).

## 5. Icons, icon packs, shapes, themes

### 5.1 Settings rows (Settings > Icons & labels, icon part)

| Setting (UI name) | Control | What it does | Choices / range | Default | Stored key | Evidence |
|---|---|---|---|---|---|---|
| Reshape legacy icons | choice menu | Legacy (non-adaptive) icons: Off / rescale only / rescale and bake a background plate | OFF=Off; AUTO=Rescale only; ON=Rescale and add background | ON | reshape_legacy | Cat:1476, Pref:242, Models:325, Str:660 |
| Normalize icon size | switch | Shrink large non-adaptive icons to Material guidelines (hidden while Reshape legacy is not Off). Summary text: "Scale large icons down to match Material guidelines". Gating: hidden depending on "Reshape legacy icons" |  | true | icon_normalization | Cat:1482, Pref:243, Models:329, Str:663 |
| Icon shadow | switch | Drop shadow outside icons |  | true | icon_shadow | Cat:1491, Pref:244, Models:332, Str:286 |
| Mark icons with swipe actions | switch | Short bar under icons that carry a swipe action |  | true | icon_swipe_indicator | Cat:1496, Pref:246, Models:338, Str:291 |
| Themed icons | switch | Draw adaptive icons monochrome layer, palette-tinted (listed on Android 13+ only). Gating: listed only when its condition holds |  | false | themed_icons | Cat:1501, Pref:247, Models:340, Str:1098 |
| Generate missing themed icons | switch | Synthesize a monochrome layer for apps that ship none (Android 13+). Gating: hidden unless "Themed icons" is on; listed only when its condition holds |  | true | themed_icons_autogen | Cat:1508, Pref:248, Models:343, Str:533 |
| Icon pack | row/dialog (sheet) | Sheet listing installed icon packs, each with a strip of 5 sampled icons; first entry "System default". Packs are found by the theme actions ADW (org.adw.launcher.THEMES), GO (com.gau.go.launcherex.theme), Nova (com.novalauncher.THEME) and Apex (category com.anddoes.launcher.THEME) (data/IconPackRepository.kt:498-506, Manifest:78-91). Toast "No icon packs installed" when none. | "" (System default) or a pack package name | "" = System default | icon_pack | Cat:1514, Pref:166, Models:169, SettingsActivity.kt:2340-2364 |
| Icon shape | row/dialog (sheet) | Sheet of every shape drawn as itself; Custom opens a per-corner editor (4 corners, radius stepper step 5, cut type Round / Squircle / Cut) and only OK commits. Shape applies to every icon unless an app overrides it. | SYSTEM (default), CIRCLE, SQUIRCLE, ROUNDED_SQUARE, SQUARE, TEARDROP, HEXAGON, PEBBLE, VESSEL, PENTAGON, HEXAGON_ROUNDED, HEPTAGON, OCTAGON, CROP, FLOWER, PLATFORM, CUSTOM (17) | SYSTEM; custom spec "" = 25% round | icon_shape, icon_shape_custom | Cat:1526, Pref:168-169, Models:171-173, data/IconShape.kt:10-27, SettingsActivity.kt:1499-1610, data/CustomShapeSpec.kt:8 |
| Glass background | choice menu | Icon backgrounds as glass: an adaptive icon's background layer (or the plate Reshape legacy bakes) becomes a translucent tinted pane with sheen, glow and lit rim; Frosted adds grain, Clear is nearly transparent, Smoked is dark glass (data/IconGlass.kt:3-27). Also applies to folder icons and both search bars. | OFF=Off; FROSTED=Frosted; CLEAR=Clear; SMOKED=Smoked | OFF | icon_glass | Cat:1531, Pref:245, Models:334, Str:287 |
| Reset custom icons | row/dialog | Dialog with a tick per kind that has custom icons (Drawer apps, Apps on the home screen, Folders and tabs, Shortcuts and contacts) with counts; ticked kinds go back to the default, with any per-item shape or style; names, hidden labels, swipe actions and icon sizes stay. Only Drawer apps starts ticked. |  | n/a (action) | n/a (edits per-item overrides) | Cat:1537, SettingsActivity.kt:1984-2040, data/CustomIcons.kt:1-12 |

### 5.2 Icon capabilities that are not settings rows

- **Reshape legacy icons** default is ON (rescale and add a background plate) (`Models:325`); the older `icon_normalize` flag is only read as a fallback when the new value is empty (`data/IconRenderer.kt:27-36`).
- **Icon pack format parsed** (`data/IconPackRepository.kt:21-37,173-220`): `appfilter.xml` `item` (component to drawable), `calendar` (dynamic date icons, drawable name prefix + day of month 1..31), `iconback`, `iconmask`, `iconupon`, `scale factor`; a pack that changes by night/day follows the launcher's theme (`:95-115`); several iconbacks are spread over unthemed apps by component (`:547-556`); packs can be browsed drawable by drawable (`:377-427`).
- **Apply from the icon pack's own app**: the exported `ApplyIconPackActivity` answers `com.hypernova.launcher.APPLY_ICON_THEME`, `com.anddoes.launcher.SET_THEME` and `org.adw.launcher.SET_THEME`, accepts only packages that advertise a theme action and asks the user to confirm (`ApplyIconPackActivity.kt:9-30`, `Manifest:232-250`, strings `icon_pack_apply*`).
- **Apps' own date icons**: activities that declare `<package>.dynamic_icons` (Google Calendar style) show the day's drawable (`data/DynamicAppIcons.kt:8-12`).
- **Per-app Edit sheet** (`ui/AppEditSheet.kt:15-75`, `Models.kt:112-136` `AppOverride`): custom name, Hide label, icon shape (default or any of the 17), icon variant (Default / Themed one-colour on a tinted plate even with themed icons off / Original unshaped; strings `variant_*_hint` Str:`variant_default_hint`), icon from any installed icon pack / another app's icon / a gallery photo / a file (centre-cropped, stored as base64 PNG so backups carry it), live preview and "Save N changes". Drawer edits apply to placed copies unless the copy has its own edit (`data/AppItemEdits.kt`).
- **Folder / launcher-action icons** can be pack drawables or photos with Reshape on/off (`Models:84-98`, `ui/FolderEditSheet.kt:184-204`).
- **Themed icons** (Android 13+): system monochrome layer tinted from the palette; optional generation of a monochrome layer for apps without one (`data/ThemedIconPainter.kt`, `data/ThemedGlyph.kt`, `data/ThemedPlate.kt`, Cat:1501-1513).
- **Normalize icon size**: shrinks non-adaptive icons so their visible area keeps within the Material guideline (round about 66% of the box, square about 65%) and never enlarges (`data/IconNormalizer.kt:8-15`).
- **Icon rendering extras**: baked-backing detection so glass can replace a tile (`data/BakedBacking.kt:15-33`), legacy glass (`data/LegacyGlass.kt:13-19`), picture-frame detection for contact photos on shortcuts (`data/PictureFrame.kt:6-11`), rendered icons cached on disk per icon configuration (`data/IconDiskCache.kt:1-14`), icon search inside the picker (`data/IconSearch.kt`).
- **Size**: one icon size on home, dock and drawer (release note in `changelogs/30.txt`); a cell too small shrinks the icon and the Icon size row shows "Icons are at the largest this grid fits" (`ui/IconFitRoom.kt:1-12`, Str:`icon_size_fitted`).
- **Labs** icon tools: Export icons (zip of PNGs plus `appfilter.xml`), Clear icon cache, Show component name (section 17).

## 6. Labels and fonts

### 6.1 Rows

| Setting (UI name) | Control | What it does | Choices / range | Default | Stored key | Evidence |
|---|---|---|---|---|---|---|
| Icon labels (desktop) | Label card on Home screen > Layout | Show/hide desktop icon labels | on / off | true | show_labels | Cat:412-435, Pref:163, Models:163, Str:`label_group` |
| Size (label) | slider in the Label card | Label text size | 9..18 sp | 12 | label_size | Cat:416-419, Pref:235, Models:311, Str:`label_card_size` |
| Font (label) | choice in the Label card | Typeface of labels | DEFAULT = sans-serif, CONDENSED = sans-serif-condensed, SERIF, MONOSPACE | DEFAULT | label_font | Cat:420-425, Pref:286, Models:413, ui/LabelStyler.kt:18-44, Str:`font_default` |
| Shadow (label) | switch in the Label card | Label text shadow | on / off | false | label_shadow | Cat:426-427, Pref:238, Models:317 |
| Single line (label) | switch in the Label card | One line everywhere; "a wrapped name reads as a broken word" | on / off | true | label_single_line | Cat:428-429, Pref:287, Models:417 |
| Label color | colour sheet | Label colour (any colour and opacity; Default = white) | curated Default, White, Black, Red, Orange, Yellow, Green, Cyan, Blue, Purple or any hex + opacity | "" = white | label_color | Cat:1561, Cat:331-342, Pref:237, Models:316 |
| Customize labels (Dock / App drawer / Folders) | switch + 4 fields | Per-surface overrides of size, font, shadow, single-line; off keeps the values | size 9..18, font, shadow, single-line | inherit | label_config (JSON) | Cat:2068-2128, ui/LabelConfig.kt:9-14, Pref:236 |
| Even row spacing (Drawer / Folders) | switch | Rows reserve room for a second label line | on / off | false | drawer_even_rows, folder_even_rows (legacy label_even_rows) | Cat:2186-2206, Pref:288-290, Models:423-425 |
| Icon labels (Dock / Drawer / Folders) | switch | Own labels switch per surface (drawer hides it in List style) | on / off | dock false, drawer true, folder true | dock_labels, drawer_labels, folder_labels | Cat:701,882,1396, Models:219,318,319 |
| Hide label (per app / shortcut) | switch in Edit sheet | Hides one app's or shortcut's label on every surface it draws (drawer entry or a placed copy) | per item | false | in app_overrides / item (`AppOverride.hideLabel`) | Models:112-122, ui/AppEditSheet.kt:79-83, data/AppItemEdits.kt |
| Rename app / shortcut | text field in Edit sheet | Custom label for an app (drawer) or a placed copy; also names folders and launcher-action icons | text | app's own name | in app_overrides / item label | Models:117-120, ui/AppEditSheet.kt:15-20 |
| Reset hidden labels | row/dialog | Every app and shortcut with a hidden label shows it again; names, icons and swipe actions stay | action | n/a | n/a | Cat:1563, SettingsActivity.kt:2059-2070, data/HiddenLabels.kt:1-8 |
| Label text fitting | automatic | Label font shrinks to fit and drops to one line when the row is too short | n/a | n/a | n/a | LauncherActivity.kt:5000-5008, ui/DrawerTileFit.kt:1-12 |
| Onboarding "Name your apps" | wizard step | Standard / Narrow / Serif / Mono / Hidden lettering in one tap | 5 choices | Standard | writes label_font + show_labels | onboarding/OnboardingChoices.kt:127-148, Str:`onboarding_names_*` |

## 7. Gestures and actions

### 7.1 Home-screen gestures (Settings > Gestures)

Every gesture stores its binding in one string-set pref `gesture_bindings` as `GESTURE:ACTION` or `GESTURE:ACTION:payload:label` (`gesture/GestureAction.kt:124-149`, `Pref:176`, `Models:182`). One row per gesture shows the bound action (an app / shortcut shows its name) and opens the action picker (`Cat:213-221`, `SettingsActivity.kt:568-572`). A warning row "Needs the accessibility service" appears when a bound action needs it and the service is off (`Cat:1736-1744`).

| Gesture (UI name) | Enum | Default action | How it is recognised | Evidence |
|---|---|---|---|---|
| Swipe up | SWIPE_UP | Open app drawer | One finger, travel at least 3x touch slop, mostly vertical (bias 1.2); fires mid-stream as the finger crosses the distance and cancels the views under it; skipped when the pager turned a page, when an icon with its own swipe claimed the direction, or from the system gesture strip | gesture/GestureAction.kt:109; gesture/HomeGestureDetector.kt:268-282,333-341; Cat:1746 |
| Swipe down | SWIPE_DOWN | Expand notifications | As swipe up; optional haptic tick when it pulls the shade | gesture/GestureAction.kt:110; Cat:1747, Cat:1749-1757; ui/ActionRunner.kt:54-70 |
| Swipe left | SWIPE_LEFT | Nothing | Only fires when the pager cannot scroll further that way (edge page, infinite scroll off); row hidden and replaced by a notice while Infinite scroll is on | gesture/HomeSwipeClassifier.kt:29-36; Cat:1761-1770, Str:`gesture_left_right_conflict_summary` |
| Swipe right | SWIPE_RIGHT | Nothing | Same | same |
| Double tap | DOUBLE_TAP | Nothing | Two taps on empty home screen only (not on an icon, folder or widget); decided on the second tap's lift so it can become a double-tap swipe | gesture/HomeGestureDetector.kt:80-120; Cat:1771 |
| Double tap & swipe up | DOUBLE_TAP_SWIPE_UP | Nothing | Second tap turns into an upward swipe | gesture/HomeGestureDetector.kt:103-112; Cat:1772 |
| Double tap & swipe down | DOUBLE_TAP_SWIPE_DOWN | Nothing | Second tap turns into a downward swipe | same; Cat:1773 |
| Pinch in | PINCH_IN | Nothing | Two-finger scale factor below 0.82 (quick-scale disabled) | gesture/HomeGestureDetector.kt:133-148,336; Cat:1775 |
| Pinch out | PINCH_OUT | Nothing | Scale factor above 1.22 | same, :337; Cat:1776 |
| Two-finger swipe up | TWO_FINGER_SWIPE_UP | Nothing | Midpoint of two fingers moves at least the swipe distance up | gesture/HomeGestureDetector.kt:221-230; Cat:1777 |
| Two-finger swipe down | TWO_FINGER_SWIPE_DOWN | Nothing | Same, down | same; Cat:1778 |
| Two-finger rotate clockwise | TWO_FINGER_ROTATE_CW | Nothing | Pointer angle changes by more than 25 degrees while the distance stays within 0.8-1.25 of its start | gesture/HomeGestureDetector.kt:196-213,338-340; Cat:1779 |
| Two-finger rotate counter-clockwise | TWO_FINGER_ROTATE_CCW | Nothing | Same, other way | same; Cat:1780 |

The 13 gestures are `gesture/GestureAction.kt:3-20`; defaults `:108-122`; UI labels `ui/settings/EnumLabels.kt:44-58`. The detector observes the touch stream and consumes nothing, apart from reporting a mid-stream vertical swipe so the activity can take the rest of the stream (`gesture/HomeGestureDetector.kt:12-20`).

### 7.2 Home button (same page, groups Home button and Lock screen)

| Setting (UI name) | Control | What it does | Choices / range | Default | Stored key | Evidence |
|---|---|---|---|---|---|---|
| Home button action | row/dialog (action picker) | What a Home press does when the launcher is already showing. Picker offers Nothing, Open search, Open app drawer, Expand notifications, Go to home page, any app (hidden ones too) or one of its shortcuts (nothing that needs the accessibility service). Stored as GestureAction name plus optional payload/label; the legacy homeSearch boolean is mirrored (Cat:1783-1784, SettingsActivity.kt:1490-1495) | NONE, OPEN_SEARCH, OPEN_DRAWER, EXPAND_NOTIFICATIONS, DEFAULT_PAGE, LAUNCH_APP, LAUNCH_SHORTCUT | OPEN_DRAWER | home_button_action (+ legacy home_search) | Cat:1785, Pref:316-317, Models:478-483, gesture/GestureAction.kt:75-97, LauncherActivity.kt:2860-2862 |
| Only on the home page | switch | On: first Home press returns to the main page, second runs the action. Off: action runs immediately. Gating: hidden depending on "Home button action" |  | true | home_button_on_main_page | Cat:1792, Pref:318, Models:487, Str:950 |
| Return to default page | switch | Home from an app / screen off goes to the default page; off keeps the page left. Summary text: "Home from an app or after the screen turns off goes to the default page" |  | true | home_return_to_default_page | Cat:1800, Pref:319, Models:490, Str:951 |
| Screen lock method | row/dialog | Chooses how Lock screen locks: the accessibility service (default) or device admin. Choosing Device admin first shows a note ("Device admin locks instantly, but biometric unlock is disabled right after; turn admin off before uninstalling") then the system admin screen; the method is kept only once the admin is really on. A "Device admin is off" warning row shows while the method is Device admin and it is inactive. | ACCESSIBILITY=Accessibility service; DEVICE_ADMIN=Device admin | ACCESSIBILITY | lock_method | Cat:1807-1826, Pref:249, Models:345, SettingsActivity.kt:1825-1862, data/SettingEnums.kt:36-42 |

Home-press page behaviour is at `LauncherActivity.kt:1003-1010,2860-2898`.

### 7.3 Every `GestureAction` value (21)

`GestureAction` enum at `gesture/GestureAction.kt:27-62`; the dispatcher is `ActionRunner.run` (`ui/ActionRunner.kt:75-158`), shared by gestures, the Home button, launcher-action icons on the desktop, icon swipes and feed-card targets (`ui/ActionRunner.kt:25-28`). "Gesture picker" = offered in the gesture picker (`GestureDefaults.pickerActions`, `GestureAction.kt:155-158`); "Icon swipe" = `ActionShortcut.choices` plus Jump to page (`LauncherActivity.kt:4087-4093`); "Home icon" = Launcher action rows of the add-to-home sheet (`ui/WidgetPickerGroups.kt:266`, `gesture/ActionShortcut.kt:34-50`); "Home button" = `HomeButtonAction.choices` (`GestureAction.kt:84-89`).

| Value | UI label (strings.xml) | Payload | Gesture picker | Icon swipe | Home icon | Home button | Needs | What it does (ActionRunner) |
|---|---|---|---|---|---|---|---|---|
| NONE | Nothing | none | as "Nothing" row | yes | no | yes | - | Does nothing; the gesture falls through (ActionRunner.kt:77) |
| OPEN_DRAWER | Open app drawer | none | yes | yes | yes | yes | - | Opens the drawer (ActionRunner.kt:78-81) |
| EXPAND_NOTIFICATIONS | Expand notifications | none | yes | yes | yes | yes | EXPAND_STATUS_BAR permission (Manifest:4) | Calls hidden StatusBarManager.expandNotificationsPanel / expand by reflection (LauncherActivity.kt:2698-2730) |
| OPEN_SETTINGS | Open launcher settings | none | yes | yes | yes | no | - | Starts SettingsActivity (ActionRunner.kt:86-89) |
| LOCK_SCREEN | Lock screen | none | yes | yes | yes | no | Accessibility service (GLOBAL_ACTION_LOCK_SCREEN) or Device admin (force-lock, `lockNow`) per Screen lock method; explains and offers the way there if missing | ActionRunner.kt:206-214, HypernovaAccessibilityService.kt:41, HypernovaDeviceAdmin.kt:22-26 |
| DEFAULT_PAGE | Go to home page | none | yes | yes | yes | yes | - | Shows the default page and the main dock page (ActionRunner.kt:91-96) |
| OPEN_SEARCH | Open search | none | yes | yes | yes | yes | - | Opens the search overlay (ActionRunner.kt:97-100) |
| RECENTS | Recent apps | none | yes | yes | yes | no | Accessibility service (GLOBAL_ACTION_RECENTS) | HypernovaAccessibilityService.showRecents (ActionRunner.kt:105) |
| QUICK_SETTINGS | Quick settings | none | yes | yes | yes | no | Accessibility service (GLOBAL_ACTION_QUICK_SETTINGS) | ActionRunner.kt:106, HypernovaAccessibilityService.kt:45 |
| ASSISTANT | Assistant | none | yes | yes | yes | no | an assistant app | Starts ACTION_ASSIST; toast "No assistant app available" (ActionRunner.kt:107-111) |
| LAUNCH_APP | Launch app | pkg/cls@userSerial | via Apps tab | via Apps tab | n/a | via Apps tab | - | Launches the app in that profile (ActionRunner.kt:112-115,162-168) |
| LAUNCH_SHORTCUT | Launch shortcut | pkg\|shortcutId@userSerial | via Apps tab (an app's shortcut) | same | n/a | same | default home app (shortcut queries need it) | Starts that app shortcut (ActionRunner.kt:116-119,171-177) |
| TOGGLE_STATUS_BAR | Toggle status bar | none | yes | yes | yes | no | - | Flips the Hide status bar setting (ActionRunner.kt:124-127) |
| TOGGLE_DOCK | Toggle dock | none | yes | yes | yes | no | - | Hides/shows the dock (ActionRunner.kt:128-131) |
| JUMP_TO_PAGE | Jump to page | 0-based page index | yes (asks which page) | yes | no (payload action) | no | - | Shows that page (ActionRunner.kt:132-137; picker `ui/ActionPickerSheet.kt:194-196,248-256`) |
| DESKTOP_PREVIEWS | Desktop previews | none | yes | yes | yes | no | - | Opens the page-thumbnail overlay (ActionRunner.kt:138-141) |
| OPEN_FEED | Feed page | none | yes | yes | yes | no | feed switched on (else toast "Enable the feed page in Settings first") | Opens the feed (ActionRunner.kt:142-149) |
| VOICE_SEARCH | Voice search | none | yes | yes | yes | no | a voice/search app | Tries ACTION_WEB_SEARCH, ACTION_VOICE_COMMAND, ACTION_ASSIST in turn; toast "No voice search app found" (ActionRunner.kt:150-153,181-194) |
| PRIVATE_SPACE | Private space | none | yes, only on a phone with a private space | yes (same filter) | yes (same filter) | no | Android 15+ private space, ACCESS_HIDDEN_PROFILES (Manifest:14) | Opens the private-space card, unlocking first (ActionRunner.kt:154-157, ui/PrivateSpaceCard.kt:1-10, `ActionShortcut.offered` GestureAction/ActionShortcut.kt:54-55) |
| LAUNCH_INTENT | (label of Launch shortcut) | intent URI | via Shortcuts tab | via Shortcuts tab | n/a | via Shortcuts tab | CALL_PHONE for direct-dial (ACTION_CALL) shortcuts, asked at first tap (LauncherActivity.kt:3180-3185, Manifest:21) | Fires an intent an app's shortcut screen made (direct dial, a Maps route) (ActionRunner.kt:120-123) |
| SEARCH_QUERY | (label of Open search) | the query | never | never | never | never | - | Re-runs a saved query in search; executable but no UI in the source creates one (see section 19) (ActionRunner.kt:101-104, GestureAction.kt:59-62) |

### 7.4 Action targets (what the picker can bind)

`ui/ActionPickerSheet.kt:36-74` is the picker for gestures, the Home button and icon swipes: a search field over three tabs (a feed card uses an apps-only variant).

- **Tab "Hypernova" (launcher actions)**: "Nothing" first, then the actions in the table for that context (`:183-201`). Each row is drawn as the tile the action gets as a home icon (`ui/ActionIcons.kt`).
- **Tab "Apps"**: every app including hidden ones; an app with shortcuts asks "app itself or one of its shortcuts" (`:203-228`). Payload carries the profile (`@userSerial`), so a swipe can open a work app from a personal icon (`LauncherActivity.kt:4108-4113`).
- **Tab "Shortcuts"**: every exported `ACTION_CREATE_SHORTCUT` activity of other apps (an app's own shortcut screen: direct dial, a Maps route, a Gmail label); the app's screen runs and its answer becomes a pinned-shortcut target or a legacy intent (`:230-246`, `SettingsActivity.kt:264-281`, `ui/CreatedShortcuts.kt`).
- **Jump to page**: a list "Page 1..N" (`:248-256`).
- Launcher actions can be placed as **home icons** (draggable or tapped rows in the add sheet) and are stored as `hypernova://action/<ACTION>[?p=<payload>]` (`gesture/ActionShortcut.kt:11-28`); an icon can be renamed and re-iconed (`LauncherActivity.kt:3711-3718`).
- Any exported activity of any installed package, as a home icon (Activities picker, `ui/ActivitiesPickerSheet.kt:43`, `data/ActivityCatalog.kt:13-18`).

### 7.5 Foreign launcher actions mapped on import

Nova-style launcher actions found in a foreign layout are mapped to these `GestureAction`s (`data/imports/LayoutConverter.kt:287-304`): APP_DRAWER, APP_SEARCH, TEXT_SEARCH, EXPAND_STATUS_BAR, EXPAND_STATUS_SETTINGS_BAR, SHOW_RECENT_APPS, SHOW_PREVIEWS, SCREEN_OFF, GOTO_DEFAULT_SCREEN, TOGGLE_DOCK, TOGGLE_STATUS_BAR, ASSIST; any name ending `_SETTINGS` maps to Open launcher settings.

## 8. Per-icon swipes and other swipe gestures

### 8.1 Per-icon swipe up / swipe down

- **Data**: `LauncherItem.swipeAction` + `swipeLabel` (up) and `swipeActionDown` + `swipeLabelDown` (down), plus `swipeToOpen` for folders (`data/Models.kt:66-75`). Targets are stored as app `pkg/cls@serial`, shortcut `pkg|id@serial`, action URI `hypernova://action/...` or an intent URI (`LauncherActivity.kt:4083-4087`, `:5155-5180`).
- **Where set**: the Edit sheet of a home / dock / folder app or shortcut (rows "Set swipe up action" / "Set swipe down action", `ui/AppEditSheet.kt:51-55,93-100`), a launcher-action icon's edit, a folder's Edit (also "Swipe to open folder": tap launches the first app, swipe up opens the folder, `ui/FolderEditSheet.kt:59-81`). Rows are hidden on a locked layout (`LauncherActivity.kt:3660`, `ui/FolderEditSheet.kt:73`).
- **Targets offered**: 16 launcher actions (the 15 `ActionShortcut.choices` + Jump to page), any app, any app's shortcut, any app's shortcut screen (`LauncherActivity.kt:4087-4125`; action list in section 7.3).
- **Behaviour**: decided as soon as the finger crosses the home swipe distance (not on lift), both directions independent, with a haptic tick; it cancels the icon's own press and claims the direction from the home swipe detector and the drawer pull so one flick runs one action (`LauncherActivity.kt:5051-5142`, `gesture/HomeGestureDetector.kt:247-255`). Works inside an open folder (`ui/FolderTileSwipeHold.kt:1-14`, `LauncherActivity.kt:5063`).
- **Indicator**: setting "Mark icons with swipe actions" draws a short bar under icons that have one (`Cat:1496`, `LauncherActivity.kt:4951`, `ui/SwipeIndicatorDrawable.kt`).
- Backed up with the layout (fields of `LauncherItem`).

### 8.2 Other swipe-style interactions

| Interaction | What it does | Evidence |
|---|---|---|
| Swipe up on empty home | Pulls the drawer in under the finger (Slide up) or opens it outright (Zoom / Fade); optional arrow hint above the dock and haptic tick | ui/DrawerOpenCurve.kt:1-10, Cat:800-821, ui/Animations.kt:92-107 |
| Side-edge swipe | Flips the home page (left edge also opens the feed) | ui/HomeEdgeSwipes.kt:1-10 |
| Feed left-edge swipe | Opens the feed page (setting Open with a left-edge swipe) | Cat:1271, ui/FeedController.kt:46 |
| Drawer tab swipe | Sideways swipe on the list follows the finger into the neighbouring tab (40% of width or 500 dp/s fling), optional loop / isolate | ui/TabSwipeDrag.kt:1-12, Cat:1007-1021 |
| Dock page swipe | Sideways swipe on a paged dock changes dock page; the dock claims the lift from the home swipe detector | ui/DockPages.kt:1-12, gesture/HomeGestureDetector.kt:249-255 |
| Folder page swipe | Horizontal folder paging (Folder scrolling = Horizontal pages) | ui/PagedGridLayoutManager.kt:1-9 |
| Folder / private-space card close | The card is a window of its own: a press outside it, including the system's home swipe starting at the screen edge, closes it, and that press counts as the close so the Home button action does not also run | ui/CardSwipeClose.kt:1-8 |
| Pull to search | Overscroll past the end of the drawer list opens search | Cat:903, ui/DrawerController.kt:484-600 |
| Page transitions while swiping | 16 scroll effects (section 1) | ui/PageTransformers.kt:11-27 |

## 9. Search

### 9.1 Global search settings (Settings > Search)

| Setting (UI name) | Control | What it does | Choices / range | Default | Stored key | Evidence |
|---|---|---|---|---|---|---|
| Web search engine | choice menu | Web fallback engine (Custom asks for its URL first) | GOOGLE, DUCKDUCKGO, BRAVE, BING, ECOSIA, STARTPAGE, QWANT, YAHOO, YANDEX, KAGI, CUSTOM (11) | GOOGLE | search_web_provider | Cat:1060, Pref:298, Models:438, search/WebSearchProvider.kt:9-37 |
| Search URL | row/dialog | Edit the Custom engine URL (must be http/https with a host; %s marks the query, else the query is appended); shown only while the engine is Custom. Dialog "Custom search engine". Gating: listed only when its condition holds |  | (empty string) | search_web_custom_url | Cat:1070, SettingsActivity.kt:1414-1439, search/WebSearchProvider.kt:46-86 |
| Search contacts | switch | Contacts as search results (needs READ_CONTACTS; asked when switched on) |  | false | search_contacts | Cat:1076, Pref:300, Models:441, Str:808 |
| Search app shortcuts | switch | App shortcuts as search results |  | true | search_shortcuts | Cat:1084, Pref:301, Models:442, Str:809 |
| Search folders | switch | Home and drawer folder names as search results |  | false | search_folders | Cat:1089, Pref:302, Models:445, Str:526 |
| Search your cards | switch | Custom cards matched by name and shown as full cards |  | true | search_cards | Cat:1094, Pref:306, Models:456, Str:1020 |
| Calculator | switch | Calculator and unit-conversion microresults |  | true | search_calculator | Cat:1099, Pref:307, Models:457, Str:810 |
| Search hidden apps | switch | Apps hidden from the drawer still appear in search. Summary text: "Hidden apps will appear in search results" |  | false | search_hidden_apps | Cat:1104, Pref:308, Models:459, Str:811 |
| Search provider chips | row/dialog | Checklist of the "Search with" chips shown when a query finds nothing locally | PLAY_STORE, MAPS, YOUTUBE, WIKIPEDIA, SPOTIFY, GOOGLE | "" = Play Store, Maps, YouTube, Wikipedia; NONE hides the row | search_chips | Cat:1110, Pref:315, Models:477, SettingsActivity.kt:2201-2221, search/WebSearchProvider.kt:91-160 |
| Search window style | choice menu | Search opens full screen (Immersive) or as a floating card (Window) | IMMERSIVE=Immersive; WINDOW=Window | IMMERSIVE | search_window_mode | Cat:1124, Pref:303, Models:448, Str:534 |
| Limit apps to one row | switch | App results in one horizontally scrolling row. Summary text: "App results in one row that scrolls sideways" |  | true | search_apps_one_row | Cat:1135, Pref:304, Models:451, Str:537 |
| Show "Search" text | switch | Show the "Search" text in the empty search window field |  | true | search_window_hint | Cat:1141, Pref:311, Models:466, Str:830 |
| Contact card view | switch | Contacts as cards with call/message actions (hidden unless Search contacts is on). Gating: hidden unless "Search contacts" is on |  | true | search_contact_cards | Cat:1146, Pref:305, Models:454, Str:541 |
| Private keyboard mode | switch | Sets IME_FLAG_NO_PERSONALIZED_LEARNING on the search field. Summary text: "Asks the keyboard not to learn from your searches" |  | true | search_private_keyboard | Cat:1151, Pref:310, Models:463, Str:813 |

### 9.2 What search does (code)

- **Two-tier fan-out** (`search/SearchOrchestrator.kt:12-90`): the immediate tier (apps, calculator, web fallback) runs synchronously on every keystroke; the async tier (app shortcuts, contacts; binder / content-provider backed) runs in a cancel-and-restart coroutine and re-delivers the merged list. Results are sectioned. Per-provider switches: calculator, shortcuts, folders, cards, contacts (`ui/SearchController.kt:449-456`).
- **Result kinds** (`search/SearchProvider.kt:13-60`): app (with bold match ranges), app shortcut (with the app's name under it), contact, folder (workspace folder item, drawer folder group, or the private space row), custom card (drawn as the full card), calculation, web row, provider chips.
- **App matching** (`search/AppMatcher.kt:2-8`): prefix at any word ("cal" finds Google Calendar), across word starts ("ym" finds YouTube Music), one typo ("pla" finds Olauncher); tiers rank results.
- **Calculator** (`search/Calculator.kt:1-4`): arithmetic ("5*8+2") and unit conversions ("12 km to mi", "100 f in c"); tapping a result copies it ("Copied to clipboard", Str:`copied_to_clipboard`).
- **Contacts** (`search/ContactSearchProvider.kt:1-6`, `search/ContactRanking.kt:1-9`): the provider's own filter (name, nickname, organization) with READ_CONTACTS; exact whole-name matches first, then matcher tiers, starred first, then alphabetical; circular photo or letter tile; contact cards offer Call and Message (`search/SmsApps.kt:1-6` lists SMS apps other than the default for the Message action).
- **App shortcuts** (`search/ShortcutSearchProvider.kt:1-14`): shortcuts of top matching apps whose label contains the query, plus any searchable app's shortcut found by its own name (a chat contact); only for the default home app.
- **Folders and private space** (`search/FolderSearchProvider.kt:1-5`, `search/PrivateSpaceSearchProvider.kt:1-8`): the private-space row is the way back to a space the system hides while locked.
- **Cards** (`search/CardSearchProvider.kt:1-5`): enabled named custom cards.
- **Web fallback**: "Search <engine> for "<query>"" opens the engine in the browser (`search/WebSearchProvider.kt:46-86`).
- **Provider chips ("Search with")**: Play Store (market:// with a web fallback), Maps (geo: with web fallback), YouTube, Wikipedia, Spotify, Google (`search/WebSearchProvider.kt:91-160`, `ui/SearchMarks.kt:1-17`); the same row appears in the drawer filter when nothing matches.
- **Recent searches**: last 8 queries, newest first, case-insensitive dedupe, stored device-locally (usage store), listed when the field is empty; tap re-runs, long-press removes one, header has Clear (`data/LauncherPreferences.kt:38,204-227`, `ui/SearchResultsAdapter.kt:605-640,679-690`, Str:`search_recent_header`). Not touched by backups or Reset (`data/LauncherPreferences.kt:204-205`, `data/UsageStore.kt:15-21`).
- **Zero-query state**: a frequent-apps strip and "suggested shortcuts" pills (the first shortcuts of the up to 8 most-launched apps, up to 12 pills, launchers excluded) (`ui/FrequentAppsRowView.kt:1-5`, `ui/SuggestedShortcuts.kt:1-12,45-72`, `ui/SearchController.kt:657`).
- **Window modes**: Immersive (full screen) or Window (floating rounded card) (`data/SettingEnums.kt:44-50`).
- **Enter** opens the first openable row (app, folder, shortcut, contact) (`search/SearchProvider.kt:49-60`).
- **Voice**: the search bars' mic listens itself and types what it hears, falling back to the phone's voice web search (`ui/VoiceSearch.kt:1-8`); action Voice search (section 7.3).
- **Hidden apps in search**: off by default (setting above); a hidden app found there gets Unhide in its menu (`LauncherActivity.kt:3381-3390`).
- **Private keyboard mode** = `IME_FLAG_NO_PERSONALIZED_LEARNING` (`Models:461-463`).
- Search results are drag sources: apps, shortcuts, folders can be long-pressed into a menu or dragged to Home (`LauncherActivity.kt:3530-3551`).

### 9.3 Desktop search bar page (Settings > Home screen > Desktop search bar; also its own long-press menu)

All values live in one JSON pref `search_bar_config` (`Pref:320`, `ui/SearchBarConfig.kt:35-150`); an empty string decodes to defaults "no desktop bar, drawer field visible". A fresh install seeds `DOCK_BELOW` placement with a shadow, a Voice button and no "Search" text (`ui/SearchBarConfig.kt:67-73`).

| Setting (UI name) | Control | What it does | Choices / range | Default (JSON field) | Evidence |
|---|---|---|---|---|---|
| Placement | choice menu | Where the bar sits | None; Above dock; Below dock; Always show at bottom (PERSISTENT, stays when the dock is off); Always show at top (pinned under the status bar on every page). WIDGET is declared but never offered here | NONE (`desktop.placement`) | Cat:372-382,1169; ui/SearchBarConfig.kt:12-23 |
| Corner radius | slider | Pill radius | 0..24 dp step 2 | 24 (`radius`) | Cat:1171; SearchBarConfig.kt:35-62 |
| Opacity | slider | Background opacity | 0..100% step 5 | 100 (`alpha`) | Cat:1178 |
| Glass background | choice menu | The pill as the icons' glass; replaces wireframe and shadow while on | Off, Frosted, Clear, Smoked | OFF (`glass`) | Cat:1185, SearchBarConfig.kt:35-62 |
| Wireframe style | switch | Outline only, no fill ("Only an outline, with no fill") | on/off | false (`wireframe`) | Cat:1192 |
| Shadow | switch | Drop shadow | on/off | false (`shadow`) | Cat:1198 |
| Show "Search" text | switch | The text beside the magnifier | on/off | true (`hint`); fresh install false | Cat:1203 |
| Buttons | 5 switches | Buttons at the bar's right end, shown in the order they were turned on | Date, Assistant, App store (any store that opens market:// links, `ui/AppStores.kt:1-5`), Voice search, Settings | none (`chips`); fresh install Voice | Cat:1208-1210, ui/SearchBarButtons.kt:26-62 |
| Long-press menu on the bar | menu | Replace (swap the bar for any app widget: search widget picker), Use the built-in bar (when replaced), Search bar settings | n/a | `search_bar_widget_id`, `search_bar_widget_provider` (id re-bound after a restore) | LauncherActivity.kt:3073-3092, Pref:313-314, Models:473-474 |

### 9.4 Drawer search bar page (Settings > App drawer > Drawer search bar)

| Setting (UI name) | Control | What it does | Choices / range | Default (JSON field) | Evidence |
|---|---|---|---|---|---|
| Placement | choice menu | Drawer field position | Top, Bottom, None (None hides it; `enabled` follows) | TOP (`drawer.placement` "" derives from `enabled`) | Cat:353-370,1217; ui/SearchBarConfig.kt:109-120 |
| Drawer search opens global search | switch | Tapping the field opens the global search overlay instead of the local filter | on/off | false (`globalOnTap`) | Cat:1218 |
| Glass background | choice menu | Field as glass; replaces filled box and outline | Off, Frosted, Clear, Smoked | OFF (`glass`) | Cat:1224 |
| Filled background | switch | Solid filled box instead of the stock outline (hidden while glass is on) | on/off | true (`filled`) | Cat:1230 |
| Corner radius | slider | Box radius; unset draws as a full pill | 0..24 dp step 2 | 24 (`radius`) | Cat:1236 |
| Show "Search" text | switch | Text in the empty field | on/off | true (`hint`) | Cat:1246 |
| Buttons | 5 switches | Date, Assistant, App store, Voice search, Settings, in turn-on order | as 9.3 | PLAY_STORE only (`drawer_action_buttons`, Models:298) | Cat:1252-1253, Pref:228 |
| Long-press menu on the field | menu | Paste (when the clipboard has text and the field takes typing) and Search bar settings | n/a | n/a | LauncherActivity.kt:3096-3123 |
| Show keyboard when opened | switch | on App drawer page; greyed when the drawer search bar is off | on/off | true | Cat:789-797 |

## 10. Notification badges and popup menu

### 10.1 Settings rows (Settings > Icons & labels, Badges and Popup menu groups)

| Setting (UI name) | Control | What it does | Choices / range | Default | Stored key | Evidence |
|---|---|---|---|---|---|---|
| Notification badges | switch | Notification badges on/off (needs notification access; asked when switched on) |  | false | badges | Cat:1583, Pref:171, Models:175, Str:98 |
| Notification-access warning row | warning row | Shown while Notification badges is on but the notification listener is not enabled; tap leads to the notification access screen (with the "restricted settings" hint when the app was not installed from the Play Store) |  | n/a | n/a | Cat:1591, Cat:142-150, Str:`badges_need_access_summary`, Str:`notification_access_restricted` |
| Badge style | choice menu | Dots (Android 8 style, the app icon's colour unless set), Numeric dots (the count), Dynamic badges (the newest notification's sender / large icon / conversation shortcut / small icon). Also writes legacy badge_counts to stay in sync (Cat:1595-1600). Gating: greyed via "Notification badges" | DYNAMIC = Dynamic badges; DOTS = Dots; NUMERIC = Numeric dots | "" derives from legacy badge_counts: DOTS unless badge_counts | badge_style | Cat:1592, Pref:173, Models:178, Str:292 |
| Badged apps | row/dialog | App checklist; an empty set means every app (re-ticking everything normalizes back to empty so new installs stay badged). Gating: greyed via "Notification badges" |  | empty = all apps | badge_apps | Cat:1601, Pref:174, Models:180, SettingsActivity.kt:2179-2197 |
| Badge color | colour sheet | Badge colour (Dots default to the app icon colour; hidden for Dynamic). Gating: hidden depending on "Badge style"; greyed via "Notification badges" |  | (empty string) | badge_color | Cat:1614, Pref:250, Models:346, Str:298 |
| Number color | colour sheet | Number colour (Numeric only). Gating: hidden depending on "Badge style"; greyed via "Notification badges" |  | (empty string) | badge_text_color | Cat:1631, Pref:253, Models:350, Str:300 |
| Corner radius | slider | 0 = square .. 100 = round (Numeric only). Gating: hidden depending on "Badge style"; greyed via "Notification badges" | 0..BadgeLimits.100 step 5 | 100 | badge_corner_radius | Cat:1636, Pref:254, Models:352, Str:301 |
| Outline | switch | Thin dark ring around every badge. Gating: greyed via "Notification badges" |  | true | badge_outline | Cat:1647, Pref:255, Models:354, Str:302 |
| Badge position | choice menu | Corner the badge sits in. Gating: greyed via "Notification badges" | TOP_RIGHT=Top right; TOP_LEFT=Top left; BOTTOM_RIGHT=Bottom right; BOTTOM_LEFT=Bottom left | TOP_RIGHT | badge_position | Cat:1652, Pref:251, Models:347, Str:303 |
| Badge on the corner | switch | Badge centred on the icon corner, half outside it. Summary text: "Half outside the icon, so it covers less of it". Gating: greyed via "Notification badges" |  | false | badge_on_corner | Cat:1656, Pref:256, Models:356, Str:304 |
| Badge size | slider | Badge size. Gating: greyed via "Notification badges" | 60..160 step 5 | 1.0 (100%) | badge_scale | Cat:1662, Pref:252, Models:348, Str:306 |
| Test notification badge | row/dialog | Posts a notification from Hypernova itself (with a picture) so a badge shows on the Hypernova Settings icon; asks for notification access and, on Android 13+, POST_NOTIFICATIONS first; a 2-second-later dump of the listener report goes to the crash log |  | n/a (action) | n/a | Cat:1673, SettingsActivity.kt:2146-2175, notification/BadgeTestNotification.kt:1-30 |

Folder badges (`folder_badges`, Cat:1367, "Needs notification badges" when badges are off) and the pinned-shortcut badge are covered in sections 4 and 10.2.

### 10.2 Badge behaviour (from code)

- **Source**: `HypernovaNotificationListener` (a `NotificationListenerService`, `Manifest:148-156`) counts active notifications per app and user ("$userHash/$packageName") and per shortcut; `BadgeState` carries counts, Dynamic faces and shortcut variants (`notification/HypernovaNotificationListener.kt:1-60`).
- **Counting rules follow Launcher3** (`notification/BadgeCounting.kt:1-27`): a notification flagged not-to-badge (by app or user channel setting) does not count; a group summary does not count while its group has children; an ongoing notification on the default "miscellaneous" channel and one with no title and no text do not count; an ongoing notification on its own channel counts; a notification counts as its own number when the app sets one, else 1.
- **Pinned app shortcuts** badge only for notifications that name them (changelog 30: "Badges for each pinned shortcut"; `BadgeCounting.kt:19-23`).
- **Dynamic badge face**: sender picture of a MessagingStyle, else the large icon (contact photo, album art), else the conversation shortcut icon, else the small icon on the notification colour (`notification/HypernovaNotificationListener.kt:21-31`).
- **Redraw only what changed**: `ui/BadgeDiff.kt:1-30`.
- **Look knobs**: style, colour, number colour, corner radius 0-100 (Numeric), outline, position (4 corners), on-the-corner, size 60-160% (rows above); drawn on home, dock, drawer, folders and the settings preview by one class (`ui/BadgeLook.kt:20-23`, `ui/BadgeDrawable.kt:21-60`).
- Notification previews in the item popup need the same access (10.3). The feed's media card uses `getActiveSessions` on the listener component, so it needs the same access (`feed/MediaCardSource.kt:16-20`).
- No code found that dismisses or clears notifications (no `cancelNotification` anywhere in the source tree).

### 10.3 Long-press (popup) menu settings


| Setting (UI name) | Control | What it does | Choices / range | Default | Stored key | Evidence |
|---|---|---|---|---|---|---|
| Popup menu items | row/dialog | Checkbox dialog with two groups. Home: Show in store, Close app, Relaunch, Save APK (none on by default). App drawer: Hide, Uninstall (both on by default) plus the same four. Subtitle shows "N on Home, M in the drawer" | Home: PLAY_STORE, CLOSE_APP, RELAUNCH, SAVE_APK; Drawer: HIDE, UNINSTALL + the same four | Home {} ; Drawer {HIDE, UNINSTALL} | popup_items_home, popup_items_drawer ("" = defaults, "NONE" = none) | Cat:1682, Pref:326-327, Models:509-510, ui/HypernovaPopupMenu.kt:28-69, SettingsActivity.kt:2481-2539 |
| Actions as icons | switch | Menu actions as one row of icons. Summary text: "Menu actions as one row of icons" |  | false | popup_action_icons | Cat:1694, Pref:324, Models:504, Str:442 |
| Notifications in popup | switch | Notification title/text lines at the top of the item popup (needs notification access) |  | true | popup_notifications | Cat:1700, Pref:321, Models:495, Str:929 |
| Notification-access warning row (popup) | warning row | Shown while Notifications in popup is on without notification access |  | n/a | n/a | Cat:1708, Str:`popup_needs_access_summary` |
| Long-press menu style | choice menu | Long-press menu layout | BLOCK=Block; PILLS=Pills; ANDROID12=Android 12 | BLOCK | popup_style | Cat:1709, Pref:325, Models:506, Str:445 |
| Visually group shortcuts | switch | Shortcut and notification rows as tiles of their own (hidden for Pills). Summary text: "Shortcuts and notifications in their own tiles". Gating: hidden depending on "Long-press menu style" |  | false | popup_group_shortcuts | Cat:1714, Pref:323, Models:501, Str:441 |
| Group shortcuts in a card | switch | Shortcut rows inside a rounded inner card (hidden while group shortcuts is on). Gating: hidden unless "Visually group shortcuts" is off |  | true | popup_card_bg | Cat:1720, Pref:322, Models:498, Str:440 |

Popup menu content (what is in the menu, not a setting): home items get Remove, Widgets (when the app has widgets), Large icon, App info, Edit, optional extras, Export PNG (Labs), then up to 4 app shortcuts that can be dragged out onto the home screen (`LauncherActivity.kt:3634-3682`); widgets get Resize, Padding, Bring to front / Send to back, Remove, App info, Widget settings, Export PNG (`:3589-3633`); on a locked layout Remove, Widgets, Large icon, Resize, Padding, stacking, Select apps and Sort are not offered while App info, Edit, extras and app shortcuts stay, and a toast "Layout is locked" shows if no row is left (`:3554-3688`). Popup colours are in Style > Popup menu (section 15).

## 11. Hide apps, work profile and private space

- **Hidden apps picker** (Settings > App drawer > Hidden apps): checklist with search; subtitle counts hidden apps; stored as `hidden_apps` string set of `userSerial/package/class` (`Cat:984-995`, `SettingsActivity.kt:2241-2248`, `Pref:175`, `Models:181`). Writes are via `LauncherPreferences.setAppHidden` (`data/LauncherPreferences.kt:137-142`).
- **Hide from drawer** row in the drawer popup (default on) with a snackbar and Undo; **Unhide** when the app is hidden (`LauncherActivity.kt:3383-3400`). Row visibility is the `Popup menu items` setting (section 10.3).
- **All tab menu**: "Show hidden apps" / "Hide hidden apps again" (reveal them in the list for a moment) and "Hide apps" (checklist) (`LauncherActivity.kt:4612-4658`, `ui/DrawerController.kt:2292`).
- **Search hidden apps** setting (off by default) lets hidden apps appear in search (`Cat:1104-1109`).
- **Hidden apps are still bindable**: the action picker lists hidden apps too ("an app kept out of the drawer is exactly the one a gesture should reach", `ui/ActionPickerSheet.kt:45-46`).
- **Hiding is not protected**: no password or biometric prompt on hidden apps (grep for biometric / passcode in `app/src/main` returns only an unrelated image fingerprint in `feed/MediaCardSource.kt`).
- **Private space (Android 15+)**: needs `ACCESS_HIDDEN_PROFILES` (`Manifest:12-14`) and the default home role. Appears as a Private tab in the drawer (`ui/DrawerController.kt:79,2352`), with Lock / Unlock, Install and Settings entries (`ui/DrawerController.kt:1059-1080`, strings `private_space_*` Str:`private_space_locked`); private-space apps live in the drawer and search only, never on the home screen: no Add to Home, not draggable (`LauncherActivity.kt:3359,3530-3535`, `data/Models.kt:722-725`); the app list cache leaves them out so a locked space cannot leak (`data/AppListCache.kt:1-8`). Action **Private space** opens a card of its apps over the home screen, unlocking first through the system prompt (`ui/PrivateSpaceCard.kt:1-10`), and a search row finds the space even while the system hides it (`search/PrivateSpaceSearchProvider.kt:1-8`). A home press made over the unlock prompt is treated as the prompt's close (`ui/UnlockPromptClose.kt:1-12`).
- **Work profile**: Work tab (setting `Separate Work tab`), pause / resume work apps, paused apps greyed, only managed profiles count as work (`data/WorkProfiles.kt:1-8`, `ui/WorkTabView.kt:1-5`, `ui/PausedIcon.kt:1-6`). A work app can be a swipe target from a personal icon (`LauncherActivity.kt:4108-4113`).
- **Hypernova's own Settings icon** appears in every launcher's drawer through an activity-alias and can be hidden with Hide apps (`Manifest:108-123`).

## 12. Widgets, feed, cards

### 12.1 Widget settings (Settings > Home screen > Advanced)

| Setting (UI name) | Control | What it does | Choices / range | Default | Stored key | Evidence |
|---|---|---|---|---|---|---|
| Allow placing items over widgets | switch | Items may be placed over widgets |  | false | widget_overlap | Cat:588, Pref:195, Models:221, Str:632 |
| Allow overlap when placing | switch | A dropped item may land on top of another; auto-placement still seeks free cells. Summary text: "A dropped item may land on top of another" |  | false | overlap_when_placing | Cat:593, Pref:196, Models:224, Str:655 |
| Widget padding | slider | Default inset in dp inside each widget cell frame (per-widget override exists: Padding row in the widget menu) | 0..24 | 0 | widget_padding | Cat:599, Pref:197, Models:226, Str:633 |
| Widget corner radius | slider | Corner clip radius for widget host views in dp (0 = no clip) | 0..32 step 2 | 16 | widget_corner_radius | Cat:606, Pref:282, Models:408, Str:693 |

### 12.2 Widget capabilities (code)

- **Host**: own `AppWidgetHost` with a host-view subclass that re-asserts the corner clip after every `RemoteViews` update (Android 12+ re-runs its own rounding) and long-presses through interactive child views (`widget/HypernovaWidgetHost.kt:1-14`, `ui/WidgetController.kt:1-12`).
- **Add**: edit-mode sheet or the app popup's "Widgets" row (per-app collapsible rows with widgets and that app's shortcuts, search field) (`ui/WidgetPickerSheet.kt:1-4`, `ui/WidgetPickerGroups.kt:1-12`, `ui/HomeEditController.kt:14-23`), drag from the sheet, bind -> configure -> finalize flow with the pending widget surviving recreate (`ui/WidgetController.kt:804-1050`, `ui/PendingWidget.kt:1-3`), pin-widget requests from apps (`PinRequestActivity.kt:26`). Provider `widgetFeatures` flags (configuration optional/reconfigurable) honoured (`widget/WidgetFeatures.kt:1-6`).
- **Resize**: Launcher3-style frame with four handles snapping to whole cells (half cells with the subgrid), any widget resizes both ways whatever its provider declares (`widget/WidgetResizeFrame.kt:1-15`, `ui/WidgetController.kt:322-380,568-640`); reports its size to the provider (`:647`).
- **Per-widget Padding dialog** (overrides the global Widget padding; `LauncherItem.widgetPadding`, `Models:76-78`, `ui/WidgetController.kt:491`).
- **Stacking**: Bring to front / Send to back, offered only when it would change something (`LauncherActivity.kt:3597-3610`, `data/WorkspaceGeometry.kt:253-285`).
- **Widget settings**: reopens the provider's own configure screen for reconfigurable widgets (`LauncherActivity.kt:3624-3630`, `ui/WidgetController.kt:930-943`).
- **Widget-as-search-bar**: any app widget can replace the built-in desktop search bar (`ui/WidgetController.kt:424-490`).
- **Restore**: after Android restores the launcher's data (new phone / cloud), widgets are re-pointed to their new ids from `APPWIDGET_HOST_RESTORED` (`widget/WidgetHostRestore.kt:1-14`, `widget/WidgetHostRestoredReceiver.kt:1-9`, `Manifest:205-213`); after a Hypernova backup import, widgets not bound here show "Tap to finish setup" until re-bound (`ui/WidgetController.kt:256-320,763-790`, Str:`widget_finish_setup`).
- Widgets cannot go in the dock; widget resize frame / overlap rules above; widgets in feed cards are in 12.3.

### 12.3 Feed page (Settings > Feed)

A page before the first home page, switched on by default (`Models:542`). Settings page rows:

| Setting (UI name) | Control | What it does | Choices / range | Default | Stored key | Evidence |
|---|---|---|---|---|---|---|
| Show before the first page | switch | Show the feed as an additional home screen page before the first |  | true | feed_enabled | Cat:1263, Pref:340, Models:542, Str:`feed_enabled` |
| Open with a left-edge swipe | switch | Open the feed with a left-edge swipe. Gating: greyed via "Show before the first page" |  | true | feed_edge_swipe | Cat:1271, Pref:341, Models:543, Str:959 |
| Search bar | switch | Search bar on the feed page. Gating: greyed via "Show before the first page" |  | true | feed_show_search | Cat:1278, Pref:342, Models:544, Str:960 |
| Buttons (Date, Assistant, App store, Voice search, Settings) | 5 switches | Buttons at the feed search bar's right end; listed only while the feed Search bar is on | DATE, ASSISTANT, PLAY_STORE (labelled App store), VOICE, SETTINGS | DATE,SETTINGS | feed_bar_buttons | Cat:1285-1286,2214-2224, Pref:343, Models:547 |
| Media controls | switch | Media card with play/pause, previous/next while something plays; subtitle "Show when media is playing". Needs notification access (a warning row appears). Gating: greyed via "Show before the first page" |  | true | feed_show_media | Cat:1301-1314, feed/MediaCardSource.kt:16-26, Str:`media_play_pause` |
| Calendar | switch | Calendar card: next 7 days, top 5 events (needs READ_CALENDAR; asked when switched on). Summary text: "Show upcoming events". Gating: greyed via "Show before the first page" |  | false | feed_show_calendar | Cat:1316, feed/CalendarCardSource.kt:1-6 |
| Starred contacts | switch | Starred contacts card (needs READ_CONTACTS; asked when switched on). Summary text: "Show starred contacts". Gating: greyed via "Show before the first page" |  | false | feed_show_contacts | Cat:1327, feed/ContactsCardSource.kt:1-5 |
| Add card | row/dialog | Add sheet: Add a widget (any size, up to a whole page), Apps and shortcuts (up to six in one card), plus the ready-made cards as switches; greyed while the feed is off |  | n/a | feed cards live in the model (feed_cards / feedOrder), not the prefs | Cat:1337, ui/FeedAddSheet.kt:1-6, Str:`feed_add_*` |
| Card colors | style sheet | Colour and opacity of every card plate (feed, drawer, search): Style > Cards |  | n/a | style_config (CARDS) | Cat:1341, Cat:2021 |

Under the rows, **every custom card is a row** with its own switch and, on tap, its editor (`Cat:1288-1299`, `Cat:2131-2160`, subtitle "Widget", "Widget . Fullscreen" or "N apps and shortcuts").

**Feed behaviour (code)**
- **Custom cards** (`feed/FeedCards.kt:1-62`, model v5): a card features an APP, a SHORTCUT or a WIDGET (`FeaturedType`), has an optional name, up to **6 action chips** (apps or shortcuts, `MAX_ACTIONS`), **Widget height** 60-800 dp step 10 (default 160), **Card background** on/off (off draws the widget bare), **Fullscreen** (the widget fills the page's visible height, the status bar goes too, the list snaps to it) (`feed/FeedCards.kt:34-62`, `ui/FeedFillPages.kt:1-12`, `feed/CardFill.kt:1-6`), enabled flag. A "Pin to top" flag is retired and read by nothing (`FeedCards.kt:29-31`; changelog 30: "Pin to top is gone").
- **Card editor** (`ui/CustomCardEditorSheet.kt:1-12`): live preview, apps/shortcuts list (up to six, first optionally a large tile), widget with Change and height (Fill the page or a set height), Card background, shortcuts under a widget; only Save commits; Remove offers Undo.
- **Card menu** (strings): Edit, Resize (height-only frame on the feed page, `ui/FeedWidgetResize.kt:1-14`), Fullscreen / Exit fullscreen, Remove with Undo (Str:`card_menu_*`).
- **Order**: all cards, built-in ones included, can be rearranged by long-press drag; a fullscreen card is always last (`feed/FeedOrder.kt:1-45`).
- **Built-in cards**: Media controls, Calendar (`CalendarContract.Instances` now to +7 days, top 5, in-card grant button when permission is missing), Starred contacts (a row of circular tiles) (`feed/MediaCardSource.kt`, `feed/CalendarCardSource.kt:1-6`, `feed/ContactsCardSource.kt:1-5`).
- **Cards elsewhere**: the same cards render in the drawer and search results (`ui/FeedCardRoutes.kt:1-8`, `search/CardSearchProvider.kt:1-5`).
- **Opening**: left-edge swipe (setting), the Feed page action, or the page itself before page 1; status-bar handling when a fullscreen card shows (`ui/FeedController.kt:46`, `LauncherActivity.kt:1762-1765`).
- **Dead prefs**: `feed_show_frequent`, `feed_show_shortcuts`, `feed_shortcut_rows` exist with defaults but nothing reads them (section 19).

## 13. Backup, restore and import

### 13.1 Settings rows (Settings > Backup)

| Setting (UI name) | Control | What it does | Choices / range | Default | Stored key | Evidence |
|---|---|---|---|---|---|---|
| Export backup | row/dialog | Writes a JSON file through the system file picker (CreateDocument). Payload = `BackupPayload { version, exportedAtEpochMs, model, prefs }`: the whole layout, per-app overrides, feed cards and every setting (`data/Models.kt:706-712`, `data/LauncherRepository.kt:901-909`). File name `Hypernova_<version>_<yyyy-MM-dd_HH-mm-ss>.json`; runs off the main thread and survives a recreate |  | n/a | n/a | Cat:1832, ui/BackupTransfer.kt:34-82 |
| Import backup | row/dialog | Picks any file; told apart by content: a JSON document is Hypernova's own, a zip archive is another launcher's backup. A confirm dialog says what will be replaced (own: layout and all settings; other: only the home screen and its grids); the current setup is saved to Automatic backups first and the import is refused if that snapshot fails |  | n/a | n/a | Cat:1833, ui/BackupTransfer.kt:84-134, data/imports/BackupFiles.kt:25-52, data/LauncherRepository.kt:933-1045 |
| Share backup | row/dialog | Exports a fresh backup and shares it with ACTION_SEND (application/json) through the app FileProvider; staged in cacheDir/share |  | n/a | n/a | Cat:1838, SettingsActivity.kt:1906-1929, Manifest:138-146 |
| Automatic backups | row/dialog | Lists local snapshots by date (newest first); choose one then Restore. Up to 5 are kept; one is written once per session after the layout loads and one before every import and reset |  | n/a | n/a (files in filesDir/auto_backups/layout-<ms>.json) | Cat:1839, SettingsActivity.kt:1864-1902, data/LauncherRepository.kt:880-899,1595, ui/LauncherViewModel.kt:1684-1692 |
| Reset to default | row/dialog | Saves a snapshot to Automatic backups first (no snapshot, no reset), then in one edit empties the home screen and writes every preference at its default with the device-profile grid and the FRESH desktop search bar (below the dock, shadow, Voice button); the first-run default layout is not replanted; widget host ids are freed. Device-local state (launch counts, recents, onboarding flags, dock page, search recents) is untouched |  | n/a | n/a | Cat:1855, SettingsActivity.kt:2072-2106, data/LauncherRepository.kt:1050-1070, ui/LauncherViewModel.kt:1666-1674 |
| Quick start | row/dialog | Re-runs the first-run wizard (rerun mode skips its gate writes) |  | n/a | n/a | Cat:1863, SettingsActivity.kt:582-589 |
| Restart Hypernova | row/dialog | Confirms, then restarts the process by scheduling the launcher intent 100 ms ahead and exiting (also on the root list as "Restart") |  | n/a | n/a | Cat:1868, SettingsActivity.kt:2112-2141, 1079-1085 |

### 13.2 Details and behaviours

- **What a Hypernova backup holds**: `LauncherModel` (items with page/cell/span/folder/widget/shortcut/intent/swipe fields, `appOverrides`, `feedCards`, `feedOrder`, `pageCount`, `defaultPage`) plus every `LauncherPrefs` field (`data/Models.kt:44-155,156-568,706-712`). The key registry is single-sourced: reading, backup, restore and reset all follow `Pref.all` (`data/Pref.kt:118-122`). Enum values are read leniently so a backup from a newer build never fails over one value (`data/SettingEnums.kt:10-33`).
- **Migrations**: model version is migrated on restore (`CURRENT_MODEL_VERSION = 6`, `data/Models.kt:138`, `data/ModelMigrations.kt`); a retired "folder A-Z" flag in an old backup sorts the folders (`data/LauncherRepository.kt:952-961`).
- **Restore clean-up**: items whose app is not installed are dropped and counted; empty folders removed; stale widget ids cleared and counted as "may need setting up again"; app shortcuts re-pinned to this launcher (`data/LauncherRepository.kt:988-1045`, `data/RestoredWidgets.kt`, `data/ShortcutPins.kt:1-9`). Result toast: "Restored N items, skipped M missing apps, K widgets may need setting up again, left out L items" (`Str:backup_imported_count` etc.).
- **Android system backup**: `allowBackup=true` with cloud-backup and device-transfer rules including the whole files domain (`Manifest:90-92`, `res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml`).
- **Import from another launcher** (`data/imports/*`, `data/LauncherRepository.kt:933-1004`): the backup is a zip (header `PK 03 04`); every `.db` (up to 6) is read for layout tables, `.xml` shared-preference files and `info.pb` / `.preferences_pb` protobuf details are read; nothing else is extracted (`data/imports/BackupFiles.kt:25-116`). Two layout families are recognised **by table structure, not by launcher name**:
  1. a `favorites` table (Launcher3-style: itemType app / intent / folder / widget / app shortcut; desktop container -100, hotseat -101, folder containers > 0; cell, span, screen, rank, profile) (`data/imports/BackupLayouts.kt:57-176`);
  2. split tables `homeitem` + `launchable` + `action` + `widget` (placed items split from what they launch; several layout ids = home pages vs dock vs another profile; a multi-row dock becomes dock pages) (`BackupLayouts.kt:178-340`).
  The source code never names Nova, Lawnchair or Smart Launcher; the README claims "Import your settings from Lawnchair, Nova or Smart Launcher" (`README.md:11`) and the onboarding says "Coming from another launcher? Import your settings" (Str:`onboarding_import_lead`).
- **What an import brings over** (`data/imports/LayoutConverter.kt:1-130`, `ForeignLayout.kt:1-100`): apps, shortcuts, intents, folders (with order), widgets (by provider, kept if installed), the dock in its slots (dock pages from a multi-row dock), page numbers (literal or compacted), the home page, half-cell positions (turns Subgrid on), grid size (grown to fit), dock slots, page count, drawer columns/rows, folder columns, and the **drawer's tabs and folders** (apps held, tabs vs folders, order, keep-in-main choice, folder icons, drawer folders placed on home) with Smart folders switched off so the same apps are not sorted twice (`data/imports/DrawerGroupTables.kt:1-30`, `DrawerGroupConverter.kt:1-12`, `DrawerFolderItems.kt:1-8`). Other launcher actions are mapped (section 7.5). Everything else (other settings, per-app looks, feed cards) stays as it was; the result summary counts items "Hypernova has no place for".
- **Limits**: 64 MB for the JSON, 64 MB per database, 20,000 archive entries, 10,000 rows per table, 9 pages (`BackupFiles.kt:143-148`, `data/LauncherRepository.kt:1599`).
- **Onboarding import**: the first-run welcome page has "Coming from another launcher? Import your settings" using the same `BackupTransfer` (`onboarding/OnboardingActivity.kt:140-160`, Str:`onboarding_import_action`).
- **Not part of backups**: launch counts, recents, search recents, dock page, onboarding / home-prompt / default-layout flags, icon cache stamp (`data/UsageStore.kt:15-21`, `data/LauncherPreferences.kt:40-44`).

## 14. Lock layout (desktop lock)

| Setting (UI name) | Control | What it does | Choices / range | Default | Stored key | Evidence |
|---|---|---|---|---|---|---|
| Lock layout | switch | Lock layout: nothing on the home screen is added, moved, removed or re-paged, by drag or by tap. Every path that would change it asks `DesktopLock.refused`, which says why ("Layout is locked") instead of doing nothing |  | false | desktop_locked | Cat:583, Pref:185, Models:200, Str:`desktop_locked`, ui/DesktopLock.kt:1-17 |

Effects found in code:
- Drag is refused with the "Layout is locked" toast; a drag that moved is told so (`ui/LiveDragController.kt:643-648,707-729`); dock drops refused (`:1285`).
- Menus drop their editing rows: items keep App info, Edit, extras and shortcuts; Remove, Widgets, Large icon, Resize, Padding, stacking, Select apps, Sort are not offered (`LauncherActivity.kt:3554-3688`); Add to Home is hidden in the drawer and for shortcut / folder menus (`:3359,3445,3472`); Move to drawer is skipped (`:3865`).
- Edit mode's page chips (add / remove / set page) and page dragging are refused (`ui/HomeEditController.kt:186,195`, `LauncherActivity.kt:5207,5253`); the Edit sheets hide swipe-action rows (`LauncherActivity.kt:3660`, `ui/FolderEditSheet.kt:73`).
- The Edit sheet of an app or folder still renames and changes the icon on a locked desktop (`LauncherActivity.kt:3577-3580`).
- Accessible move actions are not offered (`ui/ItemMoveActions.kt:117`); tapped placements through the shortcut placer ask first (`ui/ShortcutPlacer.kt:50-52`).
- The lock is a pref (`desktop_locked`), so it is in backups, and a gesture/icon cannot toggle it (no `GestureAction` for it).

## 15. Night mode, theme, colours, surfaces

### 15.1 Settings rows (Style tab)

| Setting (UI name) | Control | What it does | Choices / range | Default | Stored key | Evidence |
|---|---|---|---|---|---|---|
| Color palette | row/dialog | Where the tonal palettes come from: System (Material You system_accent1 ramp), Wallpaper (WallpaperManager colours) or Custom (a hex seed such as 3366FF, validated). Thirteen tones per role (0,10,20,30,40,50,60,70,80,90,95,99,100) for Primary, Neutral, Neutral variant roles | SYSTEM=System; WALLPAPER=Wallpaper; CUSTOM=Custom | SYSTEM; seed "" | palette_source, palette_seed | Cat:1989, Pref:279-280, Models:404-405, SettingsActivity.kt:1380-1410, ui/theme/PaletteSource.kt:9-60, ui/theme/ToneRamp.kt:11 |
| Theme | choice menu | Night mode source. Auto = dark from sunset to sunrise, estimated from the time zone (no location permission; within about an hour of real, ui/theme/NightWindow.kt:1-8); Schedule = user window; AppCompat night mode applied process-wide; schedule boundaries re-checked by a handler (ThemeEngine.kt:65-110) | SYSTEM=Follow system; LIGHT=Light; DARK=Dark; AUTO=Auto (sunset to sunrise); SCHEDULE=Schedule | SYSTEM | theme_mode | Cat:1997, Pref:273, Models:392, ui/theme/ThemeEngine.kt:11-24,65-140 |
| Dark mode schedule | row/dialog | Dark window for Schedule mode (Dark from / Dark until, in the phone's 12/24 hour style); end before start wraps past midnight; subtitle shows "start - end". Gating: hidden depending on "Theme" | minutes since midnight 0..1439 | 19:00 - 07:00 (1140 / 420) | theme_schedule_start, theme_schedule_end | Cat:2001, Pref:274-275, Models:395-396, SettingsActivity.kt:1612-1632, ui/theme/ThemeEngine.kt:99-140 |

| Setting (UI name) | Control | What it does | Choices / range | Default | Stored key | Evidence |
|---|---|---|---|---|---|---|
| Accent color | choice menu with colour dots | 10 curated accents drive Material widgets through static theme overlays (arbitrary RGB cannot reach Material internals) | Blue, Indigo, Purple, Pink, Red, Orange, Amber, Green, Teal, Cyan | BLUE | accent_color | Cat:259-278, Pref:276, Models:397, ui/theme/ThemeEngine.kt:30-50, Str:`accent_color` |


### 15.2 Surfaces (rows that open the per-surface style sheet)

| Surface (UI name) | Enum | What it styles | Evidence |
|---|---|---|---|
| Home screen | SurfaceId.HOME | a colour laid over the wallpaper, transparent unless picked | Cat:2014, ui/theme/StyleConfig.kt:15 |
| App drawer | SurfaceId.DRAWER | drawer sheet background; background opacity is the same value as the App drawer page slider | Cat:2017, ui/theme/StyleConfig.kt:15 |
| Dock | SurfaceId.DOCK | dock background; opacity = Dock page slider | Cat:2018, ui/theme/StyleConfig.kt:15 |
| Folders | SurfaceId.FOLDER | folder window / card | Cat:2019, ui/theme/StyleConfig.kt:15 |
| Popup menu | SurfaceId.POPUP | every long-press menu | Cat:2020, ui/theme/StyleConfig.kt:15 |
| Cards | SurfaceId.CARDS | the plate of every card in the feed, drawer and search (before it had its own it wore the Popup colours) | Cat:2021, ui/theme/StyleConfig.kt:15 |
| Desktop search bar | SurfaceId.SEARCH_BAR | home search pill (glass is set on the bar's own page and replaces the surface colour) | Cat:2024, ui/theme/StyleConfig.kt:15 |
| Drawer search bar | SurfaceId.DRAWER_SEARCH_BAR | drawer field | Cat:2028, ui/theme/StyleConfig.kt:15 |
| Settings | SurfaceId.SETTINGS | the Settings screens themselves (accent and text colour of Settings follow it) | Cat:2032, ui/theme/StyleConfig.kt:15 |

Each surface sheet (`ui/settings/StylePickerSheet.kt:1-12`, strings Str:`style_slot_surface`, `style_slot_text`, `style_slot_accent`, `style_fixed_colors`, `style_opacity`, `style_min_contrast`, `style_corner_radius`) edits `SurfaceStyle` (`ui/theme/StyleConfig.kt:34-47`):
- three colour slots (Surface / Text / Accent), each a **tone of the active palette** (Primary, Neutral, Neutral variant roles x 13 tones), a **fixed colour** (curated swatches or any colour via hue / shade / hex sheet with Recent colours, `ui/settings/ColorSheet.kt`, `ui/settings/CustomColorRows.kt`, Str:`color_hue`, `color_shade`, `color_hex`, `color_recent`) or Default;
- opacity (null keeps the surface's own);
- per-corner radii `[topLeft, topRight, bottomRight, bottomLeft]` in dp;
- **Minimum contrast**: the least tone gap the text keeps from the surface; the text shades itself lighter or darker to hold it (`ui/theme/Contrast.kt:11-50`);
- changes persist at once to the JSON pref `style_config`; an empty config reproduces the pre-style-engine look (`ui/theme/StyleConfig.kt:56-80`); the resolved result is memoized per (config, palette, night) (`ui/theme/SurfaceStyleResolver.kt:1-5`).
- Colour pickers elsewhere (Label color, Page indicator color, badge colours, Fast scroller colour, folder plate colour) use the same colour sheet with a curated 10-colour list (Default, White, Black, Red, Orange, Yellow, Green, Cyan, Blue, Purple) or any hex plus opacity (`Cat:331-342`, `ui/settings/ColorSheet.kt`).
- Icon theming overlap: Themed icons, glass finishes and the first-run "Look" step all write ordinary settings and styles (`onboarding/OnboardingChoices.kt:1-60`).
- Status bar / navigation bar icon tint follows the theme or the wallpaper's luminance (`ui/WallpaperStatusIcons.kt`, `ui/SystemBarIcons.kt:1-4`, section 1.2).

## 16. Accessibility service and device admin uses

### 16.1 Accessibility service (`HypernovaAccessibilityService`)

- Declared with `BIND_ACCESSIBILITY_SERVICE` (`Manifest:158-170`); config: global actions only, `canRetrieveWindowContent=false`, `canPerformGestures=false`, `isAccessibilityTool=false`, no events handled (`res/xml/accessibility_service_config.xml`, `HypernovaAccessibilityService.kt:1-23`).
- The only calls made: `performGlobalAction` for **lock screen**, **recent apps**, **quick settings** (`HypernovaAccessibilityService.kt:41-49`). These back the `LOCK_SCREEN`, `RECENTS`, `QUICK_SETTINGS` actions (gesture, icon swipe, home icon).
- Consent flow: before sending the user to the system screen a dialog "Use the Accessibility API?" states these three uses, that nothing is read or collected and that Hypernova has no internet access (Agree / Decline) (`ui/PermissionPrompts.kt:113`, Str:`accessibility_needed_message`).
- The Gestures page shows a warning row until it is on (`Cat:1736-1744`); the Permissions page lists its state (`ui/settings/LabsPermission.kt:36`).
- Separate from the service, screen-reader users get move actions on icons through the platform accessibility action API (`ui/ItemMoveActions.kt:1-9`), which needs no service of Hypernova's own.

### 16.2 Device admin (`HypernovaDeviceAdmin`)

- A `DeviceAdminReceiver` with only the `force-lock` policy (no wipe, no passwords) (`res/xml/device_admin.xml`, `HypernovaDeviceAdmin.kt:8-26`, `Manifest:215-229`).
- Used when Screen lock method = Device admin: `DevicePolicyManager.lockNow()`; if not active the user is sent to the add-admin screen (`ui/ActionRunner.kt:206-221`). The settings dialog warns that biometric unlock is disabled right after an admin lock and to turn admin off before uninstalling (Str:`lock_admin_note`).
- The Permissions page can request and (after a confirm) revoke it (`SettingsActivity.kt:190-212`).

### 16.3 Other special accesses

Notification listener, default home role, ACCESS_HIDDEN_PROFILES, QUERY_ALL_PACKAGES, EXPAND_STATUS_BAR, KILL_BACKGROUND_PROCESSES, REQUEST_DELETE_PACKAGES, SET_WALLPAPER and the runtime permissions are tabulated in section 18.

## 17. Misc, Labs, Permissions page, About, first run

### 17.1 Labs (Settings > Labs)

| Setting (UI name) | Control | What it does | Choices / range | Default | Stored key | Evidence |
|---|---|---|---|---|---|---|
| Show component in edit dialog | switch | Show the component name in the app edit sheet. Summary text: "Show the component name in the app edit sheet" |  | false | labs_show_component | Cat:1926, Pref:351, Models:563, Str:753 |
| Big grid size options | switch | Grid pickers offer up to 24x24 desktop grids and more dock, drawer and folder columns (desktop 12->24, dock 7->12, drawer columns 8->12 / rows 12->20, folder columns 6->10) |  | false | labs_big_grid | Cat:1932, Pref:353, Models:567, data/GridLimits.kt:7-21 |
| Show Export PNG in long-press menu | switch | Adds "Export PNG" to home screen item menus (apps, folders, widgets, members); saves the item's picture via a CreateDocument picker |  | false | labs_export_png | Cat:1938, Pref:352, Models:565, LauncherActivity.kt:538-560 |
| Export icons | row (runs on tap) | Saves every launchable app's own icon (before any pack or shape) as PNG plus an `appfilter.xml` mapping each component to its drawable, into a zip chosen with the file picker ("hypernova-icons.zip"); toast "Exported N icons". For icon-pack makers |  | n/a | n/a | Cat:1945, SettingsActivity.kt:233-256, data/IconExporter.kt:1-8 |
| Clear icon cache | row (runs on tap) | Every catalogue drops and redraws its icons, reading the icon pack afresh; toast "Cleared icon cache" |  | n/a | icon_cache_cleared (store key, timestamp) | Cat:1951, SettingsActivity.kt:530-533, data/LauncherPreferences.kt:246-251 |

Labs is always listed (it used to need a volume-down hold; `labs_enabled` is no longer read, `Models:557-559`).

### 17.2 Permissions page (Settings > Permissions)

One row per access with its state ("Allowed" / "Not allowed" or "On" / "Off" plus what it is for); a tap grants it or opens the system screen (`Cat:1961-1971`, `ui/settings/LabsPermission.kt:17-62`, `SettingsActivity.kt:178-221`).

| Row | Kind | Used for | Evidence |
|---|---|---|---|
| Contacts | runtime READ_CONTACTS | contacts in search and the feed | LabsPermission.kt:24, Str:`permission_contacts_use` |
| Calendar | runtime READ_CALENDAR | the feed's calendar card | LabsPermission.kt:25 |
| Notification access | special access (notification listener) | badges, notifications in the popup menu and the media card; opens a help screen incl. "Allow restricted settings" guidance for non-Play installs | LabsPermission.kt:26, ui/PermissionPrompts.kt:38 |
| Post notifications | runtime POST_NOTIFICATIONS, listed only on Android 13+ | the test notification badge | LabsPermission.kt:28-35,41 |
| Accessibility | special access | gestures that lock the screen or open recents and quick settings | LabsPermission.kt:36 |
| Device admin | special access (force-lock only); revoking asks first | locking the screen with the device admin method | LabsPermission.kt:37, SettingsActivity.kt:190-212 |

A runtime permission that Android will not ask for again sends the user to App info ("Android won't ask again. Allow it here, under Permissions", `SettingsActivity.kt:170-176`).

### 17.3 About (Settings > About)

Version (tap or long-press copies version and device details for a bug report), What's new (release notes of this build), Open-source licence (AGPL-3.0), Source code link, Privacy policy link ("No data collected; nothing leaves this phone"), Report an issue (opens a prefilled GitHub issue), Crash log (share or clear; also holds recovered-from failures) (`Cat:1874-1919`, `ui/settings/AboutLinks.kt`, `SettingsActivity.kt:1934-1982`, `Diagnostics.kt:1-6`, `MainStallWatch.kt:1-8`). A main-thread-stall watcher notes freezes in the crash log while the launcher is in front.

### 17.4 Settings app features

- Root list with large title, pinned **settings search** pill, groups Screens / Customize / Hypernova, a "Default launcher" row showing the current default and leading to the role request or the system home settings, and a Restart row (`SettingsActivity.kt:1021-1085`, `HomeRole.kt:1-6`).
- **Settings search**: flat index of every catalogue row (title + section title + extra keywords), word-wise substring; results show a "Needs X on / off" or "Depends on X" hint for rows their page currently hides; jumping flashes the row (`ui/settings/SettingsSearchIndex.kt:8-13`, `SettingsActivity.kt:1210-1265,1357-1377`, Str:`settings_search_needs_on`).
- **Live previews** at the top of pages (home, dock, folder, drawer, search, search bars, icon row) that render the unsaved slider value (`ui/settings/preview/SettingsPreviewView.kt`, `ui/settings/SettingItem.kt:10-12`); motion choices (scroll effect, launch animation, drawer transition) have a preview sheet (`ui/settings/MotionChoiceSheet.kt`, `ui/settings/preview/LaunchPreviewView.kt`, `PageEffectPreviewView.kt`).
- Open accordions ("Advanced") are remembered; the page restores across recreate (`SettingsActivity.kt:867-891`).
- Deep links into a page: `EXTRA_SECTION_TITLE_RES`, `EXTRA_HIGHLIGHT_TITLE_RES`, `EXTRA_OPEN_SEARCH_BAR`, `EXTRA_DRAWER_GROUP` (`SettingsActivity.kt:2612-2619`).
- Settings runs in its own task / recents card (`Manifest:104-111`).

### 17.5 First-run wizard (also Backup > Quick start)

Seven steps (`onboarding/OnboardingActivity.kt:816-823`): Welcome (Design my home screen, or import another launcher's backup, Privacy link) > **Look** (Classic, Glass, Quiet, Bold, plus Shuffle a look) > **Color** (accent) > **Shape** (15 icon shapes: all but Crop and Custom, `onboarding/OnboardingChoices.kt:30-34`) > **Finish** (Original, Tinted (themed icons), Frosted, Clear, Smoked; applies to icons and both search bars, `:39-60`) > **Density** (Roomy, Balanced, Packed: one grid step either way and icon scale, `:101-125`) > **Names** (Standard, Narrow, Serif, Mono, Hidden, `:127-148`) > Done ("Set as my home screen" asks for the home role). It runs over a live home-screen preview (`onboarding/HomePreviewView.kt`), asks whether to keep launcher animations when the phone's are off (`onboarding/AnimationsQuestion.kt`), and plants the fresh-install layout once (`onboarding/DefaultLayoutBuilder.kt:19-45`: dock with phone, messages, maps, browser, camera; first page with email, gallery, app store and Hypernova Settings; tablets get a different recipe). Each choice is a bundle of ordinary settings, so Settings shows and changes all of it afterwards (`onboarding/OnboardingChoices.kt:1-3`).

### 17.6 Other capabilities

- **Pin requests**: other apps can ask to pin a shortcut or widget; a transparent confirm activity asks "Add "X" to Home?" (only delivered while Hypernova is the default launcher) (`PinRequestActivity.kt:26`, Str:`pin_shortcut_title`, `pin_widget_title`, `Manifest:253-262`).
- **Default launcher**: requests the HOME role (Android 10+ RoleManager, older: home picker) (`HomeRole.kt:1-6`).
- **Animation scale**: launcher animations ignore the system animator scale while its own switch is on (`ui/AnimationScale.kt:1-12`); list animations follow the same switch (`ui/ListAnimations.kt:1-8`).
- **Launch animations** (8): System default, Adaptive icon (default), Circle, Reveal, Slide up, Zoom, Blink, Slide left (`ui/Animations.kt:61-95`, `ui/LaunchPrelude.kt:1-8`).
- **Icon exporter / pack tooling** in Labs (section 5).
- **Per-app launch statistics** kept device-locally for Most opened / Recently used sorts and frequent rows (`data/LauncherPreferences.kt:253-283`, `data/UsageStore.kt:15-43`).
- **Package events** keep the drawer live (`data/AppChanges.kt:1-4`); the drawer list is cached between runs (`data/AppListCache.kt:1-8`).
- **Shortcut pins** re-asserted on startup (`ui/LauncherViewModel.kt:1695-1702`, `data/ShortcutPins.kt:1-9`).

## 18. Special permissions summary

| Feature | Needs | Switch-on flow | Evidence |
|---|---|---|---|
| Notification badges, notifications in popup, media card | Notification listener access | explained in a dialog, then the system screen; restricted-settings hint for non-Play installs | Cat:1583-1591,1700-1708,1308-1314; ui/PermissionPrompts.kt:38; Manifest:148-156 |
| Lock screen / Recent apps / Quick settings actions | Accessibility service (global actions only) or, for lock, Device admin | disclosure dialog (Agree / Decline) then the system screen | ui/ActionRunner.kt:105-106,206-214; ui/PermissionPrompts.kt:113; Manifest:158-170 |
| Lock screen with Device admin | Device admin (force-lock) | confirm dialog then add-admin screen | Cat:1807-1826; SettingsActivity.kt:1825-1862 |
| Contact search, contact cards, feed starred-contacts card | READ_CONTACTS | requested when the switch is turned on; denial flips it back off with a toast | Cat:1076-1083, 1327-1335; SettingsActivity.kt:294-318 |
| Feed calendar card | READ_CALENDAR | same; the card also shows an in-card Grant access button | Cat:1316-1325; SettingsActivity.kt:302-310; feed/CalendarCardSource.kt:1-6 |
| Direct-dial shortcuts | CALL_PHONE | asked the first time an ACTION_CALL shortcut is tapped | LauncherActivity.kt:3180-3185; Manifest:20-21 |
| Test notification badge | POST_NOTIFICATIONS (Android 13+) | asked from that row | SettingsActivity.kt:2152-2158 |
| Private space | ACCESS_HIDDEN_PROFILES + default home | n/a | Manifest:12-14 |
| Pin shortcut / widget requests, shortcut search, shortcut queries | Default launcher (home role) | Default launcher row, onboarding "Set as my home screen" | HomeRole.kt:1-6; search/ShortcutSearchProvider.kt (default-home-only comment) |
| Expand notifications | EXPAND_STATUS_BAR (install-time) + hidden `StatusBarManager` call | none | Manifest:4; LauncherActivity.kt:2698-2730 |
| Close app popup row | KILL_BACKGROUND_PROCESSES | none | Manifest:23-24; LauncherActivity.kt:3241 |
| Uninstall row / drop target | REQUEST_DELETE_PACKAGES | none | Manifest:28-31 |
| Image-from-files wallpaper | SET_WALLPAPER | none | Manifest:25-27; WallpaperCropActivity.kt:1-8 |
| Activities picker | QUERY_ALL_PACKAGES | none | Manifest:5-10 |
| App-wide | no INTERNET permission declared | | Manifest:4-39 |

## 19. Keys present in code that look hidden, legacy or unfinished

| Key / item | What the code shows | Evidence |
|---|---|---|
| `search_history` (`searchHistory`, default true) | Declared and backed up; nothing reads it. Recent searches are recorded unconditionally in the usage store | Pref:309, Models:460, SearchController.kt:176, LauncherViewModel.kt:1070 |
| `search_query_shortcuts` (`searchQueryShortcuts`, default true) | Declared; nothing reads it. A comment in `LauncherActivity.kt:3069-3070` describes "Long-press on a recent search ... Pinning keeps the query as a home icon" but no code follows it; a long-press on a recent only removes it | Pref:312, Models:467-469, LauncherActivity.kt:3069-3070, ui/SearchResultsAdapter.kt:613-619 |
| `GestureAction.SEARCH_QUERY` | Fully handled by `ActionRunner` (re-runs a saved query) and has an icon, but is excluded from every picker and nothing in the source creates one | gesture/GestureAction.kt:59-62,155-158, ui/ActionRunner.kt:101-104, ui/ActionIcons.kt:29 |
| `feed_show_frequent`, `feed_show_shortcuts`, `feed_shortcut_rows` | Declared with defaults (true, true, 1; rows range 1..3); no settings row and no reader. Their comments describe a frequent-apps / suggested-shortcuts strip on the feed; suggested shortcuts exist only in the search window's empty state | Pref:344-345,349, Models:548-556, ui/SearchController.kt:657 |
| `labs_enabled` | "no longer read" per its own comment; kept so the 0.1.8 key stays a known setting | Pref:350, Models:557-559 |
| `SearchBarPlacement.WIDGET` | Declared "ahead of its consumer"; settings never offers it. The widget replacement of the bar is done instead through the bar's long-press "Replace" with `search_bar_widget_id` / `search_bar_widget_provider` | ui/SearchBarConfig.kt:7-23, LauncherActivity.kt:2342,2463, Cat:372-382 |
| `logo`, `logoMonochrome` in the bar configs | Retained only so old configs decode; the left icon is always the magnifier | ui/SearchBarConfig.kt:44-50,89-95 |
| `FeedCard.pinned` | Retired "Pin to top": decoded, read by nothing | feed/FeedCards.kt:26-31, fastlane changelogs/30.txt |
| `drawer_isolate_tabs` | Legacy global Isolate-tabs value; no UI; read only for tab groups that never made the Keep-in-main choice. (The UI switch named Isolate tabs is `drawer_tabs_no_swipe`, which means no swiping between tabs) | Pref:229, Models:299-301, LauncherViewModel.kt:1301 |
| `icon_normalize` | Legacy flag; no UI; fallback for `reshape_legacy` when empty | Pref:241, Models:320-325, data/IconRenderer.kt:25-36 |
| `home_rotation`, `wallpaper_scroll`, `badge_counts`, `home_search` | Legacy booleans; the UI writes the newer enum / string key and (for badge style and home button) mirrors the old one | Pref:164,172,316,338, Cat:1595-1600, SettingsActivity.kt:1490-1495 |
| `drawer_bg_color`, `folder_bg_color` | Legacy colours; the catalogue comment says the old rows were superseded by the per-surface pickers; still read as the resolver's defaults | Pref:277-278, Cat:1975-1977, ui/theme/SurfaceStyleResolver.kt |
| `smart_folders_dismissed` | Internal bookkeeping (names of deleted or oversized smart folders) | Pref:216, data/LauncherPreferences.kt:158-191 |
| `DockBgStyle.SQUARE`, alias `PILL` | SQUARE kept for docks set before the switch; PILL decodes as ROUNDED | ui/DockBgStyle.kt:5-20 |
| `StoreKeys.retiredFolderSortAz` (store key folder_sort_az) | Retired folder A-Z setting: old backups taken with it on come back sorted | data/Store.kt:51, data/LauncherRepository.kt:952-961 |
| Rows hidden unless a condition holds | e.g. Wallpaper zoom effect (omitted on phones that block the call), Themed icons (Android 13+), Work tab switch (only with a work profile), Haptic feedback on swipe down (only while Swipe down = Expand notifications), Swipe left / right (only with Infinite scroll off) | Cat:450-454,1501-1513,950-957,1749-1770; ui/WallpaperZoom.kt:24 |
| Stale comment | `SettingsActivity.kt:1302` mentions "settings results" in the global search overlay; the search code returns no settings results (search result kinds are listed in 9.2) | SettingsActivity.kt:1302-1303, search/SearchProvider.kt:13-48 |

## 20. Full stored-key registry (195 keys, `data/Pref.kt:122-353`)

Every setting stored in the main store, in registry order. 'UI' says where the user can change it, using the same phrases as the sections above.

| # | Stored key | Field | Type | Default | UI | Evidence |
|---|---|---|---|---|---|---|
| 1 | grid_rows | gridRows | int range 2..24 | 6 | UI: Desktop grid dialog | Pref:159, Models:159 |
| 2 | grid_cols | gridCols | int range 2..24 | 5 | UI: Desktop grid dialog | Pref:160, Models:160 |
| 3 | dock_count | dockCount | int range 3..12 | 5 | UI: Dock slots | Pref:161, Models:161 |
| 4 | icon_scale | iconScale | float range 0.7..2.0 | 1.0 (100%) | UI: Icon size | Pref:162, Models:162 |
| 5 | show_labels | showLabels | bool | true | UI: Settings catalogue | Pref:163, Models:163 |
| 6 | wallpaper_scroll | wallpaperScroll | bool | true | legacy, no UI (wallpaper_scroll_mode is the UI) | Pref:164, Models:164 |
| 7 | wallpaper_scroll_mode | wallpaperScrollMode | text |  | UI: Settings catalogue | Pref:165, Models:168 |
| 8 | icon_pack | iconPack | text |  | UI: Icon pack sheet | Pref:166, Models:169 |
| 9 | scroll_effect | scrollEffect | choice | NONE | UI: Settings catalogue | Pref:167, Models:170 |
| 10 | icon_shape | iconShape | choice | SYSTEM | UI: Settings catalogue | Pref:168, Models:171 |
| 11 | icon_shape_custom | iconShapeCustom | text |  | UI: custom shape editor | Pref:169, Models:173 |
| 12 | subgrid | subgrid | bool | false | UI: Desktop grid dialog checkbox | Pref:170, Models:174 |
| 13 | badges | badges | bool | false | UI: Settings catalogue | Pref:171, Models:175 |
| 14 | badge_counts | badgeCounts | bool | false | legacy mirror of badge_style | Pref:172, Models:176 |
| 15 | badge_style | badgeStyle | text |  | UI: Settings catalogue | Pref:173, Models:178 |
| 16 | badge_apps | badgeApps | textSet | emptySet() | UI: Badged apps picker | Pref:174, Models:180 |
| 17 | hidden_apps | hiddenApps | textSet | emptySet() | UI: hidden-apps picker (Cat:984) and drawer menus | Pref:175, Models:181 |
| 18 | gesture_bindings | gestureBindings | textSet | emptySet() | UI: Gestures page | Pref:176, Models:182 |
| 19 | drawer_groups | drawerGroups | textSet | emptySet() | UI: Drawer groups page (Cat:998) | Pref:177, Models:184 |
| 20 | page_indicator_style | pageIndicatorStyle | choice | LINE | UI: Settings catalogue | Pref:178, Models:186 |
| 21 | page_indicator_auto_hide | pageIndicatorAutoHide | bool | true | UI: Settings catalogue | Pref:179, Models:188 |
| 22 | page_indicator_color | pageIndicatorColor | text |  | UI: Settings catalogue | Pref:180, Models:191 |
| 23 | infinite_scroll | infiniteScroll | bool | false | UI: Settings catalogue | Pref:181, Models:192 |
| 24 | remove_empty_pages | removeEmptyPages | bool | true | UI: Settings catalogue | Pref:182, Models:195 |
| 25 | desktop_padding_h | desktopPaddingH | int range 0..48 | 0 | UI: Settings catalogue | Pref:183, Models:198 |
| 26 | desktop_padding_v | desktopPaddingV | int range 0..48 | 12 | UI: Settings catalogue | Pref:184, Models:199 |
| 27 | desktop_locked | desktopLocked | bool | false | UI: Settings catalogue | Pref:185, Models:200 |
| 28 | dock_enabled | dockEnabled | bool | true | UI: Settings catalogue | Pref:186, Models:201 |
| 29 | dock_pages | dockPages | int range 1..5 | 1 | UI: Settings catalogue | Pref:187, Models:203 |
| 30 | dock_bg_style | dockBgStyle | choice | NONE | UI: Settings catalogue | Pref:188, Models:204 |
| 31 | dock_bg_opacity | dockBgOpacity | float range 0f..1f | 0.3 (30%) | UI: Dock Background opacity slider (Cat:646) | Pref:189, Models:205 |
| 32 | dock_bg_radius | dockBgRadius | int range 0..24 | 14 | UI: Settings catalogue | Pref:190, Models:207 |
| 33 | dock_bg_behind_nav | dockBgBehindNav | bool | false | UI: Settings catalogue | Pref:191, Models:212 |
| 34 | dock_bg_padding | dockBgPadding | bool | false | UI: Settings catalogue | Pref:192, Models:217 |
| 35 | dock_labels | dockLabels | bool | false | UI: Settings catalogue | Pref:193, Models:219 |
| 36 | dock_icon_scale | dockIconScale | float range 0.7..2.0 | 1.0 (100%) | UI: Settings catalogue | Pref:194, Models:220 |
| 37 | widget_overlap | widgetOverlap | bool | false | UI: Settings catalogue | Pref:195, Models:221 |
| 38 | overlap_when_placing | overlapWhenPlacing | bool | false | UI: Settings catalogue | Pref:196, Models:224 |
| 39 | widget_padding | widgetPadding | int range 0..24 | 0 | UI: Settings catalogue | Pref:197, Models:226 |
| 40 | drawer_style | drawerStyle | choice | VERTICAL_GRID | UI: Settings catalogue | Pref:198, Models:227 |
| 41 | drawer_columns | drawerColumns | int range 0..12 | 0 | UI: Drawer grid dialog | Pref:199, Models:229 |
| 42 | drawer_rows | drawerRows | int range 0..20 | 0 | UI: Drawer grid dialog | Pref:200, Models:231 |
| 43 | drawer_auto_keyboard | drawerAutoKeyboard | bool | true | UI: Settings catalogue | Pref:201, Models:234 |
| 44 | drawer_infinite_scroll | drawerInfiniteScroll | bool | false | UI: Settings catalogue | Pref:202, Models:237 |
| 45 | drawer_page_effect | drawerPageEffect | choice | NONE | UI: Settings catalogue | Pref:203, Models:238 |
| 46 | drawer_transition | drawerTransition | choice | SLIDE_UP | UI: Settings catalogue | Pref:204, Models:240 |
| 47 | drawer_tab_bar | drawerTabBar | choice | TOP | UI: Settings catalogue | Pref:205, Models:243 |
| 48 | drawer_tab_style | drawerTabStyle | choice | CLASSIC | UI: Settings catalogue | Pref:206, Models:246 |
| 49 | drawer_tab_content | drawerTabContent | choice | LABEL | UI: Settings catalogue | Pref:207, Models:249 |
| 50 | drawer_tab_align | drawerTabAlign | choice | START | UI: Settings catalogue | Pref:208, Models:250 |
| 51 | drawer_tabs_no_swipe | drawerTabsNoSwipe | bool | false | UI: Settings catalogue | Pref:209, Models:252 |
| 52 | drawer_tabs_loop | drawerTabsLoop | bool | false | UI: Settings catalogue | Pref:210, Models:253 |
| 53 | drawer_frequent_row | drawerFrequentRow | bool | true | UI: Settings catalogue | Pref:211, Models:255 |
| 54 | drawer_remember_position | drawerRememberPosition | bool | false | UI: Settings catalogue | Pref:212, Models:257 |
| 55 | drawer_auto_close | drawerAutoClose | bool | false | UI: Settings catalogue | Pref:213, Models:260 |
| 56 | drawer_folders_first | drawerFoldersFirst | bool | true | UI: Settings catalogue | Pref:214, Models:263 |
| 57 | smart_folders | smartFolders | bool | true | UI: Settings catalogue | Pref:215, Models:265 |
| 58 | smart_folders_dismissed | smartFoldersDismissed | textSet | emptySet() | internal | Pref:216, Models:269 |
| 59 | drawer_icon_scale | drawerIconScale | float range 0.7..2.0 | 1.0 (100%) | UI: Settings catalogue | Pref:217, Models:270 |
| 60 | drawer_padding_h | drawerPaddingH | int range 0..48 | 0 | UI: Settings catalogue | Pref:218, Models:274 |
| 61 | drawer_padding_v | drawerPaddingV | int range 0..48 | 0 | UI: Settings catalogue | Pref:219, Models:275 |
| 62 | drawer_match_desktop | drawerMatchDesktop | bool | true | UI: Settings catalogue | Pref:220, Models:278 |
| 63 | drawer_bg_opacity | drawerBgOpacity | float range 0f..1f | 1.0 (100%) | UI: Drawer Background opacity slider (Cat:873) | Pref:221, Models:279 |
| 64 | drawer_fast_scroller | drawerFastScroller | bool | true | UI: Settings catalogue | Pref:222, Models:281 |
| 65 | drawer_pull_to_search | drawerPullToSearch | bool | false | UI: Settings catalogue | Pref:223, Models:283 |
| 66 | drawer_swipe_indicator | drawerSwipeIndicator | bool | false | UI: Settings catalogue | Pref:224, Models:288 |
| 67 | drawer_swipe_haptic | drawerSwipeHaptic | bool | true | UI: Settings catalogue | Pref:225, Models:289 |
| 68 | swipe_down_haptic | swipeDownHaptic | bool | true | UI: Settings catalogue | Pref:226, Models:292 |
| 69 | drawer_scrubber_color | drawerScrubberColor | text |  | UI: Settings catalogue | Pref:227, Models:294 |
| 70 | drawer_action_buttons | drawerActionButtons | text | PLAY_STORE | UI: Settings catalogue | Pref:228, Models:298 |
| 71 | drawer_isolate_tabs | drawerIsolateTabs | bool | false | legacy, no UI | Pref:229, Models:301 |
| 72 | drawer_sort | drawerSort | choice | ALPHA | UI: Settings catalogue | Pref:230, Models:302 |
| 73 | drawer_sort_buttons | drawerSortButtons | bool | false | UI: Settings catalogue | Pref:231, Models:304 |
| 74 | drawer_work_tab | drawerWorkTab | bool | true | UI: Settings catalogue | Pref:232, Models:306 |
| 75 | drawer_default_tab | drawerDefaultTab | text |  | UI: Settings catalogue | Pref:233, Models:309 |
| 76 | drawer_hide_all_tab | drawerHideAllTab | bool | false | UI: Settings catalogue | Pref:234, Models:310 |
| 77 | label_size | labelSize | int range 9..18 | 12 | UI: Settings catalogue | Pref:235, Models:311 |
| 78 | label_config | labelConfig | text |  | UI: per-surface label overrides | Pref:236, Models:314 |
| 79 | label_color | labelColor | text |  | UI: Settings catalogue | Pref:237, Models:316 |
| 80 | label_shadow | labelShadow | bool | false | UI: Settings catalogue | Pref:238, Models:317 |
| 81 | drawer_labels | drawerLabels | bool | true | UI: Settings catalogue | Pref:239, Models:318 |
| 82 | folder_labels | folderLabels | bool | true | UI: Settings catalogue | Pref:240, Models:319 |
| 83 | icon_normalize | iconNormalize | bool | false | legacy, no UI | Pref:241, Models:320 |
| 84 | reshape_legacy | reshapeLegacy | text | ON | UI: Settings catalogue | Pref:242, Models:325 |
| 85 | icon_normalization | iconNormalization | bool | true | UI: Settings catalogue | Pref:243, Models:329 |
| 86 | icon_shadow | iconShadow | bool | true | UI: Settings catalogue | Pref:244, Models:332 |
| 87 | icon_glass | iconGlass | choice | OFF | UI: Settings catalogue | Pref:245, Models:334 |
| 88 | icon_swipe_indicator | iconSwipeIndicator | bool | true | UI: Settings catalogue | Pref:246, Models:338 |
| 89 | themed_icons | themedIcons | bool | false | UI: Settings catalogue | Pref:247, Models:340 |
| 90 | themed_icons_autogen | themedIconsAutogen | bool | true | UI: Settings catalogue | Pref:248, Models:343 |
| 91 | lock_method | lockMethod | choice | ACCESSIBILITY | UI: Settings catalogue | Pref:249, Models:345 |
| 92 | badge_color | badgeColor | text |  | UI: Settings catalogue | Pref:250, Models:346 |
| 93 | badge_position | badgePosition | choice | TOP_RIGHT | UI: Settings catalogue | Pref:251, Models:347 |
| 94 | badge_scale | badgeScale | float range 0.6..1.6 | 1.0 (100%) | UI: Settings catalogue | Pref:252, Models:348 |
| 95 | badge_text_color | badgeTextColor | text |  | UI: Settings catalogue | Pref:253, Models:350 |
| 96 | badge_corner_radius | badgeCornerRadius | int range 0..100 | 100 | UI: Settings catalogue | Pref:254, Models:352 |
| 97 | badge_outline | badgeOutline | bool | true | UI: Settings catalogue | Pref:255, Models:354 |
| 98 | badge_on_corner | badgeOnCorner | bool | false | UI: Settings catalogue | Pref:256, Models:356 |
| 99 | folder_preview_style | folderPreviewStyle | choice | GRID | UI: Settings catalogue | Pref:257, Models:357 |
| 100 | folder_prioritize_first | folderPrioritizeFirst | bool | false | UI: Settings catalogue | Pref:258, Models:359 |
| 101 | folder_columns | folderColumns | int range 0..10 | 0 | UI: Settings catalogue | Pref:259, Models:361 |
| 102 | folder_close_on_launch | folderCloseOnLaunch | bool | true | UI: Settings catalogue | Pref:260, Models:362 |
| 103 | folder_icon_scale | folderIconScale | float range 0.7..2.0 | 1.0 (100%) | UI: Settings catalogue | Pref:261, Models:365 |
| 104 | folder_match_desktop | folderMatchDesktop | bool | false | UI: Settings catalogue | Pref:262, Models:366 |
| 105 | folder_show_name | folderShowName | bool | true | UI: Settings catalogue | Pref:263, Models:368 |
| 106 | folder_show_count | folderShowCount | bool | false | UI: Settings catalogue | Pref:264, Models:370 |
| 107 | folder_mode | folderMode | choice | WINDOW | UI: Settings catalogue | Pref:265, Models:372 |
| 108 | folder_shadow | folderShadow | bool | true | UI: Settings catalogue | Pref:266, Models:375 |
| 109 | folder_scroll | folderScroll | choice | HORIZONTAL | UI: Settings catalogue | Pref:267, Models:378 |
| 110 | folder_icon_shape | folderIconShape | text |  | UI: Folder icon appearance dialog | Pref:268, Models:381 |
| 111 | folder_icon_outline | folderIconOutline | bool | false | UI: Folder icon appearance dialog | Pref:269, Models:383 |
| 112 | folder_match_window_color | folderMatchWindowColor | bool | false | UI: Folder icon appearance dialog | Pref:270, Models:386 |
| 113 | folder_plate_color | folderPlateColor | text |  | UI: Folder icon appearance dialog | Pref:271, Models:389 |
| 114 | folder_badges | folderBadges | bool | false | UI: Settings catalogue | Pref:272, Models:391 |
| 115 | theme_mode | themeMode | choice | SYSTEM | UI: Settings catalogue | Pref:273, Models:392 |
| 116 | theme_schedule_start | themeScheduleStart | int range 0..1439 | 1140 | UI: Settings catalogue | Pref:274, Models:395 |
| 117 | theme_schedule_end | themeScheduleEnd | int range 0..1439 | 420 | UI: Settings catalogue | Pref:275, Models:396 |
| 118 | accent_color | accentColor | choice | BLUE | UI: Settings catalogue | Pref:276, Models:397 |
| 119 | drawer_bg_color | drawerBgColor | text |  | legacy, no UI | Pref:277, Models:399 |
| 120 | folder_bg_color | folderBgColor | text |  | legacy, no UI | Pref:278, Models:400 |
| 121 | palette_source | paletteSource | choice | SYSTEM | UI: Settings catalogue | Pref:279, Models:404 |
| 122 | palette_seed | paletteSeed | text |  | UI: Color palette dialog | Pref:280, Models:405 |
| 123 | style_config | styleConfig | text |  | UI: Style sheets and Window corner radius | Pref:281, Models:406 |
| 124 | widget_corner_radius | widgetCornerRadius | int range 0..32 | 16 | UI: Settings catalogue | Pref:282, Models:408 |
| 125 | show_scrims | showScrims | bool | false | UI: Settings catalogue | Pref:283, Models:409 |
| 126 | wallpaper_zoom | wallpaperZoom | bool | true | UI: Settings catalogue | Pref:284, Models:410 |
| 127 | auto_add_apps | autoAddApps | bool | true | UI: Settings catalogue | Pref:285, Models:412 |
| 128 | label_font | labelFont | choice | DEFAULT | UI: Settings catalogue | Pref:286, Models:413 |
| 129 | label_single_line | labelSingleLine | bool | true | UI: Settings catalogue | Pref:287, Models:417 |
| 130 | label_even_rows | labelEvenRows | bool | false | UI: Even row spacing (legacy shared key) | Pref:288, Models:423 |
| 131 | drawer_even_rows | drawerEvenRows | bool | false | UI: Even row spacing (Drawer) | Pref:289, Models:424 |
| 132 | folder_even_rows | folderEvenRows | bool | false | UI: Even row spacing (Folders) | Pref:290, Models:425 |
| 133 | dock_infinite_scroll | dockInfiniteScroll | bool | false | UI: Settings catalogue | Pref:291, Models:426 |
| 134 | dock_match_desktop | dockMatchDesktop | bool | true | UI: Settings catalogue | Pref:292, Models:429 |
| 135 | dock_overlay | dockOverlay | bool | false | UI: Settings catalogue | Pref:293, Models:431 |
| 136 | dock_auto_close | dockAutoClose | bool | false | UI: Settings catalogue | Pref:294, Models:432 |
| 137 | dock_remember_position | dockRememberPosition | bool | false | UI: Settings catalogue | Pref:295, Models:433 |
| 138 | dock_padding_h | dockPaddingH | int | 0 | UI: Settings catalogue | Pref:296, Models:435 |
| 139 | dock_padding_v | dockPaddingV | int | 0 | UI: Settings catalogue | Pref:297, Models:436 |
| 140 | search_web_provider | searchWebProvider | choice | GOOGLE | UI: Settings catalogue | Pref:298, Models:438 |
| 141 | search_web_custom_url | searchWebCustomUrl | text |  | UI: Settings catalogue | Pref:299, Models:440 |
| 142 | search_contacts | searchContacts | bool | false | UI: Settings catalogue | Pref:300, Models:441 |
| 143 | search_shortcuts | searchShortcuts | bool | true | UI: Settings catalogue | Pref:301, Models:442 |
| 144 | search_folders | searchFolders | bool | false | UI: Settings catalogue | Pref:302, Models:445 |
| 145 | search_window_mode | searchWindowMode | choice | IMMERSIVE | UI: Settings catalogue | Pref:303, Models:448 |
| 146 | search_apps_one_row | searchAppsOneRow | bool | true | UI: Settings catalogue | Pref:304, Models:451 |
| 147 | search_contact_cards | searchContactCards | bool | true | UI: Settings catalogue | Pref:305, Models:454 |
| 148 | search_cards | searchCards | bool | true | UI: Settings catalogue | Pref:306, Models:456 |
| 149 | search_calculator | searchCalculator | bool | true | UI: Settings catalogue | Pref:307, Models:457 |
| 150 | search_hidden_apps | searchHiddenApps | bool | false | UI: Settings catalogue | Pref:308, Models:459 |
| 151 | search_history | searchHistory | bool | true | UNUSED (no reader, no UI) | Pref:309, Models:460 |
| 152 | search_private_keyboard | searchPrivateKeyboard | bool | true | UI: Settings catalogue | Pref:310, Models:463 |
| 153 | search_window_hint | searchWindowHint | bool | true | UI: Settings catalogue | Pref:311, Models:466 |
| 154 | search_query_shortcuts | searchQueryShortcuts | bool | true | UNUSED (no reader, no UI) | Pref:312, Models:469 |
| 155 | search_bar_widget_id | searchBarWidgetId | int | 0 | UI: desktop search bar menu Replace | Pref:313, Models:473 |
| 156 | search_bar_widget_provider | searchBarWidgetProvider | text |  | UI: desktop search bar menu Replace | Pref:314, Models:474 |
| 157 | search_chips | searchChips | text |  | UI: Search provider chips dialog | Pref:315, Models:477 |
| 158 | home_search | homeSearch | bool | false | legacy mirror of home_button_action | Pref:316, Models:480 |
| 159 | home_button_action | homeButtonAction | text | OPEN_DRAWER | UI: Settings catalogue | Pref:317, Models:483 |
| 160 | home_button_on_main_page | homeButtonOnMainPage | bool | true | UI: Settings catalogue | Pref:318, Models:487 |
| 161 | home_return_to_default_page | homeReturnToDefaultPage | bool | true | UI: Settings catalogue | Pref:319, Models:490 |
| 162 | search_bar_config | searchBarConfig | text |  | UI: Desktop / Drawer search bar pages | Pref:320, Models:493 |
| 163 | popup_notifications | popupNotifications | bool | true | UI: Settings catalogue | Pref:321, Models:495 |
| 164 | popup_card_bg | popupCardBg | bool | true | UI: Settings catalogue | Pref:322, Models:498 |
| 165 | popup_group_shortcuts | popupGroupShortcuts | bool | false | UI: Settings catalogue | Pref:323, Models:501 |
| 166 | popup_action_icons | popupActionIcons | bool | false | UI: Settings catalogue | Pref:324, Models:504 |
| 167 | popup_style | popupStyle | choice | BLOCK | UI: Settings catalogue | Pref:325, Models:506 |
| 168 | popup_items_home | popupItemsHome | text |  | UI: Popup menu items dialog | Pref:326, Models:509 |
| 169 | popup_items_drawer | popupItemsDrawer | text |  | UI: Popup menu items dialog | Pref:327, Models:510 |
| 170 | drop_targets | dropTargets | bool | false | UI: Settings catalogue | Pref:328, Models:514 |
| 171 | undo_remove | undoRemove | bool | true | UI: Settings catalogue | Pref:329, Models:516 |
| 172 | disable_animations | disableAnimations | bool | false | UI: Settings catalogue | Pref:330, Models:518 |
| 173 | animation_speed | animationSpeed | choice | RELAXED | UI: Settings catalogue | Pref:331, Models:520 |
| 174 | launch_animation | launchAnimation | choice | ADAPTIVE_ICON | UI: Settings catalogue | Pref:332, Models:523 |
| 175 | hide_status_bar | hideStatusBar | bool | false | UI: Settings catalogue | Pref:333, Models:526 |
| 176 | dark_status_icons | darkStatusIcons | choice | AUTO | UI: Settings catalogue | Pref:334, Models:527 |
| 177 | transparent_nav | transparentNav | bool | true | UI: Settings catalogue | Pref:335, Models:528 |
| 178 | nav_bar_buttons | navBarButtons | choice | AUTO | UI: Settings catalogue | Pref:336, Models:530 |
| 179 | transparent_status | transparentStatus | bool | true | UI: Settings catalogue | Pref:337, Models:533 |
| 180 | home_rotation | homeRotation | bool | false | legacy, no UI | Pref:338, Models:535 |
| 181 | home_orientation | homeOrientation | text |  | UI: Settings catalogue | Pref:339, Models:538 |
| 182 | feed_enabled | feedEnabled | bool | true | UI: Settings catalogue | Pref:340, Models:542 |
| 183 | feed_edge_swipe | feedEdgeSwipe | bool | true | UI: Settings catalogue | Pref:341, Models:543 |
| 184 | feed_show_search | feedShowSearch | bool | true | UI: Settings catalogue | Pref:342, Models:544 |
| 185 | feed_bar_buttons | feedBarButtons | text | DATE,SETTINGS | UI: Settings catalogue | Pref:343, Models:547 |
| 186 | feed_show_frequent | feedShowFrequent | bool | true | UNUSED (no reader, no UI) | Pref:344, Models:548 |
| 187 | feed_show_shortcuts | feedShowShortcuts | bool | true | UNUSED (no reader, no UI) | Pref:345, Models:550 |
| 188 | feed_show_media | feedShowMedia | bool | true | UI: Settings catalogue | Pref:346, Models:551 |
| 189 | feed_show_calendar | feedShowCalendar | bool | false | UI: Settings catalogue | Pref:347, Models:552 |
| 190 | feed_show_contacts | feedShowContacts | bool | false | UI: Settings catalogue | Pref:348, Models:553 |
| 191 | feed_shortcut_rows | feedShortcutRows | int range 1..3 | 1 | UNUSED (no reader, no UI) | Pref:349, Models:556 |
| 192 | labs_enabled | labsEnabled | bool | false | UNUSED (no longer read) | Pref:350, Models:560 |
| 193 | labs_show_component | labsShowComponent | bool | false | UI: Settings catalogue | Pref:351, Models:563 |
| 194 | labs_export_png | labsExportPng | bool | false | UI: Settings catalogue | Pref:352, Models:565 |
| 195 | labs_big_grid | labsBigGrid | bool | false | UI: Settings catalogue | Pref:353, Models:567 |

## 21. Greps that found nothing (so nothing is claimed)

- `cancelNotification`, `BiometricPrompt` / passcode, `getLastKnownLocation`: no matches under `app/src/main/java` (badges only read notifications; hidden apps are not locked; night mode Auto uses the time zone, not location). `INTERNET` is not among the manifest permissions (`Manifest:4-39`).
- No code names Nova Launcher, Lawnchair or Smart Launcher; imports are keyed on archive table structure (13.2).
- Lock layout is a plain setting only: none of the 21 `GestureAction` values toggles it (section 7.3).

## 22. Coverage notes (what was and was not read)

- Read in full: `ui/settings/SettingsCatalogue.kt`, `data/Pref.kt`, `data/LauncherPreferences.kt`, `data/SettingEnums.kt`, `data/GridLimits.kt`, `LauncherPrefs` (`data/Models.kt` 1-736), `gesture/*` (4 files), `ui/ActionRunner.kt`, `ui/BackupTransfer.kt`, `ui/settings/EnumLabels.kt`, `ui/settings/LabsPermission.kt`, `ui/settings/SurfaceOpacity.kt`, `HypernovaAccessibilityService.kt`, `HypernovaDeviceAdmin.kt`, `AndroidManifest.xml`, `res/values/strings.xml` (all 1165 lines), `README.md`, the fastlane long description and changelog 30.
- Read in part (headers, comments and the regions named in the evidence): `SettingsActivity.kt` (about two thirds), `LauncherActivity.kt` (menus, swipes, wallpapers, search-bar menus, home button; roughly 15%), `ui/DrawerController.kt` and `ui/LauncherViewModel.kt` (greps and anchors only), `ui/LiveDragController.kt` (header), `data/LauncherRepository.kt` (pages, backup, import, reset), `data/WorkspaceGeometry.kt` (comments), `ui/WidgetController.kt` (outline), `ui/FeedController.kt`, `ui/SearchController.kt`, `data/IconPackRepository.kt`, `data/imports/*` (BackupFiles, the first 340 lines of BackupLayouts, LayoutConverter 60-300, headers of the rest), `onboarding/*` (headers, step constants, choices), `ui/settings/groups/*` (string references only).
- Not opened: `ui/settings/preview/SettingsPreviewView.kt` (87 KB), `ui/WorkspacePagerAdapter.kt`, `ui/AppDrawerAdapter.kt`, `data/AppCatalog.kt`, `data/IconRenderer.kt` beyond headers, layout XML, drawables, the `baselineprofile` module, tests, and `docs/nova_features_web.md` (the Nova side of the comparison).
- Counting rule for the area totals: items per area = table rows + bullet items in that area's sections.
