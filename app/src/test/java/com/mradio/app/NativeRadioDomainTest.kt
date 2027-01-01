package com.mradio.app
import java.time.LocalDateTime
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test
import org.json.JSONObject

class NativeRadioDomainTest {
    @Test fun repeatedLearningAndPredictionsMatchManagedReference() {
        val actual=ListeningHabits(); val expected=ListeningHabits()
        val r=Random(46); val start=LocalDateTime.of(2027,1,1,0,0)
        val all=(0..59).map{"fixture-$it"}.toSet()
        repeat(1000){i->
            val at=start.plusHours((i/5).toLong()).minusDays(if(i%43==0)2 else 0)
            val id="fixture-${r.nextInt(60)}"; val ms=r.nextLong(1,300001)
            actual.learn(id,ms,at);expected.learnReference(id,ms,at)
            val a=JSONObject(actual.toJson());val b=JSONObject(expected.toJson())
            assertEquals("day $i",b.getLong("day"),a.getLong("day"))
            val actualStations=a.getJSONObject("stations")
            val expectedStations=b.getJSONObject("stations")
            val keys=actualStations.keys().asSequence().toSet()
            assertEquals("stations $i",expectedStations.keys().asSequence().toSet(),keys)
            for(key in keys){
                val left=actualStations.getJSONArray(key);val right=expectedStations.getJSONArray(key)
                assertEquals(right.length(),left.length())
                for(slot in 0 until left.length())assertEquals("checkpoint $i / slot $slot",right.getDouble(slot),left.getDouble(slot),0.0)
            }
            val pick=actual.predict(at,all);val ref=expected.predictReference(at,all)
            assertEquals(ref?.stationId,pick?.stationId)
            if(ref!=null)assertEquals(ref.confidence,pick!!.confidence,1e-12)
        }
    }
    @Test fun filteringMatchesManagedIncludingUnicodeFallback(){
        val stations=(0..79).map{Station("s$it","Synthetic $it",listOf("https://example.invalid/"),tags=if(it%3==0)" News, JAZZ " else "rock")}
        val broken=setOf("s0","s9")
        assertEquals(StationFilter.filterReference(stations,"jazz",true,broken),StationFilter.apply(stations,"jazz",true,broken))
        val unicode=stations+stations[0].copy(tags="Jazź")
        assertEquals(StationFilter.filterReference(unicode,"jazz",true,broken),StationFilter.apply(unicode,"jazz",true,broken))
    }
    @Test fun requiredHostNativeSymbols(){
        if(System.getProperty("requireRadioDomainNative")=="true"||System.getProperty("mradio.requireNativePcm")=="true"){
            assertTrue(NativeListeningModel.verified());assertTrue(NativeStationIndex.verified())
        }
        assertNull(NativeListeningModel.predict(doubleArrayOf(Double.NaN),intArrayOf(1),0,false))
    }
}
