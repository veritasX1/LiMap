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
        versionCode = 72
        versionName = "0.1.71"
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
    // Offline-Routing (f7bec9d9): Valhalla über valhalla-mobile (MIT); rechnet nur auf den eigenen Kacheln
    // (karten/sh-valhalla.tar). Der HTTP-Kachelabruf der Bibliothek bleibt ungenutzt (kein tile_url, kein INTERNET).
    implementation("io.github.rallista:valhalla-mobile:0.6.4")
    implementation("io.github.rallista:valhalla-models:0.6.0")
    implementation("io.github.rallista:valhalla-models-config:0.6.0")
    testImplementation("junit:junit:4.13.2")
    // Echtes org.json für Unit-Tests (android.jar enthält nur Attrappen)
    testImplementation("org.json:json:20240303")
}
