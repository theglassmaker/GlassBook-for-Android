plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.glassbook.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.glassbook.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 16
        versionName = "1.3"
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
}
