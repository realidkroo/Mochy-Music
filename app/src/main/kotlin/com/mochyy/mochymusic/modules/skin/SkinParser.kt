// turns a manifest's players, font, glass, nav bar, pages and menu rows into a skin, every value checked and kept in range so a typo can't break anything

package com.mochyy.mochymusic.modules.skin

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.module.bridge.shared.SurfaceBridge
import com.mochyy.mochymusic.modules.security.ModuleSanitizer
import com.mochyy.mochymusic.modules.security.ModuleUrlGuard
import com.mochyy.mochymusic.modules.security.SafeAppSettings
import com.mochyy.mochymusic.modules.security.SafeModuleRoutes
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import java.io.File

internal object SkinParser {

    /** null when the manifest brings none of these, or none of them made sense */
    fun parse(
        moduleId: String,
        moduleName: String,
        player: JsonElement?,
        font: JsonElement?,
        pages: JsonElement?,
        files: File?,
        base: String?,
        actions: JsonElement? = null,
        glass: JsonElement? = null,
        players: JsonElement? = null,
        bar: JsonElement? = null,
        mini: JsonElement? = null,
        surface: SurfaceBridge? = null,
        floating: JsonElement? = null,
        background: JsonElement? = null,
        appBackground: JsonElement? = null,
        sheet: JsonElement? = null,
        menu: JsonElement? = null,
        sheets: JsonElement? = null,
        theme: JsonElement? = null,
        lockScreen: JsonElement? = null,
        lockScreens: JsonElement? = null,
        overlay: JsonElement? = null,
        opening: JsonElement? = null,
    ): ModuleSkin? {
        val fromZip = files != null
        val parsedPlayers = SkinPlayerParser.players(player, players, moduleName, fromZip = fromZip)
        val parsedLockScreens = SkinPlayerParser.lockScreens(lockScreen, lockScreens, moduleName, fromZip = fromZip)
        // a font has to be a file on the phone, so only a zip can bring one
        val parsedFont = (font as? JsonObject)?.let(::font)?.takeIf { fromZip }
        val parsedPages = (pages as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let { o -> page(o, fromZip = fromZip) } }.distinctBy { it.id }.take(MaxPages)
        val parsedActions = (actions as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::action) }.take(MaxActions)
        // a shader is code the gpu runs, so it only comes as a file in a zip, the same as a font
        val parsedGlass = (glass as? JsonObject)?.let(::glass)?.takeIf { fromZip }
        val parsedBar = (bar as? JsonObject)?.let { SkinBarParser.bar(it, fromZip = fromZip) }
        val parsedMini = (mini as? JsonObject)?.let { SkinPlayerParser.mini(it, moduleName, fromZip = fromZip) }
        // a slimmer or wider pill than mochy's own 64dp with 24dp sides
        val parsedMiniPill = (mini as? JsonObject)?.takeIf { it["height"] != null || it["side"] != null }?.let(::miniPill)
        // a sideways phone or a tablet gets them only when the look says so, mochy's wide bar has both otherwise
        val wideBar = (bar as? JsonObject)?.takeIf { parsedBar != null }?.laidOver("wide")
        fun miniOn(part: String) = (mini as? JsonObject)?.let { it.laidOver(part) ?: it }
            ?.let { o -> SkinPlayerParser.mini(o, moduleName, fromZip = fromZip)?.let { SkinMini(it, miniPill(o)) } }
            .takeIf { wideBar != null }
        val parsedFloating = SkinExtrasParser.floating(floating)
        val parsedSheet = SkinExtrasParser.sheetStyle(sheet)
        val parsedAppBg = SkinExtrasParser.appBackground(appBackground ?: background, fromZip, ::pageBackground)
        val parsedMenuStyle = SkinExtrasParser.menuStyle(menu)
        // "sheets": { "eq": { "look": "own", "blocks": [...] } }, each by an id the callers name
        val parsedSheets = (sheets as? JsonObject).orEmpty().entries
            .mapNotNull { (id, o) -> id.trim().lowercase().takeIf { PageId.matches(it) }?.let { key -> (o as? JsonObject)?.let { SkinPlayerParser.sheet(key, it, moduleName, fromZip) } } }
            .distinctBy { it.id }
            .take(MaxSheets)
        val parsedTheme = SkinThemeParser.theme(theme, fromZip)
        val parsedOverlay = SkinOverlayParser.overlay(overlay, fromZip)
        val parsedOpening = SkinOpeningParser.opening(opening, fromZip)
        if (parsedPlayers.isEmpty() && parsedLockScreens.isEmpty() && parsedFont == null && parsedPages.isEmpty() && parsedActions.isEmpty() &&
            parsedGlass == null && parsedBar == null && parsedMini == null &&
            parsedFloating == null && parsedSheet == null && parsedAppBg == null && parsedMenuStyle == null && parsedSheets.isEmpty() &&
            parsedTheme == null && parsedOverlay == null && parsedOpening == null
        ) return null
        return ModuleSkin(
            moduleId = moduleId,
            moduleName = moduleName,
            players = parsedPlayers,
            lockScreens = parsedLockScreens,
            font = parsedFont,
            pages = parsedPages,
            files = files,
            base = base,
            actions = parsedActions,
            glass = parsedGlass,
            bar = parsedBar,
            barSource = (bar as? JsonObject)?.takeIf { parsedBar != null },
            mini = parsedMini,
            miniPill = parsedMiniPill,
            wideBarSource = wideBar,
            wideMini = miniOn("wide"),
            sideMini = miniOn("beside"),
            surface = surface,
            floating = parsedFloating,
            sheet = parsedSheet,
            appBackground = parsedAppBg,
            menuStyle = parsedMenuStyle,
            sheets = parsedSheets,
            theme = parsedTheme,
            overlay = parsedOverlay,
            opening = parsedOpening,
        )
    }

    private fun miniPill(o: JsonObject) = SkinMiniPill(
        height = (o.float("height") ?: 64f).coerceIn(44f, 72f).dp,
        side = (o.float("side") ?: 24f).coerceIn(8f, 160f).dp,
        widest = o.float("widest")?.coerceIn(240f, 1200f)?.dp,
        lead = if (o["lead"] == null) 0.dp else (o.float("leadWidth") ?: 120f).coerceIn(0f, 400f).dp,
    )

    // ---- the bottom bar's glass -----------------------------------------------------------------

    private fun glass(o: JsonObject): SkinGlass? {
        val shader = o.string("shader")?.takeIf { name -> ShaderKinds.any { name.endsWith(it, ignoreCase = true) } } ?: return null
        val change = glassChange(o)
        val blurKey = o.string("blur")?.trim()?.takeIf { it.startsWith("$") }?.removePrefix("$")?.takeIf { it.isNotBlank() }?.take(60)
        val blurBy = o.string("blurBy")?.trim()?.removePrefix("$")?.takeIf { it.isNotBlank() }?.take(60)
        val blurRangeArr = o["blurRange"] as? JsonArray
        val blurRange = if (blurRangeArr != null && blurRangeArr.size >= 2) {
            val a = (blurRangeArr[0] as? JsonPrimitive)?.contentOrNull?.toFloatOrNull()?.coerceIn(0f, 40f)
            val b = (blurRangeArr[1] as? JsonPrimitive)?.contentOrNull?.toFloatOrNull()?.coerceIn(0f, 40f)
            if (a != null && b != null) a to b else null
        } else null
        // a glass that draws its own edge can turn off mochy's hairline and shadow, or the bars get two edges
        return SkinGlass(
            shader = shader,
            blurDp = change.blurDp ?: 6f,
            marginDp = change.marginDp ?: 16f,
            uniforms = change.uniforms,
            outline = o.bool("outline") ?: true,
            shadow = o.bool("shadow") ?: true,
            fallback = glassFallback(o["fallback"]),
            bindings = shaderUniformBindings(o["uniforms"], MochyUniforms),
            blurKey = blurKey,
            blurRange = blurRange,
            blurBy = blurBy,
            buttons = glassPart(o["buttons"]),
            popups = glassPart(o["popups"]),
            tabs = glassPart(o["tabs"]),
            press = (o["press"] as? JsonObject)?.let { press ->
                GlassPress(
                    swell = (press.float("swell") ?: 0.09f).coerceIn(0f, 0.4f),
                    light = (press.float("light") ?: 0f).coerceIn(0f, 1f),
                    lamp = (press.float("lamp") ?: 0f).coerceIn(0f, 0.6f),
                    condition = press.string("when")?.let(SkinAnimationParser::condition),
                )
            },
        )
    }

    // true, or a setting's key like "liquidButtons" or "glassLook=clear"; left out, that part keeps its own look
    private fun glassPart(element: JsonElement?): SkinCondition? {
        val raw = (element as? JsonPrimitive)?.contentOrNull?.trim()?.removePrefix("$") ?: return null
        return when (raw.lowercase()) {
            "", "false" -> null
            "true" -> Always
            else -> SkinAnimationParser.condition(raw)
        }
    }

    // holds for every module, there's no setting with this name
    private val Always = SkinCondition(key = "", value = null, negate = true)

    // "fallback": "#99131313" or { "tint": "#88131313", "rim": "#40FFFFFF", "sheen": 0.12 } for api 24-28 or blur-off
    private fun glassFallback(element: JsonElement?): SkinGlassFallback? = when (element) {
        is JsonPrimitive -> {
            val raw = element.contentOrNull?.trim()
            if (raw.isNullOrEmpty() || raw.equals("frosted", ignoreCase = true) || raw.equals("false", ignoreCase = true)) null
            else skinColor(raw)?.let { SkinGlassFallback(tint = it) }
        }
        is JsonObject -> {
            val tint = skinColor(element.string("tint") ?: element.string("color"))
            val rim = skinColor(element.string("rim") ?: element.string("outlineColor"))
            val sheen = (element.float("sheen") ?: 0.08f).coerceIn(0f, 0.4f)
            if (tint == null && rim == null && element["sheen"] == null) null else SkinGlassFallback(tint, rim, sheen)
        }
        else -> null
    }

    /** a blur, a margin and uniforms, as the glass and a setting's option both write them; mochy's own uniforms can't be set this way */
    fun glassChange(o: JsonObject): GlassChange = GlassChange(
        blurDp = o.float("blur")?.coerceIn(0f, 40f),
        marginDp = o.float("margin")?.coerceIn(0f, 64f),
        uniforms = shaderUniforms(o["uniforms"], MochyUniforms),
    )

    // "scope": "app" puts the font everywhere; left out, it stays on the module's player
    private fun font(o: JsonObject): SkinFont? = o.string("regular")?.let {
        SkinFont(regular = it, bold = o.string("bold"), wholeApp = o.string("scope")?.lowercase() == "app")
    }

    // ---- pages --------------------------------------------------------------------------------

    private fun page(o: JsonObject, fromZip: Boolean): SkinPage? {
        val id = o.string("id")?.lowercase()?.takeIf { PageId.matches(it) } ?: return null
        val blocks = pageBlocks(o["blocks"], fromZip, depth = 0)
        if (blocks.isEmpty()) return null
        val bgRaw = o["background"]
        val bgObjects = when (bgRaw) {
            is JsonArray -> bgRaw.mapNotNull { it as? JsonObject }.take(MaxPageLayers + 1)
            is JsonObject -> listOf(bgRaw)
            else -> emptyList()
        }
        val mainBg = bgObjects.firstOrNull()?.let { pageBackground(it, fromZip) }
        val extraLayers = bgObjects.drop(1).mapNotNull { layerObj ->
            pageBackground(layerObj, fromZip)?.let { PageBgLayer(it, (layerObj.float("opacity") ?: 1f).coerceIn(0.05f, 1f)) }
        } + (o["layers"] as? JsonArray).orEmpty().take(MaxPageLayers).mapNotNull { item ->
            val layerObj = item as? JsonObject ?: return@mapNotNull null
            pageBackground(layerObj, fromZip)?.let { PageBgLayer(it, (layerObj.float("opacity") ?: 1f).coerceIn(0.05f, 1f)) }
        }
        return SkinPage(
            id = id,
            title = o.string("title")?.take(60) ?: id,
            blocks = blocks,
            inSettings = o.bool("inSettings") ?: o.bool("settings") ?: false,
            subtitle = o.string("subtitle")?.take(80),
            icon = o.string("icon"),
            background = mainBg,
            replaces = replaces(o["replaces"] ?: o["takeover"]),
            condition = o.string("when")?.let(SkinAnimationParser::condition),
            size = SkinSize.of(o),
            header = o.bool("header") ?: true,
            layers = extraLayers.take(MaxPageLayers),
            edgeToEdge = o.bool("edgeToEdge") ?: o.bool("fullBleed") ?: false,
            pullZoom = o.string("overscroll")?.lowercase() == "zoom",
            side = (o.float("side") ?: 16f).coerceIn(0f, 40f).dp,
            topBlur = when (o.bool("topBlur")) {
                true -> TopBlur
                false -> 0f
                null -> (o.float("topBlur") ?: 0f).coerceIn(0f, 60f)
            },
            shelves = (o["shelves"] as? JsonObject)?.let(SkinLibraryParser::shelves) ?: ShelfLook(),
        )
    }

    // "album" or ["local_playlist", "online_playlist"]: the names of mochy's pages this one opens in place of
    // read raw, since "" is a real answer here: show no note at all when there's nothing
    private fun emptyNote(o: JsonObject): String? = (o["empty"] as? JsonPrimitive)?.contentOrNull?.take(80)

    // "labels": { "topPicks": "Picks for you" }: a block's headings in the module's own words, plain text only, short and few
    private fun pageLabels(o: JsonObject): Map<String, String> =
        (o["labels"] as? JsonObject).orEmpty().entries
            .filter { (key, _) -> LabelKey.matches(key) }
            .mapNotNull { (key, value) -> (value as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }?.let { key to it.take(60) } }
            .take(24)
            .toMap()

    private fun replaces(element: JsonElement?): List<String> {
        val list = (element as? JsonArray)?.toList() ?: listOfNotNull(element)
        return list.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase()?.takeIf { name -> PageName.matches(name) } }.distinct().take(MaxReplaces)
    }

    private fun pageBlocks(element: JsonElement?, fromZip: Boolean, depth: Int, inCard: Boolean = false): List<PageBlock> =
        (element as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let { o -> conditionalPageBlock(o, fromZip, depth, inCard) } }.take(MaxPageBlocks)

    private fun conditionalPageBlock(o: JsonObject, fromZip: Boolean, depth: Int, inCard: Boolean): PageBlock? {
        val inner = pageBlock(o, fromZip, depth, inCard) ?: return null
        val condition = o.string("when")?.let(SkinAnimationParser::condition) ?: return inner
        return PageBlock.Conditional(inner, condition)
    }

    // { "type": "shader", "shader": "page.agsl", "fallback": ["#101020", "#000000"] } or an image, live cover, ambient, or colours
    internal fun pageBackground(o: JsonObject, fromZip: Boolean): PageBackground? {
        val colors = pageColors(o)
        val gradient = SkinExtrasParser.gradientKind(o.string("gradient"))
        return when (o.string("type")?.lowercase()?.replace("_", "")?.replace("-", "")) {
            "image", "picture" -> o.string("image")?.let {
                PageBackground.Picture(it, (o.float("blur") ?: 0f).coerceIn(0f, 60f), (o.float("dim") ?: 0.35f).coerceIn(0f, 0.9f))
            }
            "subjectcover", "cover", "blurredcover" -> PageBackground.SubjectCover(
                blur = (o.float("blur") ?: 36f).coerceIn(0f, 60f),
                dim = (o.float("dim") ?: 0.45f).coerceIn(0f, 0.9f),
            )
            "playingcover", "nowplayingcover", "currentcover" -> PageBackground.PlayingCover(
                blur = (o.float("blur") ?: 36f).coerceIn(0f, 60f),
                dim = (o.float("dim") ?: 0.45f).coerceIn(0f, 0.9f),
            )
            "ambient" -> PageBackground.Ambient(dim = (o.float("dim") ?: 0.3f).coerceIn(0f, 0.9f))
            "palette", "subjectpalette", "artworkpalette" -> PageBackground.SubjectPalette(wash = (o.float("wash") ?: 0.85f).coerceIn(0.2f, 1f))
            "shader" -> pageShader(o, fromZip)?.let { PageBackground.Shader(it, colors.ifEmpty { listOf(SkinColor.Fixed(Color.Black)) }) }
                ?: colors.takeIf { it.isNotEmpty() }?.let { PageBackground.Fill(it, gradient) }
            else -> colors.takeIf { it.isNotEmpty() }?.let { PageBackground.Fill(it, gradient) }
        }
    }

    // "colors": [...] or one "color" (a shader's "fallback" reads the same way)
    private fun pageColors(o: JsonObject): List<SkinColor> {
        val list = (o["colors"] as? JsonArray) ?: (o["fallback"] as? JsonArray)
        return list?.mapNotNull { skinColor((it as? JsonPrimitive)?.content) }?.take(6)
            ?: listOfNotNull(skinColor(o.string("color") ?: o.string("fallback")))
    }

    // a shader is code the gpu runs, so it only comes as a file in a zip
    private fun pageShader(o: JsonObject, fromZip: Boolean): SkinShaderSource? {
        if (!fromZip) return null
        val file = o.string("shader")?.takeIf { name -> ShaderKinds.any { name.endsWith(it, ignoreCase = true) } } ?: return null
        return SkinShaderSource(file, shaderUniforms(o["uniforms"], PageUniforms))
    }

    private fun pageGlass(o: JsonObject): Float? = when (val g = o["glass"]) {
        is JsonPrimitive -> if (g.content.equals("true", ignoreCase = true)) DefaultCardGlass else g.content.toFloatOrNull()
        is JsonObject -> g.float("blur") ?: DefaultCardGlass
        else -> null
    }?.coerceIn(0f, 60f)

    private fun pageBlock(o: JsonObject, fromZip: Boolean, depth: Int, inCard: Boolean): PageBlock? = when (val type = o.string("type")?.lowercase()?.replace("_", "")?.replace("-", "")) {
        "heading" -> o.string("text")?.take(120)?.let {
            PageBlock.Heading(it, (o.float("size") ?: 22f).coerceIn(12f, 40f), skinWeight(o.string("weight")) ?: FontWeight.Bold)
        }
        "text" -> o.string("text")?.take(2000)?.let(PageBlock::Paragraph)
        "image" -> o.string("image")?.let {
            PageBlock.Picture(it, (o.float("height") ?: 160f).coerceIn(40f, 400f).dp, (o.float("corner") ?: 16f).coerceIn(0f, 80f).dp)
        }
        "button", "actionbutton" -> {
            val text = o.string("text")?.take(60)
            val link = o.string("link")?.takeIf { ModuleUrlGuard.isSafeRemoteUrl(it) }
            val hasRichProps = o["sheet"] != null || o["sheetPage"] != null || o["route"] != null || o["page"] != null ||
                o["search"] != null || o["action"] != null || o["seek"] != null || o["seekBy"] != null ||
                o["toggle"] != null || o["set"] != null ||
                o["toggleSetting"] != null || o["setSetting"] != null ||
                o["icon"] != null || o["glass"] != null ||
                o["colors"] != null || o["color"] != null || o["filled"] != null || o["corner"] != null
            when {
                text == null -> null
                link != null && !hasRichProps && type == "button" -> PageBlock.Button(text, link)
                else -> actionTarget(o)?.let { target ->
                    PageBlock.ActionButton(
                        text = text,
                        target = target,
                        icon = o.string("icon"),
                        filled = o.bool("filled") ?: true,
                        colors = pageColors(o),
                        corner = (o.float("corner") ?: 24f).coerceIn(0f, 50f).dp,
                        glass = pageGlass(o),
                    )
                }
            }
        }
        "divider" -> PageBlock.Divider
        "space" -> PageBlock.Space((o.float("size") ?: 16f).coerceIn(0f, 120f).dp)
        "song" -> ModuleSanitizer.safeNavArg(o.string("id"))?.let { PageBlock.Song(it, o.string("title")?.take(80) ?: it, o.string("artist")?.take(80)) }
        "playlist" -> ModuleSanitizer.safeNavArg(o.string("id"))?.let { PageBlock.Playlist(it, o.string("title")?.take(80) ?: it, o.string("subtitle")?.take(80)) }
        "album" -> ModuleSanitizer.safeNavArg(o.string("id"))?.let { PageBlock.Album(it, o.string("title")?.take(80) ?: it, o.string("subtitle")?.take(80)) }
        "artist" -> ModuleSanitizer.safeNavArg(o.string("id"))?.let { PageBlock.Artist(it, o.string("title")?.take(80) ?: it) }
        "search" -> o.string("query")?.take(120)?.let { PageBlock.Search(it, o.string("title")?.take(80) ?: it) }
        "setting" -> o.string("key")?.take(60)?.let { key ->
            val style = o.string("style")?.lowercase()?.takeIf { it in setOf("default", "segmented", "grouped") } ?: "default"
            PageBlock.Setting(key, style)
        }
        "settings", "settinggroup" -> settingRows(o["keys"] ?: o["rows"]).takeIf { it.isNotEmpty() }?.let { PageBlock.SettingGroup(o.string("title")?.take(60), it) }
        // container blocks enforce a strict depth cap, and cards cannot hold nested cards
        "card", "box", "panel" -> if (inCard || depth >= MaxPageDepth) null else pageBlocks(o["blocks"], fromZip, depth + 1, inCard = true).takeIf { it.isNotEmpty() }?.let { inside ->
            PageBlock.Card(
                blocks = inside,
                colors = pageColors(o),
                glass = pageGlass(o),
                corner = (o.float("corner") ?: 22f).coerceIn(0f, 80f).dp,
                padding = (o.float("padding") ?: 16f).coerceIn(0f, 60f).dp,
                progressive = SkinExtrasParser.blurDirection(o.string("progressive") ?: (o["glass"] as? JsonObject)?.string("progressive")),
                stroke = o.float("stroke")?.coerceIn(0.5f, 6f)?.dp,
                strokeColor = skinColor(o.string("strokeColor")),
                target = actionTarget(o),
            )
        }
        "row" -> if (depth >= MaxPageDepth) null else pageBlocks(o["blocks"], fromZip, depth + 1, inCard = inCard).takeIf { it.isNotEmpty() }?.let { inside ->
            PageBlock.Row(inside.take(MaxRowBlocks), (o.float("gap") ?: 10f).coerceIn(0f, 40f).dp)
        }
        "column" -> if (depth >= MaxPageDepth) null else pageBlocks(o["blocks"], fromZip, depth + 1, inCard = inCard).takeIf { it.isNotEmpty() }?.let { inside ->
            PageBlock.Column(inside, (o.float("gap") ?: 10f).coerceIn(0f, 40f).dp)
        }
        "stack" -> if (depth >= MaxPageDepth) null else pageBlocks(o["blocks"], fromZip, depth + 1, inCard = inCard).takeIf { it.isNotEmpty() }?.let { inside ->
            PageBlock.Stack(inside, stackAlign(o.string("align")), o.float("height")?.coerceIn(40f, 600f)?.dp)
        }
        "blur" -> PageBlock.Blur(
            radius = (o.float("radius") ?: o.float("blur") ?: DefaultCardGlass).coerceIn(1f, 60f),
            direction = SkinExtrasParser.blurDirection(o.string("direction") ?: o.string("progressive")),
            ramp = (o.float("ramp") ?: 1f).coerceIn(0.1f, 1f),
            colors = pageColors(o),
            height = (o.float("height") ?: 80f).coerceIn(16f, 400f).dp,
            corner = (o.float("corner") ?: 20f).coerceIn(0f, 80f).dp,
            steps = (o.float("steps")?.toInt() ?: 5).coerceIn(2, 8),
        )
        "shader" -> pageShader(o, fromZip)?.let {
            PageBlock.Shader(
                program = it,
                height = (o.float("height") ?: 180f).coerceIn(24f, 800f).dp,
                corner = (o.float("corner") ?: 22f).coerceIn(0f, 120f).dp,
                fallback = skinColor(o.string("fallback")),
            )
        }
        "cover" -> PageBlock.Cover(
            height = (o.float("height") ?: 240f).coerceIn(40f, 600f).dp,
            corner = (o.float("corner") ?: 20f).coerceIn(0f, 300f).dp,
            circle = o.string("shape")?.lowercase() == "circle",
        )
        "artistbanner" -> PageBlock.ArtistBanner(
            artistId = ModuleSanitizer.safeNavArg(o.string("artistId") ?: o.string("id")),
            height = (o.float("height") ?: 320f).coerceIn(160f, 520f).dp,
            corner = (o.float("corner") ?: 24f).coerceIn(0f, 48f).dp,
            edgeBlur = o.bool("edgeBlur") ?: o.bool("blur") ?: true,
            motion = o.bool("motion") ?: true,
            showAvatar = o.bool("showAvatar") ?: o.bool("avatar") ?: true,
            showLogo = o.bool("showLogo") ?: o.bool("logo") ?: true,
            showStats = o.bool("showStats") ?: o.bool("stats") ?: true,
            showActions = o.bool("showActions") ?: o.bool("actions") ?: true,
            scrim = (o.float("scrim") ?: 0.25f).coerceIn(0f, 0.85f),
        )
        "bio", "about" -> PageBlock.Bio(
            maxLines = (o.float("maxLines")?.toInt() ?: 4).coerceIn(1, 20),
            expandable = o.bool("expandable") ?: true,
            title = o.string("title")?.take(60),
        )
        "songs", "tracks" -> PageBlock.Songs(
            limit = (o.float("limit")?.toInt() ?: MaxSongs).coerceIn(1, MaxSongs),
            numbers = o.bool("numbers") ?: false,
            covers = o.bool("covers") ?: true,
            corner = (o.float("corner") ?: 8f).coerceIn(0f, 30f).dp,
            source = SkinExtrasParser.songSource(o.string("source")),
            layout = SkinExtrasParser.mediaListLayout(o.string("layout")),
            searchable = o.bool("searchable") ?: o.bool("search") ?: false,
            showMenu = o.bool("showMenu") ?: o.bool("menu") ?: true,
            empty = emptyNote(o),
            glass = pageGlass(o),
            cleanDividers = o.bool("cleanDividers") ?: o.bool("clean") ?: false,
        )
        "playlists" -> PageBlock.Playlists(
            source = SkinExtrasParser.playlistSource(o.string("source")),
            layout = SkinExtrasParser.mediaListLayout(o.string("layout")),
            limit = (o.float("limit")?.toInt() ?: 30).coerceIn(1, 100),
            columns = (o.float("columns")?.toInt() ?: 2).coerceIn(2, 4),
            covers = o.bool("covers") ?: true,
            corner = (o.float("corner") ?: 14f).coerceIn(0f, 32f).dp,
            showCount = o.bool("showCount") ?: true,
            showMenu = o.bool("showMenu") ?: o.bool("menu") ?: true,
            empty = emptyNote(o),
        )
        "albums" -> PageBlock.Albums(
            source = SkinExtrasParser.mediaSource(o.string("source")),
            layout = SkinExtrasParser.mediaListLayout(o.string("layout"), default = MediaListLayout.Row),
            limit = (o.float("limit")?.toInt() ?: 20).coerceIn(1, 100),
            columns = (o.float("columns")?.toInt() ?: 2).coerceIn(2, 4),
            corner = (o.float("corner") ?: 14f).coerceIn(0f, 32f).dp,
            showMenu = o.bool("showMenu") ?: o.bool("menu") ?: true,
            empty = emptyNote(o),
            cards = o.bool("cards") ?: true,
        )
        "artists" -> PageBlock.Artists(
            source = SkinExtrasParser.mediaSource(o.string("source")),
            layout = SkinExtrasParser.mediaListLayout(o.string("layout"), default = MediaListLayout.Row),
            limit = (o.float("limit")?.toInt() ?: 20).coerceIn(1, 100),
            columns = (o.float("columns")?.toInt() ?: 3).coerceIn(2, 4),
            empty = emptyNote(o),
        )
        "nowplaying" -> PageBlock.NowPlaying(
            glass = pageGlass(o),
            corner = (o.float("corner") ?: 22f).coerceIn(0f, 40f).dp,
            showControls = o.bool("showControls") ?: o.bool("controls") ?: true,
            showLyrics = o.bool("showLyrics") ?: o.bool("lyrics") ?: false,
        )
        "lyrics" -> PageBlock.Lyrics(
            height = (o.float("height") ?: 200f).coerceIn(60f, 520f).dp,
            size = (o.float("size") ?: 15f).coerceIn(10f, 36f).sp,
            color = skinColor(o.string("color")) ?: SkinColor.Ink,
            active = skinColor(o.string("active")),
            blur = (o.float("blur") ?: 0f).coerceIn(0f, 20f),
            sweep = o.bool("sweep") ?: true,
            seek = o.bool("seek") ?: true,
            flow = o.string("style")?.lowercase() != "expressive",
            translation = o.bool("translation") ?: false,
        )
        "settingssearch" -> PageBlock.SettingsSearch(
            placeholder = o.string("placeholder")?.take(60),
            glass = pageGlass(o),
            corner = (o.float("corner") ?: 22f).coerceIn(0f, 40f).dp,
        )
        "settingscategories" -> {
            val cats = (o["categories"] as? JsonArray).orEmpty()
                .mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase()?.take(40) }
                .distinct()
                .take(16)
            PageBlock.SettingsCategories(
                layout = SkinExtrasParser.mediaListLayout(o.string("layout")),
                categories = cats,
                columns = (o.float("columns")?.toInt() ?: 2).coerceIn(2, 3),
                glass = pageGlass(o),
                colors = pageColors(o),
                corner = (o.float("corner") ?: 22f).coerceIn(0f, 40f).dp,
            )
        }
        "appsetting", "appsettings" -> {
            val setting = SafeAppSettings.find(o.string("key") ?: o.string("setting"))
            val category = SafeAppSettings.normalizeCategory(o.string("category"))
            if (setting != null || category != null) {
                PageBlock.AppSetting(
                    settingKey = setting?.id,
                    category = if (setting == null) category else null,
                    glass = pageGlass(o),
                    corner = (o.float("corner") ?: 20f).coerceIn(0f, 40f).dp,
                )
            } else null
        }
        "settingslink" -> {
            val target = SafeModuleRoutes.sanitize(o.string("target") ?: o.string("route"))?.takeIf(SafeModuleRoutes::isSafeSettingsRoute)
            target?.let {
                PageBlock.SettingsLink(
                    target = it,
                    title = o.string("title")?.take(60),
                    subtitle = o.string("subtitle")?.take(100),
                    icon = o.string("icon"),
                    glass = pageGlass(o),
                    corner = (o.float("corner") ?: 22f).coerceIn(0f, 40f).dp,
                )
            }
        }
        "modulesettingspages", "modulepages" -> PageBlock.ModuleSettingsPages(
            glass = pageGlass(o),
            corner = (o.float("corner") ?: 22f).coerceIn(0f, 40f).dp,
        )
        "searchbar" -> PageBlock.SearchBar(
            placeholder = o.string("placeholder")?.take(60),
            glass = pageGlass(o),
            corner = (o.float("corner") ?: 24f).coerceIn(0f, 40f).dp,
        )
        "speeddial", "pinned", "quickpicks" -> PageBlock.SpeedDial(
            layout = SkinExtrasParser.mediaListLayout(o.string("layout"), default = MediaListLayout.Grid),
            columns = (o.float("columns")?.toInt() ?: 3).coerceIn(2, 4),
            limit = (o.float("limit")?.toInt() ?: 9).coerceIn(1, 24),
            corner = (o.float("corner") ?: 14f).coerceIn(0f, 32f).dp,
            gap = (o.float("gap") ?: 10f).coerceIn(0f, 40f).dp,
            empty = emptyNote(o),
        )
        "stats", "listeningstats" -> PageBlock.Stats(
            glass = pageGlass(o),
            corner = (o.float("corner") ?: 22f).coerceIn(0f, 40f).dp,
            showLibrary = o.bool("showLibrary") ?: true,
        )
        "tabs", "segmented" -> {
            val key = (o.string("key") ?: o.string("setting"))?.take(60)
            val items = (o["tabs"] as? JsonArray ?: o["items"] as? JsonArray).orEmpty().mapNotNull { el ->
                when (el) {
                    is JsonPrimitive -> el.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }?.let { v -> v.take(40) to v.replaceFirstChar { it.uppercase() }.take(30) }
                    is JsonObject -> {
                        val v = el.string("value")?.take(40) ?: el.string("id")?.take(40) ?: return@mapNotNull null
                        val l = el.string("label")?.take(30) ?: el.string("title")?.take(30) ?: v
                        v to l
                    }
                    else -> null
                }
            }.distinctBy { it.first }.take(8)
            if (key != null && items.size >= 2) {
                PageBlock.Tabs(key, items, glass = pageGlass(o), corner = (o.float("corner") ?: 20f).coerceIn(0f, 40f).dp)
            } else null
        }
        "homefeed", "feed" -> PageBlock.HomeFeed(
            heroFirst = o.bool("heroFirst") ?: o.bool("hero") ?: true,
            quickPicksRows = (o.float("quickPicksRows")?.toInt() ?: 4).coerceIn(2, 6),
            showChips = o.bool("showChips") ?: true,
            showMoods = o.bool("showMoods") ?: true,
            cardWidth = (o.float("cardWidth") ?: 150f).coerceIn(110f, 220f).dp,
            cardCorner = (o.float("cardCorner") ?: 12f).coerceIn(0f, 32f).dp,
            hero = heroCards(o["hero"] as? JsonObject),
            hideTopPicksKey = o.string("hideTopPicks")?.removePrefix("$")?.take(60),
            hideRecentsKey = o.string("hideRecents")?.removePrefix("$")?.take(60),
            hideMoodsKey = o.string("hideMoods")?.removePrefix("$")?.take(60),
            hideVideosKey = o.string("hideVideos")?.removePrefix("$")?.take(60),
            labels = pageLabels(o),
        )
        "exploregrid", "moodgrid", "explore" -> exploreGrid(o)
        "searchlive", "livesearch" -> PageBlock.SearchLive(
            placeholder = o.string("placeholder")?.take(60),
            corner = (o.float("corner") ?: 22f).coerceIn(8f, 32f).dp,
            glass = o.bool("glass") ?: true,
            showSourceSwitcher = o.bool("showSourceSwitcher") ?: true,
            showFilters = o.bool("showFilters") ?: true,
            showHistory = o.bool("showHistory") ?: true,
            browse = (o["browse"] as? JsonObject)?.let(::exploreGrid),
            rises = o.bool("rises") ?: false,
            height = (o.float("height") ?: 44f).coerceIn(34f, 60f).dp,
            mic = o.bool("mic") ?: false,
            finds = o.string("recent")?.lowercase() == "items",
            row = (o["row"] as? JsonObject)?.let(SkinLibraryParser::row),
            headingSize = (o.float("headingSize") ?: 18f).coerceIn(11f, 28f),
            clearColor = skinColor(o.string("clearColor")),
            labels = pageLabels(o),
        )
        "floatingbar", "topbar" -> PageBlock.FloatingBar(
            title = o.string("title")?.take(60),
            showBack = o.bool("showBack") ?: o.bool("back") ?: false,
            titleSize = (o.float("titleSize") ?: 33f).coerceIn(14f, 48f),
            titleSpacing = (o.float("titleSpacing") ?: -0.4f).coerceIn(-2f, 3f),
            line = o.bool("line") ?: false,
            actions = barActions(o["actions"]).flatten(),
            groups = barActions(o["actions"]),
            buttons = (o.float("buttons") ?: 40f).coerceIn(30f, 56f).dp,
            under = o.string("titleAt")?.lowercase() == "under",
            pinned = o.bool("pinned") ?: false,
            reach = (o.float("reach") ?: 0f).coerceIn(0f, 16f).dp,
            foot = (o.float("foot") ?: 4f).coerceIn(0f, 24f).dp,
        )
        "detailheader", "releaseheader" -> PageBlock.DetailHeader(
            fullBleedKey = o.string("fullBleed")?.removePrefix("$")?.take(60),
            showAbout = o.bool("showAbout") ?: true,
            showBookmark = o.bool("showBookmark") ?: true,
            showDownload = o.bool("showDownload") ?: true,
            showSearchFilter = o.bool("showSearchFilter") ?: true,
            labels = pageLabels(o),
        )
        "artistshowcase", "artistdetail" -> PageBlock.ArtistShowcase(
            motion = o.bool("motion") ?: true,
            showLatestRelease = o.bool("showLatestRelease") ?: true,
            showBio = o.bool("showBio") ?: true,
            showStats = o.bool("showStats") ?: true,
            labels = pageLabels(o),
        )
        "librarylinks", "librarymenu" -> {
            val plain = PageBlock.LibraryLinks()
            PageBlock.LibraryLinks(
                items = SkinLibraryParser.rows(o).ifEmpty { plain.items },
                iconColor = skinColor(o.string("iconColor")),
                labels = pageLabels(o),
                row = (o["row"] as? JsonObject)?.let(SkinLibraryParser::row) ?: plain.row,
            )
        }
        "collection" -> SkinLibraryParser.collection(o, pageLabels(o), emptyNote(o))
        "libraryprogress" -> PageBlock.LibraryProgress
        "play", "shuffle", "original", "use" -> control(o, type)
        "control" -> o.string("action")?.lowercase()?.let { control(o, it) }
        "player", "preview" -> PageBlock.Player(
            height = (o.float("height") ?: 420f).coerceIn(160f, 720f).dp,
            corner = (o.float("corner") ?: 28f).coerceIn(0f, 60f).dp,
        )
        "styles", "substyles" -> PageBlock.Styles
        else -> null
    }

    // ["createPlaylist", "more"] is one piece of glass, [["createPlaylist", "sort"], "more"] is two
    private fun barActions(element: JsonElement?): List<List<String>> {
        fun word(el: JsonElement) = (el as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase()?.take(20)
        val list = (element as? JsonArray)?.toList().orEmpty()
        val groups = if (list.any { it is JsonArray }) {
            list.map { el -> (el as? JsonArray)?.mapNotNull(::word) ?: listOfNotNull(word(el)) }
        } else {
            listOf(list.mapNotNull(::word))
        }
        return groups.map { it.distinct().take(5) }.filter { it.isNotEmpty() }.take(3)
    }

    // ["accent", { "key": "size", "style": "segments", "when": "big" }]
    private fun settingRows(element: JsonElement?): List<SettingRow> = (element as? JsonArray).orEmpty().mapNotNull { el ->
        when (el) {
            is JsonPrimitive -> el.contentOrNull?.trim()?.take(60)?.takeIf { it.isNotEmpty() }?.let { SettingRow(it) }
            is JsonObject -> el.string("key")?.take(60)?.let { key ->
                SettingRow(key, el.string("style")?.lowercase() in setOf("segments", "segmented"), el.string("when")?.let(SkinAnimationParser::condition))
            }
            else -> null
        }
    }.take(MaxSettingRows)

    private fun heroCards(o: JsonObject?): HeroCards = if (o == null) HeroCards() else HeroCards(
        width = (o.float("width") ?: 238f).coerceIn(140f, 340f).dp,
        aspect = (o.float("aspect") ?: 0.73f).coerceIn(0.5f, 1.8f),
        corner = (o.float("corner") ?: 16f).coerceIn(0f, 40f).dp,
        captionAbove = o.string("caption")?.lowercase() == "above",
        mesh = o.bool("mesh") ?: true,
    )

    private fun exploreGrid(o: JsonObject) = PageBlock.ExploreGrid(
        columns = (o.float("columns")?.toInt() ?: 2).coerceIn(2, 4),
        corner = (o.float("corner") ?: 18f).coerceIn(0f, 32f).dp,
        aspect = (o.float("aspect") ?: 1.72f).coerceIn(1f, 2.5f),
        showNewReleases = o.bool("showNewReleases") ?: true,
        cardWidth = (o.float("cardWidth") ?: 150f).coerceIn(110f, 220f).dp,
        showFeatures = o.bool("showFeatures") ?: true,
        showTitles = o.bool("showTitles") ?: true,
        showCharts = o.bool("showCharts") ?: false,
        tile = if (o.string("tile")?.lowercase() == "duotone") MoodTile.Duotone else MoodTile.Sleeve,
        gap = (o.float("gap") ?: 12f).coerceIn(4f, 28f).dp,
        labels = pageLabels(o),
    )

    private fun stackAlign(raw: String?): StackAlign = when (raw?.trim()?.lowercase()) {
        "top" -> StackAlign.Top
        "bottom" -> StackAlign.Bottom
        "start", "left" -> StackAlign.Start
        "end", "right" -> StackAlign.End
        else -> StackAlign.Center
    }

    // a button that plays, shuffles, opens mochy's own page or sets the module's player, in the page's words or mochy's
    private fun control(o: JsonObject, action: String): PageBlock? {
        val kind = when (action) {
            "play" -> PageControl.Play
            "shuffle" -> PageControl.Shuffle
            "original", "mochy" -> PageControl.Original
            "use", "useplayer", "setplayer" -> PageControl.UsePlayer
            else -> return null
        }
        return PageBlock.Control(o.string("text")?.take(40).orEmpty(), kind, filled = o.bool("filled") ?: (kind == PageControl.Play))
    }

    // ---- the player's menu ----------------------------------------------------------------------

    // a link only to the web, a page by its id, a search, a built-in sheet, a safe route, or a player control
    private fun action(o: JsonObject): SkinAction? {
        val title = o.string("title")?.take(40) ?: return null
        return actionTarget(o)?.let { SkinAction(title, o.string("icon"), it) }
    }

    fun actionTarget(o: JsonObject): ActionTarget? {
        o.string("link")?.takeIf { ModuleUrlGuard.isSafeRemoteUrl(it.replace(Regex("""\{[a-zA-Z0-9_]+\}"""), "x").replace(" ", "%20")) }
            ?.let { return ActionTarget.Link(it) }
        // "sheet": "sleepTimer" for a built-in sheet, or "sheet": "page:my_page" / "sheetPage": "my_page" for a module page inside a PopupSheet
        o.string("sheetPage")?.lowercase()?.takeIf { PageId.matches(it) }
            ?.let { return ActionTarget.Sheet(SheetKind.ModulePage, it) }
        o.string("sheet")?.let { raw ->
            val builtin = SkinExtrasParser.sheetKind(raw)
            if (builtin != null) return ActionTarget.Sheet(builtin)
            val pageId = raw.trim().lowercase().removePrefix("page:")
            if (PageId.matches(pageId)) return ActionTarget.Sheet(SheetKind.ModulePage, pageId)
        }
        // "openSheet": "eq" opens the module's own sheet of that id over the player
        o.string("openSheet")?.trim()?.lowercase()?.takeIf { PageId.matches(it) }?.let { return ActionTarget.ModuleSheet(it) }
        o.string("route")?.let { SafeModuleRoutes.sanitize(it) }?.let { return ActionTarget.Route(it) }
        o.string("page")?.lowercase()?.takeIf { PageId.matches(it) }?.let { return ActionTarget.Page(it) }
        o.string("search")?.take(120)?.let { return ActionTarget.Search(it) }
        // toggle or set one of the module's own settings: "toggle": "glow" or "set": { "key": "tab", "value": "songs" }
        o.string("toggle")?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith("$") }?.let { return ActionTarget.SetField(it.take(60), null) }
        (o["set"] as? JsonObject)?.let { setObj ->
            val key = setObj.string("key")?.take(60)
            val value = setObj.string("value")?.take(120)
            if (key != null) return ActionTarget.SetField(key, value)
        }
        // toggle or set an allowlisted safe Mochy app setting: "toggleSetting": "blur" or "setSetting": { "key": "pureBlack", "value": "true" }
        o.string("toggleSetting")?.let { SafeAppSettings.find(it) }?.let { return ActionTarget.SetAppSetting(it.id, null) }
        (o["setSetting"] as? JsonObject)?.let { setObj ->
            val spec = SafeAppSettings.find(setObj.string("key") ?: setObj.string("setting"))
            if (spec != null) return ActionTarget.SetAppSetting(spec.id, setObj.string("value")?.take(60))
        }
        SkinPlayerParser.buttonKind(o.string("action"))?.let { return ActionTarget.Control(it) }
        parseSeekMs(o["seek"])?.let { return ActionTarget.Seek(it, relative = false) }
        parseSeekOffsetMs(o["seekBy"])?.let { return ActionTarget.Seek(it, relative = true) }
        return null
    }

    /** parses non-negative milliseconds, "45s", "1:15", or "1:02:03.5" clamped to [0, MaxSeekMs] */
    private fun parseSeekMs(element: JsonElement?): Long? {
        val primitive = element as? JsonPrimitive ?: return null
        if (primitive.isString) {
            val raw = primitive.contentOrNull?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            if (raw.startsWith("-")) return null
            raw.toLongOrNull()?.let { return it.coerceIn(0L, MaxSeekMs) }
            if (raw.endsWith("s", ignoreCase = true)) {
                val secs = raw.dropLast(1).trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: return null
                return (secs * 1000.0).toLong().coerceIn(0L, MaxSeekMs)
            }
            val parts = raw.split(':')
            if (parts.size !in 2..3) return null
            val seconds = parts.last().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 && it < 60.0 } ?: return null
            val mins = parts[parts.size - 2].toLongOrNull()?.takeIf { it >= 0L && (parts.size == 2 || it < 60L) } ?: return null
            val hours = if (parts.size == 3) parts[0].toLongOrNull()?.takeIf { it >= 0L } ?: return null else 0L
            return ((hours * 3600.0 + mins * 60.0 + seconds) * 1000.0).coerceAtMost(MaxSeekMs.toDouble()).toLong()
        }
        val numeric = primitive.doubleOrNull?.takeIf { it.isFinite() && it >= 0.0 } ?: return null
        return numeric.coerceAtMost(MaxSeekMs.toDouble()).toLong()
    }

    /** parses signed milliseconds (e.g. -5000, "+10s", "-2.5s") clamped to [-MaxSeekMs, MaxSeekMs], rejecting 0 */
    private fun parseSeekOffsetMs(element: JsonElement?): Long? {
        val primitive = element as? JsonPrimitive ?: return null
        val ms = if (primitive.isString) {
            val raw = primitive.contentOrNull?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            raw.toLongOrNull() ?: if (raw.endsWith("s", ignoreCase = true)) {
                raw.dropLast(1).trim().toDoubleOrNull()?.takeIf { it.isFinite() }?.let { (it * 1000.0).toLong() }
            } else null
        } else {
            primitive.longOrNull ?: primitive.doubleOrNull?.takeIf { it.isFinite() }?.toLong()
        } ?: return null
        return ms.takeIf { it != 0L }?.coerceIn(-MaxSeekMs, MaxSeekMs)
    }

    private val PageId = Regex("[a-z0-9_-]{1,40}")
    // a page's name as a route writes it, with no arguments: album, local_playlist, library/songs
    private val PageName = Regex("[a-z0-9_/]{1,60}")
    private const val MaxReplaces = 8
    private const val MaxSongs = 500
    private const val MaxPages = 40
    private const val MaxPageBlocks = 120
    private const val TopBlur = 22f
    private const val MaxSettingRows = 40
    private const val MaxPageDepth = 3
    private const val MaxRowBlocks = 6
    private const val MaxPageLayers = 4
    private const val MaxActions = 12
    private const val MaxSheets = 12
    private const val MaxSeekMs = 24L * 60L * 60L * 1000L
    private val ShaderKinds = listOf(".agsl", ".sksl")
    private const val DefaultCardGlass = 24f
    // what mochy hands every page shader itself
    val PageUniforms = setOf("size", "time", "density", "touch", "pressed", "accent")
    // what mochy hands every glass shader itself
    private val LabelKey = Regex("[A-Za-z][A-Za-z0-9]{0,23}")
    val MochyUniforms = setOf("content", "size", "margin", "radius", "density", "quality", "chrome", "accent", "kind", "pill", "pillShown", "pillLift", "press", "pull", "tabCount", "tabRow", "morph")
}
