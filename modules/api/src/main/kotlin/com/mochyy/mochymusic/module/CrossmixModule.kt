// what a crossmix module gives mochy: it hears a whole song and says where the beats, the bars and the singing are

package com.mochyy.mochymusic.module

/** a module that hears songs for crossmix and the transition editor, in place of mochy's own smaller listener */
interface CrossmixModule : MochyModule {
    override val adds: Set<ModuleFeature> get() = setOf(ModuleFeature.Crossmix)

    /** starts on one song, handed over at [sampleRate]; two can be open at once, the playing song and the next one */
    fun listen(sampleRate: Int): SongListener
}

/** one song being heard, from its first sample on; closing it early drops what it heard so far */
interface SongListener : AutoCloseable {
    /** mono samples, -1 to 1 */
    fun hear(samples: FloatArray, count: Int)

    /** what it heard once the song is over, null when it couldn't make anything of it */
    fun finish(): SongHearing?
}

/** how likely a beat and a bar's first beat are at each frame, frame 0 being the song's very start, and how clearly someone sings in each second, all 0 to 1; mochy trusts a beat from about 0.5 up */
class SongHearing(val framesPerSecond: Float, val beat: FloatArray, val bar: FloatArray, val voice: FloatArray)
