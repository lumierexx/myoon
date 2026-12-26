// SPDX-License-Identifier: GPL-3.0-or-later
// YouTube Music provider. The only module allowed to import NewPipe Extractor.
// Pure JVM: Android-specific wiring lives in :app.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    api(project(":core"))
    implementation(libs.newpipe.extractor)
    implementation(libs.nanojson)
    // Not the older versions NewPipe Extractor asks for, in the app too.
    constraints {
        implementation(libs.rhino)
        implementation(libs.rhino.engine)
    }
    api(libs.okhttp)
    testImplementation(libs.junit)
    testImplementation(libs.rhino)
    testImplementation(libs.kotlinx.coroutines.test)
}
