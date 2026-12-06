import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
/** A local.properties value, or on CI (no local.properties) the matching environment variable. */
fun prop(key: String, env: String): String? =
    localProps.getProperty(key)?.trim()?.takeIf { it.isNotEmpty() }
        ?: System.getenv(env)?.trim()?.takeIf { it.isNotEmpty() }

val malClientId: String = prop("mal.clientId", "MAL_CLIENT_ID") ?: ""
// AniList app registration (redirect kanbu://anilist); a public ID, not a secret.
val aniListClientId: String = prop("anilist.clientId", "ANILIST_CLIENT_ID") ?: ""
val syncBaseUrl: String = localProps.getProperty("sync.baseUrl", "https://kanbu-sync.kanbusync.workers.dev").trim()
// search.token is a secret: local.properties only, never git (or enter it in the app).
val searchBaseUrl: String = localProps.getProperty("search.baseUrl", "https://anime-search.kanbusync.workers.dev").trim()
val searchToken: String = localProps.getProperty("search.token", "").trim()
val openSubtitlesKey: String = localProps.getProperty("opensubtitles.apiKey", "").trim()

android {
    namespace = "com.ricky.kanbu"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ricky.kanbu"
        minSdk = 26
        targetSdk = 35
        versionCode = 11
        versionName = "0.7.0"
        buildConfigField("String", "MAL_CLIENT_ID", "\"$malClientId\"")
        buildConfigField("String", "ANILIST_CLIENT_ID", "\"$aniListClientId\"")
        buildConfigField("String", "SYNC_BASE_URL", "\"$syncBaseUrl\"")
        buildConfigField("String", "SEARCH_BASE_URL", "\"$searchBaseUrl\"")
        buildConfigField("String", "SEARCH_TOKEN", "\"$searchToken\"")
        buildConfigField("String", "OPENSUBTITLES_API_KEY", "\"$openSubtitlesKey\"")
    }

    // Release key path and passwords come from local.properties at home, or from
    // environment variables (GitHub Actions secrets) on CI. Never from git.
    val releaseStore = prop("release.storeFile", "KANBU_KEYSTORE_FILE")
    signingConfigs {
        if (releaseStore != null) {
            create("release") {
                storeFile = file(releaseStore)
                storePassword = prop("release.storePassword", "KANBU_STORE_PASSWORD")
                keyAlias = prop("release.keyAlias", "KANBU_KEY_ALIAS")
                keyPassword = prop("release.keyPassword", "KANBU_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // Published APKs carry no search token; users sign in to MAL instead.
            buildConfigField("String", "SEARCH_TOKEN", "\"\"")
            buildConfigField("String", "OPENSUBTITLES_API_KEY", "\"\"")
            isMinifyEnabled = false
            if (releaseStore != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.all { test ->
            test.systemProperty("kanbu.liveTests", providers.gradleProperty("kanbu.liveTests").getOrElse("false"))
            // For a local kanbu-sync (wrangler dev with DEV_FAKE_MAL).
            test.systemProperty("kanbu.syncTestUrl", providers.gradleProperty("kanbu.syncTestUrl").getOrElse(""))
            test.testLogging { showStandardStreams = true }
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.work:work-runtime-ktx:2.10.5")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.5.1")
    implementation("androidx.media3:media3-cast:1.5.1")
    implementation("com.google.android.gms:play-services-cast-framework:21.5.0")
    implementation("androidx.mediarouter:mediarouter:1.7.0")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")

    testImplementation("junit:junit:4.13.2")
}
