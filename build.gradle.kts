// SPDX-License-Identifier: GPL-3.0-or-later
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
}

// Tests run many times a day and ask no real service for anything, not even a cover: every address outside this
// computer leads to a closed door. Only the live tests, started with MYOON_NETWORK_TESTS=1, go out.
val liveTests = providers.environmentVariable("MYOON_NETWORK_TESTS").orNull == "1"
subprojects {
    tasks.withType<Test>().configureEach {
        if (!liveTests) for (scheme in listOf("http", "https")) {
            systemProperty("$scheme.proxyHost", "127.0.0.1")
            systemProperty("$scheme.proxyPort", "9")
        }
    }
}
