// SPDX-License-Identifier: GPL-3.0-or-later
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

room {
    // Exported schemas are checked in: they back the migration tests.
    schemaDirectory("$projectDir/schemas")
}

// Release signing comes from keystore.properties in the project root (git-ignored; see
// keystore.properties.example), or from the file named by -Pmyoon.signingProperties=<path>.
// Values are never printed. Without a complete file, release builds stop with an explanation
// instead of falling back to another key.
val signingFile = providers.gradleProperty("myoon.signingProperties").orNull
    ?.let { file(it) } ?: rootProject.file("keystore.properties")
val signingProps = Properties().apply { if (signingFile.isFile) signingFile.inputStream().use(::load) }
fun signingValue(key: String): String? = signingProps.getProperty(key)?.trim()?.takeIf { it.isNotEmpty() }
val releaseStoreFile = signingValue("storeFile")?.let {
    file(if (it.startsWith("~/")) System.getProperty("user.home") + it.substring(1) else it)
}
val releaseSigningProblem: String? = when {
    !signingFile.isFile ->
        "${signingFile.name} not found at ${signingFile.path}. Copy keystore.properties.example to keystore.properties and fill it in."
    releaseStoreFile == null -> "${signingFile.name}: storeFile is empty."
    !releaseStoreFile.isFile -> "${signingFile.name}: storeFile does not exist (${releaseStoreFile.path})."
    signingValue("keyAlias") == null -> "${signingFile.name}: keyAlias is empty."
    signingValue("storePassword") == null -> "${signingFile.name}: storePassword is empty."
    else -> null
}

android {
    namespace = "com.lumierexx.myoon"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.lumierexx.myoon"
        minSdk = 26
        targetSdk = 36
        versionCode = 134
        versionName = "1.2.0-alpha15"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (releaseSigningProblem == null) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = signingValue("storePassword")
                keyAlias = signingValue("keyAlias")
                // PKCS12 keystores use one password for the store and the key.
                keyPassword = signingValue("keyPassword") ?: signingValue("storePassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
    }
}

val checkReleaseSigning by tasks.registering {
    description = "Stops release builds when keystore.properties is missing or incomplete."
    val problem = releaseSigningProblem
    doLast { if (problem != null) throw GradleException("Release signing is not set up: $problem") }
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(checkReleaseSigning) }

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs.nio)

    implementation(project(":core"))
    implementation(project(":provider-youtube"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)
    implementation(libs.haze)
    implementation(libs.haze.blur)
    implementation(libs.backdrop)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    // Already on the classpath through Coil; declared for LRCLIB calls.
    implementation(libs.okhttp)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.guava)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.media3.datasource)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
}
