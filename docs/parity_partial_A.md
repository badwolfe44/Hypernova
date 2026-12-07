# Parity table, area A: Home screen and Dock (Nova 9.0.3 vs Hypernova)

Evidence conventions: paths are under `app/src/main/java/com/hypernova/launcher/`. `Cat:N` = `ui/settings/SettingsCatalogue.kt` line N (settings row registry). Every Present/Partial cite below was opened or grepped in the code (not copied from the inventory). Missing rows list the grep terms tried (searched under `app/src/main`, case-insensitive).

| Area | Feature | Nova behavior | Hypernova status | Evidence | Difficulty | Recommended model / effort | Reason |
|---|---|---|---|---|---|---|---|
| Grid | Desktop grid (rows x columns) | Desktop grid dialog sets rows and columns, default 6 x 5. | Present | Cat:436-440; SettingsActivity.kt:1633-1675 (steppers rows/cols 2..12); data/GridLimits.kt:7-12 (24 with Labs Big grid) | n/a | n/a | Same dialog pattern as Nova. |
| Grid | Subgrid positioning | Checkbox in the grid dialog that allows half-cell placement of icons and widgets. | Present | SettingsActivity.kt:1661-1671 (checkbox, Pref.subgrid); ui/WorkspaceDrops.kt:240,366 (half-cell snap); ui/WorkspacePagerAdapter.kt:56-84; data/WorkspaceGeometry.kt:41-45 (halfCells widgets) | n/a | n/a | Half-cell icons and widgets both handled. |
| Grid | Snap-to-grid on/off toggle | Older guides mention a checkbox to turn grid snapping off for free placement; Nova 9.0.3 live app showed no such option. | Missing | grep terms: snapToGrid, snap_to_grid, gridSnap, "snap to grid", freePlace, freeform (only a WideScreen.kt comment about freeform windows matched) | large | Opus 5.5, high effort | Free placement changes drop geometry and saved layout; UNSURE it still exists in Nova (only one older third-party source). |
| Grid | Drop placement and neighbour push-aside | Dropping on an occupied cell makes room by moving neighbours, otherwise snaps to nearest free cell. | Present | data/WorkspaceGeometry.kt:12-29 (collision model), :423 (reorder skipped only when overlap allowed); ui/WorkspaceDrops.kt:224-262 | n/a | n/a | Own drag engine with push-aside preview. |
| Grid | Overlap when placing | Advanced switch: home items may overlap while being placed. | Present | Cat:593-598; data/WorkspaceGeometry.kt:24-29,423; ui/WorkspaceDrops.kt:261; data/LauncherRepository.kt:526,1410 | n/a | n/a | Pref overlap_when_placing feeds the geometry. |
| Widgets | Widget overlap when resizing | Advanced switch: widgets may be resized under or over other home items. | Partial | Cat:588-592; data/WorkspaceGeometry.kt:196-201 and :299-329 (resizeRoom calls isAreaFree without ignoreItems): the switch only lets other WIDGETS stop blocking; icons and folders still block a resize | large | Opus 5.5, high effort | Changes resize-room geometry used by the resize frame; ignoring non-widget items needs care with saved cell data. |
| Padding | Desktop padding (width and height) | Padding dialog with width x height presets, default None x None. | Present | Cat:555-568 (horizontal and vertical sliders 0..48 dp); ui/WorkspacePagerAdapter.kt:370 | n/a | n/a | Sliders instead of presets, finer than Nova. |
| Icons | Desktop icon size | Layout slider scaling home icons, default 125% in wizard. | Present | Cat:402-411 (70..200 %, step 5) | n/a | n/a | Slider with fit hint. |
| Labels | Show or hide home labels | Label switch in Layout. | Present | Cat:412-415 (LabelGroup shown/setShown) | n/a | n/a | |
| Labels | Label font | Choice of label typeface (older guides mention Condensed and Light). | Partial | Cat:420-425; ui/LabelStyler.kt:18-24 (Default, Condensed, Serif, Monospace; no Light weight) | small | Sonnet 5.5, low effort | Adding a Light or other font is one more enum value plus typeface mapping; Nova's exact font list is UNSURE (third-party sources only). |
| Labels | Label size | Slider for label text size. | Present | Cat:416-419 (9..18 sp) | n/a | n/a | |
| Labels | Label colour | Label colour picker (lives under Style in Nova). | Present | Cat:1561 (rows.color label_color, default plus curated and custom colours) | n/a | n/a | |
| Labels | Label lines (single versus multi-line) | Toggle one-line or wrapped labels. | Present | Cat:428-429 (labelSingleLine) | n/a | n/a | |
| Labels | Label shadow | Toggle drop shadow on labels. | Present | Cat:426-427 (labelShadow) | n/a | n/a | |
| Icons | Icon shadow toggle | Look and feel switch that shows or hides shadows behind icons. | Present | Cat:1492-1494 (Pref.iconShadow); data/IconRenderer.kt:115 | n/a | n/a | |
| Wallpaper | Wallpaper scrolling (On, Off, Reverse) | Choice for wallpaper panning with page swipes. | Present | Cat:444-447; ui/Animations.kt:167-170 (ON, OFF, REVERSE) | n/a | n/a | Same three values. |
| Wallpaper | Wallpaper zoom effects | Advanced switch zooming the wallpaper in and out between launcher states. | Partial | Cat:450-454; ui/WallpaperZoom.kt:7-25 (hidden-API reflection; row is left out where the platform blocks it); used for drawer, folders, private card, drag: LauncherActivity.kt:264,1540,2656,4324, ui/LiveDragController.kt:791 | medium | Sonnet 5.5, high effort | Works only where the non-SDK call is allowed (newer Android blocks it, row vanishes); needs research for a supported route. UNSURE how Nova achieves it on API 36. |
| Scroll | Transition effects | Page transition list: None, Simple, Cube, Card stack, Tablet, Revolving door, Flip, Flip vertical, In and out, Accordion, Glass, Wipe, Zoom fade, Throw. | Present | ui/PageTransformers.kt:11-27 (16 effects, all of Nova's names plus Zoom and Depth); Cat:478-481 | n/a | n/a | Superset of Nova's list. |
| Scroll | Infinite scroll (home) | Switch: last page wraps to first. | Present | Cat:543-548; ui/WorkspacePagerAdapter.kt:213; LauncherActivity.kt:1350,2130 | n/a | n/a | Turns off swipe-left/right gestures (as Nova needs for feed). |
| Scroll | Page indicator style | Choice None, Circle, Dot, Line, default Line. | Present | Cat:527-530; ui/PageIndicatorView.kt:19-23 (NONE, DOTS, CIRCLE, LINE) | n/a | n/a | |
| Scroll | Page indicator colour | Colour set under Style in Nova. | Present | Cat:532-536; LauncherActivity.kt:1990 (falls back to label colour) | n/a | n/a | |
| New apps | Auto-add new apps to home | Switch (off by default) placing newly installed apps on the home screen. | Present | Cat:461-465; ui/LauncherViewModel.kt:490; data/AutoAdd.kt:42 | n/a | n/a | Default is on in Hypernova, off in Nova. |
| Lock | Lock layout | Advanced switch preventing home layout changes. | Present | Cat:583-587; ui/DesktopLock.kt:14 | n/a | n/a | Also hides editing menu rows. |
| System | Status and bottom shadow | Advanced switch placing shadows at top and bottom of screen for contrast. | Present | Cat:455-460; LauncherActivity.kt:2455-2456 (scrimTop and scrimBottom) | n/a | n/a | One switch for both edges. No separate dock-shadow toggle. |
| Search bar | Desktop search bar placement | Choice None, Widget, Dock above icons, Dock below icons, Persistent. | Present | Cat:372-381 (None, Dock above, Dock below, Persistent, plus Top); ui/SearchBarConfig.kt:13; widget swap via bar long-press Replace LauncherActivity.kt:3073-3092 | n/a | n/a | WIDGET exists only through the Replace menu, not in the picker. |
| Search bar | Desktop search bar appearance | Style page: corner radius, shadow, transparency and colours for the desktop bar. | Present | ui/SearchBarConfig.kt:35-62 (radius, alpha, wireframe, shadow, chips, hint, glass); Cat:1169,1193-1210 | n/a | n/a | More options than Nova (glass, buttons). |
| Search bar | Weather in search bar | Optional weather icon and temperature inside the search bar. | Missing | grep terms: weather (no matches in any .kt file); manifest has no INTERNET permission | large | Opus 5.5, high effort | needs an alternative design: weather needs a data source and location or network access Hypernova deliberately lacks. Only older third-party Nova sources mention it. |
| Widgets | Global widget padding | Padding for widget frames, per widget or global. | Present | Cat:599-605 (0..24 dp) | n/a | n/a | |
| Widgets | Per-widget padding | Long-press widget menu item to thicken or thin its border. | Present | LauncherActivity.kt:3553-3600 (Padding row); ui/WidgetController.kt:495 | n/a | n/a | |
| Widgets | Widget corner radius | Slider for rounding widget corners, default 16 dp. | Present | Cat:606-613 (0..32); ui/WidgetController.kt:695-701 | n/a | n/a | Default 16 matches. |
| Widgets | Widget resize handles | Resize any widget with a frame, in whole or half cells. | Present | widget/WidgetResizeFrame.kt:12-27; ui/WidgetController.kt:570-572 (units 2 with subgrid) | n/a | n/a | |
| Widgets | Widget colour picker (Material You recolour) | Apply Material You or preset colours to widgets that support it (Nova 8.0.4+). | Missing | grep terms: widget.?(color/theme/recolor/material), dynamicColor.*widget, colorResources (only ui/theme/CustomAccent.kt ColorResourcesOverride for app UI matched) | medium | Sonnet 5.5, high effort | Needs RemoteViews colour-resource override per widget on newer Android plus a picker; several files but a known pattern. |
| Pages | Desktop previews (pinch in) | Overview of pages: reorder, delete, add, set default. | Present | ui/DesktopPreviewsOverlay.kt:21-45,190-229; ui/ActionRunner.kt:138 | n/a | n/a | Reachable by gesture or action. |
| Pages | Default home page | Mark one page as the home page. | Present | ui/DesktopPreviewsOverlay.kt:45,196-198; ui/HomeEditController.kt:35 | n/a | n/a | |
| Pages | Page count limit | Nova allows an unlimited number of desktop pages (4.0 changelog). | Partial | data/LauncherRepository.kt:1599 (MAX_PAGES = 9), also clamped at :600,612, data/imports/LayoutConverter.kt:82,130, LauncherActivity.kt:5252 | small | Sonnet 5.5, medium effort | Mostly raising one constant, but backup import clamps and pager and indicator behaviour at many pages need a check. UNSURE Nova is truly unlimited today (only an old changelog). |
| Edit | Desktop edit mode with widget panel | Long-press empty space opens edit mode with a widgets panel. | Present | ui/HomeEditController.kt:21-26 | n/a | n/a | Also has wallpaper and settings chips. |
| Edit | Icon long-press menu | Remove, Widgets, App info, Edit plus app shortcuts. | Present | LauncherActivity.kt:3553-3662 (showWorkspaceItemMenu rows Remove, Widgets, App info, Edit) | n/a | n/a | |
| Edit | Drop targets | Switch: while dragging, desktop zooms out and shows Remove, Uninstall and App info targets. | Partial | Cat:571-576; ui/LiveDragController.kt:1719-1740 (top bar with Remove, App info, Uninstall; no desktop zoom-out during the drag, grep zoom in that file shows only wallpaper and edit-mode zoom) | large | Opus 5.5, high effort | Zoom-out during a drag touches drag handling and canvas transform. UNSURE how Nova's zoom looks; core targets already work. |
| Edit | Undo bar after removal | Switch for a short undo window after removing an item. | Present | Cat:577-581 | n/a | n/a | |
| Edit | Separate home and lock wallpaper | Set wallpapers for home and lock (Android 7+). | Present | LauncherActivity.kt:5012-5018; WallpaperCropActivity.kt:103-105 (home, lock, both) | n/a | n/a | Own crop screen. |
| System | Allow home screen rotation | Switch allowing the home screen to rotate. | Present | Cat:513-525; LauncherActivity.kt:2081-2091 (Default, Auto-rotate, Force portrait, Force landscape) | n/a | n/a | More choices than Nova. |
| System | Show notification bar | Show or hide status bar on home. | Present | Cat:488-492 (hide_status_bar) | n/a | n/a | |
| System | Transparent notification bar | Off makes the bar black. | Present | Cat:503-507 | n/a | n/a | |
| System | Transparent navigation bar | Off makes the bar black. | Present | Cat:508-512 | n/a | n/a | |
| System | Dark icons (Auto) in notification bar | Choose dark or light status-bar icons, Auto by default. | Present | Cat:493-498 | n/a | n/a | Also nav bar buttons Cat:499-502. |
| System | Wallpaper in display cutout | Wallpaper extends into the notch. | Present | LauncherActivity.kt:2400-2409 (LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES) | n/a | n/a | |
| Animation | Disable animations | Switch turning off launcher animations. | Present | Cat:469-473; Animations.kt enabled() used at LiveDragController.kt:1735 | n/a | n/a | Plus Animation speed Cat:474-477. |
| Animation | App launch animation | Choice: System, Adaptive icon, Circle, Reveal, Slide up, Zoom, Blink, Slide left. | Present | Cat:482-485; LauncherActivity.kt:2977 (single launch choke point) | n/a | n/a | Same eight options. |
| Dock | Dock enable | Switch showing the dock. | Present | Cat:620-624 | n/a | n/a | |
| Dock | Dock icon size and match desktop | Own icon slider unless Match desktop size is ticked (default on). | Present | Cat:686-700 (match switch hides the 70..200 slider) | n/a | n/a | |
| Dock | Dock labels | Label switch (off by default). | Present | Cat:701-708; LauncherActivity.kt:4900-4936 | n/a | n/a | Plus per-dock label overrides Cat:709. |
| Dock | Dock padding | Padding dialog, width and height presets (default Auto x Medium). | Present | Cat:712-727 (horizontal and vertical sliders 0..48 dp) | n/a | n/a | Sliders instead of presets. |
| Dock | Dock background | Switch for a dock background (colour and transparency under Style). | Present | Cat:641-671 (switch, opacity, radius, behind-nav, inset); style target Cat:2018 | n/a | n/a | More controls than Nova. |
| Dock | Dock icon count | Dialog for icons per dock page, default 5. | Present | Cat:625-633; data/GridLimits.kt:11-12 (3..7, 12 with Labs Big grid) | n/a | n/a | Minimum is 3; Nova's minimum unverified (a forum says 1). |
| Dock | Dock pages | Dialog for number of dock pages, default 1. | Present | Cat:634-640; data/Pref.kt:140,187 (1..5); ui/DockPages.kt:18-20 | n/a | n/a | Cap of 5; Nova's cap unknown. |
| Dock | Draw behind navigation bar | Dock background extends under the nav bar. | Present | Cat:672-676 | n/a | n/a | |
| Dock | Dock infinite scroll | Wrap-around dock pages. | Present | Cat:729-734; LauncherActivity.kt:1392 | n/a | n/a | |
| Dock | Display as overlay | Dock floats above desktop for smoother dock toggling. | Present | Cat:741-746; LauncherActivity.kt:2438,2533 | n/a | n/a | |
| Dock | Dock automatically closes | Hide dock after launching an app (use with a toggle gesture). | Present | Cat:747-752; LauncherActivity.kt:2933-2934 | n/a | n/a | Only available with overlay on. |
| Dock | Dock remember position | Keep the last dock page. | Present | Cat:735-740; LauncherActivity.kt:1042,1396 | n/a | n/a | |
| Dock | Toggle dock action | Gesture or icon action that shows or hides the dock. | Present | gesture/GestureAction.kt:41; ui/ActionRunner.kt:128-131; LauncherActivity.kt:2950-2956 | n/a | n/a | |
| Dock | Dock swipe actions | Swipe up or down on a dock icon runs an action (Prime in Nova). | Present | LauncherActivity.kt:4900,4933,4969 (same bind and attachIconSwipe for dock icons) | n/a | n/a | Shared per-icon swipe mechanism; tested only by code reading. |
| Dock | Folders in the dock | Dock accepts folders. | Present | data/DockFolders.kt (file); ui/LiveDragController.kt:1285-1291 (handleDropToDock with merge) | n/a | n/a | |
| Dock | Widgets in the dock | Dock can hold a widget or search bar widget (older changelog entries 3.0, 5.5). | Missing | grep terms: widget_not_in_dock, dockable( (ui/LiveDragController.kt:1285,1319 refuses widgets with a toast) | large | Opus 5.5, high effort | Dock slots are rank-based icon cells (ui/DockPages.kt) with no spans; widget support changes dock geometry and saved layout. UNSURE it remains in Nova 9 (changelog only). |
| Dock | Vertical dock in landscape | Dock placed at the side in landscape (8.0.18 changelog mentions vertical dock background). | Missing | grep terms: vertical dock, sideDock, dock.*(side/vertical) (none); LauncherActivity.kt:2074-2077,2272-2275 shows landscape keeps a bottom dock row | large | Opus 5.5, high effort | Needs an alternate dock axis in layout, drag targeting and dock pages. UNSURE Nova 9 does this on phones (changelog sentence only). |

## Notes

Hypernova strengths (in this area, not in the Nova lists):
- Large icon: home icons and folders can be 2 x 2 cells (LauncherActivity.kt:3697, data/LargeIcons.kt).
- Widget stacking menu: Bring to front and Send to back (LauncherActivity.kt:3602).
- Remove empty pages (Cat:549-554; data/LauncherRepository.kt:661) and auto-hiding page indicator (Cat:537-542).
- Per-dock, per-drawer and per-folder label overrides (Cat:709) and a per-app Hide label in the Edit sheet.
- Home-edge swipes flip pages under gesture navigation (ui/HomeEdgeSwipes.kt:1-14).
- Accessible move actions for every icon (ui/ItemMoveActions.kt), foldable and tablet starting profile (data/DeviceProfile.kt:50).
- Dock background has opacity, radius and inset controls (Cat:646-684); rotation has four choices (Cat:513) versus Nova's single switch.
- Wallpaper cropper that targets home, lock or both (WallpaperCropActivity.kt:103-105).

Other notes:
- Defaults differ: Hypernova auto-adds new apps by default (on; Nova off), starts with page indicator Line like Nova, scroll effect NONE (Nova default is not recorded in the dump).
- Nova's Home screen desktop and dock padding use presets; Hypernova uses dp sliders (counted Present).
- Nova's Style tab owns the home, dock and search-bar colours; the equivalent here is Style (Cat:2015-2018); colours belong to the style reviewer, not this table.
- Free versus Prime was not marked for any row in the live dump; Prime hints from the web file: dock swipes, icon swipes and extended scroll effects are Prime in Nova and are already present here.
- Nova's page-count and dock-widget claims come only from old changelog lines in nova_features_web.md; confirm on a live Nova before spending effort.
