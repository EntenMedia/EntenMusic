import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// A single GitHub Actions secret contains the permanent keystore and its
// credentials. The local debug build remains usable without that secret.
val signingBundleEncoded = System.getenv("ENTENMUSIC_SIGNING_BUNDLE")
val signingBundleLines = signingBundleEncoded
    ?.takeIf { it.isNotBlank() }
    ?.let { String(Base64.getDecoder().decode(it), Charsets.UTF_8).trim().lines() }

val releaseSigningConfigured = signingBundleLines != null
val releaseKeystoreFile = if (releaseSigningConfigured) {
    val bundleLines = requireNotNull(signingBundleLines)
    require(bundleLines.size == 5 && bundleLines[0] == "ENTENMUSIC_SIGNING_BUNDLE_V1") {
        "The EntenMusic signing bundle is invalid. Recreate it with scripts/create-signing-bundle.sh."
    }
    layout.buildDirectory.file("signing/entenmusic-release.jks").get().asFile.apply {
        parentFile.mkdirs()
        writeBytes(Base64.getDecoder().decode(bundleLines[4]))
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
                storePassword = requireNotNull(signingBundleLines)[2]
                keyAlias = requireNotNull(signingBundleLines)[1]
                keyPassword = requireNotNull(signingBundleLines)[3]
            }
        }
    }

    buildTypes {
        getByName("release") {
            // Keep the installed release footprint small by removing unused code/resources.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))

            if (releaseSigningConfigured) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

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
    implementation("com.google.android.gms:play-services-auth:22.0.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")

    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-session:1.11.1")

    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
