// WidgetStyleStore.kt

package com.mochyy.mochymusic.widget

import android.content.Context
import com.mochyy.mochymusic.R

// each placed widget keeps the style picked for it, so two widgets of one size can show different styles at once
// plain SharedPreferences on purpose: receivers and the widget tick read this synchronously, awaiting DataStore there would stall drawing
object WidgetStyleStore {

    private const val PREFS = "np_widget_config"

    // saved by name, since layout ids get renumbered between builds and a saved id could land on another style after an update
    private val StyleNames = mapOf(
        "widget_np_2x2" to R.layout.widget_np_2x2,
        "widget_np_art_2x2" to R.layout.widget_np_art_2x2,
        "widget_np_art_2x2_s2" to R.layout.widget_np_art_2x2_s2,
        "widget_np_art_2x2_s3" to R.layout.widget_np_art_2x2_s3,
        "widget_turntable" to R.layout.widget_turntable,
        "widget_np_4x2" to R.layout.widget_np_4x2,
        "widget_np_art_4x2" to R.layout.widget_np_art_4x2,
        "widget_np_4x2_s2" to R.layout.widget_np_4x2_s2,
        "widget_np_4x2_s3" to R.layout.widget_np_4x2_s3,
        "widget_np_4x2_s4" to R.layout.widget_np_4x2_s4,
        "widget_np_4x2_s5" to R.layout.widget_np_4x2_s5,
        "widget_np_4x2_s6" to R.layout.widget_np_4x2_s6,
    )

    // the layout a widget is drawn with: its picked style, or its receiver's own layout when none was picked yet
    fun styleFor(context: Context, widgetId: Int, defaultLayout: Int): Int {
        val name = runCatching { prefs(context).getString(widgetId.toString(), null) }.getOrNull()
        return StyleNames[name] ?: defaultLayout
    }

    fun save(context: Context, widgetId: Int, layoutRes: Int) {
        val name = StyleNames.entries.firstOrNull { it.value == layoutRes }?.key ?: return
        prefs(context).edit().putString(widgetId.toString(), name).apply()
    }

    fun remove(context: Context, widgetIds: IntArray) {
        if (widgetIds.isEmpty()) return
        val editor = prefs(context).edit()
        widgetIds.forEach { editor.remove(it.toString()) }
        editor.apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
