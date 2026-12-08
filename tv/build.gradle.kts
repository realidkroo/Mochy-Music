// Standalone lightweight Android TV module for Mochy Music (https://github.com/realidkroo/Mochy-Music).
// Keeps full GPL-3.0 credit to Mochy Music, ViviMusic, and Metrolist.

import com.android.build.api.dsl.ApplicationExtension
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

extensions.configure<ApplicationExtension> {
    namespace = "com.mochyy.mochymusic.tv"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.mochyy.mochymusic.tv"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0-tv-lite"

        vectorDrawables.useSupportLibrary = true
    }

    flavorDimensions += "abi"
    productFlavors {
        create("universal") {
            dimension = "abi"
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
        }
        create("arm64") {
            dimension = "abi"
            ndk { abiFilters += "arm64-v8a" }
        }
        create("armeabi") {
            dimension = "abi"
            ndk { abiFilters += "armeabi-v7a" }
        }
        create("x86_64") {
            dimension = "abi"
            ndk { abiFilters += "x86_64" }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.getByName("debug")
        }
        debug {
            applicationIdSuffix = ".debug"
            isDebuggable = true
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlin {
        jvmToolchain(21)
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "META-INF/INDEX.LIST"
            excludes += "META-INF/io.netty.versions.properties"
            excludes += "META-INF/*.version"
            excludes += "META-INF/CHANGES"
            excludes += "META-INF/README.md"
            excludes += "META-INF/proguard/**"
            excludes += "META-INF/maven/**"
            excludes += "DebugProbesKt.bin"
        }
    }
}

dependencies {
    implementation(project(":providers:innertube"))
    implementation(project(":providers:youlyplus"))
    implementation(project(":providers:lrclib"))
    implementation(project(":modules:api"))
    implementation(project(":modules:monochrome"))

    implementation(libs.activity)
    implementation(libs.datastore)
    implementation(libs.viewmodel)
    implementation(libs.viewmodel.compose)

    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui)
    implementation(libs.material3)
    implementation("androidx.compose.material:material-icons-core:1.7.8")

    implementation(libs.coil)
    implementation(libs.coil.network.okhttp)

    implementation(libs.media3)
    implementation(libs.media3.okhttp)
    implementation(libs.media3.session)

    implementation(libs.ktor.serialization.json)
    implementation("com.google.zxing:core:3.5.3")

    coreLibraryDesugaring(libs.desugaring)
    testImplementation(libs.junit)
}
