package com.facetlauncher.app.domain

import android.content.pm.ApplicationInfo
import com.facetlauncher.app.data.model.AppCategory
import com.facetlauncher.app.data.model.AppCategory.ENTERTAINMENT
import com.facetlauncher.app.data.model.AppCategory.OTHER
import com.facetlauncher.app.data.model.AppCategory.PRODUCTIVITY
import com.facetlauncher.app.data.model.AppCategory.SHOPPING
import com.facetlauncher.app.data.model.AppCategory.SOCIAL
import com.facetlauncher.app.data.model.AppCategory.UTILITIES
import com.facetlauncher.app.data.model.AppInfo

/** `ApplicationInfo.CATEGORY_ACCESSIBILITY` (API 31), kept as a number so the table below reads the same on every level. */
private const val CATEGORY_ACCESSIBILITY = 8

/** What an app's own declared category says, or null when it declares none or one that has no tab. */
internal fun categoryFromSystem(systemCategory: Int): AppCategory? = when (systemCategory) {
    ApplicationInfo.CATEGORY_GAME, ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO,
    ApplicationInfo.CATEGORY_IMAGE, ApplicationInfo.CATEGORY_NEWS -> ENTERTAINMENT
    ApplicationInfo.CATEGORY_SOCIAL -> SOCIAL
    ApplicationInfo.CATEGORY_PRODUCTIVITY -> PRODUCTIVITY
    ApplicationInfo.CATEGORY_MAPS, CATEGORY_ACCESSIBILITY -> UTILITIES
    else -> null
}

/**
 * Package-name keywords for apps that declare no category, first match wins. Deliberately short and specific: a keyword that
 * also turns up in unrelated packages (`store`, `pay`) is worse than leaving an app in Other, which the user can fix by hand.
 */
private val NAME_RULES: List<Pair<AppCategory, List<String>>> = listOf(
    PRODUCTIVITY to listOf("bank", "paypal", "wallet", "invest", "trading", "crypto", "finance", "venmo"),
    SHOPPING to listOf("shop", "amazon", "ebay", "aliexpress", "flipkart", "walmart", "etsy"),
    UTILITIES to listOf("maps", "uber", "lyft", "booking", "airbnb", "flight", "airline", "hotel", "taxi", "waze", "transit"),
    SOCIAL to listOf("whatsapp", "telegram", "instagram", "facebook", "twitter", "snapchat", "tiktok", "reddit", "discord", "messenger", "signal",
        "dialer", "contacts", "messaging", "incallui", "com.android.phone", "mms"),
    ENTERTAINMENT to listOf("spotify", "music", "podcast", "netflix", "youtube", "video", "radio", "camera", "gallery", "photos", "news"),
    PRODUCTIVITY to listOf("docs", "sheets", "office", "notes", "calendar", "todo", "android.keep"),
    UTILITIES to listOf("calculator", "clock", "flashlight", "filemanager", "files"),
)

/** The category the package name's keywords point to, or null when none does. */
internal fun categoryFromName(packageName: String): AppCategory? {
    val name = packageName.lowercase()
    return NAME_RULES.firstOrNull { (_, keywords) -> keywords.any { it in name } }?.first
}

/**
 * Where [app] belongs: the user's choice in [overrides] (by package name), else what the app declares, else what its package name
 * suggests, else [OTHER].
 */
fun categoryOf(app: AppInfo, overrides: Map<String, AppCategory> = emptyMap()): AppCategory =
    overrides[app.packageName] ?: categoryFromSystem(app.systemCategory) ?: categoryFromName(app.packageName) ?: OTHER

/**
 * [apps] split by [categoryOf], in the categories' own order and each category's apps in the order given. Categories with no
 * app are left out, so a tab bar built from the keys never shows an empty tab.
 */
fun groupByCategory(apps: List<AppInfo>, overrides: Map<String, AppCategory> = emptyMap()): Map<AppCategory, List<AppInfo>> {
    val byCategory = apps.groupBy { categoryOf(it, overrides) }
    return AppCategory.entries.mapNotNull { category -> byCategory[category]?.let { category to it } }.toMap()
}

/** The drawer's category tabs: every category that has apps, in the enum's order. */
fun categoryTabs(present: Set<AppCategory>): List<AppCategory> = AppCategory.entries.filter { it in present }
