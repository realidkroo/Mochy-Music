package com.mochyy.mochymusic.modules

import android.os.Build
import com.mochyy.mochymusic.BuildConfig

// what mochy calls itself to the services its modules reach: its own name and version, never a browser's, so a server always knows who's asking
object MochyUserAgent {
    /** "Mochy/10.3.0", the version without its build number */
    val token: String by lazy { "Mochy/${BuildConfig.VERSION_NAME.substringBefore(" build#").trim()}" }

    /** "Mochy/10.3.0 (Android 13)" */
    val value: String by lazy { "$token (Android ${Build.VERSION.RELEASE})" }
}
