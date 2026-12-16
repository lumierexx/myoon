// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon

import android.app.Application
import android.content.Context

class MyoonApp : Application() {
    val graph: AppGraph by lazy { AppGraph(this) }
}

val Context.appGraph: AppGraph get() = (applicationContext as MyoonApp).graph
