package com.mradio.app

import java.net.URI
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class NativePlaylistParityTest {
    private fun host(url:String):String? = runCatching {
        URI(url).let { it.host?.takeIf { _ -> it.userInfo==null } }
    }.getOrNull()
    private fun plan(s:String, native:Boolean, count:Int=0):Any =
        try { PlaylistImportPolicy.plan(s, setOf("https://known.example.test"),count,::host,useNative=native) }
        catch(e:IllegalArgumentException) { e.message.orEmpty() }
    @Test fun nativeAndManagedAgree() {
        if(System.getProperty("mradio.requireNativePcm")!="true")return
        assertNotNull(NativePlaylist.offsets("#EXTINF:-1,A\nhttps://example.test"))
        val fixtures=mutableListOf("", "\uFEFF#EXTM3U\r\n#exTıNF:-1,\u00A0Café🧪\u2000\rhttps://a.example.test\n",
            "#EXTINF:-1,A\r#comment\n#EXTINF:-1\rhttps://a.example.test",
            "#EXTINF:-1,"+"A".repeat(99)+"🧪\nhttps://example.test", "file:///invalid",
            "#EXTINF:-1,Validated\nhttps://example.test/1\nhttps://x:user@example.test",
            "#comment\n".repeat(20000),
            (0..500).joinToString("\n"){"https://example.test/$it"},
            "invalid\n"+"https://example.test/a\n".repeat(501))
        val rng=Random(723)
        val separators=listOf("\r","\r\n","\n")
        repeat(500) {
            val lines=List(rng.nextInt(60)) {
                listOf("#EXTINF:-1,A", "#extİnf:-1,\u2000 B ", "#ignore","\u0085"," ",
                    "https://known.example.test","https://a.example.test/${rng.nextInt(6)}", "invalid",
                    "#EXTINF:-1,","\u001c https://b.example.test \u001d").random(rng)
            }
            fixtures+=lines.joinToString(separators.random(rng))
        }
        for (s in fixtures) {
            assertNotNull(NativePlaylist.offsets(s))
            for (count in listOf(0,499,500))assertEquals(plan(s,false,count),plan(s,true,count))
        }
        assertNull(NativePlaylist.offsets("x".repeat(200001)))
    }
}
