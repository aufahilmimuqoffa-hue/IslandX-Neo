plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
val keystorePath: String? = System.getenv("NOTCHLY_KEYSTORE")

android {
    namespace = "com.notchly.dynamicisland.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.notchly.dynamicisland"
        minSdk = 26
        targetSdk = 35
        versionCode = 160
        versionName = "1.6.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    signingConfigs {
        if (keystorePath != null) create("owner") {
            storeFile = file(keystorePath)
            storePassword = System.getenv("NOTCHLY_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("NOTCHLY_KEY_ALIAS")
            keyPassword = System.getenv("NOTCHLY_KEY_PASSWORD")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Tanpa keystore pemilik, APK ditandatangani dengan kunci debug agar tetap bisa dipasang.
            signingConfig = signingConfigs.findByName("owner") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
}
dependencies {
    implementation(project(":service"))
    implementation("androidx.activity:activity-compose:1.9.3")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
