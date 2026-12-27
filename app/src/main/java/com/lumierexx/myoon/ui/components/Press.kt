// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** How far a pressed control shrinks: buttons and chips, and full-width rows and cards. */
object PressScale {
    const val Button = 0.92f
    const val Wide = 0.97f
}

/**
 * The one press feedback of the app: while [source] reports a press, the element shrinks
 * to [pressedScale]; on release it springs back with a little bounce. A quick tap still
 * shows the whole dip. Only the layer changes (draw phase, no recomposition), and the
 * springs follow the system animation scale (off means no movement).
 *
 * Put it before the element's background so the whole control shrinks, and give the same
 * [source] to its clickable; [pressClickable], [pressToggleable] and [pressSelectable] do
 * both where nothing is drawn before them.
 */
fun Modifier.pressScale(source: InteractionSource, pressedScale: Float = PressScale.Button): Modifier =
    this then PressScaleElement(source, pressedScale)

/** [clickable] with the shared ripple and [pressScale]. [onHold]: what holding it does, and how TalkBack says that. */
fun Modifier.pressClickable(
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = null,
    pressedScale: Float = PressScale.Button,
    onHold: Pair<String, () -> Unit>? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed = pressScale(source, pressedScale)
    if (onHold == null) {
        pressed.clickable(source, LocalIndication.current, enabled = enabled, onClickLabel = onClickLabel, role = role, onClick = onClick)
    } else {
        pressed.combinedClickable(
            source, LocalIndication.current, enabled = enabled, onClickLabel = onClickLabel, role = role,
            onLongClickLabel = onHold.first, onLongClick = onHold.second, onClick = onClick,
        )
    }
}

/** [toggleable] with the shared ripple and [pressScale]. */
fun Modifier.pressToggleable(
    value: Boolean,
    enabled: Boolean = true,
    role: Role? = null,
    pressedScale: Float = PressScale.Button,
    onValueChange: (Boolean) -> Unit,
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    pressScale(source, pressedScale)
        .toggleable(value, source, LocalIndication.current, enabled = enabled, role = role, onValueChange = onValueChange)
}

/** [selectable] with the shared ripple and [pressScale]. */
fun Modifier.pressSelectable(
    selected: Boolean,
    enabled: Boolean = true,
    role: Role? = null,
    pressedScale: Float = PressScale.Button,
    onClick: () -> Unit,
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    pressScale(source, pressedScale)
        .selectable(selected, source, LocalIndication.current, enabled = enabled, role = role, onClick = onClick)
}

/** A remembered source for controls that draw a background before their clickable. */
@Composable
fun rememberPressSource(): MutableInteractionSource = remember { MutableInteractionSource() }

private data class PressScaleElement(val source: InteractionSource, val pressedScale: Float) :
    ModifierNodeElement<PressScaleNode>() {
    override fun create() = PressScaleNode(source, pressedScale)

    override fun update(node: PressScaleNode) {
        node.pressedScale = pressedScale
        if (node.source != source) {
            node.source = source
            node.listen()
        }
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "pressScale"
        properties["pressedScale"] = pressedScale
    }
}

private class PressScaleNode(var source: InteractionSource, var pressedScale: Float) : Modifier.Node(), LayoutModifierNode {
    private val scale = Animatable(1f)
    private var listening: Job? = null

    override fun onAttach() = listen()

    fun listen() {
        if (!isAttached) return
        listening?.cancel()
        listening = coroutineScope.launch {
            // Reused (lazy lists) or re-attached mid-press: start at rest.
            scale.snapTo(1f)
            val presses = mutableListOf<PressInteraction.Press>()
            var step: Job? = null
            source.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> presses += interaction
                    is PressInteraction.Release -> presses -= interaction.press
                    is PressInteraction.Cancel -> presses -= interaction.press
                    else -> return@collect
                }
                val previous = step
                step = if (presses.isNotEmpty()) {
                    launch {
                        previous?.cancel()
                        scale.animateTo(pressedScale, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessHigh))
                    }
                } else {
                    launch {
                        // Let the dip finish first, so even a quick tap is seen.
                        previous?.join()
                        scale.animateTo(1f, spring(0.8f, Spring.StiffnessMediumLow))
                    }
                }
            }
        }
    }

    override fun onDetach() {
        listening = null
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                val s = scale.value
                scaleX = s
                scaleY = s
            }
        }
    }
}

/**
 * For a full screen drawn over another one. Empty places do not pass taps and drags on to what
 * lies under it, and TalkBack announces [name] and no longer reads the screen below.
 */
fun Modifier.screenOver(name: String): Modifier = semantics { paneTitle = name }.pointerInput(Unit) { }
