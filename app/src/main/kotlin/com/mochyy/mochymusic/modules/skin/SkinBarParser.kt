// turns a manifest's "bar" into a nav bar: its tabs, sizes, colours, marker, shader and animations, every number kept in range and settings always reachable

package com.mochyy.mochymusic.modules.skin

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.modules.security.SafeModuleRoutes
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal object SkinBarParser {

    fun bar(o: JsonObject, fromZip: Boolean): SkinBar {
        val library = SkinBarMotionParser.library(o["keyframes"])
        // "clear" is nothing behind the tabs at all, "solid" one flat colour, "glass" the look's own or mochy's frost
        val material = o.string("material")?.lowercase()
        val clear = material == "clear" || material == "none"
        val room = o.float("room")?.coerceIn(0f, 140f)
        val hidden = o.bool("show") == false || o.bool("hidden") == true
        val edge = o.bool("edge") ?: false
        fun oneShot(name: String) = (o[name] as? JsonObject)?.let { SkinAnimationParser.timeline(it, library, SkinRepeat.Once, DefaultTapMs) }?.copy(clock = SkinClock.Time)
        val settingsInHeader = o.bool("settingsInHeader") ?: false
        return SkinBar(
            tabs = tabs(o["tabs"], settingsInHeader, library),
            height = (o.float("height") ?: 64f).coerceIn(32f, if (room != null || edge) 96f else 72f).dp,
            side = (o.float("side") ?: o.float("margin") ?: if (edge) 0f else 24f).coerceIn(0f, 120f).dp,
            corner = o.float("corner")?.coerceIn(0f, 48f)?.dp,
            glass = o.bool("glass") ?: (material == null || material == "glass" || material == "frost"),
            fill = colors(o).ifEmpty { if (material == "solid") listOf(SkinColor.Fixed(SolidBar)) else emptyList() },
            gradient = gradient(o),
            shader = shader(o, fromZip),
            labels = when (o.string("labels")?.lowercase()) {
                "always", "all", "true", "beside", "only" -> BarLabels.Always
                "selected", "lit", "active" -> BarLabels.Selected
                else -> BarLabels.Never
            },
            iconSize = (o.float("iconSize") ?: 24f).coerceIn(14f, 40f).dp,
            color = skinColor(o.string("color")),
            active = skinColor(o.string("active")),
            indicator = indicator(o["indicator"]),
            drag = o.bool("drag") ?: true,
            press = oneShot("press"),
            select = oneShot("select"),
            idle = (o["idle"] as? JsonObject)?.let { SkinAnimationParser.timeline(it, library, SkinRepeat.Loop, DefaultIdleMs) },
            outline = o.bool("outline") ?: (!clear && !edge),
            shadow = o.bool("shadow") ?: (!clear && !edge),
            size = SkinSize.of(o),
            collapse = collapse(o["collapse"]),
            pillOverflow = o.bool("pillOverflow") ?: false,
            shade = o.bool("shade") ?: true,
            ends = o.float("ends")?.coerceIn(0f, 40f)?.dp,
            swell = o.float("swell")?.coerceIn(0f, 0.12f),
            settingsInHeader = settingsInHeader,
            hidden = hidden,
            handle = handle(o["handle"] as? JsonObject),
            room = room?.dp ?: if (hidden) HandleRoom.dp else if (edge) (o.float("height") ?: 64f).coerceIn(32f, 96f).dp else null,
            width = o.float("width")?.coerceIn(80f, 900f)?.dp,
            tabWidth = o.float("tabWidth")?.coerceIn(36f, 160f)?.dp,
            align = skinAlign(o.string("align")) ?: SkinAlign.Center,
            edge = edge,
            overflow = o.bool("overflow") ?: false,
            image = image(o),
            border = (o.float("border") ?: 0f).coerceIn(0f, 8f).dp,
            borderColor = skinColor(o.string("borderColor")),
            labelSize = (o.float("labelSize") ?: 10f).coerceIn(7f, 18f),
            labelWeight = skinWeight(o.string("labelWeight")) ?: FontWeight.SemiBold,
            motion = SkinBarMotionParser.motion(o["motion"], library),
            tabMotion = SkinBarMotionParser.motion(o["tabMotion"], library),
            idleAfterMs = SkinBarMotionParser.idleAfter(o),
            layout = layout(o, fromZip),
            widest = o.float("widest")?.coerceIn(240f, 1200f)?.dp,
            labelsBeside = o.string("labels")?.lowercase() == "beside",
            labelsOnly = o.string("labels")?.lowercase() == "only",
            sidebar = sidebar(o, library, fromZip),
        )
    }

    // "sidebar": { "width": 280, "from": 900, "sections": [ { "items": ["home"] }, { "title": "Library", "items": [...], "playlists": true } ] }
    private fun sidebar(bar: JsonObject, library: Map<String, SkinKeyframes>, fromZip: Boolean): SkinSidebar? {
        val o = bar["sidebar"] as? JsonObject
        val sections = (o?.get("sections") as? JsonArray).orEmpty().mapNotNull { raw ->
            val part = raw as? JsonObject ?: return@mapNotNull null
            val items = (part["items"] as? JsonArray).orEmpty().mapNotNull { tab(it, library) }.distinctBy { it.target }.take(MaxPlaces)
            val playlists = part.bool("playlists") ?: false
            if (items.isEmpty() && !playlists) null else SideSection(part.string("title")?.take(30), items, playlists)
        }.take(MaxSections)
        if (o == null || sections.isEmpty()) return null
        return SkinSidebar(
            width = (o.float("width") ?: 280f).coerceIn(200f, 360f).dp,
            from = (o.float("from") ?: 900f).coerceIn(720f, 1600f).dp,
            sections = sections,
            fill = colors(o),
            gradient = gradient(o),
            color = skinColor(o.string("color")),
            iconColor = skinColor(o.string("iconColor")),
            quiet = skinColor(o.string("quiet")),
            marker = skinColor(o.string("marker")),
            rowHeight = (o.float("rowHeight") ?: 44f).coerceIn(32f, 72f).dp,
            corner = o.float("corner")?.coerceIn(0f, 36f)?.dp,
            iconSize = (o.float("iconSize") ?: 22f).coerceIn(14f, 40f).dp,
            labelSize = (o.float("labelSize") ?: 16f).coerceIn(10f, 24f),
            icon = o.string("icon"),
            folded = folded(bar, o["folded"] as? JsonObject, fromZip),
        )
    }

    // "folded": { "tabs": [ { "action": "sidebar" }, "home" ] } is the wide bar again with this laid over it, at the top of the screen where nothing folds or hides
    private fun folded(bar: JsonObject, o: JsonObject?, fromZip: Boolean): SkinBar? {
        if (o == null) return null
        val under = JsonObject(bar - setOf("sidebar", "collapse", "motion", "edge", "hidden", "show", "width", "tabWidth") + ("folded" to o))
        val top = under.laidOver("folded")?.let { bar(JsonObject(it - "sidebar"), fromZip) } ?: return null
        // without its button there'd be no way back to the column
        val tabs = if (top.tabs.any { it.target == BarTarget.Sidebar }) top.tabs else listOf(SkinBarTab(BarTarget.Sidebar, null, null, "")) + top.tabs.take(MaxTabs - 1)
        return top.copy(tabs = tabs, collapse = null, sidebar = null, hidden = false, edge = false)
    }

    private fun gradient(o: JsonObject): GradientKind = when (o.string("gradient")?.lowercase()) {
        "vertical", "down" -> GradientKind.Vertical
        "diagonal" -> GradientKind.Diagonal
        "radial", "round" -> GradientKind.Radial
        else -> GradientKind.Horizontal
    }

    /** every shader a bar could end up drawing with, its "cases" included, so they all compile before a setting asks for one */
    fun shaderFiles(o: JsonObject): Set<String> = buildSet { collectShaders(o, this, 0) }.take(MaxShaders).toSet()

    private fun collectShaders(element: JsonElement, into: MutableSet<String>, depth: Int) {
        if (depth > MaxDepth) return
        when (element) {
            is JsonObject -> element.forEach { (name, value) ->
                if (name == "shader") (value as? JsonPrimitive)?.contentOrNull?.takeIf(::isShader)?.let(into::add) else collectShaders(value, into, depth + 1)
            }
            is JsonArray -> element.forEach { collectShaders(it, into, depth + 1) }
            else -> Unit
        }
    }

    // "blocks" are the module's own row in place of the tabs; without a way home and to the settings it would lock people out, so those keep the tabs
    private fun layout(o: JsonObject, fromZip: Boolean): SkinPlayer? {
        val blocks = o["blocks"] ?: return null
        val kept = buildSet { collectButtons(blocks, this, 0) }
        if (ButtonKind.Home !in kept || ButtonKind.Settings !in kept) return null
        return SkinPlayerParser.mini(JsonObject(o.filterKeys { it in LayoutKeys }), "bar", fromZip)?.copy(id = "bar", background = SkinBackground.Tones)
    }

    // the buttons that are always there, so one waiting on a condition doesn't count
    private fun collectButtons(element: JsonElement, into: MutableSet<ButtonKind>, depth: Int) {
        if (depth > MaxDepth) return
        when (element) {
            is JsonArray -> element.forEach { collectButtons(it, into, depth + 1) }
            is JsonObject -> if (element["when"] == null) {
                if (element.string("type") == "button") SkinPlayerParser.buttonKind(element.string("action"))?.let(into::add)
                element["blocks"]?.let { collectButtons(it, into, depth + 1) }
            }
            else -> Unit
        }
    }

    private fun handle(o: JsonObject?): BarHandle = BarHandle(
        width = (o?.float("width") ?: 112f).coerceIn(48f, 240f),
        height = (o?.float("height") ?: 5f).coerceIn(3f, 14f),
        color = skinColor(o?.string("color")),
    )

    // "image": "images/wood.png", or { "image": "...", "fit": "tile", "opacity": 0.8 }
    private fun image(o: JsonObject): BarImage? {
        val inner = o["image"] as? JsonObject
        val path = inner?.string("image") ?: o.string("image") ?: return null
        val fit = when ((inner?.string("fit") ?: o.string("imageFit"))?.lowercase()) {
            "stretch", "fill" -> BarImageFit.Stretch
            "tile", "repeat" -> BarImageFit.Tile
            else -> BarImageFit.Cover
        }
        return BarImage(path, fit, (inner?.float("opacity") ?: o.float("imageOpacity") ?: 1f).coerceIn(0f, 1f))
    }

    private fun collapse(element: JsonElement?): BarCollapseConfig? {
        if (element == null) return null
        if (element is JsonPrimitive) {
            return if (element.contentOrNull?.trim()?.lowercase() in setOf("true", "scroll", "inline")) BarCollapseConfig() else null
        }
        val o = element as? JsonObject ?: return null
        val onScroll = o.bool("onScroll") ?: o.bool("enabled") ?: true
        val standaloneRaw = o["standalone"] ?: o["detached"]
        val standalone = standaloneRaw?.let(::tab)?.target
        return BarCollapseConfig(
            onScroll = onScroll,
            condition = o.string("when")?.let(SkinAnimationParser::condition),
            thresholdDp = (o.float("threshold") ?: 50f).coerceIn(16f, 160f).dp,
            standalone = standalone,
            mergeWhenExpanded = o.bool("mergeWhenExpanded") ?: o.bool("mergeExpanded") ?: true,
            mergeMini = o.bool("mergeMini") ?: o.bool("inlineMini") ?: true,
            collapsedHeight = (o.float("height") ?: o.float("collapsedHeight") ?: 48f).coerceIn(40f, 58f).dp,
            gap = (o.float("gap") ?: 12f).coerceIn(6f, 24f).dp,
            stiffness = (o.float("stiffness") ?: 210f).coerceIn(40f, 1_500f),
            damping = (o.float("damping") ?: 0.8f).coerceIn(0.4f, 1f),
            follow = (o.float("follow") ?: 0.35f).coerceIn(0f, 1f),
            gel = (o.float("gel") ?: 0.5f).coerceIn(0f, 1f),
        )
    }

    // "home", "search", { "page": "mine", "icon": "icons/mine.png", "label": "Mine" }; settings stays reachable either as a tab or via header + Home long-press
    private fun tabs(element: JsonElement?, settingsInHeader: Boolean, library: Map<String, SkinKeyframes>): List<SkinBarTab> {
        val list = (element as? JsonArray).orEmpty().mapNotNull { tab(it, library) }.distinctBy { it.target }.take(MaxTabs)
        if (list.isEmpty()) return emptyList()
        if (settingsInHeader) return list
        val keepsSettings = list.any { (it.target as? BarTarget.Tab)?.route == SettingsTab }
        return if (keepsSettings) list else list.take(MaxTabs - 1) + SkinBarTab(BarTarget.Tab(SettingsTab), null, null, null)
    }

    private fun tab(element: JsonElement, library: Map<String, SkinKeyframes> = emptyMap()): SkinBarTab? {
        val o = element as? JsonObject
        val name = (element as? JsonPrimitive)?.contentOrNull ?: o?.string("tab")
        val target = name?.let(::mochyTab)?.let(BarTarget::Tab)
            ?: o?.string("page")?.lowercase()?.takeIf { PageId.matches(it) }?.let(BarTarget::Page)
            ?: (o?.string("route") ?: (element as? JsonPrimitive)?.contentOrNull?.takeIf { mochyTab(it) == null })
                ?.let(SafeModuleRoutes::sanitize)
                ?.let { clean -> if (clean == "home" || clean == "search_input" || clean == "library") BarTarget.Tab(clean) else BarTarget.Route(clean) }
            ?: BarTarget.Sidebar.takeIf { o?.string("action")?.trim()?.lowercase() == "sidebar" }
            ?: SkinPlayerParser.buttonKind(o?.string("action"))?.takeIf { it in TabActions }?.let(BarTarget::Action)
            ?: return null
        return SkinBarTab(
            target, o?.string("icon"), o?.string("iconOn") ?: o?.string("activeIcon"),
            // an empty word is a word too, it leaves the tab with only its picture
            (o?.get("label") as? JsonPrimitive)?.contentOrNull?.trim()?.take(20),
            size = o?.float("size")?.coerceIn(14f, 64f)?.dp,
            color = skinColor(o?.string("color")),
            active = skinColor(o?.string("active")),
            fill = skinColor(o?.string("fill")),
            corner = o?.float("corner")?.coerceIn(0f, 48f)?.dp,
            raise = (o?.float("raise") ?: 0f).coerceIn(-24f, 40f).dp,
            motion = SkinBarMotionParser.motion(o?.get("motion"), library),
        )
    }

    // the routes of mochy's four tabs, by the names people know them by
    private fun mochyTab(raw: String): String? = when (raw.trim().lowercase()) {
        "home" -> "home"
        "search", "explore" -> "search_input"
        "library" -> "library"
        SettingsTab, "setting" -> SettingsTab
        else -> null
    }

    // "dot" or { "type": "line", "color": "accent", "corner": 2 }, and a pill can be an outline with "stroke": 2
    private fun indicator(element: JsonElement?): BarIndicator {
        val o = element as? JsonObject
        val kind = when (((element as? JsonPrimitive)?.contentOrNull ?: o?.string("type"))?.trim()?.lowercase()) {
            "dot" -> IndicatorKind.Dot
            "line", "underline" -> IndicatorKind.Line
            "glow" -> IndicatorKind.Glow
            "none", "false", "off" -> IndicatorKind.None
            else -> IndicatorKind.Pill
        }
        return BarIndicator(kind, skinColor(o?.string("color")), o?.float("corner")?.coerceIn(0f, 40f)?.dp, o?.float("stroke")?.coerceIn(0.5f, 6f)?.dp)
    }

    private fun colors(o: JsonObject): List<SkinColor> =
        (o["colors"] as? JsonArray)?.mapNotNull { skinColor((it as? JsonPrimitive)?.contentOrNull) }?.take(6)
            ?: listOfNotNull(skinColor(o.string("fill") ?: o.string("background")))

    // a shader is code the gpu runs, so it only comes as a file in a zip
    private fun shader(o: JsonObject, fromZip: Boolean): SkinShaderSource? {
        if (!fromZip) return null
        val file = o.string("shader")?.takeIf(::isShader) ?: return null
        return SkinShaderSource(file, shaderUniforms(o["uniforms"], BarUniforms))
    }

    private fun isShader(name: String) = name.endsWith(".agsl", ignoreCase = true) || name.endsWith(".sksl", ignoreCase = true)

    private const val SettingsTab = "settings"
    private const val MaxTabs = 7
    private const val MaxPlaces = 12
    private const val MaxSections = 6
    private const val MaxShaders = 6
    private const val MaxDepth = 5
    private const val HandleRoom = 26f
    private val SolidBar = Color(0xFF1C1C1E)
    private val LayoutKeys = setOf("blocks", "keyframes", "padding", "designWidth", "scale", "styles")
    // what a tab can do to the music where it stands; the rest of the player's buttons need the player open
    private val TabActions = setOf(
        ButtonKind.PlayPause, ButtonKind.Previous, ButtonKind.Next, ButtonKind.Like, ButtonKind.Shuffle, ButtonKind.Repeat, ButtonKind.OpenPlayer, ButtonKind.Back,
    )
    private const val DefaultTapMs = 320
    private const val DefaultIdleMs = 2400
    private val PageId = Regex("[a-z0-9_-]{1,40}")
    // what mochy hands the bar's shader itself
    val BarUniforms = setOf("size", "time", "density", "tabs", "selected", "pill", "pillShown", "pillLift", "pressed", "accent", "chrome", "pageScroll", "pagePull", "pageSpeed", "barFold", "barIdle")
}
