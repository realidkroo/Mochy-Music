// who listens to songs for crossmix when it isn't the built-in network: a crossmix pack

package com.mochyy.mochymusic.crossmix

import com.mochyy.mochymusic.module.SongListener

/** a crossmix pack that's picked and switched on; [key] names what it heard in the cache, so a newer copy of the pack listens again */
class CrossmixEngine(id: String, version: String, private val open: (sampleRate: Int) -> SongListener?) {
    val key = "$id@$version"

    /** starts it on one song, null when it can't take it */
    fun listen(sampleRate: Int): SongListener? = open(sampleRate)
}
