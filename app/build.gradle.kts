plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "io.github.veritasx1.limap"
    compileSdk { version = release(37) }

    defaultConfig {
        applicationId = "io.github.veritasx1.limap"
        // LiMaterial (Glas, Fensterunschärfe) braucht Android 12
        minSdk = 31
        targetSdk = 36
        versionCode = 27
        versionName = "0.1.26"
        // MapLibre bringt alle vier ABIs mit; Telefon und Emulator reichen
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    // Einheitliche Materialien aller Li-Apps als gemeinsamer Quellordner (~/LiMaterial/README.md)
    sourceSets["main"].java.srcDirs("../../LiMaterial/kern/src", "../../LiMaterial/compose/src")
    sourceSets["main"].kotlin.directories.addAll(listOf("../../LiMaterial/kern/src", "../../LiMaterial/compose/src"))

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    // MapLibre Native (BSD-2), liest PMTiles direkt aus einer Datei
    implementation("org.maplibre.gl:android-sdk:13.7.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.foundation:foundation:1.12.0")
    implementation("androidx.compose.ui:ui:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.annotation:annotation:1.9.1")
    testImplementation("junit:junit:4.13.2")
}
