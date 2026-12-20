// MixItModels.kt

package com.mochyy.mochymusic.mixit

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.db.entities.PlaylistTransition

// audio effects a user can put on the outgoing track song 1 or incoming track song 2 inside the mix it transition editor, every entry maps directly onto the crossmix transition audio processor
enum class MixItEffect(
    @StringRes val labelRes: Int,
    @StringRes val shortLabelRes: Int,
    @StringRes val descriptionRes: Int,
    val forOutgoing: Boolean = true,
    val forIncoming: Boolean = true,
    /** Beats the outgoing effect keeps ringing after the window ends (echo/reverb tails). */
    val tailBeats: Int = 0,
) {
    NONE(
        labelRes = R.string.xmix_effect_none,
        shortLabelRes = R.string.xmix_off,
        descriptionRes = R.string.mixit_effect_none_desc,
    ),
    CROSSFADE(
        labelRes = R.string.crossfade,
        shortLabelRes = R.string.mixit_effect_crossfade_short,
        descriptionRes = R.string.mixit_effect_crossfade_desc,
    ),
    ECHO(
        labelRes = R.string.xmix_effect_echo,
        shortLabelRes = R.string.mixit_effect_echo_short,
        descriptionRes = R.string.mixit_effect_echo_desc,
        tailBeats = 10,
    ),
    DUB_ECHO(
        labelRes = R.string.mixit_effect_dub_echo_label,
        shortLabelRes = R.string.mixit_effect_dub_echo_short,
        descriptionRes = R.string.mixit_effect_dub_echo_desc,
        forIncoming = false,
        tailBeats = 12,
    ),
    REVERB(
        labelRes = R.string.xmix_effect_reverb,
        shortLabelRes = R.string.mixit_effect_reverb_short,
        descriptionRes = R.string.mixit_effect_reverb_desc,
        tailBeats = 12,
    ),
    LOW_PASS(
        labelRes = R.string.mixit_effect_low_pass_label,
        shortLabelRes = R.string.mixit_effect_low_pass_short,
        descriptionRes = R.string.mixit_effect_low_pass_desc,
    ),
    HIGH_PASS(
        labelRes = R.string.mixit_effect_high_pass_label,
        shortLabelRes = R.string.mixit_effect_high_pass_short,
        descriptionRes = R.string.mixit_effect_high_pass_desc,
    ),
    BACKSPIN(
        labelRes = R.string.mixit_effect_backspin_label,
        shortLabelRes = R.string.mixit_effect_backspin_short,
        descriptionRes = R.string.mixit_effect_backspin_desc,
        forIncoming = false,
    ),
    TAPE_STOP(
        labelRes = R.string.xmix_effect_tape_stop,
        shortLabelRes = R.string.mixit_effect_tape_stop_short,
        descriptionRes = R.string.mixit_effect_tape_stop_desc,
        forIncoming = false,
    ),
    LOOP_ROLL(
        labelRes = R.string.mixit_effect_loop_roll_label,
        shortLabelRes = R.string.mixit_effect_loop_roll_short,
        descriptionRes = R.string.mixit_effect_loop_roll_desc,
        forIncoming = false,
    ),
    STUTTER_GATE(
        labelRes = R.string.mixit_effect_stutter_gate_label,
        shortLabelRes = R.string.mixit_effect_stutter_gate_short,
        descriptionRes = R.string.mixit_effect_stutter_gate_desc,
        forIncoming = false,
    ),
    RISER(
        labelRes = R.string.mixit_effect_riser_label,
        shortLabelRes = R.string.mixit_effect_riser_short,
        descriptionRes = R.string.mixit_effect_riser_desc,
        forIncoming = false,
        tailBeats = 4,
    ),
    PHASER(
        labelRes = R.string.mixit_effect_phaser_label,
        shortLabelRes = R.string.mixit_effect_phaser_short,
        descriptionRes = R.string.mixit_effect_phaser_desc,
    ),
    LOFI_MELT(
        labelRes = R.string.mixit_effect_lofi_melt_label,
        shortLabelRes = R.string.mixit_effect_lofi_melt_short,
        descriptionRes = R.string.mixit_effect_lofi_melt_desc,
    ),
    ORBIT(
        labelRes = R.string.mixit_effect_orbit_label,
        shortLabelRes = R.string.mixit_effect_orbit_short,
        descriptionRes = R.string.mixit_effect_orbit_desc,
        tailBeats = 6,
    ),
    DAMPEN(
        labelRes = R.string.xmix_effect_far_away,
        shortLabelRes = R.string.mixit_effect_dampen_short,
        descriptionRes = R.string.mixit_effect_dampen_desc,
        forIncoming = false,
        tailBeats = 6,
    );

    /** Plain technical fallback for non-UI consumers; the UI shows [labelRes]. */
    val label: String get() = name

    companion object {
        fun fromName(name: String?): MixItEffect =
            entries.firstOrNull { it.name == name } ?: CROSSFADE

        val outgoingOptions: List<MixItEffect> = entries.filter { it.forOutgoing }
        val incomingOptions: List<MixItEffect> = entries.filter { it.forIncoming }
    }
}

/** How tempos align across a Mix It transition - plain English, no DJ jargon. */
enum class MixItBeatMatchMode(
    @StringRes val labelRes: Int,
    @StringRes val subtitleRes: Int,
) {
    AUTO(
        labelRes = R.string.mixit_bm_auto_label,
        subtitleRes = R.string.mixit_bm_auto_sub,
    ),
    MATCH_OUT(
        labelRes = R.string.mixit_bm_match_out_label,
        subtitleRes = R.string.mixit_bm_match_out_sub,
    ),
    MATCH_IN(
        labelRes = R.string.mixit_bm_match_in_label,
        subtitleRes = R.string.mixit_bm_match_in_sub,
    ),
    OFF(
        labelRes = R.string.mixit_bm_off_label,
        subtitleRes = R.string.mixit_bm_off_sub,
    );

    companion object {
        fun fromName(name: String?): MixItBeatMatchMode =
            entries.firstOrNull { it.name == name } ?: AUTO
    }
}

/** What unconfigured pairs in a Mix It playlist do. */
enum class MixItFallbackMode(
    @StringRes val labelRes: Int,
    @StringRes val descriptionRes: Int,
) {
    APP_DEFAULT(
        labelRes = R.string.mixit_fallback_default_label,
        descriptionRes = R.string.mixit_fallback_default_desc,
    ),
    CROSSMIX(
        labelRes = R.string.transition_crossmix,
        descriptionRes = R.string.mixit_fallback_crossmix_desc,
    ),
    AUTO_CROSSFADE(
        labelRes = R.string.transition_auto,
        descriptionRes = R.string.mixit_fallback_auto_desc,
    ),
    OFF(
        labelRes = R.string.mixit_no_transition,
        descriptionRes = R.string.mixit_fallback_off_desc,
    );

    companion object {
        fun fromName(name: String?): MixItFallbackMode =
            entries.firstOrNull { it.name == name } ?: APP_DEFAULT
    }
}

/** One-tap curated DJ presets so anyone can sound like a pro instantly and tweak from there. */
enum class MixItPreset(
    /** Legacy English title stored in PlaylistTransition.presetName; kept for saved rows and not shown directly in UI. */
    val title: String,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
    val durationBeats: Int,
    val outEffect: MixItEffect,
    val inEffect: MixItEffect,
    val outFadeStart: Float,
    val outFadeEnd: Float,
    val inFadeStart: Float,
    val inFadeEnd: Float,
    val bassSwap: Boolean,
    val swapFrac: Float,
    val beatMatchMode: MixItBeatMatchMode = MixItBeatMatchMode.AUTO,
) {
    SMOOTH_BLEND(
        title = "Smooth Blend",
        titleRes = R.string.mixit_preset_smooth_blend_title,
        subtitleRes = R.string.mixit_preset_smooth_blend_subtitle,
        durationBeats = 12,
        outEffect = MixItEffect.CROSSFADE,
        inEffect = MixItEffect.CROSSFADE,
        outFadeStart = 0.20f,
        outFadeEnd = 0.95f,
        inFadeStart = 0.05f,
        inFadeEnd = 0.80f,
        bassSwap = true,
        swapFrac = 0.50f,
    ),
    CLUB_BASS_SWAP(
        title = "Club Bass Swap",
        titleRes = R.string.mixit_preset_club_bass_swap_title,
        subtitleRes = R.string.mixit_preset_club_bass_swap_subtitle,
        durationBeats = 16,
        outEffect = MixItEffect.CROSSFADE,
        inEffect = MixItEffect.HIGH_PASS,
        outFadeStart = 0.52f,
        outFadeEnd = 0.98f,
        inFadeStart = 0.02f,
        inFadeEnd = 0.48f,
        bassSwap = true,
        swapFrac = 0.50f,
    ),
    ECHO_DROP(
        title = "Echo Drop",
        titleRes = R.string.mixit_preset_echo_drop_title,
        subtitleRes = R.string.mixit_preset_echo_drop_subtitle,
        durationBeats = 8,
        outEffect = MixItEffect.ECHO,
        inEffect = MixItEffect.NONE,
        outFadeStart = 0.55f,
        outFadeEnd = 0.82f,
        inFadeStart = 0.72f,
        inFadeEnd = 0.92f,
        bassSwap = false,
        swapFrac = 0.78f,
    ),
    FILTER_RIDE(
        title = "Filter Ride",
        titleRes = R.string.mixit_preset_filter_ride_title,
        subtitleRes = R.string.mixit_preset_filter_ride_subtitle,
        durationBeats = 16,
        outEffect = MixItEffect.LOW_PASS,
        inEffect = MixItEffect.HIGH_PASS,
        outFadeStart = 0.35f,
        outFadeEnd = 0.98f,
        inFadeStart = 0.05f,
        inFadeEnd = 0.65f,
        bassSwap = true,
        swapFrac = 0.50f,
    ),
    DREAMY_REVERB(
        title = "Dreamy Reverb",
        titleRes = R.string.mixit_preset_dreamy_reverb_title,
        subtitleRes = R.string.mixit_preset_dreamy_reverb_subtitle,
        durationBeats = 16,
        outEffect = MixItEffect.REVERB,
        inEffect = MixItEffect.REVERB,
        outFadeStart = 0.15f,
        outFadeEnd = 0.88f,
        inFadeStart = 0.25f,
        inFadeEnd = 0.92f,
        bassSwap = true,
        swapFrac = 0.55f,
    ),
    VINYL_BACKSPIN(
        title = "Vinyl Backspin",
        titleRes = R.string.mixit_preset_vinyl_backspin_title,
        subtitleRes = R.string.mixit_preset_vinyl_backspin_subtitle,
        durationBeats = 6,
        outEffect = MixItEffect.BACKSPIN,
        inEffect = MixItEffect.NONE,
        outFadeStart = 0.75f,
        outFadeEnd = 0.88f,
        inFadeStart = 0.82f,
        inFadeEnd = 0.92f,
        bassSwap = false,
        swapFrac = 0.85f,
    ),
    TAPE_STOP_DROP(
        title = "Tape Stop",
        titleRes = R.string.mixit_preset_tape_stop_drop_title,
        subtitleRes = R.string.mixit_preset_tape_stop_drop_subtitle,
        durationBeats = 6,
        outEffect = MixItEffect.TAPE_STOP,
        inEffect = MixItEffect.NONE,
        outFadeStart = 0.72f,
        outFadeEnd = 0.88f,
        inFadeStart = 0.84f,
        inFadeEnd = 0.93f,
        bassSwap = false,
        swapFrac = 0.86f,
    ),
    HYPE_LOOP_ROLL(
        title = "Hype Loop Roll",
        titleRes = R.string.mixit_preset_hype_loop_roll_title,
        subtitleRes = R.string.mixit_preset_hype_loop_roll_subtitle,
        durationBeats = 8,
        outEffect = MixItEffect.LOOP_ROLL,
        inEffect = MixItEffect.NONE,
        outFadeStart = 0.82f,
        outFadeEnd = 0.94f,
        inFadeStart = 0.88f,
        inFadeEnd = 0.95f,
        bassSwap = false,
        swapFrac = 0.90f,
    ),
    LOFI_MELT(
        title = "Lo-Fi Melt",
        titleRes = R.string.mixit_preset_lofi_melt_title,
        subtitleRes = R.string.mixit_preset_lofi_melt_subtitle,
        durationBeats = 12,
        outEffect = MixItEffect.LOFI_MELT,
        inEffect = MixItEffect.LOFI_MELT,
        outFadeStart = 0.22f,
        outFadeEnd = 0.95f,
        inFadeStart = 0.12f,
        inFadeEnd = 0.82f,
        bassSwap = true,
        swapFrac = 0.50f,
    ),
    SPATIAL_ORBIT(
        title = "3D Orbit",
        titleRes = R.string.mixit_preset_spatial_orbit_title,
        subtitleRes = R.string.mixit_preset_spatial_orbit_subtitle,
        durationBeats = 16,
        outEffect = MixItEffect.ORBIT,
        inEffect = MixItEffect.ORBIT,
        outFadeStart = 0.25f,
        outFadeEnd = 0.95f,
        inFadeStart = 0.10f,
        inFadeEnd = 0.80f,
        bassSwap = true,
        swapFrac = 0.50f,
    );

    fun applyTo(base: PlaylistTransition, beatMs: Double): PlaylistTransition {
        val targetDuration = (durationBeats * beatMs).toLong().coerceIn(MixItLimits.MinDurationMs, MixItLimits.MaxDurationMs)
        return base.copy(
            durationMs = targetDuration,
            outEffect = outEffect.name,
            inEffect = inEffect.name,
            outFadeStart = outFadeStart,
            outFadeEnd = outFadeEnd,
            inFadeStart = inFadeStart,
            inFadeEnd = inFadeEnd,
            bassSwap = bassSwap,
            swapFrac = swapFrac,
            beatMatchMode = beatMatchMode.name,
            presetName = title,
        )
    }

    companion object {
        fun fromStoredName(name: String?): MixItPreset? =
            entries.firstOrNull { it.title == name }
    }
}

// immutable dsp specification carried by the crossmix plan and the audio processor's script wehn playing a user crafted mix it transition
@Immutable
data class MixItSpec(
    val outEffect: MixItEffect,
    val inEffect: MixItEffect,
    val outFadeStart: Float,
    val outFadeEnd: Float,
    val inFadeStart: Float,
    val inFadeEnd: Float,
    val bassSwap: Boolean,
    val swapFrac: Float,
    val label: String,
    val outVoiceLevel: Float = 1f,
    val outBassLevel: Float = 1f,
    val outInstrumentLevel: Float = 1f,
    val inVoiceLevel: Float = 1f,
    val inBassLevel: Float = 1f,
    val inInstrumentLevel: Float = 1f,
) {
    val tailBeats: Int get() = outEffect.tailBeats

    companion object {
        private fun Float.finiteIn(min: Float, max: Float, fallback: Float): Float =
            if (isFinite()) coerceIn(min, max) else fallback

        fun from(t: PlaylistTransition): MixItSpec {
            val outFx = MixItEffect.fromName(t.outEffect)
            val inFx = MixItEffect.fromName(t.inEffect)
            val oStart = t.outFadeStart.finiteIn(0f, 0.95f, 0.2f)
            val oEnd = t.outFadeEnd.finiteIn(oStart + 0.03f, 1f, 0.95f)
            val iStart = t.inFadeStart.finiteIn(0f, 0.95f, 0.05f)
            val iEnd = t.inFadeEnd.finiteIn(iStart + 0.03f, 1f, 0.8f)
            return MixItSpec(
                outEffect = outFx,
                inEffect = inFx,
                outFadeStart = oStart,
                outFadeEnd = oEnd,
                inFadeStart = iStart,
                inFadeEnd = iEnd,
                bassSwap = t.bassSwap,
                swapFrac = t.swapFrac.finiteIn(0.1f, 0.95f, 0.5f),
                label = t.presetName?.takeIf { it.isNotBlank() } ?: outFx.name,
                outVoiceLevel = t.outVoiceLevel.finiteIn(0f, 1f, 1f),
                outBassLevel = t.outBassLevel.finiteIn(0f, 1f, 1f),
                outInstrumentLevel = t.outInstrumentLevel.finiteIn(0f, 1f, 1f),
                inVoiceLevel = t.inVoiceLevel.finiteIn(0f, 1f, 1f),
                inBassLevel = t.inBassLevel.finiteIn(0f, 1f, 1f),
                inInstrumentLevel = t.inInstrumentLevel.finiteIn(0f, 1f, 1f),
            )
        }
    }
}

object MixItLimits {
    const val MinDurationMs = 500L
    const val MaxDurationMs = 28_000L
    const val DefaultDurationMs = 8_000L
    const val MinTrackMs = 2_000L
    const val MaxAutoSpeedUp = 0.15f
    const val MaxManualSpeedShift = 0.25f
    const val MaxNudgeMs = 200
}
