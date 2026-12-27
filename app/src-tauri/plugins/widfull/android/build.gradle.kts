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
    // Shizuku（tauri-kit の tauri-plugin-shizuku。状態・shell・設定の「直す」）
    implementation(project(":tauri-plugin-shizuku"))
    // A copy of the settings in the shared storage (tauri-kit)
    implementation(project(":tauri-plugin-shared-settings"))
    // Diagnostic logs and native crash/section hooks (tauri-kit)
    implementation(project(":tauri-plugin-diag"))
    implementation(project(":tauri-android"))
    testImplementation("junit:junit:${versions.getProperty("junit")}")
    testImplementation("org.json:json:${versions.getProperty("json")}")
}
