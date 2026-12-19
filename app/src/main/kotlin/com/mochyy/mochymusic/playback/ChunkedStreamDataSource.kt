// ChunkedStreamDataSource.kt

package com.mochyy.mochymusic.playback

import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener

/** fetches a youtube stream as short ranges but hands it on as one stream, so the end of a range never reads as the end of the song */
@UnstableApi
class ChunkedStreamDataSource(
    private val upstream: DataSource,
    chunkBytes: Long,
) : DataSource {

    private var baseSpec: DataSpec? = null
    private var passthrough = false
    private val ranges = StreamRangeReader(
        chunkBytes,
        openRange = { position, length ->
            upstream.open(checkNotNull(baseSpec).buildUpon().setPosition(position).setLength(length).build())
        },
        readRange = upstream::read,
        closeRange = upstream::close,
    )

    // The resolved format can carry a size even when the signed URL omits clen.
    internal data class ResolvedLength(val bytes: Long)

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        baseSpec = dataSpec
        val total = totalLength(dataSpec.uri) ?: (dataSpec.customData as? ResolvedLength)?.bytes
        if (total == null || dataSpec.position > total) {
            passthrough = true
            return upstream.open(dataSpec)
        }
        passthrough = false
        return ranges.open(dataSpec.position, dataSpec.length, total)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        if (passthrough) upstream.read(buffer, offset, length) else ranges.read(buffer, offset, length)

    override fun getUri(): Uri? = upstream.uri ?: baseSpec?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        try {
            if (passthrough) upstream.close() else ranges.close()
        } finally {
            baseSpec = null
            passthrough = false
        }
    }

    class Factory(
        private val upstream: DataSource.Factory,
        private val chunkBytes: Long,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = ChunkedStreamDataSource(upstream.createDataSource(), chunkBytes)
    }

    private companion object {
        fun totalLength(uri: Uri): Long? = runCatching {
            uri.takeIf { it.isHierarchical && (it.host == "googlevideo.com" || it.host?.endsWith(".googlevideo.com") == true) }
                ?.getQueryParameter("clen")
                ?.toLongOrNull()
                ?.takeIf { it > 0L }
        }.getOrNull()
    }
}
