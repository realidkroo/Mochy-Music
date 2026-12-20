// WidgetStyleStore.kt

package com.mochyy.mochymusic.widget

import android.content.Context

// each placed widget keeps the style picked for it, so two widgets of one size can show different styles at once
// plain SharedPreferences on purpose: receivers and the widget tick read this synchronously, awaiting DataStore there would stall drawing
object WidgetStyleStore {

    private const val PREFS = "np_widget_config"

    // the layout a widget is drawn with: its picked style, or its receiver's own layout when none was picked yet
    fun styleFor(context: Context, widgetId: Int, defaultLayout: Int): Int {
        val picked = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(widgetId.toString(), 0)
        return picked.takeIf { it != 0 } ?: defaultLayout
    }

    fun save(context: Context, widgetId: Int, layoutRes: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(widgetId.toString(), layoutRes).apply()
    }

    fun remove(context: Context, widgetIds: IntArray) {
        if (widgetIds.isEmpty()) return
        val editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        widgetIds.forEach { editor.remove(it.toString()) }
        editor.apply()
    }
}
