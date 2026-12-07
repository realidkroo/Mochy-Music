// which shelf a module sits on in the module manager, the store and the app graph: what it says it is, else what it adds

package com.mochyy.mochymusic.modules

import com.mochyy.mochymusic.module.MochyModule
import com.mochyy.mochymusic.module.ModuleFeature
import com.mochyy.mochymusic.module.ModuleIdentity
import com.mochyy.mochymusic.module.ServiceIntegrationModule
import com.mochyy.mochymusic.module.bridge.BridgedModule
import com.mochyy.mochymusic.modules.code.CodeSkinModule

enum class ModuleCategory(val wire: String) {
    Looks("looks"),
    Sources("sources"),
    Packs("packs"),
    Integrations("integrations"),
    AudioFx("audio_fx"),
    Minigames("minigames"),
    Lyrics("lyrics"),
    Info("info"),
    Tools("tools"),
    ;

    /** which tile on the module manager hub this category lives under */
    fun onHub(): ModuleCategory = when (this) {
        Lyrics, Info, Tools -> Sources
        else -> this
    }

    companion object {
        // the words makers actually write, so "theme", "skin" or "player" all land on looks
        private val Aliases = mapOf(
            "look" to Looks, "looks" to Looks, "theme" to Looks, "skin" to Looks, "player" to Looks, "players" to Looks,
            "source" to Sources, "sources" to Sources, "audio" to Sources, "stream" to Sources, "catalog" to Sources,
            "pack" to Packs, "packs" to Packs, "modulepack" to Packs,
            "integration" to Integrations, "integrations" to Integrations, "account" to Integrations, "service" to Integrations,
            "audio_fx" to AudioFx, "audiofx" to AudioFx, "fx" to AudioFx, "effects" to AudioFx, "dsp" to AudioFx,
            "minigame" to Minigames, "minigames" to Minigames, "game" to Minigames, "games" to Minigames,
            "lyrics" to Lyrics, "lyric" to Lyrics,
            "info" to Info, "metadata" to Info, "covers" to Info, "canvas" to Info,
            "tool" to Tools, "tools" to Tools, "other" to Tools,
        )

        fun parse(raw: String?): ModuleCategory? {
            val key = raw?.trim()?.lowercase()?.replace(' ', '_')?.replace('-', '_') ?: return null
            return Aliases[key] ?: Aliases[key.replace("_", "")]
        }

        fun fromWire(wire: String?): ModuleCategory? = entries.firstOrNull { it.wire == wire }
    }
}

object ModuleCategories {

    fun of(entry: ModuleEntry): ModuleCategory = of(entry.module)

    fun of(module: MochyModule): ModuleCategory {
        ModuleCategory.parse((module as? ModuleIdentity)?.category)?.let { return it }
        val adds = module.adds
        return when {
            isIntegration(module) -> ModuleCategory.Integrations
            hasSurface(module) -> ModuleCategory.Minigames
            ModuleFeature.AudioSource in adds || ModuleFeature.Catalog in adds -> ModuleCategory.Sources
            ModuleFeature.Look in adds -> ModuleCategory.Looks
            ModuleFeature.AudioProcessor in adds -> ModuleCategory.AudioFx
            ModuleFeature.Lyrics in adds -> ModuleCategory.Lyrics
            ModuleFeature.Metadata in adds || ModuleFeature.Cover in adds || ModuleFeature.Canvas in adds -> ModuleCategory.Info
            else -> ModuleCategory.Tools
        }
    }

    // a bridged module always implements the interface, so only its own flag counts
    private fun isIntegration(module: MochyModule): Boolean = when (module) {
        is BridgedModule -> module.supportsServiceIntegration || ModuleFeature.Integration in module.adds
        else -> module is ServiceIntegrationModule || ModuleFeature.Integration in module.adds
    }

    private fun hasSurface(module: MochyModule): Boolean =
        (module as? CodeSkinModule)?.hasSurface == true || (module as? BridgedModule)?.surface != null
}
