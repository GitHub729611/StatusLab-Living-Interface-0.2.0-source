plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.statuslab.living"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.statuslab.living"
        minSdk = 26
        targetSdk = 35
        versionCode = 16
        versionName = "0.9.0-alpha-native-dual-panel"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    compileOnly("de.robv.android.xposed:api:82")
}
