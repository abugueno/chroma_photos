plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.chroma.smoke"
    compileSdk = 37
    defaultConfig {
        applicationId = "dev.chroma.smoke"
        minSdk = 26
        targetSdk = 37
        versionCode = 2
        versionName = "0.2"
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("com.caverock:androidsvg-aar:1.4")
    implementation("com.google.mlkit:face-detection:16.1.7")
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.compose.material3:material3")
}
