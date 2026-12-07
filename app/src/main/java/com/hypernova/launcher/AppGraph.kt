package com.hypernova.launcher

import android.app.Application
import android.content.Context
import com.hypernova.launcher.data.AppCatalog
import com.hypernova.launcher.data.IconPackRepository
import com.hypernova.launcher.data.LauncherPreferences
import com.hypernova.launcher.data.LauncherRepository
import com.hypernova.launcher.data.ScheduledExporter
import com.hypernova.launcher.data.Updater
import com.hypernova.launcher.data.WallpaperRotator

// The app's one instance of each service, built on first use and held by
// HypernovaApp for the life of the process. The launcher, Settings and the
// wizard each keep their own LauncherViewModel (right for their lifecycles),
// but the layer beneath is shared: one app catalog with one icon cache, one
// repository, one preferences reader. Before this, opening Settings over the
// launcher built a second catalog and rendered every icon again into it.
//
// Construction only. Nothing in here does work, and nothing reads it but the
// activities and the view model factory: views, adapters and controllers take
// what they need through their constructors.
class AppGraph(val application: Application) {
    val preferences: LauncherPreferences by lazy { LauncherPreferences(application) }
    val repository: LauncherRepository by lazy { LauncherRepository(application) }
    val iconPacks: IconPackRepository by lazy { IconPackRepository(application) }
    val catalog: AppCatalog by lazy { AppCatalog(application, iconPacks) }
    // Settings > Backup > Scheduled export, asked after as the launcher
    // comes to the front.
    val scheduledExporter: ScheduledExporter by lazy { ScheduledExporter(application, repository, preferences) }
    // Settings > Home screen > Rotate wallpaper (#126), asked after as the
    // launcher comes to the front and as the screen goes off.
    val wallpaperRotator: WallpaperRotator by lazy { WallpaperRotator(application, repository, preferences) }
    // Settings > About > Check for updates, asked after as the launcher
    // comes to the front; the only thing in Hypernova that goes online.
    val updater: Updater by lazy { Updater(application) }
    val changePreview: com.hypernova.launcher.data.ChangePreview by lazy { com.hypernova.launcher.data.ChangePreview(application) }
}

val Context.appGraph: AppGraph
    get() = (applicationContext as HypernovaApp).graph
