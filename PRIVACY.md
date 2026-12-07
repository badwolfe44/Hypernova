# Privacy policy

Effective 7 December 2026. Applies to the Hypernova launcher app
(`com.hypernova.launcher`) wherever it is installed from: Google Play,
F-Droid or GitHub.

## In short

Hypernova collects no data. It has no analytics, no ads, no accounts and no
tracking. Everything it reads stays on your phone, and nothing is sent to
the developer or anyone else.

The only time Hypernova goes online is to check GitHub for a newer version
of itself, and only if you turn that on (see [Update checks](#update-checks)).

## What Hypernova reads locally

Each of these is used only on the device, only for the feature named, and
most are off until you turn the feature on.

| Access | Used for | When it is asked for |
| --- | --- | --- |
| Installed apps (`QUERY_ALL_PACKAGES`) | Showing your apps in the drawer, on the home screen and in search, and the Activities picker | Granted at install; a launcher needs it to work |
| Contacts (`READ_CONTACTS`) | Contacts in search results and the feed's contacts card | Only when you turn on contact search or that card |
| Calendar (`READ_CALENDAR`) | The feed's upcoming events card | Only when you add that card |
| Notification access | Notification badges, notifications in an app's long-press menu, and the feed's media card | Only when you turn on one of these |
| Accessibility service | Locking the screen, opening Recent apps and opening Quick settings from a gesture. It reads no screen content and nothing you type | Only after you agree in Hypernova's dialog and switch it on in Android's settings |
| Device admin (force lock only) | Locking the screen from a gesture, as an alternative to the accessibility service. It can't wipe data or change passwords | Only if you choose this lock method |
| Set alarms (`SET_ALARM`) | Search's Set alarm row, which hands the time you typed to your clock app to set | Granted at install; used only when you tap that row |
| Phone (`CALL_PHONE`) | Direct dial shortcuts placed on the home screen | The first time you tap one |
| Post notifications | The "Test notification badge" row in Settings, and the notice that a new version is out | When you tap that row, or turn on update checks |
| Internet (`INTERNET`) | Asking GitHub for the newest Hypernova release and downloading it. Nothing else uses it | Granted at install; used only while update checks are on, or when you tap Update in About |
| Install apps (`REQUEST_INSTALL_PACKAGES`) | Handing a downloaded update to Android's installer | Only when you choose to install an update; Android asks you to allow it the first time |
| Private space apps (`ACCESS_HIDDEN_PROFILES`) | Showing Android 15+ private space apps while Hypernova is your home app | Granted at install |
| Set wallpaper, close apps, request uninstall | Setting a wallpaper you picked, the optional Close app row, and uninstalling an app you chose | Granted at install; used only when you take that action |

## What Hypernova stores locally

Your layout, settings, icons, folders, drawer groups, automatic backups and
a crash log are kept in Hypernova's private app storage on your phone.
Uninstalling Hypernova, or clearing its storage, deletes them.

A downloaded update is kept in Hypernova's cache until it is installed, then
deleted.

## Update checks

Off until you turn on **Check for updates**, in the setup wizard or in
Settings → About.

- **What happens.** About once a day, Hypernova asks GitHub
  (`api.github.com`) for the newest published release of Hypernova. If it
  is newer than the version you have, Hypernova tells you, and downloads it
  from GitHub only when you choose to install it. Tapping **Update** in
  About does the same once, whether or not checks are on.
- **What is sent.** Only the request itself. Like any website, GitHub sees
  your IP address and that the request came from Hypernova's updater. No
  identifiers, settings, app lists or usage data are sent. GitHub's privacy
  statement applies to these requests.
- **What is installed.** Only Hypernova, newer than the version you have,
  signed with the same key. Android's installer asks you before installing.

## When something leaves your phone

Only when you do it yourself, or through update checks you turned on:

- **Web search.** Tapping a web search result opens your browser with your
  query on the search engine you picked. From then on that search engine's
  and that browser's privacy policies apply.
- **Sharing.** Export backup and Share crash log hand a file to the app you
  choose. The crash log holds the error, the app version and the device
  model, and is sent only if you share it.
- **Report an issue** opens a new GitHub issue in your browser with the app
  version, Android version and device model filled in. You can edit or
  remove these before posting.
- **Android backup.** If Android's own backup is on, Android may include
  Hypernova's settings in your device backup (for example to your Google
  account) or copy them to a new phone. Hypernova doesn't send these
  itself; your device backup settings control it.

## Children

Hypernova is not aimed at children and collects no data from anyone.

## Changes

Changes to this policy are published in this file in the source repository,
with a new effective date. Its history is public.

## Contact

Questions: open an issue at https://github.com/badwolfe44/Hypernova/issues.
