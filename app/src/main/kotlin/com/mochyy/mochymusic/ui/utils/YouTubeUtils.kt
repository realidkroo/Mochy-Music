// YouTubeUtils.kt

package com.mochyy.mochymusic.ui.utils

// built once, because resize() runs for every thumbnail on screen and compiling a regex each call is wasted work
private val YtimgQualityRegex = Regex("(default|mqdefault|hqdefault|sddefault|hq720|maxresdefault)\\.(jpg|webp)")
private val GoogleUserContentRegex = Regex("https://lh\\d\\.googleusercontent\\.com/.*")

fun String.resize(
    width: Int? = null,
    height: Int? = null,
): String {
    if (width == null && height == null) return this

    if (this.contains("i.ytimg.com")) {
        // query-signed YouTube thumbnails (?sqp=...) reject filename swaps with HTTP 404
        if (this.contains("?sqp=") || this.contains("&sqp=")) return this
        val requested = maxOf(width ?: 0, height ?: 0)
        val quality = if (requested >= 500) "maxresdefault" else "hqdefault"
        return this.replace(YtimgQualityRegex) { match -> "$quality.${match.groupValues[2]}" }
    }

    if (this.contains("googleusercontent.com") && this.contains("=w")) {
        val baseUrl = this.split("=w")[0]
        val w = width ?: 0
        val h = height ?: width ?: 0

        return "$baseUrl=w$w-h$h-c-l90-rj"
    }

    if (this.contains("yt3.ggpht.com")) {
        // only the size after "=" is swapped: cutting at "-s" too broke every picture whose own id has "-s" in it
        return "${this.substringBefore("=")}=s${width ?: height}"
    }

    GoogleUserContentRegex.matchEntire(this)?.let {
        val w = width ?: 0
        val h = height ?: width ?: 0
        return "${this.split("=")[0]}=w$w-h$h-c-l90-rj"
    }

    return this
}
