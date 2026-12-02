# Nova Launcher (Teslacoil Software) - web-sourced feature and settings inventory

Compiled 2026-12-01 from public web pages only. Behaviour and option names are paraphrased; quoted option names are short. Nothing here comes from decompiled code, strings or assets.

## 0. Read this first (method and trust level)

- There is no official Nova Launcher help center to crawl. `help.teslacoilapps.com` 301-redirects to `teslacoilapps.com`, which only links to `nova-archive.teslacoilapps.com` (an archived copy of the old novalauncher.com). `help.nova.app` is a different product (Panic's Nova code editor) and is irrelevant.
- The Google Play listing (`com.teslacoilsw.launcher`, `.prime`) is rendered client-side and the fetch returned only the page title. Play-listing wording below is therefore only second-hand (via Android Central / Android Authority quotes). Treat as thin.
- Official sources actually read: the live FAQ [S1], the archived FAQ [S2], the official changelog (live [S3], archive back to 2011 [S4]), the Nova 8.1 beta page [S5], the 6.1 release page [S6], and the homepage [S7]. These give feature names and a few menu paths but no full settings reference.
- Everything with a source id of S8 or higher is **third-party** (reviews, how-tos, forums). Most are 2015-2021 and use older menu names. Nova 8 (July 2022) redesigned the settings (a "Settings" page plus a separate "Style" page), so older menu paths may not match the current app.
- Column "Tier": Free / Prime / Unknown. "Flag" marks thin, conflicting or dated documentation.
- Row ids (D1, K1, ...) are only for counting and cross-reference.

Settings top-level names seen across versions (Nova 5-7 era): Desktop (called Home screen in newer builds), Dock, App & widget drawers (App drawer in newer builds), Folders, Look & feel, Night mode, Gestures & inputs, Notification badges, Integrations, Search (added in 7), Backup & import settings, Labs (hidden). Nova 8 adds Style, Cards, About and Contact Support. [S1][S2][S8][S9][S25][S5]

---

## 1. Desktop / Home screen

| Id | Name | What it does | Type / choices | Default | Tier | Source | Flag |
|---|---|---|---|---|---|---|---|
| D1 | Desktop grid | Sets rows and columns of icon cells per home page | Rows x columns; widely cited upper bound about 12x12 (not confirmed for desktop) | Undocumented | Free | S8, S20, S12 | Max size inconsistent; Labs "Big grid size options" removes limits (S14) |
| D2 | Subgrid positioning | Lets icons and widgets be placed and sized in half-cell steps (e.g. 5x1.5 widget) | Toggle, in Desktop > Desktop grid | Off (implied) | Free | S21, S13 | One author's setup showed it checked |
| D3 | Snap to grid | Checkbox to turn grid snapping off for freer placement | Checkbox | On (implied) | Free | S8 | Single source |
| D4 | Icon layout: icon size | Scales home icons | Slider, up to 150% mentioned (older 50% floor mentioned) | 100% (implied) | Free since 6.0 (Prime before) | S23, S12, S11 | CONFLICT: S11/S12 (2017-18) say Prime; 6.0 changelog (2018) says no longer Prime |
| D5 | Icon layout: labels | Show/hide icon text labels | Toggle | On | Free | S8, S13 | |
| D6 | Icon layout: label text | Font style, color, size, drop shadow, one-line vs multi-line wrap | Font (e.g. Condensed, Light), size ticks, color picker, shadow toggle, multi-line toggle | Undocumented | Free | S8, S12, S13 | Label color later moved to Style > Home Screen > Text (S1) |
| D7 | Width padding / Height padding | Spacing of the grid from screen edges and between rows/cols | Presets such as None / Medium / Large | Undocumented | Free | S12, S8 | Preset names from one guide only |
| D8 | Widget padding (per widget) | Long-press a widget for Remove, Padding, Resize, App Info; padding thickens or thins widget border | Per-widget toggle | Undocumented | Free | S8, S3 (3.0: per-widget padding toggle) | |
| D9 | Widget corner radius | Custom corner rounding for widgets | Slider (name unconfirmed) | Undocumented | Free | S4 (7.0.45), S10 | Settings label not documented |
| D10 | Persistent search bar | Keeps a search bar on the desktop | Never / Landscape / Portrait (older); "Search bar placement" later | Off | Free | S20, S8, S12 | Older choice names; newer UI unknown |
| D11 | Search bar style | Shape/color of desktop search bar | Pixel-style "G" logo with oval/bar, bar color, colored or mono G, round and pill styles | Undocumented | Free | S12, S13, S29, S4 (5.2, 5.5) | |
| D12 | Search bar weather | Weather icon/temperature inside search bar; unit selectable | Checkbox in Search bar style; originally gated by Labs "Allow weather in search bar" | Off | Free | S9, S12, S4 (7.0.39 weather icon, 7.0.40 manual location) | Whether Labs gate still exists is unknown |
| D13 | Search provider | Choose search engine used by Nova search widgets | List (Google, DuckDuckGo, etc.) | Google | Free | S8, S10, S22 (Nova 7 added a Search section) | |
| D14 | Scroll effect (free set) | Page transition when swiping between home pages | Simple, Cube, Card Stack | Simple (author choice) | Free | S11, S12 | Counts from one article |
| D15 | Scroll effects (extended set) | More than 10 transitions | Examples named: Revolving door, Flip, Glass, Throw, Wipe, Accordion, Tablet (1.0.2) | n/a | Prime | S11, S8, S4, S19-forum via search | Full list never documented; Nova 6 effects were "restored" in Nova 7 (S22) |
| D16 | Wallpaper scrolling | Parallax-scroll wallpaper with pages | Toggle (author used a "Force" value) | Undocumented | Free | S8, S13 | Option values unclear |
| D17 | Infinite scroll | Last page wraps to first | Toggle; must be OFF for Google Discover integration | Off (implied) | Free | S8, S1 | |
| D18 | Page indicator | Dots/line style and color; can be set to None | Style, color, None | Undocumented | Free | S8, S12, S4 (6.1 indicator; scroll indicator 2.3) | |
| D19 | New apps / automatically add shortcuts | Stop or allow Play Store-installed apps being auto-placed (matching Play Store setting must also be off) | Toggle | Undocumented | Free | S8, S13 | |
| D20 | Overlap when placing (widget overlap) | Lets widgets sit on top of or beneath icons; may block folder creation by drag if enabled | Toggle in Home screen > Advanced | Undocumented | Free | S1, S2, S8 | Sources disagree on whether it is Desktop > Advanced (old) or Home screen > Advanced (8.x) |
| D21 | Lock desktop | Prevents moving icons/widgets and changing wallpaper; long-press shows unlock | Toggle in Advanced | Off | Free | S9, S8, S20 | History: temporary unlock since 1.2 (S4) |
| D22 | Top and bottom screen shadow | Edge shadow on desktop | Toggle in Advanced | Undocumented | Free | S8 | Single source |
| D23 | Home pages management | Add/remove/reorder pages shown as cards; default home page marked | Cards UI | n/a | Free | S20, S8 | |
| D24 | Disable icon shadows | Turns off shadow behind icons | Toggle | Undocumented | Free | S4 (7.0.50) | |
| D25 | Undo bar | After removing a desktop item, a bar lets you reverse it | Behavior | On | Free | S4 (6.1.6), S24 | |
| D26 | Wallpaper in notch | Wallpaper extends into display cutout when status bar hidden | Behavior | Undocumented | Free | S4, S24 | |
| D27 | Separate home / lock wallpapers | Supported on Android 7+; per-page wallpaper NOT supported | Limitation | n/a | Free | S1 | |
| D28 | Page-count behaviour: unlimited pages and blank pages | Unlimited desktop pages, blank pages | Behavior | n/a | Free | S4 (4.0) | Historical |
| D29 | Fling-to-delete, auto-rearrange, bulk add | Legacy desktop editing helpers | Behavior | n/a | Free | S4 (1.3, 1.1) | Historical; current presence unknown |
| D30 | Dynamic calendar icon | Home icon for calendar shows the date | Behavior | n/a | Free | S4 (3.0) | Historical |

## 2. Dock

| Id | Name | What it does | Type / choices | Default | Tier | Source | Flag |
|---|---|---|---|---|---|---|---|
| K1 | Dock enable | Turn dock on/off | Toggle | On | Free | S20, S4 (8.0.1 fix) | |
| K2 | Dock icons per page | Number of icons across the dock | 1 to about 7 on phones | Undocumented | Free | S13, S12 (5 used), search snippet | Upper bound from forum reply |
| K3 | Dock pages | Multiple scrollable dock pages | Count | 1 | Free | S13, S4 (beta 2-4) | |
| K4 | Dock icon layout | Icon size, label on/off, label text | Slider, toggles | Undocumented | Free | S12, S13 | |
| K5 | Dock background | Shape and color of dock | Rectangle and other shapes; color; transparency (e.g. 85%) | Undocumented | Free | S12, S13 | |
| K6 | Draw behind navigation bar | Dock background extends under nav bar | Toggle | Undocumented | Free | S12, S4 (5.0) | |
| K7 | Dock width padding / height (top/bottom) padding | Margins around dock | None / Medium / Large | Undocumented | Free | S12, S13 | |
| K8 | Dock infinite scroll | Wrap-around dock pages | Toggle | Off | Free | S13, search snippet | |
| K9 | Dock as overlay (Advanced) | Dock floats above desktop content | Toggle | Off | Free | search snippet (androidguys) | Old source; Advanced also reported to hold auto-close and remember-position |
| K10 | Dock search bar / widget in dock | Search bar or any widget in dock | Option | n/a | Free | S4 (5.5, 3.0) | |
| K11 | Dock swipe actions | Prime dock swipes (swipe on dock icon) | Gesture | n/a | Prime | S4 (1.0 notes "dock swipes"), S11 | Meaning overlaps icon swipes |
| K12 | Hide dock shadow | Remove dock shadow | Toggle | n/a | Free | S4 (1.0.2) | Historical |
| K13 | Vertical dock background; large-screen dock placement | Vertical dock background restored; improved placement on large screens | Behavior | n/a | Free | S3 (8.0.18) | |
| K14 | Dock settings location | Dock options were merged into Desktop in 6.0, but later guides list a Dock section | n/a | n/a | n/a | S23, S12, S8 | CONFLICT on where Dock lives |

## 3. App & widget drawer

| Id | Name | What it does | Type / choices | Default | Tier | Source | Flag |
|---|---|---|---|---|---|---|---|
| A1 | Drawer style | Vertical, Horizontal, or List layout | Vertical / Horizontal / List | Vertical (typical) | Free | S8, S13 | CONFLICT: horizontal and card backgrounds "removed" in Nova 7 beta (S22) while 2018-2021 guides list them |
| A2 | Drawer app grid | Grid size for drawer separate from desktop | 4 per screen up to 12x12 | Undocumented | Free | S8, S12 | |
| A3 | Drawer icon layout | Icon size, labels, label color/size/shadow, one-line mode | Controls as desktop; match-desktop size option (6.0) | Undocumented | Free | S8, S23 | Label color now Style > App Drawer > Text (S1) |
| A4 | Frequently used apps | Row of most used apps at top (needs usage tracking) | Toggle | Off | Free | S8, S12, S4 (4.2) | |
| A5 | Swipe to open + swipe indicator | Open drawer by swiping up (Pixel-style) or old button; optional swipe-up indicator | Toggles | Undocumented | Free | S8, S12, S4 (5.0) | |
| A6 | Open app drawer trigger / icon | Custom drawer-button icon or Nova Action placed in dock | Setting "Open App Drawer" > Icon; or Nova Actions widget | n/a | Free | S1, S18 | |
| A7 | Card background | Lollipop-style card page background | Toggle | Off | Free | S12, S4 (3.3) | Removed in Nova 7 per S22 |
| A8 | Drawer background | Color and transparency of drawer | Color + transparency % | Undocumented | Free | S12, S13 | Separate drawer wallpaper not supported; no blur (S1) |
| A9 | Fast scrollbar and accent color | Side fast-scroll bar with selectable color | Toggle + color | Undocumented | Free | S12, S13, S4 (4.2) | |
| A10 | Drawer search bar | Search bar in drawer, can sit at bottom; style matches desktop (6.0); persistent (4.2) | Toggle, placement, style | Undocumented | Free | S22, S23, S12 | |
| A11 | Immersive app search | Full-screen search view when drawer opens; keyboard auto-open option | Toggle | Undocumented | Free | S4 (8.0.6, 8.1.3) | |
| A12 | Tab bar | Show tabs across top of drawer; options: tab style, menu action icons, isolate tabs; bar can sit at bottom | Toggle + style | Off | Prime (needs drawer groups) | S9, S22 | "Isolate tabs" effect not documented |
| A13 | Drawer groups: tabs | Create custom tabs; add apps per tab; reorder; emoji labels via pencil icon | Tab list | One default "Apps" tab | Prime | S9, S16, S11, search snippet (gadgethacks) | |
| A14 | Drawer groups: folders | Folders inside the drawer (Settings > App drawer > Drawer groups > Folders) | Folder list | None | Prime | S1, S10 | |
| A15 | Smart Folders | Auto-sorts apps into drawer folders or tabs | Toggle (Nova Settings > App Drawer > Smart Folders) | Off | Unknown | S5, S3 (8.1.0 beta) | Beta feature; tier not stated |
| A16 | Hide apps | Hide chosen apps from drawer; also via eye icon on long-press. Still show on home screen and in search | App picker | None hidden | Prime | S1, S2, S9, S10 | CONFLICT: S32 (androidguias) lists as free in one place; others Prime |
| A17 | Folders first / auto close / remember position (drawer folders) | Behavior toggles for drawer folders | Toggles | Undocumented | Unknown | S13 | Unclear which section they belong to |
| A18 | Drawer scroll effect | Transition for page scroll; open/scroll transition animations (7.0.43) | Same list as desktop | Simple | Free (3 effects) / Prime (rest) | S12, S4 | |
| A19 | Sort order | Alphabetical only; no manual sort | Limitation | n/a | n/a | S1, S2 | S32 (low trust) claims "most used / recent" sorts: unreliable |
| A20 | Widget drawer | Widgets listed in own drawer, grouped, with widget search | UI | n/a | Free | S4 (4.0) | |
| A21 | Drawer long-press popup | App info, uninstall, Save APK (7.0), shortcut list (Android 7.1+), icon edit | Menu | n/a | Free | S22, S4 | |
| A22 | Work profile apps tab | Android for Work apps in their own tab | Behavior | n/a | Free | S4 (4.0, 7.0.45) | |
| A23 | Shortcut and work-profile badge toggle | Hide/show the small badges on shortcut and work icons | Toggle | Undocumented | Free | S4 (7.0.41) | |
| A24 | Cards in drawer | Pinned cards (media, weather, maps) under frequently used apps; up to two pinned | Configured in Nova Settings > Cards | n/a | Unknown | S31, S4 (8.0.7) | Moved to Nova Now in 8.1 |
| A25 | Frequently used shortcuts | Shows shortcuts to frequently used actions (needs usage access) | Toggle | Off | Unknown | S4 (8.0.6) | |
| A26 | Edit icon/title of drawer apps | Rename and re-icon drawer apps | Per-app edit | n/a | Free | S4 (2.1) | |

## 4. Folders

| Id | Name | What it does | Type / choices | Default | Tier | Source | Flag |
|---|---|---|---|---|---|---|---|
| F1 | Folder preview (icon) style | How contents appear in folder icon | Stack, Grid, Fan-type, Android N preview, Radial (7.0); circle/square/platform/disc named in old guides | Undocumented | Free | S13, S12, S20, S22 | Names differ per version |
| F2 | Folder background shape | Round, Squircle etc. matching adaptive-icon shapes | List | Undocumented | Free | S23 (6.0) | |
| F3 | Folder background | Color and transparency of open folder; transparency to 100% for see-through | Color + slider | Undocumented | Free | S9, S12 | |
| F4 | Window style | Windowed or Immersive; immersive has "Align Bottom" (8.0) | Choice + toggle | Undocumented | Free | S23, S25 | |
| F5 | Folder grid | Rows/columns inside folder (Folders > Window style > Grid) | Size | Undocumented | Free | search snippet (androidpolice) | |
| F6 | Folder icon layout | Icon size, labels, one-line | Slider/toggles | Undocumented | Free | S12, S13 | Can match desktop size (6.0) |
| F7 | Folder scrolling | Vertical or horizontal; paginated vertical (7.0); page indicator for horizontal (6.0) | Choice | Undocumented | Free | S23, S22, S4 | |
| F8 | Folder open animation | Transition animation when opening (e.g. circle) | Choice | Undocumented | Free | S13, S4 (3.2) | |
| F9 | Prioritize first icon in preview | Keeps first folder item prominent | Toggle | Undocumented | Free | S4 (7.0.46) | |
| F10 | Swipe to open folder | Swiping the icon opens it; tap action can be "first item in folder" | Edit folder > toggle | Off | Prime | S9, S16 | |
| F11 | Folder icon customization | Custom folder icons; edit via long-press | Edit dialog | n/a | Free | S4 (beta 13), S11 | |
| F12 | Numeric dots on folders | Badge counts on folders | Behavior | n/a | Prime (badges) | S4 (6.1.1) | |
| F13 | Create / drag-out behavior | Folders made by dragging icon onto icon or out of drawer | Behavior | n/a | Free | S1, S2 | Needs overlap setting off |
| F14 | Large folders | Scrollable folders holding more than 16 apps | Behavior | n/a | Free | S4 (beta 15) | |

## 5. Look & feel (and Style, Nova 8)

| Id | Name | What it does | Type / choices | Default | Tier | Source | Flag |
|---|---|---|---|---|---|---|---|
| L1 | Icon theme | Apply icon pack to all icons; per-icon override via edit | Icon pack list | System icons | Free | S8, S12, S9 | |
| L2 | Adaptive icons shape | Force icons into a shape; presets include System, Round, Square, plus customizable; later Flower, Pebble, Vessel, Pentagon, Hexagon, Heptagon, Octagon | List + custom | System | Free | search snippet (androidpolice), S4 (6.0, 6.2.13-15) | Menu name "Adaptive icon style" in newer builds |
| L3 | Reshape legacy icons | Apply chosen shape or a backing plate to non-adaptive icons | Toggle | Undocumented | Free | S8, search snippet (medium/teslacoilapps blog fetch failed) | |
| L4 | Prefer legacy icons | Ignore adaptive icon rules | Toggle | Off | Free | S8 | |
| L5 | Normalize icon size | Shrinks oversized icons to uniform size | Toggle | Undocumented | Free | S8, S4 (4.1) | |
| L6 | App animation | Open-app transition: Nova style or system, Pie-style option | Choice | Undocumented | Free | S8, S13, S4 | |
| L7 | Animation speed | Speed of launcher animations, can be reduced/disabled | Slider | Undocumented | Free | S19, S10 | Path "Nova Settings > Animation Speed" from low-quality source |
| L8 | Screen orientation | Force/allow rotation | Choice | Undocumented | Free | S10, S13 | |
| L9 | Show/hide notification (status) bar | Hide status bar on desktop | Toggle | On | Free | S10, S13 | |
| L10 | Transparent notification bar | Transparent status/system bars; option to disable transparency (7.0.46) | Toggle | Undocumented | Free | S10, S4 | |
| L11 | Material You custom colors | Color scheme extracted from wallpaper; manual color pick if needed | Toggle + picker | Undocumented | Free | S25, S4 (8.0, 8.0.4) | Exact labels not documented |
| L12 | Widget color picker | Apply Material You colors to supporting widgets (20+ presets or custom) | Picker | n/a | Free | S4 (8.0.4), S32 | |
| L13 | Settings/Style split | Nova 8 separates "Settings" and "Style" pages; label colors live in Style | UI | n/a | n/a | S25, S1 | |
| L14 | Style > Home Screen > Text; Style > App Drawer > Text | Label color/typography | Options | Undocumented | Free | S1 | |
| L15 | Popup menu style | Android 8.1-style popup; appearance options | Option | n/a | Free | S4 (5.5) | |
| L16 | Haptic feedback on expand-notifications swipe | Can be disabled | Toggle | On | Free | S22 | |
| L17 | App Language support | Per-app language (Android 13+) | System | n/a | Free | S3 (8.0.14) | |
| L18 | Gemini assistant icon | Assistant icon option in search | Toggle | n/a | Free | S3 (8.0.14) | |
| L19 | Reset custom icons | Restores default icons | Action | n/a | Free | S4 (8.0.3) | |
| L20 | Bixby suppression | Stops Bixby from taking Assistant/Gemini shortcut | Behavior | n/a | Free | S3 (8.0.18) | |
| L21 | Icon edit dialog | Long-press > Edit: pick built-in icon, icon-pack icon or gallery image; transparent icon possible | Per-icon | n/a | Free | S9 | |

## 6. Night mode

| Id | Name | What it does | Type / choices | Default | Tier | Source | Flag |
|---|---|---|---|---|---|---|---|
| N1 | Night mode switch | Dark theme for search bar, drawer, folders and Nova settings | Modes: Off, Always on, Scheduled (custom times or sunrise-sunset), Manual, System (follows Android dark theme, 6.2.2) | Undocumented | Free | S4, search snippets (droid-life 2019, androidpolice 2019, 9to5google 2016) | Snippet-level only |
| N2 | Night mode color | Choice of three dark colors including solid black | Choice | Undocumented | Free | search snippet (droid-life 2019) | |
| N3 | Elements themed | Choose which parts follow night mode (e.g. drawer icon, folders, search) | Checkboxes | Undocumented | Free | S13, S10, S4 (4.3) | |
| N4 | Google Discover theme | Light / Dark / Follow Night mode (needs Companion APK, Oreo+) | Choice | Undocumented | Free | S6 | |
| N5 | Auto triggers by location or ambient light | Claimed only by one low-quality source | n/a | n/a | n/a | S32 | Unreliable, do not trust |

## 7. Gestures & inputs

| Id | Name | What it does | Type / choices | Default | Tier | Source | Flag |
|---|---|---|---|---|---|---|---|
| G1 | Home button | Action on home press; "only on main home page" limiter | Action list: App Search, Recent Apps, Google Discover, app, etc. | Undocumented | Free in some guides | S8, S13 | Tier unclear |
| G2 | Swipe up / swipe down (desktop) | Assign action | Nova action / app / shortcut | Swipe down = notifications (default) | Prime | S8, S18, S11 | S10 lists gestures as Prime; some say simple gestures free (S32) |
| G3 | Double tap | Assign action (e.g. screen lock) | Same list | Undocumented | Prime | S9, S19, S18 | |
| G4 | Double tap + swipe up/down | Two-gesture combos (5.0) | Same list | Undocumented | Prime | S4, S29 | |
| G5 | Pinch in / pinch out | Assign action | Same list | Pinch out = recent apps (per one guide) | Prime | S8, S13 | |
| G6 | Two-finger swipe up / down | Assign action | Same list | Two-finger up = Nova settings (one guide) | Prime | S8, S11 | |
| G7 | Rotate (two-finger) | Assign action | Same list | Undocumented | Prime | S11 | |
| G8 | Swipe left / right on desktop | New in Nova 8 | Action list | Undocumented | Prime | S25, S4 | Collides with Google Discover left swipe (S18) |
| G9 | Edge swipe (Integrations) | Swipe from left edge on any page to open Google Now/Discover | Toggle | Off | Free | S16, S17 | Older (2018) |
| G10 | Nova actions | Open App Drawer, Expand notifications, Expand quick settings, Screen lock, App search, Recent apps, Open Google Search, Open Nova settings, Go to page, Preview screens | Pick list | n/a | Free actions, gesture slots Prime | S15, S8, S19, S13 | No official full list |
| G11 | Screen lock / screen off methods | Device admin (blocks fingerprint unlock), Timeout (black screen, 5s), Accessibility service | Method choice | Undocumented | Prime (via gesture) | S9, S29, S18 | |
| G12 | Action sources | Actions can be Nova actions, installed apps, app shortcuts, Activities | Tabs | n/a | Free | S15, S19 | |
| G13 | Hotword ("OK Google") | Pass hotword on desktop | Toggle | Undocumented | Free | S13, S4 (3.0) | Current availability unknown |
| G14 | Icon / folder gestures | Swipe up (and down) per icon/folder; see section 12 | Edit dialog | n/a | Prime | S9, S22 | |
| G15 | Double-tap notification bar to sleep | Works only if device ROM supports | Limitation | n/a | n/a | S1 | |
| G16 | Gesture navigation | Controlled by Android, not Nova | Limitation | n/a | n/a | S1 | |

## 8. Notification badges

| Id | Name | What it does | Type / choices | Default | Tier | Source | Flag |
|---|---|---|---|---|---|---|---|
| B1 | Dynamic badges | Badge shows a preview image from the notification (sender photo, album art) | Style choice | Undocumented | Prime | S1, S24, S4 (5.1) | FAQ archive says dynamic and numeric badges can't mix across apps |
| B2 | Notification dots | Android O-style plain dot | Style choice | n/a | Prime | S1, S4 (5.2) | |
| B3 | Numeric dots | Count of notifications in shade | Style choice | n/a | Prime | S1, S6, S4 (6.1.6) | |
| B4 | Off | Disable badges | Choice | n/a | Free | S8 | |
| B5 | Unread counts (TeslaUnread) | Legacy: totals for unread SMS/Gmail via companion app | Plugin | n/a | Prime | S6, S11, S10 | Uses SMS/CALL_LOG perms; Play removal after March 9 (2019); may be obsolete |
| B6 | Badge position / size / colors / corner | Corner, size, colors | Controls | n/a | Prime | S24, S13 | Exact labels unknown |
| B7 | Notification preview on long-press | Shows unread notifications in popup | Behavior | n/a | Prime | S24 | |
| B8 | Notification access | Needs access permission and unrestricted battery | System permission | n/a | n/a | S32 | Low-trust source |
| B9 | Respect system badge settings | Honor Oreo+ system notification setting | Behavior | n/a | n/a | S4 (6.0-beta9) | |

## 9. Backup & import settings

| Id | Name | What it does | Type / choices | Default | Tier | Source | Flag |
|---|---|---|---|---|---|---|---|
| R1 | Backup | Save settings and layout to local storage, Google Drive or share | Action | Local | Free | S10, S8, S17 | |
| R2 | Restore or manage backups | View, restore, delete backups | Action | n/a | Free | S8, S12 | |
| R3 | Quick Start | Re-run initial wizard for major settings | Action | n/a | Free | S8, S29 | |
| R4 | Reset to default | Clears customizations | Action | n/a | Free | S8 | |
| R5 | Import from other launcher | Copy layout from stock/other launcher; offered at first run | Action | n/a | Free | S8, S20, S4 (1.3) | |
| R6 | Version compatibility | Nova 7 backups only on Nova 7, Nova 8 only on Nova 8 | Limitation | n/a | n/a | S1 | |
| R7 | Contact Support | Support/feature requests within settings | Link | n/a | n/a | S1 | |

## 10. Labs (hidden)

| Id | Name | What it does | Type / choices | Default | Tier | Source | Flag |
|---|---|---|---|---|---|---|---|
| X1 | Unlock Labs | Nova 7: long-press volume down in settings (up disables); Nova 8: long-press Nova icon under About | Gesture | Hidden | Free | S1, S9 | |
| X2 | Allow weather in search bar | Enables weather in search bar | Toggle | Off | Free | S14, S9 | Older versions |
| X3 | Bypass system icon theme | Stops OEM skins from adding icon backgrounds | Toggle | Off | Free | S14 | |
| X4 | Big grid size options | Lifts grid size limits | Toggle | Off | Free | S14 | |
| X5 | Permissions shortcut | Quick access to Nova permissions | Drop-down | n/a | Free | S14 | |
| X6 | Debug drop-down | Clear icon cache, email device info | Tools | n/a | Free | S14 | |
| X7 | Gmail unread count | Experimental | Toggle | Off | Free | S9 | Name only |
| X8 | Upside-down screen | Experimental | Toggle | Off | Free | S9 | Name only |
| X9 | Disable Google Now On Tap | Experimental | Toggle | Off | Free | search snippet (androguider) | Name unconfirmed |

## 11. Search, Integrations, Cards, Nova Now (Nova 7-8 additions)

| Id | Name | What it does | Type / choices | Default | Tier | Source | Flag |
|---|---|---|---|---|---|---|---|
| Q1 | Search providers | Choose/add search engines | List | Google | Free | S10, S22 | |
| Q2 | Limit apps to one row | Show single row of app results (Nova Settings > Search) | Toggle | Off | Free | S3 | |
| Q3 | Web suggestions | Google suggestions; paste into bar | Toggle | Undocumented | Free | S3 (8.0.15) | |
| Q4 | Search by package name; open URLs; IP addresses; tap to copy MicroResults | Misc search features | Behavior | n/a | Free | S3 | |
| Q5 | Branch Search | Offline index of shortcuts and contacts; opt-in toggle | Toggle | Off | Free | S25, S4 (8.0.2) | |
| Q6 | Search integrations | Spotify, Slack, Discord, Dropbox, OneDrive, GitHub, Twitch, Wikipedia, Maps, YouTube, system calendar (Reddit and Netflix per one source) | Toggles | Undocumented | Free | S4, S31, S10 | Reddit/Netflix: thin |
| Q7 | Search history (web) | Saved across sessions; can be disabled | Toggle | On | Free | S26 | |
| Q8 | Customizable search bar style; keyboard auto-open | | Options | n/a | Free | S26 | |
| Q9 | Calculator and Play Store lookups | Quick calc in search | Behavior | n/a | Free | S10 | |
| Q10 | Google Discover integration | Needs sideloaded Nova Google Companion; Android 5+ ; turn off infinite scroll | Toggle + theme | Off | Free | S1, S6 | |
| Q11 | Smartspacer feed support | Alternate feed provider | Toggle | n/a | Free | S4 (8.0.9) | |
| Q12 | Cards | Custom app/widget/shortcut cards with Conditions (e.g. Bluetooth earbuds connected), pin by long-press, preset per-app/contact cards | Nova Settings > Cards | n/a | Unknown | S5 | Beta |
| Q13 | Nova Now feed | Swipe-right feed: search, app recommendations, cards | Behavior | n/a | Unknown | S5, S26 | Beta; later 8.1.3 |
| Q14 | Media, Weather, Maps, Calendar cards (Deezer, Spotify integration) | Cards | Cards | n/a | Unknown | S3, S26 | |

## 12. Non-settings features

| Id | Name | What it does | Tier | Source | Flag |
|---|---|---|---|---|---|
| Z1 | Icon swipe action | Long-press icon > Edit > Swipe action: swipe up (and down, 7.0) triggers app, shortcut or Nova action; tap still opens app | Prime | S9, S22, S11 | |
| Z2 | Swipe to open folder | See F10 | Prime | S9 | |
| Z3 | Icon edit | Edit label/icon from home or drawer | Free | S9 | |
| Z4 | Widget long-press menu | Remove, Padding, Resize, App Info | Free | S8 | |
| Z5 | Nova Actions (widget picker group) | Draggable shortcut items such as App Drawer button | Free | S1, S18 | |
| Z6 | Activities shortcuts | Shortcut to any app activity | Free | S19, S4 (1.1) | |
| Z7 | Android 7.1 launcher shortcuts | App shortcut popup | Free | S4 (5.0), S29 | |
| Z8 | Settings search | Search box in Nova settings | Free | S4 (6.0) | |
| Z9 | Infinite scroll, scroll effects, grid snapping, widget overlap, hide apps, drawer groups | See sections 1 and 3 | | | |
| Z10 | Sesame shortcuts / Sesame deep search | Companion app; results (apps, contacts, conversations, Spotify playlists) in Nova search; needs Nova 5.4+; Sesame has 14-day trial | Free in Nova | S28, S4 (5.4) | Dated 2017-18, may be unsupported |
| Z11 | TeslaUnread | Companion for unread counts, also WidgetLocker | Prime | S6, search snippet (apkmirror) | |
| Z12 | Nova Google Companion | Sideloaded APK for Discover | Free | S1 | |
| Z13 | Prime unlocker app | Lifetime buyers keep separate Nova Prime APK; subscribers use in-app | n/a | S1, S18 | |
| Z14 | Floating Nova icon fix | Disable shortcut but keep accessibility service | n/a | S1 | |
| Z15 | Contact Support / Feature requests | In settings | n/a | S1 | |
| Z16 | Beta channels | Play beta and Discord/novalauncher.com | n/a | S1 | |

## 13. Prime-only items (consolidated)

1. Gestures (all desktop gestures) [S1,S7,S11]
2. Icon swipes and swipe-down action [S9,S22]
3. Swipe to open folder (hidden folders) [S9]
4. Dock swipes [S4]
5. Hide apps (conflict: free in one low-trust source) [S1,S10]
6. Drawer groups: tabs, folders, tab bar, unlimited custom tabs [S1,S9,S11]
7. Notification badges: dynamic, dots, numeric [S1]
8. Unread counts via TeslaUnread [S6,S10]
9. Extended scroll effects (more than 10) [S11]
10. Icon size slider (Prime before Nova 6.0; free since) [S23]
11. Double-tap screen lock (via gesture) [S9]
12. Ad-free experience (live site and FAQ say free shows ads; the archived FAQ says Nova has no ads) [S1,S2,S7]

Pricing: yearly subscription or lifetime (live site). Lifetime reported at 3.99 USD (Jan 2026), historically 4.99 with sales; Instabridge acquired Nova on 2026-01-20 and has hinted at new tiers, with a rumored "Nova Plus" (unconfirmed). [S27,S7]

## 14. Areas flagged as thin or conflicting

- Official per-setting documentation does not exist; menu names mostly from 2015-2021 third-party guides.
- Nova 8 settings tree (Style, Cards, Search, Integrations, About) has no complete public listing.
- Labs contents for Nova 8 are undocumented.
- Gesture action list: no authoritative complete list.
- Free vs Prime for icon size, hide apps, home-button action, and Smart Folders/Cards conflicts or is unstated.
- Dock location (merged into Desktop vs separate) conflicts.
- Drawer horizontal style and card background removed in Nova 7 but still listed in guides.
- Night mode option names from snippets only.
- Google Play listing text not retrieved.

## Sources

- S1 https://novalauncher.com/faq (official FAQ, live)
- S2 https://nova-archive.teslacoilapps.com/faq.html (official FAQ, archived)
- S3 https://novalauncher.com/beta (official changelog, recent)
- S4 https://nova-archive.teslacoilapps.com/beta/ (official changelog, full history)
- S5 https://novalauncher.com/nova-8-1 (official Nova 8.1 beta page)
- S6 https://novalauncher.com/versions/6-1 (official 6.1 page)
- S7 https://novalauncher.com/ , https://nova-archive.teslacoilapps.com , https://teslacoilapps.com/
- S8 https://www.digitaltrends.com/phones/how-to-use-nova-launcher/ (third-party)
- S9 https://beebom.com/cool-nova-launcher-tricks (third-party)
- S10 https://www.androidauthority.com/nova-launcher-885296/ (third-party)
- S11 https://www.guidingtech.com/nova-launcher-prime-vs-nova-launcher/ (third-party)
- S12 https://www.howtogeek.com/285117/how-to-make-nova-launcher-look-and-function-like-the-pixel-launcher/
- S13 https://en.androidsis.com/nova-launcher-configuration/
- S14 https://android.gadgethacks.com/how-to/nova-launcher-101-unlock-hidden-labs-menu-for-experimental-features-0181743
- S15 https://android.gadgethacks.com/how-to/nova-launcher-101-set-up-home-screen-gestures-0179904
- S16 https://android.gadgethacks.com/how-to/7-tips-make-you-feel-like-nova-launcher-master-0182369
- S17 https://android.gadgethacks.com/how-to/5-tips-increase-your-productivity-using-nova-launcher-0182389
- S18 https://www.cloudspress.com/create-more-useful-shortcuts-on-androids-home-screen-with-nova-launcher-gestures/
- S19 https://www.techbloat.com/how-to-use-nova-launcher-like-a-pro.html
- S20 https://forums.androidcentral.com/threads/guide-nova-launcher.299378
- S21 https://androidcentral.com/subgrid-positioning-why-i-keep-coming-back-nova-launcher
- S22 https://www.androidcentral.com/nova-launcher-7-completely-rewritten-heres-whats-new ; https://www.droid-life.com/2021/01/02/nova-launcher-7-hits-beta-and-its-a-huge-update/ ; https://9to5google.com/2021/01/04/nova-launcher-7-major-update-beta/
- S23 https://www.xda-developers.com/nova-launcher-6-stable-update/ ; https://www.androidpolice.com/2018/08/07/nova-launcher-v6-0-beta-adds-search-settings-many-customization-options-apk-download/
- S24 https://www.xda-developers.com/nova-launcher-stable-update-6dot1/ ; https://www.androidcentral.com/newest-nova-launcher-beta-brings-dynamic-notification-badges
- S25 https://www.androidpolice.com/nova-launcher-8-hands-on/ ; https://www.androidpolice.com/nova-launcher-8-beta-material-you-redesigned-settings-menu/ ; https://www.xda-developers.com/nova-launcher-beta-material-you-theming-redesigned-settings-more/ ; https://www.droid-life.com/2022/07/15/nova-launcher-8-download-features/
- S26 https://www.droid-life.com/2025/10/31/theres-a-fresh-build-of-nova-launcher-available/
- S27 https://www.androidauthority.com/nova-lifetime-deal-before-it-ends-3641474/ ; https://www.androidauthority.com/used-nova-launcher-10-years-done-with-it-why-3659417/
- S28 https://www.droid-life.com/2017/07/26/nova-launcher-sesame-shortcuts/
- S29 https://www.androidcentral.com/nova-launcher-50-brings-pixel-y-goodness-all-new-gesture-options
- S31 https://alternativeto.net/news/2023/10/nova-launcher-8-0-7-beta-new-card-style-widgets-enhanced-search-and-improved-ux
- S32 (low trust) https://en.androidguias.com/nova-launcher-trucos-consejos/ ; https://androidexperto.com/how-to-use-nova-launcher-a-complete-guide/
- Search-result snippets only (page fetch blocked): techpp.com/2017/07/31/nova-launcher-settings/ ; blog.aivanet.com Nova settings post ; droid-life 2019 night mode ; androidpolice 2019 dark theme ; androguider Labs ; androidguys dock ; medium.com/@teslacoilapps/reshaping-icons-f835f7c46e12 (official dev blog, 403).
