package com.facetlauncher.app.domain

import android.content.pm.ApplicationInfo
import com.facetlauncher.app.data.model.AppCategory
import com.facetlauncher.app.data.model.AppCategory.BOOKS
import com.facetlauncher.app.data.model.AppCategory.COMMUNICATION
import com.facetlauncher.app.data.model.AppCategory.CUSTOMIZATION
import com.facetlauncher.app.data.model.AppCategory.FINANCE
import com.facetlauncher.app.data.model.AppCategory.FOOD
import com.facetlauncher.app.data.model.AppCategory.GAMES
import com.facetlauncher.app.data.model.AppCategory.HEALTH
import com.facetlauncher.app.data.model.AppCategory.MAPS_TRAVEL
import com.facetlauncher.app.data.model.AppCategory.MEDIA
import com.facetlauncher.app.data.model.AppCategory.NEWS
import com.facetlauncher.app.data.model.AppCategory.OTHER
import com.facetlauncher.app.data.model.AppCategory.PHOTOS
import com.facetlauncher.app.data.model.AppCategory.PRODUCTIVITY
import com.facetlauncher.app.data.model.AppCategory.SECURITY
import com.facetlauncher.app.data.model.AppCategory.SHOPPING
import com.facetlauncher.app.data.model.AppCategory.SOCIAL
import com.facetlauncher.app.data.model.AppCategory.TOOLS
import com.facetlauncher.app.data.model.AppInfo

/** `ApplicationInfo.CATEGORY_ACCESSIBILITY` (API 31), kept as a number so the table below reads the same on every level. */
private const val CATEGORY_ACCESSIBILITY = 8

/** What an app's own declared category says, or null when it declares none. */
internal fun categoryFromSystem(systemCategory: Int): AppCategory? = when (systemCategory) {
    ApplicationInfo.CATEGORY_GAME -> GAMES
    ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO -> MEDIA
    ApplicationInfo.CATEGORY_IMAGE -> PHOTOS
    ApplicationInfo.CATEGORY_NEWS -> NEWS
    ApplicationInfo.CATEGORY_SOCIAL -> SOCIAL
    ApplicationInfo.CATEGORY_PRODUCTIVITY -> PRODUCTIVITY
    ApplicationInfo.CATEGORY_MAPS -> MAPS_TRAVEL
    CATEGORY_ACCESSIBILITY -> TOOLS
    else -> null
}

/**
 * Package-name keywords for apps whose declared category is missing or only "productivity" (which Android files banks, VPNs and
 * readers under), first match wins. Generic words only, nothing per brand or phone maker. Deliberately specific: a keyword that
 * turns up inside unrelated packages (`store`, `book`, `mart`, `ride`) is worse than leaving an app in Other.
 */
private val NAME_RULES: List<Pair<AppCategory, List<String>>> = listOf(
    FINANCE to listOf("bank", "paypal", "wallet", "invest", "trading", "crypto", "finance", "venmo", "pay", "money", "insur", "loan", "credit", "wealth", "mutual"),
    // Ahead of shopping, so an Amazon reader counts as books.
    BOOKS to listOf("kindle", "audible", ".ebook", "comic", "manga", "webtoon", "novel"),
    FOOD to listOf("food", "delivery", "restaurant", "diner"),
    // Ahead of shopping, which takes "basket".
    GAMES to listOf("basketball"),
    SHOPPING to listOf("basket", "shop", "amazon", "ebay", "aliexpress", "flipkart", "walmart", "etsy", "grocer", "fashion", "market"),
    MAPS_TRAVEL to listOf("maps", "uber", "lyft", "booking", "airbnb", "flight", "airline", "hotel", "taxi", "waze", "transit", "travel", "trip", "rail"),
    COMMUNICATION to listOf("whatsapp", "telegram", "messenger", "signal", "dialer", "contacts", "messaging", "incallui", "com.android.phone", "mms",
        "browser", "com.android.chrome", "com.chrome.", "firefox", "com.opera", "duckduckgo", "com.microsoft.emmx"),
    SOCIAL to listOf("instagram", "facebook", "twitter", "snapchat", "tiktok", "reddit", "discord"),
    GAMES to listOf("game", "steam", "arcade", "puzzle"),
    MEDIA to listOf("spotify", "music", "podcast", "netflix", "youtube", "video", "radio"),
    PHOTOS to listOf("camera", "gallery", "photos"),
    NEWS to listOf("news"),
    HEALTH to listOf("health", "fitness", "workout"),
    PRODUCTIVITY to listOf("docs", "sheets", "office", "notes", "calendar", "todo", "android.keep", "reminder", "tasks"),
    SECURITY to listOf("vpn", "authenticator", "password", "vault"),
    CUSTOMIZATION to listOf("launcher", "wallpaper", "theme", "settings"),
    TOOLS to listOf("calculator", "clock", "flashlight", "filemanager", "files", ".iot"),
)

/** The category the package name's keywords point to, or null when none does. */
internal fun categoryFromName(packageName: String): AppCategory? {
    val name = packageName.lowercase()
    return NAME_RULES.firstOrNull { (_, keywords) -> keywords.any { it in name } }?.first
}

/**
 * What [app] is: what it declares, else what the bundled list says, else what its package name suggests, else [OTHER]. A declared
 * "productivity" yields to the list and the name rules, as it is Android's catch-all.
 */
fun categoryOf(app: AppInfo): AppCategory {
    val declared = categoryFromSystem(app.systemCategory)
    if (declared != null && declared != PRODUCTIVITY) return declared
    return app.bundledCategory ?: categoryFromName(app.packageName) ?: declared ?: OTHER
}
