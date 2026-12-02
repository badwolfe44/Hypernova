# Nova Launcher 9.0.3 - live settings dump

Raw findings from the live audit of the official Nova Launcher on an Android 16 (API 36, Google Play image) emulator. Behaviour and option names only; nothing was decompiled and no code, strings or assets were copied. Generated 2026-12-01.

## 0. Method, environment and honest caveats

- **App under test:** Nova Launcher `com.teslacoilsw.launcher` 9.0.3 (code 90301) plus the legacy Prime unlock package `com.teslacoilsw.launcher.prime`. Settings shows *"Nova Prime - Activated by Pro Key APK"*, so Prime features were unlocked during the audit.
- **How it was read:** `adb shell uiautomator dump` (text, not screenshots) driven by a recursive crawler I wrote, then a second *tap-free* sweep that scrolled every page top to bottom to catch anything the crawler missed. Nova 9's settings are Jetpack Compose, so nothing is `clickable`; rows were found by their text containers.
- **Defaults:** all values are from a clean state (Nova app data cleared, first-run wizard clicked through with its defaults). Checkbox states that the dump cannot expose were read from screenshots (section 6).
- **Prime flag is NOT in this file.** With Prime unlocked, Nova shows no lock icons or badges on settings, so the UI gives no per-option Prime/free signal. Use `docs/nova_features_web.md` (web research, with its conflicts flagged) for the free/Prime split. I did not test without Prime.
- **Mistakes made and cleaned up:** my first crawler tapped slider buttons (icon size 125% -> 120%, restored); later crawler versions tapped some switch-like rows and gesture action choices. Each time I cleared Nova's data and re-ran the first-run wizard, so the defaults recorded here come from clean states. No purchase, trial, sign-in or Google-account change was made. The first-run paywall (Prime / "Nova Plus" plans) was dismissed with "Not now".
- **Not opened (risky or out of scope), listed so nothing is silently missing:** Manage Subscription, Say thanks, About, Contact support, Select default launcher, Nova AI chat, Data & Privacy, Report usage, Restart, Reset to default, Quick start, Share backup, the Prime/changelog row, "Help improve folders / Contribute app categorizations", the cards editors and each integration's connect flow.
- **Known thin spots:** the *Hide apps* list rendered no app rows in the accessibility tree (only the title), so its contents are unrecorded. Style > search-bar pages have a Palette sub-view that was only partly walked. Sliders show their value but not their min/max. The *Folders* and *Look & feel* pages have no expandable Advanced section.

## 1. Settings map

Two bottom tabs: **Settings** and **Style**. Settings tab rows (summary text in brackets): Search; Nova AI (Chat and privacy); Home screen (grid, icon layout, dock...); App drawer; Folders; Search (search window and bar); Cards; Look & feel; Gestures & inputs; Feed page; Integrations; Notification badges; Backup & restore; Manage Subscription; version/changelog row; Select default launcher; Say thanks; About; Contact support; FAQ and Twitter links; and a collapsed **Advanced** section (Error & usage reporting, Report usage and crash information, Data & Privacy, Restart Nova Launcher, Screen lock method).
Style tab: Palette (System / Mode: Follow system) and colour pages for Nova Settings, Home screen, App drawer, Folders, Popup menu, Nova Now, Desktop search bar, Drawer search bar, Nova Now search bar.

## 2. First-run wizard (defaults it showed)

1. Paywall screen (Prime $4.99/year, "Nova Plus" $99.99/year or $14.99/month, 3-day trial) with a "Not now" button.
2. Search: Mode **Immersive**; Shortcut Search **on** (local on-device indexing of app shortcuts and contacts); Contact Search **off**; Home screen search bar placement **Dock (Below icons)**; App drawer search bar placement **Top**.
3. App drawer: style **Vertical**; Show Keyboard on; Frequently used apps on; Frequently used shortcuts on; Smart Folders on.
4. Icon style: icon size **125%**; shapes Round (default) / Squircle / Rounded square / Flower / More.
5. "Setup is finished" -> Go home. (Quick start in Backup & restore re-launches this wizard.)

## 3. Page-by-page tables

Columns: *Default / summary* is what the row showed at default. *Opens*: dialog / screen / sub-view / no visible change (a switch-like row). *Choices seen* are the options listed by a dialog (dialogs were dismissed without choosing). Text after a table headed **Seen only by the sweep** was not in the crawl rows.


### settings

| Item | Type | Default / summary | State | Opens | Choices seen |
|---|---|---|---|---|---|
| Nova Launcher | header/label |  |  |  |  |
| Search | row |  |  | not opened |  |
| Nova AI | row | Chat and privacy |  | not opened |  |
| Home screen | row | Set grid, icon layout, dock settings, and more |  | screen |  |
| App drawer | row | Set layout, style, opening gesture, and more |  | screen |  |
| Folders | row | Set window styles, background colors, and icon layout |  | screen |  |
| Search | row | Nova's search window and bar configuration |  | not opened |  |
| Cards | row | Build cards to show in Nova Search or set conditions for them to appear in your app drawer or feed |  | screen |  |
| Look & feel | row | Icon preferences, popup menu, and notification bar options |  | screen |  |
| Gestures & inputs | row |  |  | screen |  |
| Gestures & inputs | row | Define secondary home button action, along with swipe, tap, and pinch gestures on home screen |  | screen |  |
| Feed page | row | Control and customize the feed pages at the edge of your home screen |  | screen |  |
| Integrations | row | Connect other Apps to Nova, for example to enhance shortcut search content |  | screen |  |
| Notification badges | row | Choose from dynamic badges, notification dots, or numeric dots |  | screen |  |
| Backup & restore | row | Backup or restore existing Nova setup and settings or reset to default |  | not opened |  |
| Manage Subscription | row | Nova Prime · Activated by Pro Key APK |  | not opened |  |
| Nova Prime 90301 (9.0.3) | row | Tap to see the current changelog and to check for updates |  | not opened |  |
| Select default launcher | row | Nova Launcher |  | not opened |  |
| Say thanks | row | If you enjoy Nova Launcher, drop us a comment in the Play Store |  | not opened |  |
| About | row | Nova Launcher information, open source licenses, and translation information |  | not opened |  |
| Contact support | row | If you're having issues, have a question, or simply love Nova, this is where you can get in touch |  | not opened |  |
| Advanced | row |  |  | dialog | Notification badges; Backup & restore; Backup or restore existing Nova setup and settings or reset to default; Manage Subscription; Nova Prime · Activated by Pro Key APK; Nova Prime 90301 (9.0.3) ; Tap to see the current changelog and to check for updates; Select default launcher; Say thanks; If you |

**Inside the expanded *Advanced* section:** Error & usage reporting · Report usage and crash information · Data & Privacy · View and manage data · Restart Nova Launcher · Kill the launcher and restart it · Screen lock method · There are various methods for allowing Nova to lock the screen depending on the device and Android version, which can be defined here


### settings > Home screen

| Item | Type | Default / summary | State | Opens | Choices seen |
|---|---|---|---|---|---|
| Layout | slider/label |  |  |  |  |
| 125% | slider/label |  |  |  |  |
| Icon size | slider/label |  |  |  |  |
| Label | switch |  | on |  |  |
| Desktop grid | row | 6 ✕ 5 |  | dialog | Desktop grid; 5; 6; Subgrid positioning; <Info>; Cancel; OK |
| Padding | row | None ✕ None |  | dialog | Padding; Cancel; OK |
| Dock | row | Icon layout, background, pages |  | screen |  |
| Search | header/label |  |  |  |  |
| Search bar placement | row | Dock (Below icons) |  | dialog | None; Widget; Dock (Above icons); Dock (Below icons); Persistent; Layout; Icon size; 125%; Label; Desktop grid; 6 ✕ 5; Padding; None ✕ None; Dock; Icon layout, background, pages; Search; Search bar placement; <Settings>; Dock (Below icons); Scroll; <Back>; Home screen; Search; Search bar placement; |
| Scroll | header/label |  |  |  |  |
| Wallpaper scrolling | row | Scroll wallpaper when swiping between home screen pages \| On |  | dialog | On; Off; Reverse; Search bar placement; <Settings>; Dock (Below icons); Scroll; Wallpaper scrolling; Scroll wallpaper when swiping between home screen pages; On; Widget corner radius   ; 16dp; Transition effect; Animation when swiping between home screen pages; Infinite scroll; Seamlessly swipe bet |
| 16dp | slider/label |  |  |  |  |
| Widget corner radius | slider/label |  |  |  |  |
| Transition effect | row | Animation when swiping between home screen pages |  | dialog | Transition effect; None; Simple; Cube; Card stack; Tablet; Revolving door; Flip; Flip vertical; In and out; Cancel; OK; Revolving door; Flip; Flip vertical; In and out; Accordion; Glass; Wipe; Zoom fade; Throw |
| Infinite scroll | row | Seamlessly swipe between first and last pages | checkbox, OFF | no visible change |  |
| Page indicator | row | Displays above the dock to show which home screen page is currently active |  | dialog | None; <CIRCLE>; <DOT>; <LINE>; Search bar placement; <Settings>; Dock (Below icons); Scroll; Wallpaper scrolling; Scroll wallpaper when swiping between home screen pages; On; Widget corner radius   ; 16dp; Transition effect; Animation when swiping between home screen pages; Infinite scroll; Seamles |
| New apps | header/label |  |  |  |  |
| Add icons to home screen | switch | Automatically add newly installed apps to home screen | off |  |  |

**Inside the expanded *Advanced* section:** Lock layout · Prevent changes to home screen layout · Show shadow · Places a shadow at the top and bottom of the screen, increases contrast with status bar icons · Widget overlap · Allow widgets to be placed under or on top of other home screen items when resizing · Overlap when placing · Allow home screen items to overlap when being placed · Wallpaper Zoom Effects · Zoom in and out of wallpaper when transitioning between states


### settings > Home screen > Dock

| Item | Type | Default / summary | State | Opens | Choices seen |
|---|---|---|---|---|---|
| Nova Launcher | header/label |  |  |  |  |
| Calculator | header/label |  |  |  |  |
| Clock | header/label |  |  |  |  |
| Messages | header/label |  |  |  |  |
| Settings | header/label |  |  |  |  |
| Enable | switch |  | on |  |  |
| Layout | slider/label |  |  |  |  |
| 125% | slider/label |  |  |  |  |
| Icon size | slider/label |  |  |  |  |
| Match desktop size | row |  | checkbox, ON | no visible change |  |
| Label | switch |  | off |  |  |
| Padding | row | Auto ✕ Medium |  | dialog | Padding; Auto; Cancel; OK |
| Dock background | switch |  | switch, OFF |  |  |
| Dock icons | row | 5 |  | dialog | Dock icons; 5; Cancel; OK |
| Dock pages | row | 1 |  | dialog | 1; Cancel; OK; Match desktop size; Label; Padding; Auto ✕ Medium; Dock background; Dock icons; 5; Dock pages; 1; Infinite scroll; Advanced; <Back>; Dock |
| Draw behind navigation bar | row |  |  | sub-view |  |
| Infinite scroll | switch |  | off |  |  |

**Inside the expanded *Advanced* section:** Display as overlay · Places the dock above the home screen for a smoother experience when using a dock toggle gesture · Automatically close · Hide dock once an app is launched (best with a gesture to toggle the dock) · Remember position


### settings > App drawer

| Item | Type | Default / summary | State | Opens | Choices seen |
|---|---|---|---|---|---|
| Nova Launcher | header/label |  |  |  |  |
| Calculator | header/label |  |  |  |  |
| Clock | header/label |  |  |  |  |
| Messages | header/label |  |  |  |  |
| Settings | header/label |  |  |  |  |
| Layout | slider/label |  |  |  |  |
| 125% | slider/label |  |  |  |  |
| Icon size | slider/label |  |  |  |  |
| Match desktop size | row |  | checkbox, ON | no visible change |  |
| Label | switch |  | on |  |  |
| Drawer App Grid | row | 6 ✕ 5 |  | dialog | Drawer App Grid; Screen orientation; Portrait; 5; 6; Cancel; OK |
| Colors | row |  |  | sub-view |  |
| App drawer style | row | Vertical |  | dialog | Vertical; List; Horizontal |
| Transition animation | row | Slide up |  | dialog | Transition effect; Zoom; Slide up; Fade; Cancel; OK |
| Search bar placement | row | Top |  | dialog | None; Top; Bottom |
| Tab bar placement | row | None |  | dialog | None; Top; Bottom |
| Frequently used apps | switch | Keep commonly used apps in the top row for quick access | on |  |  |
| Frequently used shortcuts | switch | Keep commonly used shortcuts in the top row for quick access | on |  |  |
| Smart Folders | switch | Automatically organize my apps into folders | on |  |  |
| Contribute app categorizations to help improve the product | row | Ask |  | not opened |  |
| Open App Drawer | row | Swipe |  | dialog | Swipe; Icon; Other |
| Pull to search | switch | Pull down towards the bottom of the app drawer to open the search window | off |  |  |
| Show Keyboard | switch | Immediately show keyboard when the drawer is opened | on |  |  |
| Fast scrollbar | switch | Add a thumb slider to quickly navigate apps alphabetically | on |  |  |
| Apps | header/label |  |  |  |  |
| Hide apps | row | Prevent specific apps from showing in the app drawer |  | screen |  |
| Drawer groups | row | Customize tabs and folders in the drawer |  | screen |  |
| Folders first | row | Show folders before apps in the drawer | checkbox, ON | no visible change |  |
| Work apps in their own tab | row |  | checkbox, ON | no visible change |  |
| Horizontal Scroll | row |  | dropdown (value text not exposed) | sub-view |  |

**Seen only by the sweep:** <Nova Search> · <Settings> · Help improve folders · Advanced

**Inside the expanded *Advanced* section:** Automatically close · Hide drawer once an app is launched · Remember position · Don't return to the first page (or top) of the drawer after an app is launched, the screen is turned off, or the home button is pressed while in an app


### settings > App drawer > Drawer groups

| Item | Type | Default / summary | State | Opens | Choices seen |
|---|---|---|---|---|---|
| Tabs | header/label |  |  |  |  |
| Apps | header/label |  |  |  |  |
| All apps, excluding hidden | header/label |  |  |  |  |
| Folders | header/label |  |  |  |  |
| Entertainment | header/label |  |  |  |  |
| YouTube, YouTube Music | header/label |  |  |  |  |
| Finance | header/label |  |  |  |  |
| Empty | header/label |  |  |  |  |
| Food | header/label |  |  |  |  |
| Games | header/label |  |  |  |  |
| Shopping | header/label |  |  |  |  |
| Social | header/label |  |  |  |  |
| Messages, Phone | header/label |  |  |  |  |
| Travel | header/label |  |  |  |  |
| Maps | header/label |  |  |  |  |

**Seen only by the sweep:** <More options>


### settings > App drawer > Hide apps

_No rows captured by the crawl._

**Seen only by the sweep:** <More options>


### settings > Folders

| Item | Type | Default / summary | State | Opens | Choices seen |
|---|---|---|---|---|---|
| Nova Launcher | header/label |  |  |  |  |
| Calculator | header/label |  |  |  |  |
| Clock | header/label |  |  |  |  |
| Messages | header/label |  |  |  |  |
| Folder | header/label |  |  |  |  |
| Layout | slider/label |  |  |  |  |
| 125% | slider/label |  |  |  |  |
| Icon size | slider/label |  |  |  |  |
| Match desktop size | row |  | checkbox, ON | no visible change |  |
| Label | switch |  | on |  |  |
| Colors | row |  |  | sub-view |  |
| Mode | row | Window |  | dialog | Window; Immersive |
| Shadow | switch |  | on |  |  |
| 24dp | slider/label |  |  |  |  |
| Corner radius | slider/label |  |  |  |  |
| Show folder name | switch |  | on |  |  |
| Grid | header/label |  |  |  |  |
| AUTO | header/label |  |  |  |  |
| Scroll direction | row | Horizontal |  | dialog | Horizontal; Vertical |

**Seen only by the sweep:** <Decrease> · <Increase> · Folder icon appearance


### settings > Cards

| Item | Type | Default / summary | State | Opens | Choices seen |
|---|---|---|---|---|---|
| Cards | header/label |  |  |  |  |
| Your cards | header/label |  |  |  |  |
| Media controls | header/label |  |  |  |  |
| AccuWeather | header/label |  |  |  |  |
| Games | header/label |  |  |  |  |
| Photos | header/label |  |  |  |  |
| Screenshots | header/label |  |  |  |  |

**Seen only by the sweep:** <Settings> · <Add> · Map locations · Set a schedule to see your favorite places with navigation shortcuts.


### settings > Look & feel

| Item | Type | Default / summary | State | Opens | Choices seen |
|---|---|---|---|---|---|
| Look & feel | header/label |  |  |  |  |
| Icon style | row | Theme and shape |  | screen |  |
| Allow Home screen rotation | switch | When phone is rotated | off |  |  |
| App animation | row | When launching an app or returning to the home screen |  | dialog | App animation; System; Adaptive icon; Circle; Reveal; Slide up; Zoom; Blink; Slide left; Cancel; OK |
| Popup menu | row |  |  | screen |  |
| Drop targets | switch | During drag and drop of icons, zoom out the desktop and show targets including Remove, Uninstall and App Info | off |  |  |
| Show undo bar | switch | Allow undoing for a short period after removing a desktop item | on |  |  |
| Disable animations | switch |  | off |  |  |
| Notification bar | header/label |  |  |  |  |
| Show notification bar | switch | Show/hide the notification bar while on home screen | on |  |  |
| Transparent notification bar | switch | Disabling this makes the notification bar black while on home screen | on |  |  |
| Transparent navigation bar | switch | Disabling this makes the navigation bar black while on home screen | on |  |  |

**Seen only by the sweep:** <More> · Dark icons · Auto · Use dark icons in the notification bar on home screen


### settings > Look & feel > Icon style

| Item | Type | Default / summary | State | Opens | Choices seen |
|---|---|---|---|---|---|
| Icon theme | row | Choose the theme to apply to your app icons |  | dialog | Icon theme; <Menu>; System |
| Icon shape | header/label |  |  |  |  |
| Round (Default) | row |  |  | no visible change |  |
| Squircle | row |  |  | no visible change |  |
| Rounded square | row |  |  | no visible change |  |
| Flower | row |  |  | no visible change |  |
| More | row |  |  | dialog | More shapes; Square; Teardrop; Pebble; Vessel; Pentagon; Hexagon; Heptagon; Octagon; Crop |
| Custom | row |  |  | sub-view |  |
| Reshape legacy icons | row | Reshape or add a background to make all icons match | checkbox, ON | no visible change |  |
| Adaptive icon animations | switch | Wiggle icons during drag and drop | on |  |  |
| Shadow | switch | Show shadows behind icons | on |  |  |

**Seen only by the sweep:** Adaptive · Legacy · Android 7.1 icons · Prefer icons meant for Android 7.1 or lower instead of modern icons if the app provides both


### settings > Look & feel > Popup menu

| Item | Type | Default / summary | State | Opens | Choices seen |
|---|---|---|---|---|---|
| Notifications | header/label |  |  |  |  |
| Colors | row |  |  | sub-view |  |
| Card background | switch |  | on |  |  |
| Visually group shortcuts | switch |  | off |  |  |
| 8dp | slider/label |  |  |  |  |
| Corner radius | slider/label |  |  |  |  |
| Home | header/label |  |  |  |  |
| Drawer | header/label |  |  |  |  |
| Uninstall | header/label |  |  |  |  |
| Play Store | header/label |  |  |  |  |
| Notifications | slider/label |  |  |  |  |
| Close app | header/label |  |  |  |  |
| Relaunch | header/label |  |  |  |  |
| Save APK | header/label |  |  |  |  |
| Hide | header/label |  |  |  |  |

**Seen only by the sweep:** <Decrease> · <Increase>


### settings > Gestures & inputs

| Item | Type | Default / summary | State | Opens | Choices seen |
|---|---|---|---|---|---|
| Gestures & inputs | header/label |  |  |  |  |
| Button actions | header/label |  |  |  |  |
| Home button | row | Nova Search |  | screen |  |
| Only on main home page | row | Return to the main home page with the first tap, execute the action with a second tap | checkbox, ON | no visible change |  |
| Gestures | header/label |  |  |  |  |
| Swipe up | row | App drawer |  | not opened |  |
| Swipe down | row | Expand notifications |  | not opened |  |
| Swipe left | row | None |  | not opened |  |
| Swipe right | row | None |  | not opened |  |
| Double tap | row | None |  | screen |  |
| Double tap + swipe up | row | None |  | not opened |  |
| Double tap + swipe down | row | None |  | not opened |  |
| Two finger swipe up | row | Nova Settings |  | not opened |  |
| Two finger swipe down | row | Nova Search |  | not opened |  |
| Pinch in | row | Desktop previews |  | screen |  |
| Expand notifications | row |  |  | screen |  |
| Pinch out | row | Recent apps |  | screen |  |
| Two finger rotation (counterclockwise) | row | None |  | screen |  |

**Seen only by the sweep:** <Settings> · Two finger rotation (clockwise)


### settings > Feed page

| Item | Type | Default / summary | State | Opens | Choices seen |
|---|---|---|---|---|---|
| Feed page | header/label |  |  |  |  |
| Nova Now | header/label |  |  |  |  |
| Nova Now is a customizable surface made up of your apps, shortcuts and Cards that aims to help you reach relevant content in your apps right when you need it. | header/label |  |  |  |  |
| Settings | header/label |  |  |  |  |
| Show before first page | switch | Show Nova Now as an additional home screen page before the first | on |  |  |
| Colors | row |  |  | screen |  |
| Layout | header/label |  |  |  |  |
| Frequently used apps | switch | Keep commonly used apps in the top row for quick access | on |  |  |
| Frequently used shortcuts | switch | Keep commonly used shortcuts in the top row for quick access | on |  |  |
| 1 rows | slider/label |  |  |  |  |
| Suggested shortcuts rows | slider/label |  |  |  |  |
| Show Keyboard | switch | Immediately show the keyboard when Nova Now is opened | off |  |  |
| Search bar | row | Customize the appearance of the search bar in Nova Now |  | screen |  |
| Additional feed | header/label |  |  |  |  |
| Additional feed | row | After swiping to Nova Now, swipe again to access an additional feed \| Google |  | dialog | None; Google; Smartspacer |
| Transition animation | row | Page |  | dialog | Transition animation; Page; Slide the page into place like on Pixel Launcher; Overlay; Slide in as an overlay (smoother on lower end devices); Cancel; OK |
| Theme | row | Follow Nova mode |  | dialog | Light; Dark; Follow Nova mode |
| Install Google Now Companion | row | Not installed |  | external:com.android.chrome |  |

**Seen only by the sweep:** <Settings> · <Decrease> · <Increase> · After swiping to Nova Now, swipe again to access an additional feed · Advanced

**Inside the expanded *Advanced* section:** Edge swipe · In addition to the first launcher page, swipe in from the left edge of any home page to show your feed


### settings > Feed page > Colors

| Item | Type | Default / summary | State | Opens | Choices seen |
|---|---|---|---|---|---|
| Color picker | row |  |  | no visible change |  |
| System palette | header/label |  |  |  |  |
| Fixed colors | header/label |  |  |  |  |
| 50% | slider/label |  |  |  |  |
| Transparency | slider/label |  |  |  |  |
| Custom color | row |  |  | sub-view |  |

**Seen only by the sweep:** Nova Now · <Filled.Check> · Surface · Text · Accent · <Decrease> · <Increase>


### settings > Feed page > Search bar

| Item | Type | Default / summary | State | Opens | Choices seen |
|---|---|---|---|---|---|
| Enable | switch |  | on |  |  |
| Appearance | header/label |  |  |  |  |
| Shadow | switch |  | off |  |  |
| 25% | slider/label |  |  |  |  |
| Corner radius | slider/label |  |  |  |  |
| Colors | row |  |  | sub-view |  |

**Seen only by the sweep:** Nova Now search bar · <Decrease> · <Increase>


### settings > Integrations

| Item | Type | Default / summary | State | Opens | Choices seen |
|---|---|---|---|---|---|
| Integrations | header/label |  |  |  |  |
| API Integrations | header/label |  |  |  |  |
| Connect to other services allowing Nova to index and search their shortcuts. Nova will connect to either the app or the app's web server to get data.  Some of these apps already provide Android shortcuts that Nova can index and search, however the API Integration greatly expands the available shortcuts for the app.  Nova Launcher will never share data received from these services. | header/label |  |  |  |  |
| Your Apps | header/label |  |  |  |  |
| Calendar | switch | Your upcoming events | off |  |  |
| All Integrations | header/label |  |  |  |  |
| Spotify | switch | Your full library and recently played items | off |  |  |
| Deezer | switch | Your playlists, Flow and recently played tracks | off |  |  |
| Twitch | switch | Streams of channels you follow, followed channels videos and top streams from your games | off |  |  |
| Slack | switch | Channels and DMs | off |  |  |
| Discord | switch | Your servers (not including specific channels - API limitation) | off |  |  |
| Dropbox | switch | Your files | off |  |  |
| Microsoft OneDrive | switch | Your files | off |  |  |
| GitHub | switch | Your repositories and pull requests | off |  |  |
| Sesame Shortcuts | header/label |  |  |  |  |
| Shortcuts in app search | switch | Show Sesame shortcuts in app search results | off |  |  |
| Shortcuts in icon long-press menu | switch | Show Sesame shortcuts in the menu when long-pressing an icon on the home screen or app drawer | off |  |  |

**Seen only by the sweep:** <Refresh> · Not installed


### settings > Notification badges

| Item | Type | Default / summary | State | Opens | Choices seen |
|---|---|---|---|---|---|
| Notification badges | switch |  | off |  |  |
| Choose a style | row | Dynamic badges |  | dialog | Choose a style; Dynamic badges; Uses notification content to create a custom badge; Dots; Android 8.0+ style badges; 3; Numeric Dots; Displays a badge with the number of notifications; Cancel; OK |
| Large | switch |  | off |  |  |
| Medium | row |  |  | no visible change |  |
| Small | switch |  | off |  |  |
| Notifications in popup menu | switch | Show notification content when long-pressing on an app with a badge | on |  |  |
| Test notification badge | row | Post a notification that will create a badge on the Nova Settings icon |  | external:com.google.android.permissioncontroller |  |


### style

| Item | Type | Default / summary | State | Opens | Choices seen |
|---|---|---|---|---|---|
| Nova Launcher | header/label |  |  |  |  |
| Search | row |  |  | not opened |  |
| Palette | row | System |  | dialog | System; Local Wallpaper; Custom |
| Mode | row | Follow system |  | dialog | Follow system; Light; Dark; Auto; Schedule |
| Nova Settings | row |  |  | screen |  |
| Home screen | row |  |  | screen |  |
| App drawer | row |  |  | screen |  |
| Folders | row |  |  | screen |  |
| Popup menu | row |  |  | screen |  |
| Nova Now | row |  |  | screen |  |
| Desktop search bar | row |  |  | screen |  |
| Drawer search bar | row |  |  | screen |  |
| Nova Now search bar | row |  |  | screen |  |

**Seen only by the sweep:** Style


### style > Nova Settings

| Item | Type | Default / summary | State | Opens | Choices seen |
|---|---|---|---|---|---|
| Color picker | row |  |  | no visible change |  |
| System palette | header/label |  |  |  |  |
| Fixed colors | header/label |  |  |  |  |
| Custom color | row |  |  | sub-view |  |

**Seen only by the sweep:** <Filled.Check> · Surface · Text · Accent


### style > Home screen

| Item | Type | Default / summary | State | Opens | Choices seen |
|---|---|---|---|---|---|
| Color picker | row |  |  | no visible change |  |
| System palette | header/label |  |  |  |  |
| Fixed colors | header/label |  |  |  |  |
| Custom color | row |  |  | sub-view |  |

**Seen only by the sweep:** Surface · Text · Accent · <Filled.Check>


### style > App drawer

| Item | Type | Default / summary | State | Opens | Choices seen |
|---|---|---|---|---|---|
| Nova Launcher | header/label |  |  |  |  |
| Calculator | header/label |  |  |  |  |
| Clock | header/label |  |  |  |  |
| Messages | header/label |  |  |  |  |
| Settings | header/label |  |  |  |  |
| Colors | row |  |  | sub-view |  |

**Seen only by the sweep:** <Nova Search> · System palette · <Filled.Check> · Surface · Text · Accent · Fixed colors · 0% · Transparency · <Decrease> · <Increase> · Custom color


### style > Folders

| Item | Type | Default / summary | State | Opens | Choices seen |
|---|---|---|---|---|---|
| Nova Launcher | header/label |  |  |  |  |
| Calculator | header/label |  |  |  |  |
| Clock | header/label |  |  |  |  |
| Messages | header/label |  |  |  |  |
| Folder | header/label |  |  |  |  |
| Colors | row |  |  | sub-view |  |

**Seen only by the sweep:** System palette · <Filled.Check> · Surface · Text · Accent · Fixed colors · 0% · Transparency · <Decrease> · <Increase> · Custom color


### style > Popup menu

| Item | Type | Default / summary | State | Opens | Choices seen |
|---|---|---|---|---|---|
| Notifications | header/label |  |  |  |  |
| Colors | row |  |  | sub-view |  |

**Seen only by the sweep:** System palette · Surface · Text · Icon Palette · <Filled.Check> · Fixed colors · 0% · Transparency · <Decrease> · <Increase> · Custom color


### style > Nova Now

| Item | Type | Default / summary | State | Opens | Choices seen |
|---|---|---|---|---|---|
| Color picker | row |  |  | no visible change |  |
| System palette | header/label |  |  |  |  |
| Fixed colors | header/label |  |  |  |  |
| 50% | slider/label |  |  |  |  |
| Transparency | slider/label |  |  |  |  |
| Custom color | row |  |  | sub-view |  |

**Seen only by the sweep:** <Filled.Check> · Surface · Text · Accent · <Decrease> · <Increase>


### style > Desktop search bar

| Item | Type | Default / summary | State | Opens | Choices seen |
|---|---|---|---|---|---|
| Colors | row |  |  | sub-view |  |
| System palette | header/label |  |  |  |  |
| Fixed colors | header/label |  |  |  |  |
| 0% | header/label |  |  |  |  |
| Transparency | header/label |  |  |  |  |
| 0% | slider/label |  |  |  |  |
| Transparency | slider/label |  |  |  |  |
| Custom color | row |  |  | sub-view |  |

**Seen only by the sweep:** <Nova Search> · <Assistant> · <Filled.Check> · Surface · Text · Accent · <Decrease> · <Increase>


### style > Drawer search bar

| Item | Type | Default / summary | State | Opens | Choices seen |
|---|---|---|---|---|---|
| Colors | row |  |  | sub-view |  |
| System palette | header/label |  |  |  |  |
| Fixed colors | header/label |  |  |  |  |
| 0% | header/label |  |  |  |  |
| Transparency | header/label |  |  |  |  |
| 0% | slider/label |  |  |  |  |
| Transparency | slider/label |  |  |  |  |
| Custom color | row |  |  | sub-view |  |

**Seen only by the sweep:** <Nova Search> · <Filled.Check> · Surface · Text · Accent · <Decrease> · <Increase>


### style > Nova Now search bar

| Item | Type | Default / summary | State | Opens | Choices seen |
|---|---|---|---|---|---|
| Colors | row |  |  | sub-view |  |
| System palette | header/label |  |  |  |  |
| Fixed colors | header/label |  |  |  |  |
| Custom color | row |  |  | sub-view |  |

**Seen only by the sweep:** <Filled.Check> · Surface · Text · Accent


### settings > Backup & restore

| Item | What it does (as described by Nova) |
|---|---|
| Backup | Saves your current configuration (opens the Android file saver, default name `YYYY-MM-DD_HH-MM.novabackup`, Downloads) |
| Share backup | Create and share a backup in one step; not saved locally (not tapped) |
| Restore backup | Roll back to a previous configuration (opens the Android file picker, then asks *Overwrite current layout?* Cancel / OK; OK restores and returns to the home screen) |
| Quick start | Re-launches the initial setup process (not tapped) |
| Reset to default | Remove customizations and start from scratch (not tapped) |

## 4. Gestures and the action picker

Gesture rows (default action in brackets, from the live settings): Home button (**Nova Search**; with the *Only on main home page* checkbox ON: first tap returns to the main page, second tap runs the action); Swipe up (**App drawer**); Swipe down (**Expand notifications**); Swipe left (None); Swipe right (None); Double tap (None); Double tap + swipe up (None); Double tap + swipe down (None); Two finger swipe up (**Nova Settings**); Two finger swipe down (**Nova Search**); Pinch in (**Desktop previews**); Pinch out (**Recent apps**); Two finger rotation counterclockwise (None); Two finger rotation clockwise (None).

Every gesture, the home button and the per-icon swipes open the same **Choose action** screen with three tabs: **NOVA**, **APPS**, **SHORTCUTS**. The NOVA tab lists: None, App drawer, Expand notifications, Expand quick settings, Recent apps, Screen lock, Nova Search, Nova Now, Assistant, Toggle notification bar, Toggle dock, Default page, Desktop previews. APPS lists installed apps (launch app); SHORTCUTS lists app shortcuts. (Choices were listed but never selected.)

## 5. Behaviours exercised by hand (not just read from settings)

| Behaviour | What I did | Result |
|---|---|---|
| Long-press a home icon | `input swipe` hold 0.9 s on an icon | Row of actions **Remove / Widgets / App info / Edit**, plus the app's own shortcuts (e.g. Gmail: *Compose*). |
| Per-icon **Edit shortcut** | Edit on an icon | Dialog with **Icon**, **App label**, **Swipe up**, **Swipe down** (both default None) and DONE. Swipe up/down open the Choose-action screen above. |
| Long-press empty home area | hold on empty space | Desktop edit mode with a **Widgets** panel (widget list). |
| Swipe up on home (default) | swipe | Opens the app drawer: search bar on top (*Search apps*), vertical grid, alphabetical, no tabs by default. |
| Backup | Backup & restore > Backup > SAVE | Wrote `2026-12-01_19-28.novabackup`, 49,798 bytes. A ZIP containing `nova.xml` (preferences), `nova.db` (layout database, ~90 KB uncompressed), `cards.datastore` and `supportDetails.txt`. (Contents not read.) |
| Restore | Restore backup > pick the file > OK | Prompt *Overwrite current layout? This will replace your current layout with the one from the backup file*; after OK the launcher returns to the home screen. |
| Prime status | Settings main page | Shows *Nova Prime - Activated by Pro Key APK* (legacy unlock package honoured by 9.0.3). |
| First run after data clear | Home pressed | Paywall + wizard (section 2) appear again; "Not now" purchases nothing. |

### Behaviours I could only read from settings (not exercised on the device)

Each line states what the setting implies; verify by hand before relying on it.

- **Scroll / transition effects** (Home screen > Transition effect): None, Simple, Cube, Card stack, Tablet, Revolving door, Flip, Flip vertical, In and out (list continues past the first screenful). Wallpaper scrolling: On / Off / Reverse.
- **Infinite scroll** (Home screen, and a separate one for Dock pages): checkbox, default OFF; swiping past the last page wraps to the first.
- **Grid / snapping:** Desktop grid dialog = rows x columns steppers (default 6 x 5) with a **Subgrid positioning** checkbox (+ Info) that allows half-cell placement; Padding dialog (width x height presets, default None x None). No separate "snap to grid" toggle was visible in 9.0.3.
- **Widget overlap:** Advanced > *Widget overlap* (allow widgets under/over other items when resizing) and *Overlap when placing* (allow items to overlap while being placed). Also *Lock layout*, *Show shadow*, *Wallpaper Zoom Effects*.
- **Dock:** Enable switch; icon size; match desktop size; label; padding (Auto x Medium); Dock background switch; Dock icons (5); Dock pages (1); Infinite scroll for dock; Advanced: Display as overlay, Automatically close, Remember position. A *Toggle dock* gesture action exists.
- **Drawer:** style Vertical / List / Horizontal (+ *Horizontal Scroll* dropdown); transition Zoom / Slide up / Fade; search bar placement None / Top / Bottom; **tab bar placement** None / Top / Bottom; the Drawer groups screen lists default tabs and folders (Entertainment, Finance, Food, Games, Shopping, Social, Travel...) under "Tabs", "Apps - All apps, excluding hidden" and "Folders"; Smart Folders, frequently used apps/shortcuts, Pull to search, Show keyboard, Fast scrollbar, Folders first, Work apps in their own tab; Advanced: Automatically close, Remember position.
- **Hide apps:** row says *Prevent specific apps from showing in the app drawer*; the page opens with a *More options* menu (the app list was not captured).
- **Folders:** Mode Window / Immersive, Shadow, corner radius (24dp), Show folder name, Grid AUTO, Scroll direction Horizontal / Vertical, Folder icon appearance, separate icon size/label settings.
- **Notification badges:** *Choose a style* - Dynamic badges with sizes Large / Medium / Small (dots and numeric styles per the page summary); *Notifications in popup menu*; *Test notification badge* (posts a notification and triggers a notification-permission prompt; not granted).
- **Popup menu:** notifications, card background, visually group shortcuts, corner radius (8dp), and the entries Home / Drawer: Uninstall, Play Store, Close app, Relaunch, Save APK, Hide.
- **Icon swipes / folder swipes:** per-icon Swipe up / Swipe down confirmed (above). Whether *folders* accept swipe actions was not tested.
- **Integrations / Sesame:** API Integrations (Calendar, Spotify, Deezer, Twitch, Slack, Discord, Dropbox, Microsoft OneDrive, GitHub) and *Sesame Shortcuts* (search results and long-press menu; shows "Not installed"). Nova Now feed: *Show before first page*, *Edge swipe*, *Additional feed (Google)*, *Install Google Now Companion* (opens a browser link).

## 6. Defaults for controls the dump cannot read (from screenshots)


- Home screen > Infinite scroll: checkbox, OFF
- Dock > Match desktop size: checkbox, ON
- Dock > Dock background: switch, OFF
- App drawer > Match desktop size: checkbox, ON
- App drawer > Folders first: checkbox, ON
- App drawer > Work apps in their own tab: checkbox, ON
- App drawer > Horizontal Scroll: dropdown (value text not exposed)
- Folders > Match desktop size: checkbox, ON
- Icon style > Reshape legacy icons: checkbox, ON
- Gestures & inputs > Only on main home page: checkbox, ON

Also read visually on Home screen: Wallpaper scrolling = On; Widget corner radius = 16dp; Page indicator = line; Search bar placement = Dock (Below icons); Add icons to home screen = OFF.

## 7. Raw page text (sweep) for the Style tab


- **style:** Search · Palette · System · Mode · Follow system · Nova Settings · Home screen · App drawer · Folders · Popup menu · Nova Now · Style · Desktop search bar · Drawer search bar · Nova Now search bar
- **style > Nova Settings:** Nova Settings · Color picker · System palette · <Filled.Check> · Fixed colors · Surface · Text · Accent · Custom color
- **style > Home screen:** Home screen · Color picker · System palette · Fixed colors · Surface · Text · Accent · <Filled.Check> · Custom color
- **style > App drawer:** App drawer · <Nova Search> · Colors · System palette · <Filled.Check> · Surface · Text · Accent · Fixed colors · 0% · Transparency · <Decrease> · <Increase> · Custom color
- **style > Folders:** Folders · Folder · Colors · System palette · <Filled.Check> · Surface · Text · Accent · Fixed colors · 0% · Transparency · <Decrease> · <Increase> · Custom color
- **style > Popup menu:** Popup menu · Notifications · Colors · System palette · Surface · Text · Icon Palette · <Filled.Check> · Fixed colors · 0% · Transparency · <Decrease> · <Increase> · Custom color
- **style > Nova Now:** Nova Now · Color picker · System palette · <Filled.Check> · Fixed colors · Surface · Text · Accent · 50% · Transparency · <Decrease> · <Increase> · Custom color
- **style > Desktop search bar:** Desktop search bar · <Nova Search> · <Assistant> · Colors · System palette · <Filled.Check> · Fixed colors · Surface · Text · Accent · 0% · Transparency · <Decrease> · <Increase> · Custom color
- **style > Drawer search bar:** Drawer search bar · <Nova Search> · Colors · System palette · <Filled.Check> · Fixed colors · Surface · Text · Accent · 0% · Transparency · <Decrease> · <Increase> · Custom color
- **style > Nova Now search bar:** Nova Now search bar · Colors · System palette · <Filled.Check> · Fixed colors · Surface · Text · Accent · Custom color