import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
}

// Release signing (2026-11-29): the release key comes from local.properties (git ignores it) or, in CI, from
// environment variables, never from source. Without all four values a release build stays unsigned. See CLAUDE.md.
val releaseSigning: Map<String, String>? = run {
    val local = Properties()
    rootProject.file("local.properties").takeIf { it.isFile }?.reader(Charsets.UTF_8)?.use { local.load(it) }
    val values = listOf("storeFile", "storePassword", "keyAlias", "keyPassword").associateWith { key ->
        local.getProperty("adventio.release.$key")
            ?: System.getenv("ADVENTIO_RELEASE_" + key.replace(Regex("([A-Z])"), "_\$1").uppercase())
    }
    if (values.values.all { !it.isNullOrBlank() }) values.mapValues { it.value!! } else null
}

android {
    namespace = "com.uaybalam.adventio"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.uaybalam.adventio"
        minSdk = 35
        targetSdk = 35
        // CI builds pass -Padventio.versionName (the tag's version, or branch-sha), so the headset's app info shows which
        // build is installed. versionCode stays 1, so any build installs over any other.
        versionCode = 1
        versionName = providers.gradleProperty("adventio.versionName").getOrElse("1.0")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters.add("arm64-v8a") }
    }

    signingConfigs {
        releaseSigning?.let { s ->
            create("release") {
                storeFile = file(s.getValue("storeFile"))
                storePassword = s.getValue("storePassword")
                keyAlias = s.getValue("keyAlias")
                keyPassword = s.getValue("keyPassword")
                // v1 (JAR) as well as v2: minSdk 35 needs only v2, but some store checks still read v1.
                enableV1Signing = true
                enableV2Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (releaseSigning != null) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
    }
    androidResources {
        // Clips, thumbnails, voice tracks, scores, prop models and Spatial Editor bundles are read straight from the APK
        // (`pico-cli app bundle verify` checks the bundles).
        noCompress += listOf("mp4", "mov", "jpg", "mp3", "ogg", "wav", "glb", "bundle")
    }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.core.ktx)
    implementation(platform(libs.spatial.bom))
    implementation(libs.spatial.core)
    implementation(libs.spatial.ui.platform)
    implementation(libs.spatial.ui.foundation)
    implementation(libs.spatial.ui.design)
    implementation(libs.spatial.ui.sense)
    implementation(libs.spatial.ui.tracking)
    implementation(libs.androidx.ui.tooling)
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.appcompat)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    debugImplementation(libs.androidx.ui.tooling.preview)
}

configurations.all {
    resolutionStrategy {
        exclude("androidx.compose.ui", "ui")
        exclude("androidx.compose.ui", "ui-graphics")
        exclude("androidx.compose.ui", "ui-text")
        exclude("androidx.compose.foundation", "foundation")
    }
}
