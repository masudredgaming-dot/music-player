import java.util.Base64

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
        versionCode = 23
        versionName = "3.0.0"
    }

    // v2.6: one fixed signing key for every build (Termux build.sh AND CI). The key is the
    // same Android debug key that signed all earlier releases (v2.0.0 - v2.5.0), stored as
    // base64 in keystore/debug.keystore.b64. It is a public debug key for this personal
    // app only; it is not a private release key. A different key would make Android say
    // "App not installed" when an update is installed over the old app.
    val fixedKeystoreFile = rootProject.file("keystore/debug.keystore.b64")
    signingConfigs {
        create("fixedDebug") {
            if (fixedKeystoreFile.exists()) {
                val out = rootProject.file("build/signing/debug.keystore")
                out.parentFile.mkdirs()
                out.writeBytes(Base64.getDecoder().decode(fixedKeystoreFile.readText().trim()))
                storeFile = out
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        getByName("debug") {
            if (fixedKeystoreFile.exists()) {
                signingConfig = signingConfigs.getByName("fixedDebug")
            }
        }
        getByName("release") {
            if (fixedKeystoreFile.exists()) {
                signingConfig = signingConfigs.getByName("fixedDebug")
            }
        }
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
