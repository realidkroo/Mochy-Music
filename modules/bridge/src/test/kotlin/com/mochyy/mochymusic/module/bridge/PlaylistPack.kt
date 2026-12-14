package com.mochyy.mochymusic.module.bridge

import com.mochyy.mochymusic.module.LibExpose
import com.mochyy.mochymusic.module.MochyModule
import com.mochyy.mochymusic.module.ModuleFeature
import com.mochyy.mochymusic.module.ModuleHost
import com.mochyy.mochymusic.module.ModuleInfo

class PlaylistPack : MochyModule, LibExpose.Provider {
    override val info = ModuleInfo("example", "Example", "1.0", "Playlist bridge test")
    override val adds = emptySet<ModuleFeature>()
    private lateinit var host: ModuleHost

    override fun attach(host: ModuleHost) {
        this.host = host
    }

    override fun onAppStart() {
        host.log((host as LibExpose.Host).playlists("list"))
    }
}
