// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Line icons drawn for Myōon's dock and player (stroke 1.8 on a 24 grid). */
object MyoonIcons {
    private fun lineIcon(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = block,
            )
        }.build()

    val Home: ImageVector = lineIcon("Home") {
        moveTo(4f, 10.5f)
        lineTo(12f, 4f)
        lineTo(20f, 10.5f)
        lineTo(20f, 18.5f)
        quadTo(20f, 20f, 18.5f, 20f)
        lineTo(14.5f, 20f)
        lineTo(14.5f, 14f)
        lineTo(9.5f, 14f)
        lineTo(9.5f, 20f)
        lineTo(5.5f, 20f)
        quadTo(4f, 20f, 4f, 18.5f)
        close()
    }

    val Search: ImageVector = lineIcon("Search") {
        moveTo(17f, 10.5f)
        arcTo(6.5f, 6.5f, 0f, true, true, 4f, 10.5f)
        arcTo(6.5f, 6.5f, 0f, true, true, 17f, 10.5f)
        close()
        moveTo(15.2f, 15.2f)
        lineTo(20.5f, 20.5f)
    }

    /** Collection: two upright spines and one leaning one. */
    val Collection: ImageVector = lineIcon("Collection") {
        moveTo(5f, 4f); lineTo(5f, 20f)
        moveTo(9.5f, 4f); lineTo(9.5f, 20f)
        moveTo(13.5f, 4.5f); lineTo(19.5f, 19.5f)
    }

    val Wave: ImageVector = lineIcon("Wave") {
        moveTo(2f, 12f)
        curveTo(4f, 7f, 6f, 7f, 8f, 12f)
        reflectiveCurveTo(12f, 17f, 14f, 12f)
        reflectiveCurveTo(18f, 7f, 20f, 12f)
        lineTo(22f, 12f)
    }

    val ChevronDown: ImageVector = lineIcon("ChevronDown") {
        moveTo(6f, 9.5f); lineTo(12f, 15.5f); lineTo(18f, 9.5f)
    }

    val ChevronLeft: ImageVector = lineIcon("ChevronLeft") {
        moveTo(14.5f, 6f); lineTo(8.5f, 12f); lineTo(14.5f, 18f)
    }

    val Queue: ImageVector = lineIcon("Queue") {
        moveTo(4f, 6.5f); lineTo(18f, 6.5f)
        moveTo(4f, 11.5f); lineTo(18f, 11.5f)
        moveTo(4f, 16.5f); lineTo(12f, 16.5f)
        moveTo(15f, 14.5f); lineTo(19.5f, 17f); lineTo(15f, 19.5f); close()
    }

    val Output: ImageVector = lineIcon("Output") {
        moveTo(5.5f, 5f); lineTo(12.5f, 5f)
        quadTo(14f, 5f, 14f, 6.5f); lineTo(14f, 17.5f)
        quadTo(14f, 19f, 12.5f, 19f); lineTo(5.5f, 19f)
        quadTo(4f, 19f, 4f, 17.5f); lineTo(4f, 6.5f)
        quadTo(4f, 5f, 5.5f, 5f); close()
        moveTo(16.8f, 9.5f); quadTo(18.3f, 12f, 16.8f, 14.5f)
        moveTo(19.3f, 7.5f); quadTo(22f, 12f, 19.3f, 16.5f)
    }

    val Account: ImageVector = lineIcon("Account") {
        moveTo(15.5f, 8.5f)
        arcTo(3.5f, 3.5f, 0f, true, true, 8.5f, 8.5f)
        arcTo(3.5f, 3.5f, 0f, true, true, 15.5f, 8.5f)
        close()
        moveTo(5f, 19.5f)
        quadTo(5.5f, 14f, 12f, 14f)
        quadTo(18.5f, 14f, 19f, 19.5f)
    }

    val More: ImageVector = ImageVector.Builder("More", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.White)) {
            for (cx in listOf(5f, 12f, 19f)) {
                moveTo(cx + 1.8f, 12f)
                arcTo(1.8f, 1.8f, 0f, true, true, cx - 1.8f, 12f)
                arcTo(1.8f, 1.8f, 0f, true, true, cx + 1.8f, 12f)
                close()
            }
        }
    }.build()
}
