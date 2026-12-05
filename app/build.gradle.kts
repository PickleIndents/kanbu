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
val malClientId: String = localProps.getProperty("mal.clientId", "").trim()
// Notes and favourites sync server (kanbu-sync Worker). Override with sync.baseUrl in local.properties.
val syncBaseUrl: String = localProps.getProperty("sync.baseUrl", "https://kanbu-sync.kanbusync.workers.dev").trim()
// Episode search (anime-search Worker). The token is a secret: set search.token in local.properties
// (never in git), or leave it out and enter it in the app under Settings → Debrid services.
val searchBaseUrl: String = localProps.getProperty("search.baseUrl", "https://anime-search.kanbusync.workers.dev").trim()
val searchToken: String = localProps.getProperty("search.token", "").trim()

android {
    namespace = "com.ricky.kanbu"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ricky.kanbu"
        minSdk = 26
        targetSdk = 35
        versionCode = 7
        versionName = "0.6.1"
        buildConfigField("String", "MAL_CLIENT_ID", "\"$malClientId\"")
        buildConfigField("String", "SYNC_BASE_URL", "\"$syncBaseUrl\"")
        buildConfigField("String", "SEARCH_BASE_URL", "\"$searchBaseUrl\"")
        buildConfigField("String", "SEARCH_TOKEN", "\"$searchToken\"")
    }

    // Release builds are signed with your own key (paths and passwords in local.properties, never in git),
    // so every new APK installs over the last one and keeps your sign-ins and data.
    val releaseStore = localProps.getProperty("release.storeFile")?.trim()?.takeIf { it.isNotEmpty() }
    signingConfigs {
        if (releaseStore != null) {
            create("release") {
                storeFile = file(releaseStore)
                storePassword = localProps.getProperty("release.storePassword")
                keyAlias = localProps.getProperty("release.keyAlias")
                keyPassword = localProps.getProperty("release.keyPassword")
            }
        }
    }

    buildTypes {
        release {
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
            // Live API tests run only with: gradlew testDebugUnitTest -Pkanbu.liveTests=true
            test.systemProperty("kanbu.liveTests", providers.gradleProperty("kanbu.liveTests").getOrElse("false"))
            // Sync client tests against a local kanbu-sync (wrangler dev with DEV_FAKE_MAL): -Pkanbu.syncTestUrl=http://127.0.0.1:8799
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
    implementation("androidx.browser:browser:1.8.0")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")

    testImplementation("junit:junit:4.13.2")
}
