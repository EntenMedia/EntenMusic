/*
 * EntenMusic
 * Copyright (C) 2026 EntenMusic contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Release signing comes from the environment (GitHub Secrets in CI), never from the repository.
// Without all four values the release APK stays unsigned.
val signKeystoreFile = providers.environmentVariable("ENTENMUSIC_KEYSTORE_FILE")
val signStorePassword = providers.environmentVariable("ENTENMUSIC_KEYSTORE_PASSWORD")
val signKeyAlias = providers.environmentVariable("ENTENMUSIC_KEY_ALIAS")
val signKeyPassword = providers.environmentVariable("ENTENMUSIC_KEY_PASSWORD")

android {
    namespace = "de.entenmusic"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "de.entenmusic.app"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.compileSdk.get().toInt()
        versionCode = libs.versions.versionCode.get().toInt()
        versionName = libs.versions.versionName.get()
    }

    signingConfigs {
        create("release") {
            if (listOf(signKeystoreFile, signStorePassword, signKeyAlias, signKeyPassword).all { it.isPresent }) {
                storeFile = file(signKeystoreFile.get())
                storePassword = signStorePassword.get()
                keyAlias = signKeyAlias.get()
                keyPassword = signKeyPassword.get()
            }
        }
    }

    buildTypes {
        release {
            if (listOf(signKeystoreFile, signStorePassword, signKeyAlias, signKeyPassword).all { it.isPresent })
                signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    // The app speaks German, English is the fallback. The translations that libraries bring along
    // (Material, ML Kit, ...) for other languages are left out of the APK.
    androidResources {
        localeFilters += listOf("de", "en")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // The dependency blob AGP adds to APKs is signed with a Google key, not needed here
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    packaging.resources.excludes += listOf(
        "/META-INF/*.version",
        "/META-INF/*.kotlin_module",
        "/META-INF/**/*.kotlin_builtins",
        "/META-INF/{AL2.0,LGPL2.1}",
        "/META-INF/LICENSE*",
        "/META-INF/NOTICE*",
        "/kotlin/**",
        "/DebugProbesKt.bin",
    )

    testOptions.unitTests.isReturnDefaultValues = true
}

dependencies {
    // The four modules taken over from Kreate, see docs/KREATE_INTEGRATION.md
    implementation(project(":ai"))
    implementation(project(":model"))
    implementation(project(":preferences"))
    implementation(project(":database"))
    implementation(project(":provider"))
    implementation(project(":lyrics"))
    implementation(project(":shazam"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.ktor)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)

    implementation(libs.okhttp)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.client.logging)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.koin.bom))
    implementation(libs.koin.android)
    implementation(libs.koin.androidx.compose)
    implementation(libs.kermit)

    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)
    implementation(libs.play.services.cast.framework)
    implementation(libs.androidx.mediarouter)
    implementation(libs.androidx.media3.datasource.okhttp)
    implementation(libs.androidx.media3.exoplayer.hls)

    testImplementation(libs.junit)
}

// A release must not carry the temporary debug log (lines marked DEBUGLOG-TEMP), see
// docs/DEBUGLOG_ENTFERNEN.md. The debug build and the CI are not affected.
val verifyNoDebugLog by tasks.registering {
    val sources = rootProject.fileTree(rootProject.projectDir) {
        include("**/src/main/**/*.kt", "**/src/main/**/*.xml")
        exclude("**/build/**")
    }
    inputs.files(sources)
    doLast {
        val left = sources.files.filter { it.readText().contains("DEBUGLOG-TEMP") }
        if (left.isNotEmpty()) {
            throw GradleException(
                "Das temporäre Debug-Log ist noch im Quelltext, vor dem Release entfernen " +
                    "(docs/DEBUGLOG_ENTFERNEN.md): " + left.joinToString { it.name },
            )
        }
    }
}

tasks.configureEach {
    if (name == "assembleRelease" || name == "bundleRelease") dependsOn(verifyNoDebugLog)
}
