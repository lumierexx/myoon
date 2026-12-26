// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Radius
import com.lumierexx.myoon.ui.theme.Space
import kotlin.math.roundToInt

/** One row of a ⋮ menu: label, optional icon (and its tint), action. */
data class MenuItem(val label: String, val icon: ImageVector? = null, val tint: Color? = null, val onClick: () -> Unit)

/** An open menu: where its button is (window px), what it lists, how to close it. */
internal class MenuRequest(val anchor: () -> Rect, val items: () -> List<MenuItem>, val dismiss: () -> Unit)

/** The app-wide layer the ⋮ menus open in, above every screen and the dock. */
@Stable
class MenuHostState {
    internal var request by mutableStateOf<MenuRequest?>(null)
}

val LocalMenuHost = staticCompositionLocalOf<MenuHostState?> { null }

/**
 * Wraps the app: [content] is recorded (when [backdrop] is set) so an open menu refracts
 * whatever is under it, then the open menu is drawn on top in the same window.
 */
@Composable
fun MenuHost(backdrop: LayerBackdrop?, lightMode: Boolean, content: @Composable () -> Unit) {
    val state = remember { MenuHostState() }
    CompositionLocalProvider(LocalMenuHost provides state) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)) {
                content()
            }
            MenuLayer(state, if (backdrop != null && LiquidGlass.available(lightMode)) backdrop else null)
        }
    }
}

/**
 * ⋮ menu: glass panel that grows out of its button (top-right corner on the button's,
 * or growing upwards near the bottom of the screen), closes on a tap outside or Back.
 * Call it next to the button inside the same Box. Without a [MenuHost] (previews) it
 * falls back to a plain dropdown.
 */
@Composable
fun MyoonMenu(expanded: Boolean, onDismiss: () -> Unit, items: List<MenuItem>) {
    val host = LocalMenuHost.current
    if (host == null) {
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismiss,
            containerColor = MyoonColors.SurfaceSecondary,
            shape = RoundedCornerShape(Radius.card),
            border = androidx.compose.foundation.BorderStroke(1.dp, MyoonColors.Outline),
        ) {
            items.forEach { item ->
                DropdownMenuItem(
                    text = { Text(item.label, style = MyoonType.BodyMd, color = MyoonColors.TextPrimary) },
                    onClick = {
                        onDismiss()
                        item.onClick()
                    },
                )
            }
        }
        return
    }
    var anchor by remember { mutableStateOf(Rect.Zero) }
    // Zero-size probe: reports the bounds of the Box that holds the button.
    Spacer(Modifier.size(0.dp).onGloballyPositioned { c -> anchor = c.parentLayoutCoordinates?.boundsInWindow() ?: Rect.Zero })
    val currentItems by rememberUpdatedState(items)
    val currentDismiss by rememberUpdatedState(onDismiss)
    DisposableEffect(expanded, host) {
        if (!expanded) return@DisposableEffect onDispose {}
        val request = MenuRequest({ anchor }, { currentItems }, { currentDismiss() })
        host.request = request
        onDispose { if (host.request === request) host.request = null }
    }
}

/** Plain label list, the older call shape. */
@JvmName("MyoonMenuLabels")
@Composable
fun MyoonMenu(expanded: Boolean, onDismiss: () -> Unit, items: List<Pair<String, () -> Unit>>) =
    MyoonMenu(expanded, onDismiss, items.map { (label, action) -> MenuItem(label, onClick = action) })

private val MenuShape = RoundedCornerShape(Radius.card)

/** Darker smoke than the dock: menu text sits on it, whatever the page shows. */
private val MenuSmoke = Color(14, 14, 17).copy(alpha = 0.72f)

@Composable
private fun MenuLayer(state: MenuHostState, backdrop: Backdrop?) {
    val request = state.request
    var shown by remember { mutableStateOf<MenuRequest?>(null) }
    if (request != null) shown = request
    val progress = remember { Animatable(0f) }
    LaunchedEffect(request) {
        if (request != null) {
            progress.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow))
        } else {
            progress.animateTo(0f, tween(140))
            shown = null
        }
    }
    val menu = shown ?: return
    BackHandler(enabled = request != null) { request?.dismiss?.invoke() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    // Written in layout, read by the touch handler and the draw-phase transform.
    val placed = remember { PanelPlacement() }
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInWindow() }
            // A touch outside the panel closes the menu and goes no further.
            .then(
                if (request != null) {
                    Modifier.pointerInput(request) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (!placed.rect.contains(down.position)) {
                                down.consume()
                                request.dismiss()
                            }
                        }
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        val margin = with(LocalDensity.current) { Space.md.toPx() }
        val panel = Modifier
            .layout { measurable, constraints ->
                val p = measurable.measure(
                    constraints.copy(minWidth = 0, minHeight = 0, maxHeight = (constraints.maxHeight - 2 * margin.roundToInt()).coerceAtLeast(0)),
                )
                val a = menu.anchor()
                val x = (a.right - origin.x - p.width).coerceIn(margin, (constraints.maxWidth - p.width - margin).coerceAtLeast(margin))
                val top = a.top - origin.y
                val up = top + p.height > constraints.maxHeight - margin
                val y = if (up) (a.bottom - origin.y - p.height).coerceAtLeast(margin) else top
                placed.growsUp = up
                placed.rect = Rect(x, y, x + p.width, y + p.height)
                layout(constraints.maxWidth, constraints.maxHeight) { p.place(x.roundToInt(), y.roundToInt()) }
            }
            .widthIn(min = 216.dp, max = 280.dp)
        val transform: GraphicsLayerScope.() -> Unit = {
            val t = progress.value
            scaleX = 0.4f + 0.6f * t
            scaleY = 0.4f + 0.6f * t
            alpha = t.coerceIn(0f, 1f)
            transformOrigin = TransformOrigin(1f, if (placed.growsUp) 1f else 0f)
        }
        val surface = if (backdrop != null) {
            Modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { MenuShape },
                effects = {
                    blur(6.dp.toPx())
                    lens(refractionHeight = 16.dp.toPx(), refractionAmount = 28.dp.toPx(), depthEffect = true, chromaticAberration = true)
                },
                highlight = { LensRim },
                shadow = null,
                layerBlock = transform,
                onDrawSurface = { drawRect(MenuSmoke) },
            )
        } else {
            Modifier
                .graphicsLayer(transform)
                .background(MyoonColors.SurfaceSecondary, MenuShape)
                .border(1.dp, MyoonColors.Outline, MenuShape)
        }
        Column(panel.then(surface).clip(MenuShape).verticalScroll(rememberScrollState()).padding(vertical = Space.xs)) {
            menu.items().forEach { item ->
                MenuRow(item) {
                    menu.dismiss()
                    item.onClick()
                }
            }
        }
    }
}

private class PanelPlacement {
    var rect: Rect = Rect.Zero
    var growsUp: Boolean = false
}

@Composable
private fun MenuRow(item: MenuItem, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .pressClickable(pressedScale = PressScale.Wide, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.lg, vertical = Space.md),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        item.icon?.let { Icon(it, null, tint = item.tint ?: MyoonColors.TextPrimary, modifier = Modifier.size(22.dp)) }
        Text(
            item.label,
            style = MyoonType.BodyMd,
            color = MyoonColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
