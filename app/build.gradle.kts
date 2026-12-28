import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Properties
import java.util.TimeZone

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

// Version follows the build date: versionCode YYYYMMDD, versionName vYYYY.MM.DD.
// The build host is often a Linux container whose clock stays on UTC, which is
// a day behind the phone for a few hours after local midnight. Resolve the
// device's own zone so the version always matches the calendar date the build
// was made on: -Pmoviyan.timezone, then $TZ, then the Android property, then
// the host default.
fun buildTimeZone(): TimeZone {
    val configured = providers.gradleProperty("moviyan.timezone").orNull
        ?.takeIf { it.isNotBlank() }
        ?: System.getenv("TZ")?.takeIf { it.isNotBlank() }
    if (configured != null) return TimeZone.getTimeZone(configured)

    val device = runCatching {
        ProcessBuilder("getprop", "persist.sys.timezone")
            .redirectErrorStream(true)
            .start()
            .inputStream.bufferedReader()
            .use { it.readText().trim() }
    }.getOrNull()
    if (!device.isNullOrBlank() && device.contains("/")) return TimeZone.getTimeZone(device)

    return TimeZone.getDefault()
}

val buildZone: TimeZone = buildTimeZone()
val buildStamp: String = SimpleDateFormat("yyyyMMdd", Locale.US)
    .apply { timeZone = buildZone }
    .format(Date())
val buildVersionName: String =
    "v${buildStamp.substring(0, 4)}.${buildStamp.substring(4, 6)}.${buildStamp.substring(6, 8)}"

logger.lifecycle("Moviyan build $buildStamp ($buildVersionName) in ${buildZone.id}")

android {
    namespace = "com.aliedu.app.moviyan"
    compileSdk = 36
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.aliedu.app.moviyan"
        minSdk = 24
        targetSdk = 36
        versionCode = buildStamp.toInt()
        versionName = buildVersionName
        vectorDrawables {
            useSupportLibrary = true
        }

        buildConfigField("String", "BUILD_STAMP", "\"$buildStamp\"")
        buildConfigField("String", "GITHUB_URL", "\"https://github.com/MurShidM01/Moviyan\"")
        buildConfigField("String", "GITHUB_RELEASES", "\"https://github.com/MurShidM01/Moviyan/releases\"")
        buildConfigField("String", "GITHUB_ISSUES", "\"https://github.com/MurShidM01/Moviyan/issues\"")
        buildConfigField("String", "GITHUB_LICENSE", "\"https://github.com/MurShidM01/Moviyan/blob/main/LICENSE\"")
        buildConfigField("String", "RELEASES_API", "\"https://api.github.com/repos/MurShidM01/Moviyan/releases/latest\"")
    }

    // Release builds are signed with a dedicated private keystore. The file and
    // passwords live outside the repository (signing.properties, local Gradle
    // properties, or env), never in source control.
    val signingProps = Properties().apply {
        val propsFile = rootProject.file("signing.properties")
        if (propsFile.isFile) propsFile.inputStream().use { load(it) }
    }
    val releaseStorePath = providers.gradleProperty("moviyan.release.storeFile").orNull
        ?: System.getenv("MOVIYAN_STORE_FILE")
        ?: signingProps.getProperty("storeFile")?.takeIf { it.isNotBlank() }
        ?: "${System.getProperty("user.home")}/.android/moviyan-release.keystore"
    val releaseKeystore = rootProject.file(releaseStorePath)
    val releaseStorePassword = providers.gradleProperty("moviyan.release.storePassword").orNull
        ?: System.getenv("MOVIYAN_STORE_PASSWORD")
        ?: signingProps.getProperty("storePassword")?.takeIf { it.isNotBlank() }
    val releaseKeyAlias = providers.gradleProperty("moviyan.release.keyAlias").orNull
        ?: System.getenv("MOVIYAN_KEY_ALIAS")
        ?: signingProps.getProperty("keyAlias")?.takeIf { it.isNotBlank() }
        ?: "moviyan"
    val releaseKeyPassword = providers.gradleProperty("moviyan.release.keyPassword").orNull
        ?: System.getenv("MOVIYAN_KEY_PASSWORD")
        ?: signingProps.getProperty("keyPassword")?.takeIf { it.isNotBlank() }
        ?: releaseStorePassword
    signingConfigs {
        if (releaseKeystore.exists() && !releaseStorePassword.isNullOrBlank()) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    val releaseSigning = signingConfigs.findByName("release")
    if (releaseSigning == null) {
        logger.warn(
            "Moviyan: release signing is not configured — assembleRelease will produce an UNSIGNED APK. " +
                "Provide signing.properties, MOVIYAN_* environment variables, or -Pmoviyan.release.* properties."
        )
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = releaseSigning
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    // Cronet ships one .so per ABI. Splitting keeps the phone download around
    // 9 MB instead of 17 MB; the universal APK stays as a fallback.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    kotlinOptions {
        jvmTarget = "21"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/io.netty.versions.properties"
            excludes += "/META-INF/*.kotlin_module"
            excludes += "/META-INF/DEPENDENCIES"
            excludes += "/META-INF/LICENSE*"
            excludes += "/META-INF/NOTICE*"
            excludes += "/META-INF/versions/9/OSGI-INF/MANIFEST.MF"
            excludes += "DebugProbesKt.bin"
            excludes += "kotlin-tooling-metadata.json"
        }
        // Compressed native libraries keep the download small; the installer
        // extracts them once.
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

dependencyLocking {
    lockAllConfigurations()
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("com.google.android.material:material:1.12.0")

    implementation(platform("androidx.compose:compose-bom:2025.01.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.navigation:navigation-compose:2.10.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jsoup:jsoup:1.18.3")

    implementation("io.coil-kt.coil3:coil-compose:3.0.4")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.0.4")

    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.5.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
    implementation("androidx.media3:media3-datasource-okhttp:1.5.1")
    implementation("androidx.media3:media3-common:1.5.1")
    implementation("androidx.media3:media3-datasource-cronet:1.5.1")

    implementation("org.chromium.net:cronet-embedded:143.7445.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    testImplementation("junit:junit:4.13.2")
}
