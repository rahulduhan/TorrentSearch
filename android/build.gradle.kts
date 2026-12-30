plugins {
    id("com.android.application") version "9.4.1"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.10"
}

android {
    namespace = "io.github.rahulduhan.torrentsearch"
    compileSdk = 37
    defaultConfig {
        applicationId = namespace
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"
    }
    buildFeatures { compose = true }
    sourceSets["main"].kotlin.srcDir("../core")
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    val localLibs = providers.gradleProperty("localLibs").orNull
    if (localLibs != null) {
        implementation(files("$localLibs/jsoup.jar", "$localLibs/gson.jar"))
    } else {
        implementation("org.jsoup:jsoup:1.22.1")
        implementation("com.google.code.gson:gson:2.11.0")
    }
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel:2.9.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation(platform("androidx.compose:compose-bom:2026.02.01"))
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
}
