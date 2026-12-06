plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.mussica.app"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.mussica.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }
    signingConfigs {
        create("mussica") {
            storeFile = rootProject.file("mussica.keystore")
            storePassword = "mussica123"
            keyAlias = "mussica"
            keyPassword = "mussica123"
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("mussica")
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    lint { checkReleaseBuilds = false; abortOnError = false }
}

dependencies {
    implementation("androidx.webkit:webkit:1.11.0")
}
