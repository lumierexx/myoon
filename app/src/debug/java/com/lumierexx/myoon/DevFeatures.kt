// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon

import com.lumierexx.myoon.provider.testaudio.TestAudioProvider

/** Debug build: bundled test tones (assets in src/debug) for player testing. */
object DevFeatures {
    fun testAudio(): TestAudioProvider? = TestAudioProvider()
}
