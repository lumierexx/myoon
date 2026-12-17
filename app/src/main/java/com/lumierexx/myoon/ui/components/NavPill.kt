// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Space
import kotlinx.coroutines.launch

/**
 * `silver-glass rounded-full p-xs grid`: 52 dp items; the active one sits on a white 10 %
 * capsule with a filled icon. None is active on Profil.
 *
 * The capsule is one layer that slides between items: a tap moves it, and a long press
 * lifts it (slightly larger, with a soft silver sheen) so it follows the finger; the
 * item under it lights up with a light tick, and the screen changes only on release.
 * A cancelled gesture sends it back. Position and scale are read in the layout/draw
 * phase, so dragging does not recompose the dock. TalkBack still selects the items
 * themselves; animations follow the system animation scale.
 */
@Composable
fun NavPill(tabs: List<DockTab>, selected: DockTab?, onSelect: (DockTab) -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.nav_main)
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val inset = with(LocalDensity.current) { Space.xs.toPx() }
    val currentOnSelect by rememberUpdatedState(onSelect)
    val selectedIndex = tabs.indexOf(selected)
    // Read inside the long-lived gesture handler, which must see the latest selection.
    val currentSelected by rememberUpdatedState(selectedIndex)

    var widthPx by remember { mutableIntStateOf(0) }
    val cellPx = if (widthPx > 0) (widthPx - 2 * inset) / tabs.size else 0f
    // Left edge of the capsule (px from the pill's inner edge), its lift (0..1) and visibility.
    val x = remember { Animatable(0f) }
    val lift = remember { Animatable(0f) }
    val shown = remember { Animatable(if (selectedIndex >= 0) 1f else 0f) }
    var dragging by remember { mutableStateOf(false) }
    // The item the capsule is over while dragging; -1 when not dragging.
    var hovered by remember { mutableIntStateOf(-1) }

    fun slotOf(i: Int) = i * cellPx
    fun indexAt(px: Float) = ((px - inset) / cellPx).toInt().coerceIn(0, tabs.lastIndex)
    val settle = spring<Float>(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)

    LaunchedEffect(selectedIndex, cellPx) {
        if (cellPx <= 0f || dragging) return@LaunchedEffect
        if (selectedIndex < 0) {
            shown.animateTo(0f, tween(150))
        } else if (shown.value == 0f) {
            x.snapTo(slotOf(selectedIndex))
            shown.animateTo(1f, tween(150))
        } else {
            x.animateTo(slotOf(selectedIndex), settle)
        }
    }

    Box(
        modifier
            .fillMaxWidth()
            .silverGlass(CircleShape)
            .onSizeChanged { widthPx = it.width },
    ) {
        // The capsule, under the items: drawn only (draw phase), never laid out again.
        Box(
            Modifier
                .matchParentSize()
                .drawBehind {
                    if (cellPx <= 0f || shown.value == 0f) return@drawBehind
                    val s = 1f + 0.08f * lift.value
                    val h = size.height - 2 * inset
                    val w = cellPx * s
                    val hh = h * s
                    val left = inset + x.value + (cellPx - w) / 2
                    val top = inset + (h - hh) / 2
                    val r = CornerRadius(hh / 2, hh / 2)
                    val topLeft = Offset(left, top)
                    val box = Size(w, hh)
                    drawRoundRect(Color.White.copy(alpha = 0.10f + 0.04f * lift.value), topLeft, box, r, alpha = shown.value)
                    if (lift.value > 0f) {
                        drawRoundRect(
                            Brush.linearGradient(
                                listOf(Color.White.copy(alpha = 0.16f), MyoonColors.Primary.copy(alpha = 0.04f), Color.White.copy(alpha = 0.10f)),
                                start = topLeft,
                                end = topLeft + Offset(w, hh),
                            ),
                            topLeft,
                            box,
                            r,
                            alpha = lift.value * shown.value,
                        )
                    }
                },
        )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(Space.xs)
                .semantics { contentDescription = label }
                .selectableGroup(),
        ) {
            tabs.forEachIndexed { i, tab ->
                val active = if (hovered >= 0) i == hovered else tab == selected
                val fg by animateColorAsState(if (active) MyoonColors.TextPrimary else MyoonColors.TextSecondary, tween(180), label = "tabFg")
                Column(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .clip(CircleShape)
                        // Touch goes through the overlay below; this keeps TalkBack and keyboard selection.
                        .selectable(selected = tab == selected, role = Role.Tab, onClick = { onSelect(tab) })
                        .padding(vertical = Space.xs),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Space.xs, Alignment.CenterVertically),
                ) {
                    Icon(if (active) tab.activeIcon else tab.icon, null, tint = fg, modifier = Modifier.size(22.dp))
                    OneLine(stringResource(tab.label), MyoonType.MetaSm, fg)
                }
            }
        }
        // Touch overlay: tap selects, long press + drag moves the capsule.
        Box(
            Modifier
                .matchParentSize()
                .pointerInput(tabs, cellPx) {
                    if (cellPx <= 0f) return@pointerInput
                    detectTapGestures(
                        onLongPress = { /* handled by the drag detector */ },
                        onTap = { currentOnSelect(tabs[indexAt(it.x)]) },
                    )
                }
                .pointerInput(tabs, cellPx) {
                    if (cellPx <= 0f) return@pointerInput
                    val maxX = slotOf(tabs.lastIndex)
                    fun follow(fingerX: Float) = (fingerX - inset - cellPx / 2).coerceIn(0f, maxX)
                    fun finish(commit: Boolean) {
                        val target = hovered
                        dragging = false
                        hovered = -1
                        scope.launch { lift.animateTo(0f, settle) }
                        val now = currentSelected
                        if (commit && target >= 0) {
                            scope.launch { x.animateTo(slotOf(target), settle) }
                            if (target != now) currentOnSelect(tabs[target])
                        } else if (now >= 0) {
                            scope.launch { x.animateTo(slotOf(now), settle) }
                        } else {
                            scope.launch { shown.animateTo(0f, tween(150)) }
                        }
                    }
                    detectDragGesturesAfterLongPress(
                        onDragStart = { start ->
                            dragging = true
                            hovered = indexAt(start.x)
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            scope.launch {
                                if (shown.value == 0f) x.snapTo(follow(start.x))
                                launch { shown.animateTo(1f, tween(120)) }
                                launch { lift.animateTo(1f, settle) }
                                x.animateTo(follow(start.x), settle)
                            }
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val fx = follow(change.position.x)
                            scope.launch { x.snapTo(fx) }
                            val over = indexAt(change.position.x)
                            if (over != hovered) {
                                hovered = over
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                            }
                        },
                        onDragEnd = { finish(commit = true) },
                        onDragCancel = { finish(commit = false) },
                    )
                },
        )
    }
}
