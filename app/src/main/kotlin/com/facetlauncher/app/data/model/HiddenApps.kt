package com.facetlauncher.app.data.model

// A facet's hidden apps are [vaultKey]s: a package in one profile. These drop them from what a facet shows, never from storage.

fun List<AppInfo>.withoutHidden(hidden: Set<String>): List<AppInfo> = if (hidden.isEmpty()) this else filterNot { it.vaultKey in hidden }

/** The hidden apps, marked, for search to look through as well. */
fun List<AppInfo>.hiddenForSearch(hidden: Set<String>): List<AppInfo> =
    if (hidden.isEmpty()) emptyList() else filter { it.vaultKey in hidden }.map { it.copy(isHiddenResult = true) }

fun List<Folder>.foldersWithoutHidden(hidden: Set<String>): List<Folder> =
    if (hidden.isEmpty()) this else map { it.copy(apps = it.apps.withoutHidden(hidden)) }

/** Hidden apps are left out, also from inside folders; a folder stays, even when that leaves it empty. */
fun List<PlacedItem>.itemsWithoutHidden(hidden: Set<String>): List<PlacedItem> {
    if (hidden.isEmpty()) return this
    return mapNotNull { item ->
        when (item) {
            is PlacedItem.SingleApp -> item.takeUnless { it.app.vaultKey in hidden }
            is PlacedItem.FolderItem -> PlacedItem.FolderItem(item.folder.copy(apps = item.folder.apps.withoutHidden(hidden)))
        }
    }
}

/**
 * [full] with its visible entries rearranged into [reordered]'s order and every entry [isHidden] left in its own slot, so
 * a drag on a list that does not show the hidden ones does not move them.
 */
fun <T> mergeReorder(full: List<T>, reordered: List<T>, isHidden: (T) -> Boolean): List<T> {
    val next = reordered.iterator()
    val merged = full.mapNotNull { entry ->
        if (isHidden(entry)) entry else if (next.hasNext()) next.next() else null
    }
    return merged + next.asSequence().toList()
}
