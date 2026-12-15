plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.mitz.neuramp"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.mitz.neuramp"
        minSdk = 29
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    // Chave fixa: cada build novo instala por cima do anterior, sem desinstalar.
    signingConfigs {
        create("neu") {
            storeFile = file("neuramp.keystore")
            storePassword = "neuramp7k"
            keyAlias = "neuramp"
            keyPassword = "neuramp7k"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("neu")
        }
        debug { signingConfig = signingConfigs.getByName("neu") }
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
