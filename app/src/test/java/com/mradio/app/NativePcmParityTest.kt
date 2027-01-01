package com.mradio.app

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.random.Random
import kotlin.math.abs
import kotlin.system.measureNanoTime
import org.junit.Assert.*
import org.junit.Test

/** Both real Kotlin/JNI paths operate on direct buffers; only synthetic PCM. */
class NativePcmParityTest {
    private fun buffer(n:Int)=ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder())
    private fun bytes(b:ByteBuffer):ByteArray=ByteArray(b.position()).also { b.flip();b.get(it) }
    @Test fun nativeMixedFormatsSettingsAndBufferSplits() {
        if (System.getProperty("mradio.requireNativePcm")!="true")return
        assertTrue(NativePcm.available())
        val r=Random(71)
        for (channels in 1..2) for (floating in listOf(false,true)) for (rate in listOf(44100,48000,96000)) {
            val native=PcmNormalizer();val ref=PcmNormalizer(false)
            val initial=SoundSettings(true)
            native.configure(rate,initial); ref.configure(rate,initial)
            val frame=channels*(if(floating)4 else 2)
            val src=buffer(frame*60000)
            repeat(channels*60000){n->
                val value=if(floating&&n%151==0)Float.NaN else r.nextFloat()*2f-1f
                if(floating)src.putFloat(value) else src.putShort((value*32767f).toInt().toShort())
            }
            val data=bytes(src)
            var at=0;var step=0
            while(at<data.size){
                val size=minOf(data.size-at,r.nextInt(1,8192))
                val s=SoundSettings(step%10<5)
                val ain=buffer(size).apply{put(data,at,size);flip()}
                val bin=buffer(size).apply{put(data,at,size);flip()}
                val expected=ref.outputSize(size,frame)
                assertEquals(expected,native.outputSize(size,frame))
                val a=buffer(expected);val b=buffer(expected)
                native.process(ain,a,channels,floating,s);ref.process(bin,b,channels,floating,s)
                assertEquals(expected,a.position());assertEquals(expected,b.position())
                a.flip();b.flip()
                while(a.hasRemaining()){
                    if(floating){
                        val x=a.getFloat();val y=b.getFloat()
                        if(y.isNaN()) assertTrue(x.isNaN()) else assertTrue("float mismatch $x $y",abs(x-y)<2e-6f)
                    }else assertTrue(abs(a.getShort().toInt()-b.getShort().toInt())<=1)
                }
                at+=size;step++
                if(step==7){native.reset();ref.reset()}
            }
            assertTrue("actual native buffer required",native.nativeProcessed)
        }
    }
    @Test fun warmedSyntheticBufferTiming(){
        if(System.getProperty("mradio.requireNativePcm")!="true")return
        val n=48000*4
        val source=buffer(n).apply{repeat(n/2){putShort((it*3917%50000-25000).toShort())};flip()}
        val out=buffer(n)
        val s=SoundSettings(true)
        val a=PcmNormalizer();val b=PcmNormalizer(false)
        a.configure(48000,s);b.configure(48000,s)
        fun batch(p:PcmNormalizer):Long=measureNanoTime{repeat(20){source.position(0);out.clear();p.process(source,out,2,false,s)}}
        repeat(3){batch(a);batch(b)}
        val native=mutableListOf<Long>();val ref=mutableListOf<Long>()
        repeat(5){if(it%2==0){native+=batch(a);ref+=batch(b)}else{ref+=batch(b);native+=batch(a)}}
        assertTrue(a.nativeProcessed)
        println("PCM synthetic 20x 1s median ns: Kotlin=${ref.sorted()[2]} Rust+JNI=${native.sorted()[2]}")
    }
}
