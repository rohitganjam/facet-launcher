package com.facetlauncher.app.data

import android.content.Context
import com.facetlauncher.app.data.model.AppCategory

private const val BUNDLED_CATEGORIES_ASSET = "app_categories.tsv"

/** The categories the app ships with, by package name, for apps that declare none. Empty if the asset can't be read. */
internal fun loadBundledCategories(context: Context): Map<String, AppCategory> = runCatching {
    context.assets.open(BUNDLED_CATEGORIES_ASSET).bufferedReader().useLines { parseBundledCategories(it) }
}.getOrDefault(emptyMap())

internal fun parseBundledCategories(lines: Sequence<String>): Map<String, AppCategory> = lines
    .filterNot { it.startsWith("#") }
    .mapNotNull { line ->
        val category = AppCategory.fromName(line.substringAfter('\t', "").trim())
        category?.let { line.substringBefore('\t') to it }
    }
    .toMap()
