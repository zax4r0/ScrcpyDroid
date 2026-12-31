import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
}

val targetMonitorAssets = layout.buildDirectory.dir("generated/targetMonitorAssets")
val bundleTargetMonitor by tasks.registering(Sync::class) {
    dependsOn(":target-monitor:assembleRelease")
    from(project(":target-monitor").layout.buildDirectory.file("outputs/apk/release/target-monitor-release.apk")) {
        rename { "target-monitor.apk" }
    }
    into(targetMonitorAssets)
}

tasks.named("preBuild") {
    dependsOn(bundleTargetMonitor)
}

android {
    sourceSets.getByName("main").assets.srcDir(targetMonitorAssets.get().asFile)

    namespace = "dev.scrcpydroid"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.scrcpydroid"
        minSdk = 26
        targetSdk = 36
        versionCode = 28
        versionName = "1.1.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    val keystorePropertiesFile = rootProject.file("keystore.properties")
    val keystoreProperties = Properties().apply {
        if (keystorePropertiesFile.exists()) {
            keystorePropertiesFile.inputStream().use { load(it) }
        }
    }

    val releaseStorePath = System.getenv("KEYSTORE_FILE")
        ?: keystoreProperties.getProperty("storeFile")
        ?: (project.findProperty("RELEASE_STORE_FILE") as String?)
    val releaseStorePassword = System.getenv("KEYSTORE_PASSWORD")
        ?: keystoreProperties.getProperty("storePassword")
        ?: (project.findProperty("RELEASE_STORE_PASSWORD") as String?)
    val releaseKeyAlias = System.getenv("KEY_ALIAS")
        ?: keystoreProperties.getProperty("keyAlias")
        ?: (project.findProperty("RELEASE_KEY_ALIAS") as String?)
    val releaseKeyPassword = System.getenv("KEY_PASSWORD")
        ?: keystoreProperties.getProperty("keyPassword")
        ?: (project.findProperty("RELEASE_KEY_PASSWORD") as String?)
        ?: releaseStorePassword
    val hasReleaseSigning = !releaseStorePath.isNullOrBlank() &&
        !releaseStorePassword.isNullOrBlank() &&
        !releaseKeyAlias.isNullOrBlank() &&
        file(releaseStorePath).exists()

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStorePath!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        disable += "NullSafeMutableLiveData"
    }

    packaging {
        resources {
            excludes += listOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/LICENSE.md",
                "/META-INF/LICENSE-notice.md",
                "/META-INF/LICENSE.txt",
                "/META-INF/NOTICE.txt",
                "/META-INF/NOTICE.md",
                "/META-INF/INDEX.LIST",
                "/META-INF/DEPENDENCIES"
            )
        }
    }
}

kotlin {
    jvmToolchain(17)
    compilerOptions {
        optIn.addAll(
            "androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
            "androidx.compose.material3.ExperimentalMaterial3Api",
            "androidx.compose.foundation.layout.ExperimentalLayoutApi"
        )
    }
}

dependencies {
    // Kotlin & Coroutines
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    // AndroidX & Core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation("dev.zax4r0.suite:suite-ipc:1.0.0")

    // Compose & Material 3 Expressive
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.ui.text.google.fonts)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.graphics.shapes)

    // Navigation
    implementation(libs.androidx.navigation.compose)

    // Hilt Dependency Injection
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    // dadb, libadb, okio & DataStore
    implementation(libs.dadb)
    implementation(libs.libadb)
    implementation("org.bouncycastle:bcprov-jdk15to18:1.81")
    implementation(libs.okio)
    implementation(libs.datastore.preferences)

    // Testing
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}
