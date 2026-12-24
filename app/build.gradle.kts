import java.util.Properties

plugins {
    id("com.android.application")
    kotlin("android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The release key stays outside the repository. Without it, release builds are unsigned.
val signing = rootProject.file("local.properties").takeIf { it.exists() }?.let { file ->
    Properties().apply { file.inputStream().use { load(it) } }.getProperty("releaseSigning")
}?.let(::File)?.takeIf { it.exists() }?.let { file -> Properties().apply { file.inputStream().use { load(it) } } }

android {
    namespace = "dev.ryoku.hub"
    compileSdk = 36
    defaultConfig {
        applicationId = "dev.rudran.ryokuhub"
        minSdk = 29
        targetSdk = 36
        versionCode = 69
        versionName = "0.34.10"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        buildConfig = true
        compose = true
        aidl = true
    }
    if (signing != null) signingConfigs.create("release") {
        storeFile = File(signing.getProperty("store"))
        storePassword = signing.getProperty("password")
        keyAlias = signing.getProperty("alias")
        keyPassword = signing.getProperty("password")
    }
    // With the release key present, local builds and published ones can update each other.
    buildTypes.getByName("debug") {
        signingConfigs.findByName("release")?.let { signingConfig = it }
    }
    buildTypes.create("preview") {
        signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        isMinifyEnabled = true
        isShrinkResources = true
        matchingFallbacks += listOf("release")
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
    buildTypes.getByName("release") {
        signingConfig = signingConfigs.findByName("release")
        isMinifyEnabled = true
        isShrinkResources = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
}
kotlin { compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }

dependencies {
    implementation(project(":shared"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("androidx.camera:camera-camera2:1.7.0")
    implementation("androidx.camera:camera-lifecycle:1.7.0")
    implementation("androidx.camera:camera-view:1.7.0")
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
}

tasks.withType<Test>().configureEach {
    val bridge = providers.environmentVariable("RYOKU_HUB_BINARY")
    inputs.file(bridge).optional()
    if (bridge.isPresent) outputs.upToDateWhen { false }
}
