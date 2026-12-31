package com.mradio.app

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import org.junit.Assert.*
import org.junit.Test

class BoundedRadioInputTest {
    private class Counted(private val prefix: ByteArray = byteArrayOf()) : InputStream() {
        var consumed = 0
        override fun read(): Int = if (consumed < prefix.size) prefix[consumed++].toInt() and 255
            else { consumed++; 'x'.code }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            repeat(len) { b[off + it] = read().toByte() }
            return len
        }
    }

    @Test fun fullReaderStopsAtLimitPlusOneAndRequiresValidUtf8() {
        val stream = Counted()
        assertThrows(IOException::class.java) { BoundedRadioInput.readUtf8(stream, 16) }
        assertEquals(17, stream.consumed)
        assertEquals("1234", BoundedRadioInput.readUtf8("1234".byteInputStream(), 4))
        assertEquals("é", BoundedRadioInput.readUtf8("é".byteInputStream(), 2))
        assertThrows(IOException::class.java) {
            BoundedRadioInput.readUtf8(byteArrayOf(0xc3.toByte()).inputStream(), 1)
        }
        val short = object : InputStream() {
            var n = 0
            override fun read(): Int = if (n++ == 0) 'a'.code else -1
            override fun read(b: ByteArray, off: Int, len: Int): Int = if (n == 0) 0 else -1
        }
        assertEquals("a", BoundedRadioInput.readUtf8(short, 8))
    }

    @Test fun playlistProbeDoesNotWaitForEofAndRejectsTruncatedLink() {
        val stream = Counted("#EXTM3U\nhttps://example.test/radio\n".toByteArray())
        assertEquals("https://example.test/radio", BoundedRadioInput.playlistUrl(stream))
        assertEquals(BoundedRadioInput.REMOTE_PLAYLIST_BYTES, stream.consumed)
        assertNull(BoundedRadioInput.playlistUrl(Counted("https://example.test/".toByteArray())))
        assertEquals("http://example.test/s", BoundedRadioInput.playlistUrl("File1=http://example.test/s".byteInputStream()))
        assertNull(BoundedRadioInput.playlistUrl("no stream".byteInputStream()))
    }

    private fun deflated(text: String): ByteArray = ByteArrayOutputStream().also { bytes ->
        DeflaterOutputStream(bytes).use { it.write(text.toByteArray()) }
    }.toByteArray()

    private fun b64(bytes: ByteArray) = Base64.getEncoder().encodeToString(bytes)

    @Test fun zlibRequiresCompleteBoundedUrlAndRejectsMalformedInput() {
        val url = "https://example.test/radio?q=123"
        val zip = deflated(url)
        assertEquals(url, BoundedRadioInput.decodeStreamUrl(b64(zip)))
        assertNull(BoundedRadioInput.decodeStreamUrl(b64(zip.copyOf(zip.size - 1))))
        assertNull(BoundedRadioInput.decodeStreamUrl(b64(zip + byteArrayOf(1))))
        assertNull(BoundedRadioInput.decodeStreamUrl("!not-base64"))
        assertNull(BoundedRadioInput.decodeStreamUrl("a".repeat(16_385)))
        val maximal = "https://example.test/" + "x".repeat(4096 - "https://example.test/".length)
        assertEquals(maximal, BoundedRadioInput.decodeStreamUrl(b64(deflated(maximal))))
        assertNull(BoundedRadioInput.decodeStreamUrl(b64(deflated(maximal + "x"))))
        assertNull(BoundedRadioInput.decodeStreamUrl(b64(deflated("https://example.test/" + "x".repeat(1_000_000)))))
        assertNull(BoundedRadioInput.decodeStreamUrl(b64(deflated("http://example.test/\u0000x"))))
        assertNull(BoundedRadioInput.decodeStreamUrl(b64(deflated("file:///etc/test"))))

        val dictionary = Deflater().apply { setDictionary("dictionary".toByteArray()) }
        try {
            val out = ByteArrayOutputStream()
            DeflaterOutputStream(out, dictionary).use { it.write(url.toByteArray()) }
            assertNull(BoundedRadioInput.decodeStreamUrl(b64(out.toByteArray())))
        } finally { dictionary.end() }
    }
}
