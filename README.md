<p align="center">
  <img src="fastlane/metadata/android/en-US/images/icon.png" width="128" alt="Hypernova logo">
</p>

<h1 align="center">Hypernova</h1>

<p align="center">
  <b>An infinitely customizable Android home screen.</b><br>
  No ads. No tracking. No account. Offline unless you turn on update checks.
</p>

<p align="center">
  <a href="https://github.com/badwolfe44/Hypernova/releases/latest"><img src="https://img.shields.io/github/v/release/badwolfe44/Hypernova?label=Download%20APK&style=for-the-badge&color=3D8BFF" alt="Download the latest APK"></a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-9%2B-22D3EE" alt="Android 9 or newer">
  <img src="https://img.shields.io/badge/tracking-none-FF4D3A" alt="No tracking">
  <a href="LICENSE"><img src="https://img.shields.io/github/license/badwolfe44/Hypernova?color=0B1020" alt="License"></a>
</p>

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.jpg" width="200" alt="Home screen with a clock widget, apps and a glass dock">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.jpg" width="200" alt="Feed page with an apps card and a quick toggles card">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.jpg" width="200" alt="App drawer with a folder">
  <br>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.jpg" width="200" alt="Search working out 15% of 240">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.jpg" width="200" alt="Setup wizard: pick a starting look">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.jpg" width="200" alt="Settings">
</p>

## Why Hypernova

- **Make it yours in a minute.** A setup wizard restyles the whole screen in one tap (Classic, Glass, Quiet or Bold), then lets you fine-tune colours, icon shape, grid size, labels and search.
- **Then change everything.** Grid, icons, labels, dock, drawer, folders, gestures, animations and fonts all have their own settings, and *Changed settings* shows everything you've changed from its default.
- **A feed one swipe away.** Cards for your apps, widgets, calendar, notes, countdowns, quick toggles, places and a weekly look at your most-used apps.
- **Private by design.** Nothing you do leaves your phone. Hypernova goes online only to check GitHub for its own updates, and only if you turn that on. Every permission is optional.
- **Never lose your layout.** Automatic restore points, scheduled backups to a folder, and imports from other launchers.

## Features

<details>
<summary><b>Home screen and dock</b></summary>

- Adjustable grid, icon size, labels and margins
- Widgets that resize, overlap and recolour, plus widget stacks you swipe through
- As many pages as you like, with scroll effects and a page indicator
- A dock with multiple pages, or a side dock in landscape
- Home profiles to switch between whole layouts, and a guest mode for lending your phone
- A list-style home for a minimal look
- At a glance, live clock icons and wallpaper rotation

</details>

<details>
<summary><b>App drawer and folders</b></summary>

- Vertical grid, list or horizontal pages, with a fast scroller
- Tabs and folders to group apps, smart folders that sort apps for you, a Work tab
- Hidden apps, which can be locked behind your screen lock
- Folders with custom covers, backgrounds, opening animations and swipe-to-open

</details>

<details>
<summary><b>Search</b></summary>

- Instant results for apps, folders, app shortcuts, contacts and calendar events
- Quick answers: sums, percentages and unit conversions
- Search actions, pinned results and your own search keywords for apps
- One tap to search the same words in Google, Maps, YouTube, Wikipedia and more

</details>

<details>
<summary><b>Look and feel</b></summary>

- Icon packs, custom icons, icon shapes and themed icons
- Light, dark, pure black and automatic night mode; colours from your wallpaper or your own
- Glass, tinted and frosted surfaces for the dock, drawer, folders and search
- Label fonts, greyscale icons on a schedule, and launch, drawer and page animations
- Notification badges in several styles

</details>

<details>
<summary><b>Gestures</b></summary>

Swipes, double taps, pinches and two- and three-finger gestures can open apps, shortcuts, the drawer, notifications, quick settings, recent apps or search, or lock the screen. You can also set the home button's action, and add a pause before opening apps you'd rather not open on reflex.

</details>

<details>
<summary><b>Backup and restore</b></summary>

- Export your whole setup, layout and settings to one file, by hand or on a schedule
- Automatic restore points, with a preview before anything is replaced
- Bring your home screen over from a Nova Launcher, Lawnchair or other Launcher3-style backup

</details>

## Privacy

Hypernova collects no data and has no ads, analytics or accounts. It goes online for one thing only: checking GitHub for a newer Hypernova, which is off until you turn it on. Every permission is optional and used only by the feature that asks for it:

| Permission | Used for |
| --- | --- |
| Contacts | Contact search and the starred contacts card |
| Calendar | Calendar search and the calendar card |
| Phone | Direct-dial shortcuts |
| Photos | The latest photos and screenshots cards |
| Notification access | Badges and the media card |
| Accessibility or device admin | Gestures that lock the screen or open recent apps and quick settings |
| Internet | Update checks, if you turn them on: asks GitHub for the newest release and downloads it |
| Install apps | Handing a downloaded update to Android's installer, which asks you first |

See [PRIVACY.md](PRIVACY.md) for the full policy.

## Install

Download the APK from the [latest release](https://github.com/badwolfe44/Hypernova/releases/latest) and open it on your phone, then choose Hypernova as your home app. Each release lists the APK's SHA-256 checksum and signing certificate, so you can check your download.

To stay up to date, turn on **Check for updates** at the end of setup or in **Settings → About**. Hypernova then checks GitHub once a day, tells you when a new version is out, and installs it when you say so. It only installs Hypernova, signed with the same key as the copy you have.

## Build from source

You'll need JDK 17 and the Android SDK.

```sh
./gradlew assembleDebug
```

The debug build installs beside the release one as *Hypernova Debug*.

## Feedback

Found a bug? [Open an issue](https://github.com/badwolfe44/Hypernova/issues/new/choose), or use **Settings → About → Report an issue** in the app.

## License

Hypernova is free software under the [GNU AGPL-3.0](LICENSE).
