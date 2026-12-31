// a held thumb as real glass: the control under it is bent towards the rim, its colours come apart at the ends and the light catches the edge

package com.mochyy.mochymusic.ui.component

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** where the glass lies and how it bends, against its height: [bend] is how far the top and foot reach outside, [ends] the same for its sides, below zero stretches what is in there */
internal class Lens(val box: Rect, val amount: Float, val bend: Float, val ends: Float, val shade: Float = 0f, val body: Float = 0f)

/** android 13 and up bend the picture itself, older phones get the drawn one from drawLens */
internal val realLens: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

/** puts the glass [at] says over whatever is drawn after this, and costs nothing while it says none */
internal fun Modifier.heldLens(at: DrawScope.() -> Lens?): Modifier = if (realLens) this then LensElement(at) else this

private data class LensElement(val at: DrawScope.() -> Lens?) : ModifierNodeElement<LensNode>() {
    override fun create() = LensNode(at)

    override fun update(node: LensNode) {
        node.at = at
    }
}

private class LensNode(var at: DrawScope.() -> Lens?) : Modifier.Node(), DrawModifierNode {
    // only made once a finger holds this very control, a page can have thirty of them
    private var layer: GraphicsLayer? = null

    // compiled before the first touch and off the main thread, or the first hold would wait for it
    override fun onAttach() {
        if (realLens && !sharedLens.isInitialized()) coroutineScope.launch(Dispatchers.Default) { sharedLens.value }
    }

    override fun onDetach() {
        layer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        layer = null
    }

    override fun ContentDrawScope.draw() {
        val lens = at()
        if (lens == null || lens.amount < 0.01f || !realLens) {
            drawContent()
            return
        }
        // the glass is bigger than the control, so the layer keeps room for it and its shadow all round
        val room = ceil(LensRoom.toPx())
        val held = layer ?: requireGraphicsContext().createGraphicsLayer().also { layer = it }
        held.record(size = IntSize(ceil(size.width + room * 2f).toInt(), ceil(size.height + room * 2f).toInt())) {
            translate(room, room) { this@draw.drawContent() }
        }
        held.topLeft = IntOffset(-room.roundToInt(), -room.roundToInt())
        held.renderEffect = lensEffect(lens, room, 1.dp.toPx(), LensShadow.toPx())
        drawLayer(held)
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun lensEffect(lens: Lens, room: Float, line: Float, soft: Float) = sharedLens.value.run {
    setAgslUniform("box", lens.box.left + room, lens.box.top + room, lens.box.right + room, lens.box.bottom + room)
    setAgslUniform("bend", lens.ends * lens.box.height * lens.amount, lens.bend * lens.box.height * lens.amount)
    setAgslUniform("amount", lens.amount.coerceAtMost(1f))
    setAgslUniform("shade", lens.shade)
    setAgslUniform("body", lens.body)
    setAgslUniform("line", line)
    setAgslUniform("soft", soft)
    agslRenderEffect(this, "content").asComposeRenderEffect()
}

private val LensRoom = 16.dp
private val LensShadow = 8.dp

// kept as any so android 12 and older never have to know the class behind it
private val sharedLens: Lazy<Any> = lazy { createAgslShader(LENS_AGSL) }

private const val LENS_AGSL = """
uniform shader content;
uniform float4 box;
uniform float2 bend;
uniform float amount;
uniform float shade;
uniform float body;
uniform float line;
uniform float soft;

half4 main(float2 p) {
    float2 middle = (box.xy + box.zw) * 0.5;
    float2 reach = (box.zw - box.xy) * 0.5;
    float round = reach.y;
    float2 from = p - middle;
    float2 out2 = max(abs(from) - reach + round, float2(0.0));
    float far = length(out2);
    float edge = far - round;
    half4 plain = content.eval(p);
    float fall = clamp(1.0 - max(edge, 0.0) / soft, 0.0, 1.0);
    float dark = 0.2 * amount * fall * fall;
    half4 outside = half4(plain.rgb * (1.0 - dark), plain.a + dark * (1.0 - plain.a));
    if (edge > 1.0) return outside;

    float2 normal = far > 0.001 ? out2 / far * sign(from) : float2(0.0);
    float u = clamp(far / round, 0.0, 1.0);
    float side = from.x < 0.0 ? -1.0 : 1.0;
    float goes = min(1.0, 6.0 * content.eval(float2(middle.x + side * (reach.x + line * 2.0), middle.y)).a);
    float near = goes * (1.0 - smoothstep(round * 0.4, round * 0.64, reach.x - abs(from.x)));
    float fold = near * smoothstep(round * 0.4, round * 0.7, abs(from.y));
    float2 pull = normal * bend * (1.0 - sqrt(max(1.0 - u * u, 0.0)));
    pull.x *= bend.x > 0.0 ? 1.0 - goes : 1.0;
    pull.y = mix(pull.y * (1.0 - near), -from.y * 0.42, fold);
    float split = 0.11 * abs(normal.x);
    half4 seen = content.eval(p + pull);
    half4 red = (content.eval(p + pull * (1.0 + split)) + content.eval(p + pull * (1.0 + split * 2.2)) + seen) / 3.0;
    half4 blue = (content.eval(p + pull * (1.0 - split)) + content.eval(p + pull * (1.0 - split * 2.2)) + seen) / 3.0;
    half4 glass = half4(red.r, seen.g, blue.b, 1.0);
    glass.a = max(seen.a, max(glass.r, max(glass.g, glass.b)));

    float down = clamp((p.y - box.y) / (box.w - box.y), 0.0, 1.0);
    float dim = shade * amount * max(1.0 - smoothstep(0.2, 0.55, down), abs(normal.x) * u * u);
    glass.rgb *= 1.0 - dim;
    float veil = body * amount * (1.0 - glass.a);
    glass = half4(glass.rgb + veil, glass.a + veil);

    half4 back = content.eval(p - normal * round * 0.38);
    float flat2 = normal.y * normal.y * (1.0 - smoothstep(0.25, 1.0, abs(from.x) / reach.x));
    float grey = dot(back.rgb, half3(0.3, 0.55, 0.15));
    half3 rim = mix(back.rgb, half3(grey), 0.75 * flat2) * (0.75 + 1.0 * flat2) + 0.09 * normal.y * normal.y;
    rim = mix(rim, glass.rgb * 0.45, goes * normal.x * normal.x);
    float on = (1.0 - smoothstep(line * 0.4, line * 1.3, -edge)) * amount * max(back.a, goes);
    glass = half4(mix(glass.rgb, min(rim, half3(1.0)), on), mix(glass.a, 1.0, on));

    float cover = clamp(0.5 - edge, 0.0, 1.0);
    return mix(outside, glass, cover);
}
"""
