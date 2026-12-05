package com.facetlauncher.app.data.di

import javax.inject.Qualifier

/** The `facet_activity` DataStore: today's water count and goal and the step counter's day baseline. Never travels in a backup. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ActivityDataStore
