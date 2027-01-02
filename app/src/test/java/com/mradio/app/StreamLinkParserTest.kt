package com.mradio.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StreamLinkParserTest {
    @Test fun sharedHttpsStreamIsNotTruncatedAtLetterS() {
        assertEquals(
            "https://stream.zeno.fm/stream123",
            StreamLinkParser.httpUrlFromText("Listen now: https://stream.zeno.fm/stream123"),
        )
    }

    @Test fun retainsQueryParametersAndStopsAtWhitespace() {
        assertEquals(
            "https://radio.example.com/live.m3u8?token=abc&quality=high",
            StreamLinkParser.httpUrlFromText(
                "Radio: https://radio.example.com/live.m3u8?token=abc&quality=high next",
            ),
        )
    }

    @Test fun trimsPunctuationAfterSharedLinks() {
        assertEquals(
            "http://radio.example.com:8000/live",
            StreamLinkParser.httpUrlFromText("Play (http://radio.example.com:8000/live)."),
        )
    }

    @Test fun extractsEmbeddedMRadioDeepLink() {
        assertEquals(
            "mradio://open?url=https%3A%2F%2Fstream.zeno.fm%2Flive",
            StreamLinkParser.deepLinkFromSharedText(
                "Open in mRadio: mradio://open?url=https%3A%2F%2Fstream.zeno.fm%2Flive",
            ),
        )
    }

    @Test fun nativeSharedTextMatchesManagedIncludingFallback(){
        val native=NativePcm.available()
        if(System.getProperty("mradio.requireNativePcm")=="true"||
            System.getProperty("requireRadioDomainNative")=="true")
            org.junit.Assert.assertTrue(native)
        val r=kotlin.random.Random(743)
        val fragments=listOf("text ", "HTTP://a.invalid", "HTTPS://b.invalid/x?token=1",
            "mradio://open?url=x", "MRADIO://OPEN?z", "https://", "mradio://open?",
            "\\t","\n","\u000b","\u000c"," ", "<",">","'","\"","`",".",",",")","]","}")
        repeat(2000){
            val text=buildString{repeat(r.nextInt(1,20)){append(fragments[r.nextInt(fragments.size)])}}
            for(kind in 0..1){
                val expected=StreamLinkParser.managed(text,kind)
                assertEquals(expected,StreamLinkParser.extract(text,kind))
                if(native){
                    val packed=NativePcm.sharedLinkNative(text,kind)
                    org.junit.Assert.assertTrue(packed>=-1L)
                    val actual=if(packed==-1L)null else text.substring((packed ushr 32).toInt(),packed.toInt())
                    assertEquals(expected,actual)
                }
            }
        }
        for(text in listOf("Écouter https://a.invalid","mradİo://open?url=x","\uD800 http://a.invalid",
            " ".repeat(65_537)+"http://a.invalid")){
            for(kind in 0..1){
                assertEquals(StreamLinkParser.managed(text,kind),StreamLinkParser.extract(text,kind))
                if(native)assertEquals(-2L,NativePcm.sharedLinkNative(text,kind))
            }
        }
    }

    @Test fun ignoresPlainTextWithoutLinks() {
        assertNull(StreamLinkParser.httpUrlFromText("Not a stream"))
        assertNull(StreamLinkParser.deepLinkFromSharedText("Nothing to open"))
    }
}
