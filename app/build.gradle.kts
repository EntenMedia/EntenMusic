import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val signingVariables = listOf(
    "ENTENMUSIC_KEYSTORE_BASE64",
    "ENTENMUSIC_KEYSTORE_PASSWORD",
    "ENTENMUSIC_KEY_ALIAS",
    "ENTENMUSIC_KEY_PASSWORD"
)
val configuredSigningVariables = signingVariables.count { !System.getenv(it).isNullOrBlank() }
require(configuredSigningVariables == 0 || configuredSigningVariables == signingVariables.size) {
    "Release signing requires all four ENTENMUSIC_* environment variables. See docs/INSTALLATION-UND-RELEASE.md."
}
val releaseSigningConfigured = configuredSigningVariables == signingVariables.size
val releaseKeystoreFile = if (releaseSigningConfigured) {
    layout.buildDirectory.file("signing/entenmusic-release.jks").get().asFile.apply {
        parentFile.mkdirs()
        writeBytes(Base64.getDecoder().decode(requireNotNull(System.getenv("ENTENMUSIC_KEYSTORE_BASE64"))))
    }
} else {
    null
}

android {
    namespace = "de.entenmedia.entenmusic"
    compileSdk = 37

    defaultConfig {
        applicationId = "de.entenmedia.entenmusic"
        minSdk = 26
        targetSdk = 35
        versionCode = providers.gradleProperty("appVersionCode").orNull?.toIntOrNull() ?: 2
        versionName = providers.gradleProperty("appVersionName").orNull ?: "0.2.0"
    }

    signingConfigs {
        if (releaseSigningConfigured) {
            create("release") {
                storeFile = requireNotNull(releaseKeystoreFile)
                storePassword = System.getenv("ENTENMUSIC_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ENTENMUSIC_KEY_ALIAS")
                keyPassword = System.getenv("ENTENMUSIC_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("debug") {
            // Use the permanent app key for test builds when configured. This lets
            // test APKs update in place and later be replaced by a release APK.
            if (releaseSigningConfigured) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        getByName("release") {
            if (releaseSigningConfigured) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    buildFeatures { compose = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.09.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")

    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-session:1.11.1")

    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
