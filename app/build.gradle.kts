// Imported by name: inside a build script, "java" is the Java extension,
// so java.net and java.security can't be spelled out in full.
import java.net.URI
import java.security.MessageDigest
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// The on-device engine's library (1.4): see the dependencies and fetchSherpa below.
val sherpaVersion = "2.0.3"
val sherpaSha256 = "4c766e2e74c9d33d595338c21fe3b305c73ba45d47e96a235675c33142a2ec50"
val sherpaAar: File = layout.projectDirectory.file("libs/sherpa-onnx-$sherpaVersion.aar").asFile

/*
 * The TV's Google sign-in (data/TvSignIn.kt) needs an OAuth client of the
 * type "TVs and Limited Input devices" (docs/GOOGLE-SETUP.md). The build takes
 * its ID and secret from the file Google gives you for it (Download JSON,
 * client_secret_….json), left in this folder or the one it's in; or from
 * local.properties:
 *
 *     glassbook.tvClientId=….apps.googleusercontent.com
 *     glassbook.tvClientSecret=…
 *
 * Neither leaves this machine: both are in .gitignore. Without them the TV
 * simply doesn't offer sign-in.
 */
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

val tvClient: Pair<String, String> = run {
    // Trimmed of spaces and quotes: a value pasted in quotes would reach
    // Google with them, and Google says the client doesn't exist.
    fun own(name: String) = localProperties.getProperty(name).orEmpty().trim().trim('"', '\'').trim()
    val typed = own("glassbook.tvClientId") to own("glassbook.tvClientSecret")
    if (typed.first.isNotEmpty() && typed.second.isNotEmpty()) return@run typed
    listOfNotNull(rootDir, rootDir.parentFile)
        .flatMap { folder -> folder.listFiles { f -> f.name.startsWith("client_secret") && f.name.endsWith(".json") }.orEmpty().toList() }
        .sortedByDescending { it.lastModified() }
        .firstNotNullOfOrNull { file ->
            val text = runCatching { file.readText() }.getOrDefault("")
            fun value(name: String) = Regex("\"" + name + "\"\\s*:\\s*\"([^\"]+)\"").find(text)?.groupValues?.get(1).orEmpty()
            // The folder this one is in can hold another app's.
            val mine = value("project_id").contains("glassbook", ignoreCase = true)
            (value("client_id") to value("client_secret")).takeIf { mine && it.first.isNotEmpty() && it.second.isNotEmpty() }
        } ?: ("" to "")
}

// Said at build time, so a build without the TV client isn't mistaken for a
// sign-in that doesn't work: without it the TV has no Sign in with Google.
if (tvClient.first.isEmpty()) {
    logger.warn(
        "GlassBook: no client for the TV's Google sign-in (client_secret_….json, or glassbook.tvClientId and " +
            "glassbook.tvClientSecret in local.properties). This build's TV won't offer Sign in with Google."
    )
}

android {
    namespace = "com.glassbook.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.glassbook.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 18
        versionName = "1.5"
        manifestPlaceholders["tvClientId"] = tvClient.first
        manifestPlaceholders["tvClientSecret"] = tvClient.second
        // The on-device engine's native code (1.4): 64-bit and 32-bit ARM,
        // which is every phone. Emulators on Intel Macs are left out.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    buildTypes {
        release {
            // R8: strips unused code and optimizes what's left (inlining,
            // removing Compose's debug paths). The biggest single speed-up on
            // a mid-range phone. Names are kept readable; see proguard-rules.pro.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }

        // Debug-signed so it installs over a debug build, but not debuggable,
        // so Compose runs without the debug tooling that makes a debug build a
        // useless thing to judge smoothness on.
        create("fast") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            isDebuggable = false
            matchingFallbacks += listOf("release")
        }
    }


    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        // Much of media3-exoplayer is still marked @UnstableApi (the audio
        // processors, ForwardingPlayer's overrides, onSetMediaItems). Opting in
        // once here keeps the annotation out of every file that touches it.
        freeCompilerArgs += "-opt-in=androidx.media3.common.util.UnstableApi"
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        // The engine's native libraries compressed in the APK (1.4): about
        // half the download, unpacked once when the app installs. Its C and
        // C++ libraries are for other languages; the app loads only the JNI
        // one and ONNX Runtime, about 10 MB per ABI once compressed.
        jniLibs.useLegacyPackaging = true
        jniLibs.excludes += listOf("**/libsherpa-onnx-c-api.so", "**/libsherpa-onnx-cxx-api.so")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    debugImplementation(libs.androidx.ui.tooling)

    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.media3.datasource)
    implementation(libs.androidx.media3.database)

    // Google sign-in and Drive (1.3).
    implementation(libs.play.services.auth)
    implementation(libs.androidx.work.runtime)

    implementation(libs.androidx.palette)

    implementation(libs.haze)
    implementation(libs.haze.materials)

    // Installs the Compose libraries' own baseline profiles, so their hot
    // paths are compiled ahead of time instead of warming up in the JIT.
    implementation(libs.androidx.profileinstaller)

    // sherpa-onnx (Apache 2.0), speech recognition on the phone (1.4). Its
    // Android library isn't on Maven, so it comes from its GitHub release,
    // fetched once into app/libs and checked (fetchSherpa, below).
    implementation(files(sherpaAar))
}

val fetchSherpa by tasks.registering {
    val aar = sherpaAar
    outputs.file(aar)
    onlyIf { !aar.exists() }
    doLast {
        aar.parentFile.mkdirs()
        val part = File(aar.path + ".part")
        URI("https://github.com/k2-fsa/sherpa-onnx/releases/download/v$sherpaVersion/sherpa-onnx-$sherpaVersion.aar")
            .toURL().openStream().use { input -> part.outputStream().use { input.copyTo(it) } }
        val digest = MessageDigest.getInstance("SHA-256")
        part.inputStream().use { s ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val n = s.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        val hex = digest.digest().joinToString("") { "%02x".format(it) }
        check(hex == sherpaSha256) { "sherpa-onnx $sherpaVersion didn't match its checksum" }
        check(part.renameTo(aar)) { "Couldn't move sherpa-onnx into app/libs" }
    }
}

tasks.named("preBuild") { dependsOn(fetchSherpa) }
