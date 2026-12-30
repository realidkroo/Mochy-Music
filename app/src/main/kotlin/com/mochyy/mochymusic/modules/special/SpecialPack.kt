// one pack mochy offers for a few days, as the signed list describes it

package com.mochyy.mochymusic.modules.special

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SpecialPack internal constructor(
    /** the module's own id; a file that turns out to be any other module is thrown away */
    val id: String,
    val name: String,
    val version: String,
    val url: String,
    val bytes: Long,
    val sha256: String,
    /** the first and the last day it's offered, "2026-12-24", by the phone's own calendar */
    val from: String,
    val until: String,
    /** its picture, kept inside the signed list so nothing has to be fetched to show the sheet */
    val picture: Bitmap?,
) {
    fun offeredOn(day: String): Boolean = day in from..until

    val moduleId: String get() = "local.$id"

    internal companion object {
        /** the packs in a list that already passed its signature check; anything incomplete or from another host is dropped */
        fun parse(list: ByteArray, today: String): List<SpecialPack> = runCatching {
            val root = JSONObject(list.toString(Charsets.UTF_8))
            // a list nobody renewed stops counting, so an old one can't be played back forever
            if (!Day.matches(root.optString("expires")) || today > root.optString("expires")) return emptyList()
            val packs = root.optJSONArray("packs") ?: return emptyList()
            (0 until packs.length()).mapNotNull { packs.optJSONObject(it)?.let(::pack) }.distinctBy { it.id }.take(MaxPacks)
        }.getOrDefault(emptyList())

        private fun pack(item: JSONObject): SpecialPack? {
            val pack = SpecialPack(
                id = item.optString("id"),
                name = item.optString("name").take(60),
                version = item.optString("version").take(20),
                url = item.optString("url"),
                bytes = item.optLong("bytes"),
                sha256 = item.optString("sha256").lowercase(Locale.ROOT),
                from = item.optString("from"),
                until = item.optString("until"),
                picture = item.optString("picture").takeIf { it.isNotBlank() }?.let(::picture),
            )
            val whole = Id.matches(pack.id) && pack.name.isNotBlank() && SpecialDownload.allowed(pack.url) &&
                pack.bytes in 1..SpecialDownload.MaxBytes && Hash.matches(pack.sha256) && Day.matches(pack.from) && Day.matches(pack.until)
            return pack.takeIf { whole }
        }

        private fun picture(base64: String): Bitmap? = runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()

        fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())

        private val Id = Regex("[a-z0-9][a-z0-9._-]{0,40}")
        private val Hash = Regex("[0-9a-f]{64}")
        private val Day = Regex("\\d{4}-\\d{2}-\\d{2}")
        private const val MaxPacks = 6
    }
}
