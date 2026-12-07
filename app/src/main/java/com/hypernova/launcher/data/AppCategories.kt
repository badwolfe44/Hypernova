package com.hypernova.launcher.data

import android.content.pm.ApplicationInfo

// Category buckets for Smart Folders. Localized display names live in
// EnumLabels (the data layer stays resource-free).
enum class SmartCategory {
    GAMES,
    // Music and video together.
    ENTERTAINMENT,
    IMAGE,
    SOCIAL,
    NEWS,
    MAPS,
    PRODUCTIVITY,
    FINANCE,
    FOOD,
    SHOPPING,
    TRAVEL
}

// Resolves an app to a Smart Folder category: the curated package-prefix map
// wins (it covers apps that never set ApplicationInfo.category, and fixes a
// few that set it oddly), then the manifest category.
object AppCategories {

    // Prefix -> category. Matched by "package startsWith prefix"; keep
    // prefixes specific enough not to swallow unrelated vendors.
    private val prefixMap: List<Pair<String, SmartCategory>> = listOf(
        // Social / messaging
        "com.whatsapp" to SmartCategory.SOCIAL,
        "org.telegram" to SmartCategory.SOCIAL,
        "com.instagram" to SmartCategory.SOCIAL,
        "com.facebook.katana" to SmartCategory.SOCIAL,
        "com.facebook.lite" to SmartCategory.SOCIAL,
        "com.facebook.orca" to SmartCategory.SOCIAL,
        "com.snapchat" to SmartCategory.SOCIAL,
        "com.twitter" to SmartCategory.SOCIAL,
        "com.zhiliaoapp.musically" to SmartCategory.SOCIAL,
        "com.linkedin" to SmartCategory.SOCIAL,
        "com.reddit" to SmartCategory.SOCIAL,
        "com.discord" to SmartCategory.SOCIAL,
        "org.thoughtcrime.securesms" to SmartCategory.SOCIAL,
        "com.pinterest" to SmartCategory.SOCIAL,
        "jp.naver.line" to SmartCategory.SOCIAL,
        "com.google.android.apps.tachyon" to SmartCategory.SOCIAL,
        "com.google.android.apps.meetings" to SmartCategory.SOCIAL,
        "com.google.android.apps.messaging" to SmartCategory.SOCIAL,
        "com.samsung.android.messaging" to SmartCategory.SOCIAL,
        // Entertainment: music
        "com.spotify" to SmartCategory.ENTERTAINMENT,
        "com.google.android.apps.youtube.music" to SmartCategory.ENTERTAINMENT,
        "com.amazon.mp3" to SmartCategory.ENTERTAINMENT,
        "com.soundcloud" to SmartCategory.ENTERTAINMENT,
        "com.gaana" to SmartCategory.ENTERTAINMENT,
        "com.jio.media.jiobeats" to SmartCategory.ENTERTAINMENT,
        "com.shazam" to SmartCategory.ENTERTAINMENT,
        // Entertainment: video
        "com.google.android.youtube" to SmartCategory.ENTERTAINMENT,
        "com.netflix" to SmartCategory.ENTERTAINMENT,
        "com.amazon.avod" to SmartCategory.ENTERTAINMENT,
        "com.disney" to SmartCategory.ENTERTAINMENT,
        "com.hotstar" to SmartCategory.ENTERTAINMENT,
        "in.startv.hotstar" to SmartCategory.ENTERTAINMENT,
        "com.mxtech.videoplayer" to SmartCategory.ENTERTAINMENT,
        "org.videolan.vlc" to SmartCategory.ENTERTAINMENT,
        "tv.twitch" to SmartCategory.ENTERTAINMENT,
        // Image / camera
        "com.google.android.apps.photos" to SmartCategory.IMAGE,
        "com.adobe.lrmobile" to SmartCategory.IMAGE,
        "com.vsco" to SmartCategory.IMAGE,
        "com.canva.editor" to SmartCategory.IMAGE,
        // News
        "com.google.android.apps.magazines" to SmartCategory.NEWS,
        "flipboard.app" to SmartCategory.NEWS,
        "com.dailyhunt" to SmartCategory.NEWS,
        "bbc.mobile.news" to SmartCategory.NEWS,
        // Food: delivery and restaurants. Before the ride apps below, so
        // Uber Eats is food and not "com.ubercab" maps.
        "com.ubercab.eats" to SmartCategory.FOOD,
        "com.application.zomato" to SmartCategory.FOOD,
        "in.swiggy" to SmartCategory.FOOD,
        "com.doordash" to SmartCategory.FOOD,
        "com.grubhub" to SmartCategory.FOOD,
        "com.dominos" to SmartCategory.FOOD,
        "com.mcdonalds" to SmartCategory.FOOD,
        "com.starbucks" to SmartCategory.FOOD,
        "com.yelp" to SmartCategory.FOOD,
        "com.opentable" to SmartCategory.FOOD,
        "com.instacart" to SmartCategory.FOOD,
        // Maps / travel
        "com.google.android.apps.maps" to SmartCategory.MAPS,
        "com.waze" to SmartCategory.MAPS,
        "com.ubercab" to SmartCategory.MAPS,
        "com.olacabs" to SmartCategory.MAPS,
        "in.redbus" to SmartCategory.MAPS,
        "com.rapido" to SmartCategory.MAPS,
        // Productivity
        "com.google.android.apps.docs" to SmartCategory.PRODUCTIVITY,
        "com.google.android.keep" to SmartCategory.PRODUCTIVITY,
        "com.google.android.calendar" to SmartCategory.PRODUCTIVITY,
        "com.google.android.gm" to SmartCategory.PRODUCTIVITY,
        "com.microsoft.office" to SmartCategory.PRODUCTIVITY,
        "com.microsoft.teams" to SmartCategory.PRODUCTIVITY,
        "com.todoist" to SmartCategory.PRODUCTIVITY,
        "com.notion.id" to SmartCategory.PRODUCTIVITY,
        "com.evernote" to SmartCategory.PRODUCTIVITY,
        "com.slack" to SmartCategory.PRODUCTIVITY,
        "us.zoom" to SmartCategory.PRODUCTIVITY,
        // Finance / banking / UPI
        "com.phonepe" to SmartCategory.FINANCE,
        "net.one97.paytm" to SmartCategory.FINANCE,
        "com.google.android.apps.nbu.paisa" to SmartCategory.FINANCE,
        "in.org.npci.upiapp" to SmartCategory.FINANCE,
        "com.sbi." to SmartCategory.FINANCE,
        "com.icicibank" to SmartCategory.FINANCE,
        "com.snapwork.hdfc" to SmartCategory.FINANCE,
        "com.axis.mobile" to SmartCategory.FINANCE,
        "com.paypal" to SmartCategory.FINANCE,
        "com.venmo" to SmartCategory.FINANCE,
        "com.revolut" to SmartCategory.FINANCE,
        "com.coinbase" to SmartCategory.FINANCE,
        "com.zerodha" to SmartCategory.FINANCE,
        "in.zerodha" to SmartCategory.FINANCE,
        "com.groww" to SmartCategory.FINANCE,
        // Shopping
        "com.amazon.mShop" to SmartCategory.SHOPPING,
        "in.amazon.mShop" to SmartCategory.SHOPPING,
        "com.flipkart" to SmartCategory.SHOPPING,
        "com.ebay" to SmartCategory.SHOPPING,
        "com.etsy" to SmartCategory.SHOPPING,
        "com.walmart" to SmartCategory.SHOPPING,
        // Specific ids, not vendor roots: "com.alibaba" also took DingTalk,
        // and "com.target" any vendor whose name starts that way (B15).
        "com.target.ui" to SmartCategory.SHOPPING,
        "com.alibaba.aliexpresshd" to SmartCategory.SHOPPING,
        "com.alibaba.intl.android" to SmartCategory.SHOPPING,
        "com.aliexpress" to SmartCategory.SHOPPING,
        "com.shopee" to SmartCategory.SHOPPING,
        "com.zalando" to SmartCategory.SHOPPING,
        "com.myntra" to SmartCategory.SHOPPING,
        "com.meesho" to SmartCategory.SHOPPING,
        "com.shein" to SmartCategory.SHOPPING,
        "com.bestbuy" to SmartCategory.SHOPPING,
        // Travel: stays and flights (rides stay under maps)
        "com.booking" to SmartCategory.TRAVEL,
        "com.airbnb" to SmartCategory.TRAVEL,
        "com.tripadvisor" to SmartCategory.TRAVEL,
        "com.expedia" to SmartCategory.TRAVEL,
        "com.kayak" to SmartCategory.TRAVEL,
        "com.makemytrip" to SmartCategory.TRAVEL,
        "com.goibibo" to SmartCategory.TRAVEL,
        "com.skyscanner" to SmartCategory.TRAVEL,
        "com.agoda" to SmartCategory.TRAVEL,
        "com.hopper" to SmartCategory.TRAVEL,
        "com.ryanair" to SmartCategory.TRAVEL,
        "com.delta.mobile.android" to SmartCategory.TRAVEL,
        "com.united.mobile.android" to SmartCategory.TRAVEL,
        "com.aa.android" to SmartCategory.TRAVEL,
        "com.lufthansa" to SmartCategory.TRAVEL
    )

    // systemCategory is ApplicationInfo.category (CATEGORY_UNDEFINED when the
    // manifest doesn't declare one). Returns null when the app fits nowhere.
    fun categoryOf(packageName: String, systemCategory: Int): SmartCategory? {
        prefixMap.firstOrNull { packageName.startsWith(it.first) }?.let { return it.second }
        return when (systemCategory) {
            ApplicationInfo.CATEGORY_GAME -> SmartCategory.GAMES
            ApplicationInfo.CATEGORY_AUDIO -> SmartCategory.ENTERTAINMENT
            ApplicationInfo.CATEGORY_VIDEO -> SmartCategory.ENTERTAINMENT
            ApplicationInfo.CATEGORY_IMAGE -> SmartCategory.IMAGE
            ApplicationInfo.CATEGORY_SOCIAL -> SmartCategory.SOCIAL
            ApplicationInfo.CATEGORY_NEWS -> SmartCategory.NEWS
            ApplicationInfo.CATEGORY_MAPS -> SmartCategory.MAPS
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> SmartCategory.PRODUCTIVITY
            else -> null
        }
    }
}

// The categories users picked for their apps (LauncherPrefs.smartCategoryApps),
// one entry per app as "userSerial/pkg/cls|CATEGORY". A pick wins over the
// automatic category; an entry this version cannot read is skipped, so the
// app falls back to its automatic one.
object SmartCategoryPicks {

    private const val SEPARATOR = '|'

    fun decode(entries: Set<String>): Map<String, SmartCategory> =
        entries.mapNotNull { entry ->
            val key = entry.substringBeforeLast(SEPARATOR, missingDelimiterValue = "")
            val category = SmartCategory.entries.firstOrNull { it.name == entry.substringAfterLast(SEPARATOR) }
            if (key.isEmpty() || category == null) null else key to category
        }.toMap()

    // The app's own pick, or null for Automatic.
    fun pickOf(entries: Set<String>, appKey: String): SmartCategory? = decode(entries)[appKey]

    // The entries with the app's pick set to `category`; null is Automatic,
    // which drops the app's entry.
    fun with(entries: Set<String>, appKey: String, category: SmartCategory?): Set<String> {
        val others = entries.filterNot { it.substringBeforeLast(SEPARATOR, missingDelimiterValue = "") == appKey }
        return if (category == null) others.toSet() else others.toSet() + "$appKey$SEPARATOR${category.name}"
    }

    // The category an app's smart folder is chosen by: its pick, else the
    // automatic one (asked only when there is no pick).
    fun resolve(picks: Map<String, SmartCategory>, appKey: String, automatic: () -> SmartCategory?): SmartCategory? =
        picks[appKey] ?: automatic()
}
