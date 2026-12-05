plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val releaseStorePath = System.getenv("AFK_KEYSTORE_PATH")
val releaseStorePassword = System.getenv("AFK_KEYSTORE_PASSWORD")
val releaseKeyAlias = System.getenv("AFK_KEY_ALIAS")
val releaseKeyPassword = System.getenv("AFK_KEY_PASSWORD")

android {
    namespace = "com.afksystem.agent"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.afksystem.agent"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "0.3.0"
    }

    signingConfigs {
        create("release") {
            if (!releaseStorePath.isNullOrBlank()) {
                storeFile = file(releaseStorePath)
            }
            storePassword = releaseStorePassword
            keyAlias = releaseKeyAlias
            keyPassword = releaseKeyPassword
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    dependencies {
        implementation("com.squareup.okhttp3:okhttp:4.12.0")
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}
