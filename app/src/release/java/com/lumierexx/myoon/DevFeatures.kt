// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon

import com.lumierexx.myoon.provider.testaudio.TestAudioProvider

/** Release build: no test audio; the tones are not even packaged. */
object DevFeatures {
    fun testAudio(): TestAudioProvider? = null
}
