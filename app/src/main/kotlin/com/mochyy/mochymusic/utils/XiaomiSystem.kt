// XiaomiSystem.kt

package com.mochyy.mochymusic.utils

private fun systemProperty(key: String): String? = try {
    Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, key) as? String
} catch (e: Exception) {
    null
}

// miui, or hyperos after it; both bend a few android basics (lock screen access, how live updates are drawn) their own way
internal val isMiui: Boolean by lazy {
    !systemProperty("ro.miui.ui.version.name").isNullOrEmpty() || !systemProperty("ro.mi.os.version.name").isNullOrEmpty()
}

// cached once per process so settings screens never repeat a content provider ipc on every recomposition
@Volatile
private var cachedHyperIslandProtocol: Int? = null

// hyperos 3+ reports its focus notification (super island) protocol here; 3 is the first that draws the island from miui.focus.param
internal fun hyperIslandProtocol(context: android.content.Context): Int {
    if (!isMiui) return 0
    cachedHyperIslandProtocol?.let { return it }
    val value = runCatching {
        android.provider.Settings.System.getInt(context.contentResolver, "notification_focus_protocol", 0)
    }.getOrDefault(0)
    cachedHyperIslandProtocol = value
    return value
}
