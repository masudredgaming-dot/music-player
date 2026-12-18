plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.masud.musicplayer"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.masud.musicplayer"
        minSdk = 24
        targetSdk = 34
        versionCode = 21
        versionName = "2.5.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

// Framework-only build: no AndroidX, Material, Glide or Media3 dependencies.
// Those libraries bring resources that the Termux aapt2 override cannot link.
dependencies {
}
