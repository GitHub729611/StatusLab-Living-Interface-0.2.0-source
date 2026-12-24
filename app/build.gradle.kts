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
        versionCode = 11
        versionName = "0.5.1-alpha"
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
