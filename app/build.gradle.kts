import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.security.MessageDigest
import java.util.Base64
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

fun localSetting(property: String, environment: String): String? {
    val file = rootProject.file("local.properties")
    val local = if (file.isFile) Properties().apply { file.inputStream().use { load(it) } }.getProperty(property) else null
    return local?.takeIf { it.isNotBlank() } ?: System.getenv(environment)?.takeIf { it.isNotBlank() }
        ?: oldName(property, environment)?.let { (oldProperty, oldEnvironment) -> localSetting(oldProperty, oldEnvironment) }
}

// 2.0.1 part 6 (the rename to QEFTO): settings still under the app's old name (prism.* in local.properties,
// PRISM_* in the environment, where the owner's release key and Telegram app ID are kept) keep working.
fun oldName(property: String, environment: String): Pair<String, String>? =
    if (property.startsWith("qefto.") && environment.startsWith("QEFTO_"))
        ("prism." + property.removePrefix("qefto.")) to ("PRISM_" + environment.removePrefix("QEFTO_"))
    else null

fun environmentSetting(name: String): String? =
    System.getenv(name)?.takeIf { it.isNotBlank() } ?: System.getenv("PRISM_" + name.removePrefix("QEFTO_"))?.takeIf { it.isNotBlank() }

// The owner's release keystore (2.0.0): a path in qefto.releaseStoreFile / QEFTO_RELEASE_STORE_FILE, or the file as
// base64 in QEFTO_RELEASE_KEYSTORE_BASE64 (written under build/, which git ignores). Null when neither is set.
fun releaseKeystore(): File? {
    localSetting("qefto.releaseStoreFile", "QEFTO_RELEASE_STORE_FILE")?.let { path -> return rootProject.file(path).takeIf { it.isFile } }
    val encoded = environmentSetting("QEFTO_RELEASE_KEYSTORE_BASE64")?.filterNot { it.isWhitespace() }?.takeIf { it.isNotEmpty() } ?: return null
    val out = layout.buildDirectory.file("signing/release.jks").get().asFile
    out.parentFile.mkdirs()
    out.writeBytes(Base64.getDecoder().decode(encoded))
    return out
}

// Every CPU type Android 11+ devices use. One APK per ABI plus a universal APK (see `splits` below).
val targetAbis = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")

// FFmpeg and yt-dlp's Python come from youtubedl-android's AARs. prepare_engine.py keeps the ABIs above, swaps in
// 16 KB-aligned ARM64 libwebp builds (Android 15+ 16 KB page-size devices) and, since rc36 (N-310), leaves out the
// files nothing QEFTO runs loads or imports. The library AAR is taken without its POM, so its dependencies are
// declared by hand in `dependencies` below.
val upstreamFfmpeg: Configuration by configurations.creating { isTransitive = false }
val upstreamLibrary: Configuration by configurations.creating { isTransitive = false }
val ffmpegArchive = layout.buildDirectory.file("engine/ffmpeg-universal.aar")
val libraryArchive = layout.buildDirectory.file("engine/youtubedl-library.aar")
val prepareEngine = tasks.register<Exec>("prepareEngine") {
    val engineDirectory = layout.projectDirectory.dir("engine")
    val ffmpeg: FileCollection = upstreamFfmpeg
    val library: FileCollection = upstreamLibrary
    inputs.files(ffmpeg, library)
    inputs.dir(engineDirectory)
    inputs.property("targetAbis", targetAbis)
    outputs.files(ffmpegArchive, libraryArchive)
    executable = "python3"
    argumentProviders.add(CommandLineArgumentProvider {
        listOf(
            engineDirectory.file("prepare_engine.py").asFile.path,
            ffmpeg.singleFile.path,
            library.singleFile.path,
            ffmpegArchive.get().asFile.path,
            libraryArchive.get().asFile.path,
            targetAbis.joinToString(","),
        )
    })
}

android {
    namespace = "dev.nostafobic.qefto"
    compileSdk = 36

    defaultConfig {
        // New ID so the rebuild installs next to V1.2.0 (dev.nostafobic.grab). See docs/DECISIONS.md N-1.
        applicationId = "dev.nostafobic.qefto"
        // Android 11 and newer; built and tuned for Android 16.
        minSdk = 30
        targetSdk = 36
        versionCode = 363
        versionName = "2.1.0-rc12"
        // QEFTO Cloud (N-31): an optional Telegram app ID baked into the build, from local.properties
        // (qefto.telegramApiId / qefto.telegramApiHash) or the environment. Never committed. Without one, the app
        // asks the user for their own from my.telegram.org.
        buildConfigField("int", "TELEGRAM_API_ID", (localSetting("qefto.telegramApiId", "QEFTO_TELEGRAM_API_ID") ?: "0").toIntOrNull()?.toString() ?: "0")
        // The log (QeftoLog): in every build. rc26 (owner: "keep the logging system in stable version"); it was in test
        // builds (debug, optimized) only. Still on the phone only, until the user shares it.
        buildConfigField("boolean", "BETA_LOG", "true")
        buildConfigField("String", "TELEGRAM_API_HASH", "\"" + (localSetting("qefto.telegramApiHash", "QEFTO_TELEGRAM_API_HASH") ?: "").filter { it.isLetterOrDigit() } + "\"")
    }

    signingConfigs {
        // Shared, non-secret debug key so every build updates the previous one in place.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        // 2.0.0 (owner, 2026-12-15): the stable release is signed with the owner's own key, which never goes in git.
        // It comes from local.properties (qefto.release*) or the environment (QEFTO_RELEASE_*); the keystore itself
        // as a file path, or base64 text for a cloud environment. Without all four, the release APK is left unsigned.
        val releaseStore = releaseKeystore()
        val releaseStorePassword = localSetting("qefto.releaseStorePassword", "QEFTO_RELEASE_STORE_PASSWORD")
        val releaseKeyAlias = localSetting("qefto.releaseKeyAlias", "QEFTO_RELEASE_KEY_ALIAS")
        val releaseKeyPassword = localSetting("qefto.releaseKeyPassword", "QEFTO_RELEASE_KEY_PASSWORD") ?: releaseStorePassword
        if (releaseStore != null && releaseStorePassword != null && releaseKeyAlias != null && releaseKeyPassword != null) {
            create("release") {
                storeFile = releaseStore
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            // 2.0.0-rc1 (N-241, owner's item 13: "sudden fps drops … maybe we didn't shrink the code (R8)"): R8 removes
            // the code nothing reaches and optimizes the rest; unused resources go too. Names are kept (see the rules).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
        // The build to judge speed on a phone (decision N-26). Debuggable apps aren't compiled ahead of time and run
        // Compose with debug overhead, so the debug APK feels slow. This one is release code that isn't debuggable,
        // signed with the same public debug key and package as the debug build, so it installs over it and keeps
        // its data. It isn't a store release: that needs the owner's own key (N-1). Since 2.0.0-rc1 it is shrunk by
        // R8 like the release (N-241); the owner checks it on the phone before the stable release.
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
            // 2.0.1 part 5b (owner: "the full suite takes a lot of time"): those JVMs run side by side, half the
            // processors' worth (2 in the cloud). The tests' servers take free ports, so they don't meet.
            it.maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(1)
            it.systemProperty("sun.net.http.allowRestrictedHeaders", "true")
            it.systemProperty("qefto.screenshots", layout.buildDirectory.dir("screenshots").get().asFile.path)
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
            // Stable prep: data files QEFTO never reads. Bouncy Castle is used only for the hub's certificates and
            // Argon2, never its post-quantum Picnic signatures or the certificate-path reviewer's messages; protobuf's
            // .proto sources aren't needed at run time (its classes are compiled in).
            "org/bouncycastle/pqc/**", "org/bouncycastle/**/CertPathReviewerMessages*.properties", "google/protobuf/*.proto",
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
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.androidx.work.runtime)
    implementation(libs.coil.compose)
    implementation(libs.androidx.jankstats)
    // rc36 (N-310): youtubedl-android's library with a slimmer Python (prepareEngine above), and the dependencies its
    // POM declares (versions as published; newer ones win where other libraries ask for them).
    add(upstreamLibrary.name, "${libs.youtubedl.library.get()}@aar")
    implementation(files(libraryArchive).builtBy(prepareEngine))
    implementation(libs.youtubedl.common)
    implementation(libs.jackson.databind)
    implementation(libs.jackson.annotations)
    implementation(libs.commons.io)
    implementation(libs.androidx.appcompat)
    // core-ktx, the library's last one, is already declared above.
    // beta37: NewPipe Extractor reads YouTube links in-process (no Python start); yt-dlp stays for everything else
    // and as the fallback. GPL-3.0, like QEFTO. Its JitPack jars' checksums are pinned below.
    implementation(libs.newpipe.extractor)
    add(upstreamFfmpeg.name, "${libs.youtubedl.ffmpeg.get()}@aar")
    implementation(files(ffmpegArchive).builtBy(prepareEngine))
    implementation(libs.nanohttpd)
    // beta77 (N-170): photo albums sorted on the phone (TensorFlow Lite, renamed LiteRT; Apache-2.0). Pinned below.
    implementation(libs.litert)
    implementation(libs.bouncycastle.pkix)
    implementation(libs.zxing.core)
    // beta68: the live QR scanner (owner). CameraX handles the phone makers' camera quirks; Apache-2.0 like the rest of AndroidX.
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.camerax.view)
    // TDLib (Telegram's client library) for QEFTO Cloud. The AAR's checksum is pinned below.
    implementation(libs.tdlib)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
}

// QEFTO Cloud signs in to people's Telegram accounts through TDLib, a prebuilt native library from JitPack
// (com.github.tdlibx:td). Pin its exact bytes so a changed upload can never slip into a build (decision N-31).
val tdlibSha256 = "0ad84491ddc56aa8d7055371fdbae992e83a552a58738e26ab8d779a3676090a"
val tdlibArchive: Configuration by configurations.creating { isTransitive = false }
dependencies { add(tdlibArchive.name, "${libs.tdlib.get()}@aar") }
val verifyTdlib = tasks.register("verifyTdlib") {
    val archive: FileCollection = tdlibArchive
    inputs.files(archive)
    doLast {
        val digest = MessageDigest.getInstance("SHA-256").digest(archive.singleFile.readBytes()).joinToString("") { "%02x".format(it) }
        if (digest != tdlibSha256) throw GradleException("TDLib AAR checksum mismatch: $digest")
    }
}
tasks.named("preBuild") { dependsOn(verifyTdlib) }

// beta37: NewPipe Extractor and its JSON parser are built by JitPack from source; pin their exact bytes the same way.
val newpipeSha256 = mapOf(
    "NewPipeExtractor-v0.27.1.jar" to "154fd5efc333d8fdc9cc60abac12d42cd6bf49c8df2f93c5a850fd60c8d7534a",
    "nanojson-e9d656ddb49a412a5a0a5d5ef20ca7ef09549996.jar" to "d495881a322b3c72e5d43284afd7d7021520028ca8b7c6ba861e3fd8d90614d5",
)
val newpipeJars: Configuration by configurations.creating { isTransitive = true }
dependencies { add(newpipeJars.name, libs.newpipe.extractor.get().toString()) }
val verifyNewPipe = tasks.register("verifyNewPipe") {
    val jars: FileCollection = newpipeJars.filter { it.name in newpipeSha256.keys }
    inputs.files(jars)
    doLast {
        val found = jars.files.associateBy { it.name }
        newpipeSha256.forEach { (name, expected) ->
            val file = found[name] ?: throw GradleException("$name wasn't resolved")
            val digest = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
            if (digest != expected) throw GradleException("$name checksum mismatch: $digest")
        }
    }
}
tasks.named("preBuild") { dependsOn(verifyNewPipe) }

// beta77 (N-170): LiteRT runs the photo albums' image model on the phone; pin its exact bytes like the others.
val litertSha256 = mapOf(
    "litert-1.4.2.aar" to "9b02cdf9db0a698b341b59e75c54ab8221d6304577cc43830d01024caf1fca74",
    "litert-api-1.4.2.aar" to "66c2ba8086bd5cbf89bec2bd81c3de6c1a852312829cd55bc30c9dd26ffa357c",
)
val litertArchives: Configuration by configurations.creating { isTransitive = false }
dependencies {
    add(litertArchives.name, "${libs.litert.get()}@aar")
    add(litertArchives.name, "com.google.ai.edge.litert:litert-api:${libs.versions.litert.get()}@aar")
}
val verifyLitert = tasks.register("verifyLitert") {
    val archives: FileCollection = litertArchives
    inputs.files(archives)
    doLast {
        val found = archives.files.associateBy { it.name }
        litertSha256.forEach { (name, expected) ->
            val file = found[name] ?: throw GradleException("$name wasn't resolved")
            val digest = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
            if (digest != expected) throw GradleException("$name checksum mismatch: $digest")
        }
    }
}
tasks.named("preBuild") { dependsOn(verifyLitert) }

// rc39 (N-313): youtubedl-android unpacks Python and FFmpeg with Apache Commons Compress, which makes each zip extra
// field class by reflection. R8 had left them without their no-argument constructors, so Analyze closed QEFTO whenever
// an archive had to be unpacked (rc36–38). After R8, each one must still have it (proguard-rules.pro keeps them).
val engineExtraFields = listOf("AsiExtraField", "X5455_ExtendedTimestamp", "X7875_NewUnix", "JarMarker",
    "UnicodePathExtraField", "UnicodeCommentExtraField", "Zip64ExtendedInformationExtraField", "X000A_NTFS",
    "X0014_X509Certificates", "X0015_CertificateIdForFile", "X0016_CertificateIdForCentralDirectory",
    "X0017_StrongEncryptionHeader", "X0019_EncryptionRecipientCertificateList")
fun checkEngineKeeps(mapping: File) {
    val lines = mapping.readLines()
    val missing = engineExtraFields.filter { name ->
        val start = lines.indexOfFirst { it.startsWith("org.apache.commons.compress.archivers.zip.$name -> ") }
        if (start < 0) return@filter true
        val members = lines.drop(start + 1).takeWhile { it.startsWith(" ") || it.startsWith("#") }
        members.none { Regex("""\bvoid <init>\(\)""").containsMatchIn(it) }
    }
    if (missing.isNotEmpty()) throw GradleException("R8 left these zip extra fields without their constructor (the engine's unpacking would fail): $missing")
}
listOf("Optimized", "Release").forEach { variant ->
    val mapping = layout.buildDirectory.file("outputs/mapping/${variant.lowercase()}/mapping.txt")
    tasks.matching { it.name == "minify${variant}WithR8" }.configureEach { doLast { checkEngineKeeps(mapping.get().asFile) } }
}

// 2.0.0: say plainly when a release build lacks the owner's key or the built-in Telegram app ID (both come from
// outside git; see GUIDE.md › Build it yourself).
if (gradle.startParameter.taskNames.any { "Release" in it || it.endsWith("assemble") || it.endsWith("build") }) {
    if (android.signingConfigs.findByName("release") == null)
        logger.warn("QEFTO: no release key (QEFTO_RELEASE_*), so the release APKs are unsigned.")
    if ((localSetting("qefto.telegramApiId", "QEFTO_TELEGRAM_API_ID") ?: "0").toIntOrNull() in setOf(null, 0))
        logger.warn("QEFTO: no Telegram app ID (QEFTO_TELEGRAM_API_ID/HASH), so Cloud will ask users for their own.")
}
