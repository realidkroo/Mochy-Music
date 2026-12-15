package com.mochyy.mochymusic.modules

import com.mochyy.mochymusic.constants.ProviderWaitDefaultSeconds

// Audio Quality's provider wait: how long a provider gets to answer, and a lossless copy to load, before mochy moves on
object ProviderWait {
    @Volatile
    var ms: Long = ProviderWaitDefaultSeconds * 1000L
}
