// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon

/** Puts [part] in the place of the one the app would make itself. Before its first use. */
fun AppGraph.replace(name: String, part: Any) {
    AppGraph::class.java.getDeclaredField("$name\$delegate").apply { isAccessible = true }.set(this, lazyOf(part))
}
