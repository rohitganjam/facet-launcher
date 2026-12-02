import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
    id("dev.detekt")
}

// Release signing — kept out of git entirely (see .gitignore). `keystore.properties` holds the
// real path/passwords; its absence (a fresh checkout, CI without secrets) only breaks a release
// build, never debug, so this stays null rather than error()-ing at configuration time.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) keystorePropertiesFile.inputStream().use { load(it) }
}

// The Unsplash proxy's address and the Play Integrity project number come from the git-ignored `local.properties`, for every build type.
val localPropertiesFile = rootProject.file("local.properties")
val localProperties = Properties().apply {
    if (localPropertiesFile.exists()) localPropertiesFile.inputStream().use { load(it) }
}
fun localString(name: String): String = "\"${localProperties.getProperty(name, "").trim()}\""

// The Google Cloud project that Play Integrity tokens are made for. Not a secret; 0 means none, so no token is requested.
fun localLong(name: String): String = "${localProperties.getProperty(name, "").trim().toLongOrNull() ?: 0L}L"

// A release built without them would ship with the Unsplash tab broken (no address, or every report refused for want of a token), so it stops instead.
if (gradle.startParameter.taskNames.any { Regex("(assemble|bundle|package).*Release").containsMatchIn(it) }) {
    val missing = listOfNotNull(
        "unsplash.proxyUrl".takeIf { localProperties.getProperty(it, "").isBlank() },
        "play.cloudProjectNumber".takeIf { (localProperties.getProperty(it, "").trim().toLongOrNull() ?: 0L) == 0L },
    )
    if (missing.isNotEmpty()) throw GradleException("A release build needs ${missing.joinToString()} in local.properties (see CLAUDE.md).")
}

android {
    namespace = "com.facetlauncher.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.facetlauncher.app"
        minSdk = 30
        targetSdk = 36
        versionCode = 56
        versionName = "0.2.10"
        testInstrumentationRunner = "com.facetlauncher.app.HiltTestRunner"
        buildConfigField("String", "UNSPLASH_PROXY_URL", localString("unsplash.proxyUrl"))
        buildConfigField("long", "PLAY_CLOUD_PROJECT_NUMBER", localLong("play.cloudProjectNumber"))
    }

    signingConfigs {
        if (keystorePropertiesFile.exists()) {
            create("release") {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
            // This app has no native code of its own, but the release APK still bundles a
            // handful of transitive .so libs (AndroidX Graphics' libandroidx.graphics.path.so,
            // DataStore's libdatastore_shared_counter.so) — without this, a native crash in
            // either would show up in Play Console's Android vitals as raw unsymbolicated hex
            // addresses instead of a real stack trace. AGP bundles the resulting native debug
            // symbol table directly in the release AAB (bundleRelease) automatically; no
            // separate upload to Play Console is needed.
            ndk {
                debugSymbolLevel = "FULL"
            }
        }
        create("benchmark") {
            initWith(buildTypes.getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            isDebuggable = false
        }
        // Release without R8: the baseline profile has to be recorded against the original class and method names.
        create("profile") {
            initWith(buildTypes.getByName("release"))
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            isDebuggable = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
        unitTests {
            // Robolectric JVM unit tests need this to resolve real compiled resources (e.g.
            // context.getString(R.string.x)) — without it, any resource lookup throws
            // Resources$NotFoundException at runtime even though the resource genuinely exists
            // and the code compiles fine. Never needed until SystemSettingsRepositoryTest became
            // the first test to call context.getString() on an app string resource.
            isIncludeAndroidResources = true
        }
    }

    sourceSets {
        getByName("main") {
            java.srcDirs("src/main/kotlin")
        }
        getByName("test") {
            java.srcDirs("src/test/kotlin")
        }
        getByName("profile") {
            kotlin.directories.add("src/benchmark/kotlin")
            manifest.srcFile("src/benchmark/AndroidManifest.xml")
        }
        getByName("androidTest") {
            java.srcDirs("src/androidTest/kotlin")
            // Exported Room schema JSONs (room.schemaLocation below) — MigrationTestHelper reads
            // them via Context.getAssets() at <databaseClass.canonicalName>/<version>.json, which
            // already matches this folder's own layout. AGP only merges assets for real
            // (non-unit-test) variants, so this must live on androidTest, not test — see
            // FacetDatabaseMigrationTest.
            assets.srcDirs("$projectDir/schemas")
        }
    }
}

dependencies {
    detektPlugins(project(":detekt-rules"))
    // Third-party Compose best-practice rules (Modifier placement/ordering, state hoisting,
    // remember misuse, etc.) — mechanizes several conventions CLAUDE.md already asks for by hand.
    // Pinned to the exact version built against this project's detekt-core (2.0.0-alpha.6, see
    // its POM) rather than "latest", since compose-rules tracks detekt's API closely.
    detektPlugins("io.nlopez.compose.rules:detekt:0.6.7")
    // detekt's own standard rule sets — only the 5 that back detekt.yml's small, explicit
    // allowlist (see its own comment there for which specific rules and why). Same version as
    // detekt-core (2.0.0-alpha.6) for the same API-compatibility reason as compose-rules above.
    detektPlugins("dev.detekt:detekt-rules-potential-bugs:2.0.0-alpha.6")
    detektPlugins("dev.detekt:detekt-rules-complexity:2.0.0-alpha.6")
    detektPlugins("dev.detekt:detekt-rules-style:2.0.0-alpha.6")
    detektPlugins("dev.detekt:detekt-rules-naming:2.0.0-alpha.6")
    detektPlugins("dev.detekt:detekt-rules-exceptions:2.0.0-alpha.6")

    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    // Overrides the BOM's 1.4.0 for the wavy progress indicator (1.5 only) — drop once a BOM pins a stable 1.5.
    implementation("androidx.compose.material3:material3:1.5.0-beta01")
    // SPIKE: blur and refraction of a wallpaper layer behind Home (glass-wallpaper-spike).
    implementation("io.github.kyant0:backdrop:2.0.1")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")

    implementation("com.google.dagger:hilt-android:2.60.1")
    ksp("com.google.dagger:hilt-compiler:2.60.1")

    implementation("androidx.navigation:navigation-compose:2.10.2")
    implementation("androidx.hilt:hilt-navigation-compose:1.4.0")

    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    // 1.2.1, not 1.2.0: 1.2.0's libdatastore_shared_counter.so has a GNU_RELRO segment that
    // doesn't end on a 16 KB boundary (Play Console flags this as a crash risk on 16 KB-page
    // devices) — confirmed by pulling both .so files from Maven and diffing their ELF program
    // headers directly, since the 1.2.1 release notes don't call this out in prose. 1.2.1's
    // binary is a real rebuild (new .relro_padding section, RELRO end lands exactly on 0xC000)
    // and isn't just a relabeled 1.2.0.
    implementation("androidx.datastore:datastore-preferences:1.2.1")

    // F14 Backup & Restore: the exported JSON model (data/model/BackupBundle.kt). Declared here so room-testing and
    // navigation resolve to one kotlinx-serialization; an older version crashes room-testing with AbstractMethodError.
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")

    // Stable collection types for composable parameters (ImmutableList, ImmutableMap, ImmutableSet), so detekt's UnstableCollections rule stays quiet.
    implementation("org.jetbrains.kotlinx:kotlinx-collections-immutable:0.5.2")

    // Installs src/main/baseline-prof.txt on devices that don't get it from Play (sideloaded APKs, first launch after an update).
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")

    // Google Play Billing for the one-time Facet Pro purchase (docs/architecture/16-flow-billing.md)
    implementation("com.android.billingclient:billing-ktx:9.1.0")

    // Play Integrity: proves to the Unsplash proxy that a download report comes from our genuine app
    implementation("com.google.android.play:integrity:1.6.0")

    // Material You colours from Facet's own wallpaper copy, on every API level (MaterialKolor's build of Google's material-color-utilities)
    implementation("com.materialkolor:material-color-utilities:6.0.0")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.17")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    testImplementation("org.mockito:mockito-core:5.24.0")
    testImplementation("androidx.test:core:1.7.0")
    testImplementation("com.google.dagger:hilt-android-testing:2.60.1")
    kspTest("com.google.dagger:hilt-compiler:2.60.1")

    androidTestImplementation(platform("androidx.compose:compose-bom:2026.09.00"))
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    androidTestImplementation("androidx.test.espresso:espresso-intents:3.7.0")
    androidTestImplementation("androidx.test:rules:1.7.0")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.navigation:navigation-testing:2.10.2")
    androidTestImplementation("org.mockito:mockito-android:5.24.0")
    androidTestImplementation("androidx.room:room-testing:2.8.5")
    androidTestImplementation("com.google.dagger:hilt-android-testing:2.60.1")
    kspAndroidTest("com.google.dagger:hilt-compiler:2.60.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestUtil("androidx.test:orchestrator:1.6.1")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

detekt {
    // Our own :detekt-rules "facet" rule set and compose-rules' "Compose" rule set are always
    // explicitly opted in per-rule (see detekt.yml), regardless of these two flags. Detekt's own
    // standard rule sets (style/complexity/naming/potential-bugs/exceptions/...) are a different
    // story: both `disableDefaultRuleSets = false` AND `buildUponDefaultConfig = true` are
    // required together for ANY of their rules to run at all — confirmed empirically, either flag
    // alone produces zero findings even with the rule-set jars on the `detektPlugins` classpath.
    // `buildUponDefaultConfig` means an unlisted standard rule keeps whatever active/inactive
    // state detekt's own bundled default.yml gives it — which is why detekt.yml explicitly turns
    // off the noisy ones (MaxLineLength, MagicNumber) that are default-active there but don't fit
    // this codebase's style, rather than leaving them to flood the build unannounced.
    disableDefaultRuleSets = false
    buildUponDefaultConfig = true
    baseline = file("detekt-baseline.xml")
    source.setFrom(files("src/main/kotlin"))
    config.setFrom(files("detekt.yml"))
}

// detekt's bundled Kotlin-compiler-adjacent code predates this machine's JDK default and doesn't
// recognize its version string as a --jvm-target value — pin explicitly to match the rest of the
// project.
tasks.withType<dev.detekt.gradle.Detekt>().configureEach {
    jvmTarget = "17"
}
tasks.withType<dev.detekt.gradle.DetektCreateBaselineTask>().configureEach {
    jvmTarget = "17"
}

// Weather is the only network use and it needs INTERNET. The source manifest declares it on purpose, so check that
// the merged manifest of both variants still has it (a stray tools:node="remove" would break weather silently).
val verifyInternetPermission = tasks.register("verifyInternetPermission") {
    group = "verification"
    description = "Fails if the merged debug or release manifest does not declare android.permission.INTERNET."
    val merged = listOf("debug", "release").map { variant ->
        layout.buildDirectory.file("intermediates/merged_manifests/$variant/process${variant.replaceFirstChar(Char::uppercase)}Manifest/AndroidManifest.xml")
    }
    inputs.files(merged)
    doLast {
        merged.forEach { file ->
            val manifest = file.get().asFile
            check(manifest.exists()) { "Missing merged manifest: $manifest" }
            check(manifest.readText().contains("android.permission.INTERNET")) {
                "android.permission.INTERNET is missing from $manifest, so weather cannot reach MET. Check the manifest for a tools:node=\"remove\" on it."
            }
        }
    }
}
tasks.named("check") { dependsOn(verifyInternetPermission) }
afterEvaluate {
    verifyInternetPermission.configure { dependsOn("processDebugManifest", "processReleaseManifest") }
    listOf("assembleRelease", "bundleRelease").forEach { name -> tasks.findByName(name)?.dependsOn(verifyInternetPermission) }
}
