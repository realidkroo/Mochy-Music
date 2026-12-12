// SharedPointerInput.kt

package com.mochyy.mochymusic.ui.utils

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputEventHandler
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.unit.IntSize

// like pointerInput, but the layers drawn under this one still get the same touches, compose otherwise hands a touch only to the top sibling it lands on
fun Modifier.pointerInputSharedWithSiblings(key: Any?, block: PointerInputEventHandler): Modifier =
    this then SharedPointerInputElement(key, block)

private class SharedPointerInputElement(
    private val key: Any?,
    private val block: PointerInputEventHandler,
) : ModifierNodeElement<SharedPointerInputNode>() {
    override fun create() = SharedPointerInputNode(block)

    override fun update(node: SharedPointerInputNode) = node.update(block)

    // only a new key restarts the gesture, the same as pointerInput, a fresh lambda on every recomposition mustn't
    override fun equals(other: Any?) = other is SharedPointerInputElement && other.key == key

    override fun hashCode() = key.hashCode()
}

private class SharedPointerInputNode(block: PointerInputEventHandler) : DelegatingNode(), PointerInputModifierNode {
    private val input = delegate(SuspendingPointerInputModifierNode(block))

    fun update(block: PointerInputEventHandler) {
        input.pointerInputEventHandler = block
    }

    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) =
        input.onPointerEvent(pointerEvent, pass, bounds)

    override fun onCancelPointerInput() = input.onCancelPointerInput()

    override fun sharePointerInputWithSiblings() = true
}
