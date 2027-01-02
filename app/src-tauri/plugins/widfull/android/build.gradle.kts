import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.widfull.plugin"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    buildFeatures {
        aidl = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_1_8
    }
}

val versions = Properties().apply { file("../../gradle-versions.properties").inputStream().use { load(it) } }

dependencies {
    implementation("androidx.core:core-ktx:${versions.getProperty("androidx.core")}")
    implementation("androidx.activity:activity:${versions.getProperty("androidx.activity")}")
    implementation(project(":tauri-plugin-shizuku"))
    implementation(project(":tauri-plugin-shared-settings"))
    implementation(project(":tauri-plugin-diag"))
    implementation(project(":tauri-android"))
    // The same version as tauri-plugin-shizuku's, which does not expose it
    implementation("dev.rikka.shizuku:api:${versions.getProperty("shizuku")}")
    testImplementation("junit:junit:${versions.getProperty("junit")}")
    testImplementation("org.json:json:${versions.getProperty("json")}")
}
