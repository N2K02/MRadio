package com.mradio.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class NativeDirectoryParityTest {
    private fun records(content: String, native: Boolean) =
        DirectoryRecords.parse(content,native).objects().map { it.toString() }.toList()

    @Test fun parityIncludingDirectoryScoreAndLocalRecords() {
        if(System.getProperty("mradio.requireNativePcm")!="true") return
        val rng=Random(713)
        repeat(300) {
            val fixture=JSONArray()
            repeat(rng.nextInt(35)) { i ->
                fixture.put(JSONObject().put("stationuuid","station-$i")
                    .put("name",listOf("Café🎵","CAfé 🎵","News, [Test]","").random(rng))
                    .put("url", "http://example.test/$i")
                    .put("url_resolved", listOf("","https://example.test/$i","file:///invalid").random(rng))
                    .put("lastcheckok",rng.nextInt(2)).put("bitrate",rng.nextInt(-50,500))
                    .put("tags","news, \"quoted\"").put("favicon","https://example.test/logo")
                    .put("countrycode","MU").put("state","Port Louis")
                    .put("nested",JSONObject().put("decimal",-12.5).put("a",JSONArray(listOf(true,JSONObject.NULL,"[]{}")))))
            }
            val content=fixture.toString()
            assertTrue(DirectoryRecords.parse(content).native)
            assertEquals(records(content,false),records(content,true))
            assertEquals(RadioBrowser.parse(DirectoryRecords.parse(content,false)),RadioBrowser.parse(DirectoryRecords.parse(content,true)))
        }
        repeat(300) {
            val fixture=JSONArray()
            repeat(rng.nextInt(35)) { i ->
                fixture.put(JSONObject().put("stationuuid","station-$i")
                    .put("name",listOf("Café🎵","CAfé 🎵","News, [Test]","").random(rng))
                    .put("url", "http://example.test/$i")
                    .put("url_resolved", listOf("","https://example.test/$i","file:///invalid").random(rng))
                    .put("lastcheckok",rng.nextInt(2)).put("bitrate",rng.nextInt(-50,500))
                    .put("tags","news, \"quoted\"").put("favicon","https://example.test/logo")
                    .put("countrycode","MU").put("state","Port Louis").put("ignored", "discarded 😀".repeat(30)))
            }
            val content=fixture.toString()
            val projected=DirectoryRecords.parse(content,stationFieldsOnly=true)
            assertTrue(projected.native)
            assertTrue(projected.directStationFields)
            assertEquals(RadioBrowser.parse(DirectoryRecords.parse(content,false)),RadioBrowser.parse(projected))
        }
        val stations=listOf(Station("one","Café",listOf("https://example.test/1")),Station("two","News",listOf("http://example.test/2")))
        val saved=JSONArray(stations.map{it.toJson()}).toString()
        assertEquals(stations,DirectoryRecords.parse(saved).objects().map { Station.fromJson(it) }.toList())
    }

    @Test fun directStationFieldsPreserveEscapesMissingFieldsAndPlatformCoercions() {
        val canonical="""[{"url":"https:\/\/example.test\/stream","name":"A\u0020B \"quote\"","bitrate":2147483647,"lastcheckok":1},{"name":"Café🎵","url":"http://example.test/2","bitrate":-2147483648},{"name":"","url":"http://example.test/3"},{}]"""
        val managed=RadioBrowser.parse(DirectoryRecords.parse(canonical,false))
        val actual=DirectoryRecords.parse(canonical,stationFieldsOnly=true)
        if(System.getProperty("mradio.requireNativePcm")=="true")assertTrue(actual.directStationFields)
        assertEquals(managed,RadioBrowser.parse(actual))
        for(raw in listOf("""{"name":null}""","""{"name":true}""","""{"name":12}""",
            """{"bitrate":"128"}""","""{"bitrate":1.5}""","""{"bitrate":2147483648}""")){
            val text="["+raw.dropLast(1)+""","url":"https://example.test"}]"""
            val records=DirectoryRecords.parse(text,stationFieldsOnly=true)
            assertFalse(records.directStationFields)
            assertEquals(RadioBrowser.parse(DirectoryRecords.parse(text,false)),RadioBrowser.parse(records))
        }
    }

    @Test fun malformedOrUnsupportedFallsBackWithoutPartialResults() {
        if(System.getProperty("mradio.requireNativePcm")!="true") return
        for(s in listOf("[{},]", "[1]", "[{a:1}]", "[{\"a\":1e999}]", "[{}] tail", "[{\"a\":1,\"a\":2}]",
            "["+"{},".repeat(4096)+"{}]", "[{\"x\":"+"[".repeat(70)+"0"+"]".repeat(70)+"}]")) {
            val managed=runCatching {records(s,false)}
            val candidate=runCatching {DirectoryRecords.parse(s).also{assertFalse(it.native)}.objects().map{it.toString()}.toList()}
            assertEquals(managed.getOrNull(), candidate.getOrNull())
            assertEquals(managed.isSuccess,candidate.isSuccess)
        }
    }
}
