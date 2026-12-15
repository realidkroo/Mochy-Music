// MochyHaptics.kt

package com.mochyy.mochymusic.ui.component

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalView
import com.mochyy.mochymusic.constants.HapticStrength

// distinct tactile sensations calibrated for modern lra motors with clean fallbacks on older phones
enum class HapticCue {
    TAP,
    TICK,
    PLAY,
    PAUSE,
    SKIP,
    TOGGLE_ON,
    TOGGLE_OFF,
    LIKE,
    UNLIKE,
    SHEET_OPEN,
    SHEET_CLOSE,
    LONG_PRESS,
    CONFIRM,
    REJECT,
    EDGE_BUMP,
}

// global live snapshot read by both compose controls and non-compose callbacks like studio hold ramp
object MochyHapticsConfig {
    @Volatile var enabled: Boolean = true
    @Volatile var strength: HapticStrength = HapticStrength.GENTLE
}

// provides tactile cues across the whole app and also backs compose's LocalHapticFeedback so every existing haptic obeys the user's toggle and sensitivity
@Stable
class MochyHaptics internal constructor(
    private val view: View?,
) : HapticFeedback {
    private val vibrator: Vibrator? = view?.context?.applicationContext?.resolveVibrator()
    private val hasVibrator: Boolean = vibrator?.hasVibrator() == true
    private val hasAmplitude: Boolean = hasVibrator && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        runCatching { vibrator?.hasAmplitudeControl() == true }.getOrDefault(false)

    // cached primitive capability probe so every tap pays zero binder overhead
    private val supportsBasicPrimitives: Boolean = hasVibrator && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
        runCatching {
            vibrator?.areAllPrimitivesSupported(
                VibrationEffect.Composition.PRIMITIVE_CLICK,
                VibrationEffect.Composition.PRIMITIVE_TICK,
            ) == true
        }.getOrDefault(false)

    private val supportsRichPrimitives: Boolean = supportsBasicPrimitives && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        runCatching {
            vibrator?.areAllPrimitivesSupported(
                VibrationEffect.Composition.PRIMITIVE_THUD,
                VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
            ) == true
        }.getOrDefault(false)

    @Volatile private var lastFiredMs: Long = 0L
    @Volatile private var lastCue: HapticCue? = null
    @Volatile private var previewHoldUntilMs: Long = 0L

    fun play(cue: HapticCue) {
        if (!MochyHapticsConfig.enabled) return
        fire(cue, MochyHapticsConfig.strength, isPreview = false)
    }

    // lets the settings sheet demonstrate gentle vs strong right when the user taps an option
    fun preview(cue: HapticCue, strength: HapticStrength) {
        fire(cue, strength, isPreview = true)
    }

    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        val cue = when (hapticFeedbackType) {
            HapticFeedbackType.LongPress -> HapticCue.LONG_PRESS
            HapticFeedbackType.TextHandleMove,
            HapticFeedbackType.SegmentTick,
            HapticFeedbackType.SegmentFrequentTick -> HapticCue.TICK
            HapticFeedbackType.Confirm -> HapticCue.CONFIRM
            HapticFeedbackType.Reject -> HapticCue.REJECT
            HapticFeedbackType.ToggleOn -> HapticCue.TOGGLE_ON
            HapticFeedbackType.ToggleOff -> HapticCue.TOGGLE_OFF
            HapticFeedbackType.GestureThresholdActivate -> HapticCue.PLAY
            HapticFeedbackType.GestureEnd -> HapticCue.SHEET_CLOSE
            HapticFeedbackType.ContextClick,
            HapticFeedbackType.KeyboardTap,
            HapticFeedbackType.VirtualKey -> HapticCue.TAP
            else -> HapticCue.TAP
        }
        play(cue)
    }

    private fun fire(cue: HapticCue, strength: HapticStrength, isPreview: Boolean) {
        val now = SystemClock.uptimeMillis()
        if (isPreview) {
            // keep a live sensitivity preview from being cut short by the sheet closing right after
            previewHoldUntilMs = now + 120L
        } else {
            if (now < previewHoldUntilMs) return
            val minGap = if (cue == HapticCue.TICK) 8L else 18L
            // stops nested clickables from double-firing on a single tap while letting distinct high-priority cues land cleanly
            if (now - lastFiredMs < minGap && (lastCue == cue || cue == HapticCue.TAP || cue == HapticCue.TICK)) {
                return
            }
        }
        lastFiredMs = now
        lastCue = cue

        val vib = vibrator
        if (hasVibrator && vib != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val played = runCatching {
                val effect = buildEffect(cue, strength) ?: return@runCatching false
                vibrateTouch(vib, effect)
                true
            }.getOrDefault(false)
            if (played) return
        }

        // fallback for phones without a direct vibrator or pre-api-26 devices
        fallbackViewHaptic(cue, strength)
    }

    private fun buildEffect(cue: HapticCue, strength: HapticStrength): VibrationEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        val strong = strength == HapticStrength.STRONG

        if (supportsBasicPrimitives && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return buildPrimitiveEffect(cue, strong)
        }
        if (hasAmplitude) {
            return buildWaveformEffect(cue, strong)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return buildPredefinedEffect(cue, strong)
        }
        val duration = when (cue) {
            HapticCue.TICK -> if (strong) 8L else 5L
            HapticCue.TAP, HapticCue.TOGGLE_OFF, HapticCue.UNLIKE, HapticCue.SHEET_CLOSE -> if (strong) 12L else 7L
            HapticCue.PLAY, HapticCue.PAUSE, HapticCue.SKIP, HapticCue.TOGGLE_ON, HapticCue.SHEET_OPEN, HapticCue.EDGE_BUMP -> if (strong) 18L else 10L
            HapticCue.LIKE, HapticCue.LONG_PRESS, HapticCue.CONFIRM, HapticCue.REJECT -> if (strong) 24L else 14L
        }
        return VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun buildPrimitiveEffect(cue: HapticCue, strong: Boolean): VibrationEffect {
        val click = VibrationEffect.Composition.PRIMITIVE_CLICK
        val tick = VibrationEffect.Composition.PRIMITIVE_TICK
        val thud = if (supportsRichPrimitives && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibrationEffect.Composition.PRIMITIVE_THUD
        } else {
            click
        }
        val lowTick = if (supportsRichPrimitives && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibrationEffect.Composition.PRIMITIVE_LOW_TICK
        } else {
            tick
        }
        val comp = VibrationEffect.startComposition()
        when (cue) {
            HapticCue.TAP -> comp.addPrimitive(tick, if (strong) 0.64f else 0.28f)
            HapticCue.TICK -> comp.addPrimitive(lowTick, if (strong) 0.50f else 0.22f)
            HapticCue.PLAY -> {
                // quick micro-prime into a crisp click so play feels like a mechanical switch clicking home
                comp.addPrimitive(tick, if (strong) 0.52f else 0.22f)
                comp.addPrimitive(click, if (strong) 0.96f else 0.48f, 18)
            }
            HapticCue.PAUSE -> comp.addPrimitive(click, if (strong) 0.84f else 0.40f)
            HapticCue.SKIP -> {
                // directional flick: crisp click followed by a lighter trailing tick
                comp.addPrimitive(click, if (strong) 0.80f else 0.38f)
                comp.addPrimitive(tick, if (strong) 0.54f else 0.24f, 24)
            }
            HapticCue.TOGGLE_ON -> {
                comp.addPrimitive(lowTick, if (strong) 0.50f else 0.22f)
                comp.addPrimitive(click, if (strong) 0.88f else 0.44f, 16)
            }
            HapticCue.TOGGLE_OFF -> comp.addPrimitive(lowTick, if (strong) 0.68f else 0.32f)
            HapticCue.LIKE -> {
                // two-beat heartbeat pulse for liking a track
                comp.addPrimitive(tick, if (strong) 0.72f else 0.34f)
                comp.addPrimitive(thud, if (strong) 1.0f else 0.58f, 54)
            }
            HapticCue.UNLIKE -> comp.addPrimitive(lowTick, if (strong) 0.58f else 0.26f)
            HapticCue.SHEET_OPEN -> comp.addPrimitive(thud, if (strong) 0.78f else 0.36f)
            HapticCue.SHEET_CLOSE -> comp.addPrimitive(lowTick, if (strong) 0.56f else 0.26f)
            HapticCue.LONG_PRESS -> comp.addPrimitive(thud, if (strong) 0.95f else 0.48f)
            HapticCue.CONFIRM -> {
                comp.addPrimitive(tick, if (strong) 0.68f else 0.32f)
                comp.addPrimitive(click, if (strong) 0.96f else 0.48f, 40)
            }
            HapticCue.REJECT -> {
                comp.addPrimitive(thud, if (strong) 0.88f else 0.44f)
                comp.addPrimitive(thud, if (strong) 0.88f else 0.44f, 48)
            }
            HapticCue.EDGE_BUMP -> comp.addPrimitive(thud, if (strong) 0.66f else 0.30f)
        }
        return comp.compose()
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun buildWaveformEffect(cue: HapticCue, strong: Boolean): VibrationEffect = when (cue) {
        HapticCue.TAP -> VibrationEffect.createOneShot(if (strong) 11L else 7L, if (strong) 118 else 40)
        HapticCue.TICK -> VibrationEffect.createOneShot(if (strong) 8L else 5L, if (strong) 84 else 28)
        HapticCue.PLAY -> VibrationEffect.createWaveform(
            if (strong) longArrayOf(0, 8, 16, 16) else longArrayOf(0, 6, 16, 11),
            if (strong) intArrayOf(0, 110, 0, 225) else intArrayOf(0, 36, 0, 88),
            -1,
        )
        HapticCue.PAUSE -> VibrationEffect.createOneShot(if (strong) 15L else 10L, if (strong) 185 else 68)
        HapticCue.SKIP -> VibrationEffect.createWaveform(
            if (strong) longArrayOf(0, 13, 22, 8) else longArrayOf(0, 9, 22, 6),
            if (strong) intArrayOf(0, 175, 0, 108) else intArrayOf(0, 64, 0, 36),
            -1,
        )
        HapticCue.TOGGLE_ON -> VibrationEffect.createWaveform(
            if (strong) longArrayOf(0, 7, 15, 14) else longArrayOf(0, 5, 15, 10),
            if (strong) intArrayOf(0, 96, 0, 200) else intArrayOf(0, 32, 0, 78),
            -1,
        )
        HapticCue.TOGGLE_OFF -> VibrationEffect.createOneShot(if (strong) 12L else 8L, if (strong) 130 else 44)
        HapticCue.LIKE -> VibrationEffect.createWaveform(
            if (strong) longArrayOf(0, 12, 54, 20) else longArrayOf(0, 9, 54, 15),
            if (strong) intArrayOf(0, 160, 0, 245) else intArrayOf(0, 62, 0, 110),
            -1,
        )
        HapticCue.UNLIKE -> VibrationEffect.createOneShot(if (strong) 11L else 7L, if (strong) 115 else 38)
        HapticCue.SHEET_OPEN -> VibrationEffect.createOneShot(if (strong) 16L else 11L, if (strong) 156 else 54)
        HapticCue.SHEET_CLOSE -> VibrationEffect.createOneShot(if (strong) 11L else 7L, if (strong) 105 else 34)
        HapticCue.LONG_PRESS -> VibrationEffect.createOneShot(if (strong) 20L else 14L, if (strong) 210 else 82)
        HapticCue.CONFIRM -> VibrationEffect.createWaveform(
            if (strong) longArrayOf(0, 10, 40, 17) else longArrayOf(0, 8, 40, 12),
            if (strong) intArrayOf(0, 150, 0, 235) else intArrayOf(0, 54, 0, 96),
            -1,
        )
        HapticCue.REJECT -> VibrationEffect.createWaveform(
            if (strong) longArrayOf(0, 17, 46, 17) else longArrayOf(0, 12, 46, 12),
            if (strong) intArrayOf(0, 195, 0, 195) else intArrayOf(0, 72, 0, 72),
            -1,
        )
        HapticCue.EDGE_BUMP -> VibrationEffect.createOneShot(if (strong) 14L else 9L, if (strong) 140 else 46)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun buildPredefinedEffect(cue: HapticCue, strong: Boolean): VibrationEffect {
        val id = when (cue) {
            HapticCue.TICK -> VibrationEffect.EFFECT_TICK
            HapticCue.TAP, HapticCue.TOGGLE_OFF, HapticCue.UNLIKE, HapticCue.SHEET_CLOSE ->
                if (strong) VibrationEffect.EFFECT_CLICK else VibrationEffect.EFFECT_TICK
            HapticCue.PLAY, HapticCue.PAUSE, HapticCue.SKIP, HapticCue.TOGGLE_ON, HapticCue.SHEET_OPEN, HapticCue.EDGE_BUMP ->
                if (strong) VibrationEffect.EFFECT_HEAVY_CLICK else VibrationEffect.EFFECT_CLICK
            HapticCue.LIKE, HapticCue.CONFIRM, HapticCue.REJECT -> VibrationEffect.EFFECT_DOUBLE_CLICK
            HapticCue.LONG_PRESS -> VibrationEffect.EFFECT_HEAVY_CLICK
        }
        return VibrationEffect.createPredefined(id)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun vibrateTouch(vibrator: Vibrator, effect: VibrationEffect) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            TouchAttrs.vibrate(vibrator, effect)
        } else {
            vibrator.vibrate(effect)
        }
    }

    private fun fallbackViewHaptic(cue: HapticCue, strength: HapticStrength) {
        val target = view ?: return
        val strong = strength == HapticStrength.STRONG
        val constant = when (cue) {
            HapticCue.TICK -> HapticFeedbackConstants.CLOCK_TICK
            HapticCue.LONG_PRESS -> HapticFeedbackConstants.LONG_PRESS
            HapticCue.CONFIRM -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
            HapticCue.REJECT -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
            HapticCue.PLAY, HapticCue.PAUSE, HapticCue.SKIP, HapticCue.LIKE ->
                if (strong) HapticFeedbackConstants.VIRTUAL_KEY else HapticFeedbackConstants.KEYBOARD_TAP
            else -> if (strong) HapticFeedbackConstants.KEYBOARD_TAP else HapticFeedbackConstants.CLOCK_TICK
        }
        @Suppress("DEPRECATION")
        target.performHapticFeedback(constant, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private object TouchAttrs {
        private val attrs: VibrationAttributes = VibrationAttributes.Builder()
            .setUsage(VibrationAttributes.USAGE_TOUCH)
            .build()

        fun vibrate(vibrator: Vibrator, effect: VibrationEffect) {
            vibrator.vibrate(effect, attrs)
        }
    }

    companion object {
        val NoOp = MochyHaptics(null)
    }
}

val LocalMochyHaptics = staticCompositionLocalOf { MochyHaptics.NoOp }

@Composable
fun rememberMochyHaptics(): MochyHaptics {
    val view = LocalView.current
    return remember(view) { MochyHaptics(view) }
}

private fun Context.resolveVibrator(): Vibrator? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
}.getOrNull()
