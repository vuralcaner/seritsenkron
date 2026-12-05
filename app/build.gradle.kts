plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.canervural.seritsenkron"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.canervural.seritsenkron"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.1"
    }

    // Sabit imza: her derleme (GitHub dahil) ayni anahtarla imzalanir, boylece
    // "adb install -r" ile guncelleme calisir. Acik kaynak bir hobi uygulamasi icindir.
    signingConfigs {
        create("fixed") {
            storeFile = file("serit-senkron.keystore")
            storePassword = "seritsenkron"
            keyAlias = "seritsenkron"
            keyPassword = "seritsenkron"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("fixed")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("fixed")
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
