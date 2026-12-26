package com.mochyy.mochymusic.module.bridge

import com.mochyy.mochymusic.module.CatalogModule
import com.mochyy.mochymusic.module.ModuleHost
import com.mochyy.mochymusic.module.ModuleInfo

open class PlainCatalog : CatalogModule {
    override val info = ModuleInfo("catalog", "Catalog", "1.0", "Dislike bridge test")
    protected lateinit var host: ModuleHost

    override fun attach(host: ModuleHost) {
        this.host = host
    }
}

class DislikeCatalog : PlainCatalog() {
    override val takesDislikes = true

    override suspend fun dislikeVideo(videoId: String, dislike: Boolean): Boolean {
        host.log("$videoId $dislike")
        return true
    }
}
