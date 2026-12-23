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
        versionCode = 2
        versionName = "1.1"
    }

    // Mesma chave fixa de todos os apps (a do HexCore): atualiza por cima sem desinstalar.
    signingConfigs {
        create("neu") {
            storeFile = file("hexcore.keystore")
            storePassword = "hexcore7k"
            keyAlias = "hexcore"
            keyPassword = "hexcore7k"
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
