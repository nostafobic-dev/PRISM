import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Every CPU type Android 11+ devices use. One APK per ABI plus a universal APK (see `splits` below).
val targetAbis = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")

// FFmpeg comes from youtubedl-android's AAR. prepare_ffmpeg.py keeps the ABIs above and swaps in
// 16 KB-aligned ARM64 libwebp builds (Android 15+ 16 KB page-size devices).
val upstreamFfmpeg: Configuration by configurations.creating { isTransitive = false }
val ffmpegArchive = layout.buildDirectory.file("engine/ffmpeg-universal.aar")
val prepareFfmpeg = tasks.register<Exec>("prepareFfmpeg") {
    val engineDirectory = layout.projectDirectory.dir("engine")
    val upstream: FileCollection = upstreamFfmpeg
    inputs.files(upstream)
    inputs.dir(engineDirectory)
    inputs.property("targetAbis", targetAbis)
    outputs.file(ffmpegArchive)
    executable = "python3"
    argumentProviders.add(CommandLineArgumentProvider {
        listOf(
            engineDirectory.file("prepare_ffmpeg.py").asFile.path,
            upstream.singleFile.path,
            ffmpegArchive.get().asFile.path,
            targetAbis.joinToString(","),
        )
    })
}

android {
    namespace = "dev.nostafobic.prism"
    compileSdk = 36

    defaultConfig {
        // New ID so the rebuild installs next to V1.2.0 (dev.nostafobic.grab). See docs/DECISIONS.md N-1.
        applicationId = "dev.nostafobic.prism"
        // Android 11 and newer; built and tuned for Android 16.
        minSdk = 30
        targetSdk = 36
        versionCode = 208
        versionName = "2.0.0-beta06"
    }

    signingConfigs {
        // Shared, non-secret debug key so every build updates the previous one in place.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // The build to judge speed on a phone (decision N-26). Debuggable apps aren't compiled ahead of time and run
        // Compose with debug overhead, so the debug APK feels slow. This one is release code that isn't debuggable,
        // signed with the same public debug key and package as the debug build, so it installs over it and keeps
        // its data. It isn't a store release: that needs the owner's own key (N-1). R8 stays off until it can be
        // checked on a phone.
        create("optimized") {
            initWith(getByName("release"))
            isDebuggable = false
            signingConfig = signingConfigs.getByName("debug")
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-optimized"
            matchingFallbacks += "release"
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include(*targetAbis.toTypedArray())
            isUniversalApk = true
        }
    }

    lint {
        // Guards the Android 11 minimum: any call newer than minSdk without a version check fails the build.
        checkOnly += setOf("NewApi", "InlinedApi")
        abortOnError = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            // Robolectric installs Conscrypt as a JVM-wide security provider, which breaks the desktop
            // TLS used by the real-HTTPS tests if they share a JVM. One JVM per test class keeps them apart.
            it.forkEvery = 1
            it.systemProperty("sun.net.http.allowRestrictedHeaders", "true")
            it.systemProperty("prism.screenshots", layout.buildDirectory.dir("screenshots").get().asFile.path)
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        dex { useLegacyPackaging = true }
        jniLibs {
            // yt-dlp/FFmpeg run as executables extracted from the APK.
            useLegacyPackaging = true
            keepDebugSymbols += "**/*.zip.so"
        }
        resources.excludes += listOf(
            "META-INF/versions/**", "META-INF/DEPENDENCIES", "META-INF/LICENSE*",
            "META-INF/NOTICE*", "lib/**/darwin/**", "lib/**/linux/**",
        )
    }
}

kotlin {
    jvmToolchain(21)
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.documentfile)
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.media3.ui.compose)
    implementation(libs.androidx.work.runtime)
    implementation(libs.coil.compose)
    implementation(libs.androidx.jankstats)
    implementation(libs.youtubedl.library)
    add(upstreamFfmpeg.name, "${libs.youtubedl.ffmpeg.get()}@aar")
    implementation(files(ffmpegArchive).builtBy(prepareFfmpeg))
    implementation(libs.scrypt)
    implementation(libs.nanohttpd)
    implementation(libs.bouncycastle.pkix)
    implementation(libs.zxing.core)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
}
