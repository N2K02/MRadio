package com.mradio.app

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.Base64
import java.util.zip.Inflater

/** Small, explicit limits on untrusted directory and playlist inputs. */
internal object BoundedRadioInput {
    const val DIRECTORY_JSON_BYTES = 2 * 1024 * 1024
    const val REMOTE_PLAYLIST_BYTES = 4000
    const val LOCAL_PLAYLIST_BYTES = 200_000
    const val STREAM_URL_BYTES = 4096
    private const val ENCODED_URL_CHARS = 16_384
    private val playlistLink = Regex("""https?://[^\s"'<>]+""")

    /** Read at most max+1 bytes. Never allocate or consume the rest of an oversized body. */
    fun readUtf8(input: InputStream, max: Int): String {
        require(max in 1..DIRECTORY_JSON_BYTES)
        val bytes = read(input, max, rejectOverflow = true)
        return strictUtf8(bytes)
    }

    /** Remote .pls/.m3u probing needs only a small prefix, not EOF on a live stream. */
    fun playlistUrl(input: InputStream): String? {
        val bytes = read(input, REMOTE_PLAYLIST_BYTES, rejectOverflow = false)
        val text = bytes.toString(Charsets.UTF_8)
        val match = playlistLink.find(text) ?: return null
        // A URL touching the capped boundary might be incomplete. Don't probe it.
        if (bytes.size == REMOTE_PLAYLIST_BYTES && match.range.last == text.lastIndex) return null
        return match.value
    }

    private fun read(input: InputStream, max: Int, rejectOverflow: Boolean): ByteArray {
        val output = ByteArrayOutputStream(minOf(max, 8192))
        val buffer = ByteArray(minOf(max, 8192))
        while (output.size() < max) {
            val count = input.read(buffer, 0, minOf(buffer.size, max - output.size()))
            if (count < 0) return output.toByteArray()
            if (count == 0) {
                // A provider returning no progress must not cause a busy loop.
                val byte = input.read()
                if (byte < 0) return output.toByteArray()
                output.write(byte)
            } else {
                output.write(buffer, 0, count)
            }
        }
        if (rejectOverflow && input.read() != -1) throw IOException("Input is too large")
        return output.toByteArray()
    }

    private fun strictUtf8(bytes: ByteArray): String = Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(bytes)).toString()

    /** Existing platform-native zlib; cap the encoded and inflated sizes, reject incomplete input. */
    fun decodeStreamUrl(encoded: String): String? {
        if (encoded.length > ENCODED_URL_CHARS || encoded.isBlank()) return null
        return try {
            val compressed = Base64.getDecoder().decode(encoded)
            val inflater = Inflater()
            try {
                inflater.setInput(compressed)
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(1024)
                while (!inflater.finished()) {
                    val room = STREAM_URL_BYTES - output.size()
                    // One extra byte detects oversized output without retaining it.
                    val n = inflater.inflate(buffer, 0, minOf(buffer.size, room + 1))
                    if (n > room || (n == 0 && !inflater.finished())) return null
                    output.write(buffer, 0, n)
                }
                if (inflater.remaining != 0) null else strictUtf8(output.toByteArray()).trim()
                    .takeIf { url -> (url.startsWith("http://") || url.startsWith("https://")) &&
                        url.none { it.isISOControl() } }
            } finally {
                inflater.end()
            }
        } catch (_: Exception) {
            null
        }
    }
}
