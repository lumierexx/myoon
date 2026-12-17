// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import org.junit.Assert.assertEquals
import org.junit.Test

class TitleTest {
    @Test
    fun artistPrefixIsRemovedOnlyWhenItIsTheUploader() {
        assertEquals("Gala bunga matahari", YouTubeMusicProvider.cleanTitle("Sal Priadi - Gala bunga matahari", "Sal Priadi"))
        assertEquals("Bertaut", YouTubeMusicProvider.cleanTitle("Bertaut", "Nadin Amizah"))
        assertEquals("Hindia - Secukupnya", YouTubeMusicProvider.cleanTitle("Hindia - Secukupnya", "Sal Priadi"))
        assertEquals("Sal Priadi -", YouTubeMusicProvider.cleanTitle("Sal Priadi -", "Sal Priadi"))
    }
}
