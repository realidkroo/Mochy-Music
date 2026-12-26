// one ball rolled out of a pile and what it's stuck to, sizes and places in dp

package com.mochyy.mochymusic.ui.overlay

internal class StackBall(var x: Float, var y: Float, var r: Float) {
    var vx = 0f
    var vy = 0f
    var angle = 0f
    var spin = 0f

    /** follows the finger instead of falling */
    var held = false

    /** came off a stack, so it won't stick again until someone picks it up */
    var tumbled = false

    /** how long it has been lying around loose */
    var loose = 0f

    /** what holds it to whatever is under it, null while it's free */
    var bond: StackBond? = null

    /** the ball sitting on this one */
    var above: StackBall? = null

    /** which way was up when it stuck, so a face sits straight however far the ball had rolled */
    var upright = 0f

    /** its place in the stack from the bottom, -1 while it's on its own */
    var place = -1

    /** how many are in its stack */
    var tall = 0

    /** where it stood before it came down, so the head keeps its face and hat while it rolls away */
    var lastPlace = -1
    var lastTall = 0

    val mass: Float get() = r * r
    val inverseMass: Float get() = if (held) 0f else 1f / mass
    val inverseInertia: Float get() = if (held) 0f else 2f / (mass * r * r)
}

// one ball pressed onto another: it bends a little like a stiff spring, and lets go when it's bent or pulled too far
internal class StackBond(
    /** the ball below, or null when this one sits on the pill */
    val below: StackBall?,
    /** where they touch, from the lower ball's middle, or along the pill from its left end */
    val lowerX: Float,
    val lowerY: Float,
    /** the same spot from the upper ball's middle */
    val upperX: Float,
    val upperY: Float,
    val restAngle: Float,
) {
    var impulseX = 0f
    var impulseY = 0f
    var twist = 0f

    /** 1 holds as it should, 0 is slush: a stack that got too tall gives way at the bottom */
    var strength = 1f
}

/** a flat topped thing balls can land on, a capsule like the mini player */
internal class StackShelf(var left: Float = 0f, var top: Float = 0f, var right: Float = 0f, var bottom: Float = 0f, var radius: Float = 0f) {
    var solid = false
    val width: Float get() = right - left
}
