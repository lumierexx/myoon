// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import kotlin.math.roundToInt
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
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
 * Dock menu on dark smoke glass, styled after the user's reference photos: 52 dp items
 * with semi-bold labels; the active one sits on a grey capsule (lighter top left, thin
 * rim) with a filled icon. None is active on Profil.
 *
 * The capsule is one layer that slides between items: a tap moves it, and a long press
 * lifts it into a clear dark lens with a brighter rim that follows the finger; items
 * under the lens light up, a light tick marks each new item, and the screen changes
 * only on release.
 * A swipe that moves at once does nothing; after any gesture ends or is cancelled the
 * capsule springs back onto the active item. Position and scale are read in the layout/draw
 * phase, so dragging does not recompose the dock. TalkBack still selects the items
 * themselves; animations follow the system animation scale.
 */
/** Tab labels: semi-bold, a size up from meta text, as in the reference photos. */
private val TabLabel = MyoonType.LabelMd.copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)

/** Unselected items: light grey, readable on the dark dock glass. */
private val TabIdle = Color(0xFFB4B4BA)

@Composable
fun NavPill(
    tabs: List<DockTab>,
    selected: DockTab?,
    onSelect: (DockTab) -> Unit,
    modifier: Modifier = Modifier,
    /** False when the caller draws the glass (the collapsing dock). */
    glass: Boolean = true,
) {
    val label = stringResource(R.string.nav_main)
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val inset = with(LocalDensity.current) { Space.xs.toPx() }
    val rimPx = with(LocalDensity.current) { 1.dp.toPx() }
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

    // Items the lens covers by at least a quarter while dragging; changes only at boundaries.
    val covered by remember(cellPx, tabs.size) {
        derivedStateOf {
            if (cellPx <= 0f) emptySet()
            else (0 until tabs.size).filterTo(HashSet()) { i -> cellPx - kotlin.math.abs(x.value - i * cellPx) >= cellPx * 0.25f }
        }
    }

    // Liquid glass: while dragging, the lifted capsule is a real lens over the icons.
    val env = LocalGlass.current
    val page = env.liquid
    val liquidLens = page != null && LiquidGlass.available(env.lightMode)
    val iconsBackdrop = rememberLayerBackdrop()
    val lensBackdrop = rememberCombinedBackdrop(page ?: iconsBackdrop, iconsBackdrop)

    fun slotOf(i: Int) = i * cellPx
    fun indexAt(px: Float) = ((px - inset) / cellPx).toInt().coerceIn(0, tabs.lastIndex)
    val settle = spring<Float>(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)

    // Finger position the lifted lens follows (px, like x).
    var dragTarget by remember { mutableFloatStateOf(0f) }

    // At rest the capsule always sits on the active item: after a tap, a drag, a cancelled
    // gesture or a new layout it springs back there.
    LaunchedEffect(selectedIndex, cellPx, dragging) {
        if (cellPx <= 0f || dragging) return@LaunchedEffect
        launch { lift.animateTo(0f, settle) }
        if (selectedIndex < 0) {
            shown.animateTo(0f, tween(150))
        } else if (shown.value == 0f) {
            x.snapTo(slotOf(selectedIndex))
            shown.animateTo(1f, tween(150))
        } else {
            launch { shown.animateTo(1f, tween(120)) }
            x.animateTo(slotOf(selectedIndex), settle)
        }
    }

    Box(
        modifier
            .fillMaxWidth()
            .then(if (glass) Modifier.silverGlass(CircleShape, sheen = MenuSheen, look = DockLook) else Modifier)
            .onSizeChanged { widthPx = it.width },
    ) {
        // The capsule, under the items: drawn only (draw phase), never laid out again.
        Box(
            Modifier
                .matchParentSize()
                .drawBehind {
                    if (cellPx <= 0f || shown.value == 0f) return@drawBehind
                    val l = lift.value
                    val a = shown.value
                    val h = size.height - 2 * inset
                    // Lifted it becomes a clear lens, a little wider and as tall as the dock inside its rim.
                    val w = cellPx * (1f + 0.10f * l)
                    val hh = h + (size.height - 2 * rimPx - h) * l
                    val left = inset + x.value + (cellPx - w) / 2
                    val top = (size.height - hh) / 2
                    val r = CornerRadius(hh / 2, hh / 2)
                    val topLeft = Offset(left, top)
                    val box = Size(w, hh)
                    // Resting: grey capsule, lighter towards the top left, with a thin rim.
                    drawRoundRect(
                        Brush.linearGradient(
                            listOf(Color.White.copy(alpha = 0.17f), Color.White.copy(alpha = 0.09f), Color.White.copy(alpha = 0.06f)),
                            start = topLeft,
                            end = topLeft + Offset(w, hh),
                        ),
                        topLeft, box, r, alpha = a * (1f - l),
                    )
                    // Lifted: a clear lens, a little larger, with a soft silver sheen
                    // (with liquid glass the lens above draws itself).
                    if (liquidLens) return@drawBehind
                    drawRoundRect(Color.Black.copy(alpha = 0.14f), topLeft, box, r, alpha = a * l)
                    drawRoundRect(
                        Brush.linearGradient(
                            listOf(Color.White.copy(alpha = 0.13f), MyoonColors.Primary.copy(alpha = 0.04f), Color.White.copy(alpha = 0.08f)),
                            start = topLeft,
                            end = topLeft + Offset(w, hh),
                        ),
                        topLeft, box, r, alpha = a * l,
                    )
                    val stroke = rimPx * (1f + 0.5f * l)
                    drawRoundRect(
                        Color.White.copy(alpha = 0.13f + 0.22f * l),
                        topLeft + Offset(stroke / 2, stroke / 2),
                        Size(w - stroke, hh - stroke),
                        CornerRadius(hh / 2 - stroke / 2, hh / 2 - stroke / 2),
                        style = Stroke(stroke),
                        alpha = a,
                    )
                },
        )
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (liquidLens) Modifier.layerBackdrop(iconsBackdrop) else Modifier)
                .padding(Space.xs)
                .semantics { contentDescription = label }
                .selectableGroup(),
        ) {
            tabs.forEachIndexed { i, tab ->
                val active = if (dragging) i in covered else tab == selected
                val fg by animateColorAsState(if (active) MyoonColors.TextPrimary else TabIdle, tween(180), label = "tabFg")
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
                    Icon(if (active) tab.activeIcon else tab.icon, null, tint = fg, modifier = Modifier.size(24.dp))
                    // Shrinks only when the label would not fit (narrow phone with large font).
                    BasicText(
                        stringResource(tab.label),
                        style = TabLabel,
                        color = { fg },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = TabLabel.fontSize, stepSize = 0.5.sp),
                    )
                }
            }
        }
        if (liquidLens) {
            // The lifted lens: refracts the page and the icons under it, follows the finger.
            Box(
                Modifier
                    .matchParentSize()
                    .layout { measurable, constraints ->
                        val outerH = constraints.maxHeight
                        val l = lift.value
                        val h = outerH - 2 * inset
                        val w = (cellPx * (1f + 0.10f * l)).coerceAtLeast(1f)
                        val hh = (h + (outerH - 2 * rimPx - h) * l).coerceAtLeast(1f)
                        val placeable = measurable.measure(Constraints.fixed(w.roundToInt(), hh.roundToInt()))
                        // Takes the pill's full (bounded) size; the lens is placed inside it.
                        layout(constraints.maxWidth, outerH) {
                            placeable.place((inset + x.value + (cellPx - w) / 2).roundToInt(), ((outerH - hh) / 2).roundToInt())
                        }
                    }
                    .drawBackdrop(
                        backdrop = lensBackdrop,
                        shape = { CircleShape },
                        effects = {
                            lens(refractionHeight = 10.dp.toPx(), refractionAmount = 18.dp.toPx(), depthEffect = true, chromaticAberration = true)
                        },
                        highlight = { LensRim },
                        shadow = null,
                        layerBlock = { alpha = shown.value * lift.value },
                        onDrawSurface = { drawRect(Color.White.copy(alpha = 0.04f)) },
                    ),
            )
        }
        // Touch overlay. One gesture at a time decides, before the finger passes the touch
        // slop, between a tap (selects) and a long press (lifts the lens and drags it).
        // A swipe that starts moving at once is neither: the capsule does not move.
        Box(
            Modifier
                .matchParentSize()
                .pointerInput(tabs, cellPx) {
                    if (cellPx <= 0f) return@pointerInput
                    val maxX = slotOf(tabs.lastIndex)
                    fun follow(fingerX: Float) = (fingerX - inset - cellPx / 2).coerceIn(0f, maxX)
                    val slop = viewConfiguration.touchSlop
                    var followJob: Job? = null
                    // Ends every lift, whatever ends it (release, cancel, a new layout):
                    // the effect above then springs the capsule back onto the active item.
                    fun finish(commit: Boolean) {
                        followJob?.cancel()
                        followJob = null
                        val target = hovered
                        hovered = -1
                        dragging = false
                        if (commit && target >= 0 && target != currentSelected) currentOnSelect(tabs[target])
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        // 0: held still past the long-press time; 1: tap; 2: moved or cancelled.
                        var outcome = 0
                        withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            while (true) {
                                val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                if (c == null || c.isConsumed) { outcome = 2; break }
                                if (!c.pressed) { outcome = 1; break }
                                if ((c.position - down.position).getDistance() > slop) { outcome = 2; break }
                            }
                        }
                        when (outcome) {
                            1 -> currentOnSelect(tabs[indexAt(down.position.x)])
                            2 -> Unit
                            else -> {
                                dragging = true
                                hovered = indexAt(down.position.x)
                                dragTarget = follow(down.position.x)
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                followJob = scope.launch {
                                    if (shown.value == 0f) x.snapTo(dragTarget)
                                    launch { shown.animateTo(1f, tween(120)) }
                                    launch { lift.animateTo(1f, settle) }
                                    // Follows the finger every frame, eased so the first jump to it glides.
                                    while (isActive) {
                                        withFrameNanos { }
                                        val d = dragTarget - x.value
                                        x.snapTo(if (kotlin.math.abs(d) < 0.5f) dragTarget else x.value + d * 0.45f)
                                    }
                                }
                                var commit = false
                                try {
                                    while (true) {
                                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                        if (!c.pressed) { commit = true; c.consume(); break }
                                        c.consume()
                                        dragTarget = follow(c.position.x)
                                        val over = indexAt(c.position.x)
                                        if (over != hovered) {
                                            hovered = over
                                            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                                        }
                                    }
                                } finally {
                                    finish(commit)
                                }
                            }
                        }
                    }
                },
        )
    }
}
