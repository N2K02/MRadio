package com.mradio.app

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** One direct buffer batch, no native audio ownership. The Java engine's
 * same state is used for heap/unsupported/failed native paths. */
internal object NativePcm {
    const val MAX_BYTES = 1_048_576
    @JvmStatic private external fun processDirect(input:ByteBuffer, at:Int, output:ByteBuffer,dest:Int,count:Int,
        channels:Int,floating:Boolean,enabled:Boolean,state:FloatArray):Boolean
    private val ready by lazy {
        try {
            System.loadLibrary("mradio_pcm")
            val source=ByteBuffer.allocateDirect(8).order(ByteOrder.nativeOrder()).apply { putFloat(0.75f);putFloat(-0.25f);flip() }
            val target=ByteBuffer.allocateDirect(8).order(ByteOrder.nativeOrder())
            val reference=SoundEngine().apply { configure(48000); apply(SoundSettings(true));reset() }
            val state=FloatArray(9).also { reference.snapshot(it) }
            val gain=reference.nextGain(0.75f,-0.25f)
            processDirect(source,0,target,0,8,2,true,true,state) &&
                kotlin.math.abs(target.getFloat(0)-0.75f*gain)<1e-6f &&
                kotlin.math.abs(target.getFloat(4)+0.25f*gain)<1e-6f
        }catch(_:LinkageError){false}catch(_:SecurityException){false}
    }
    @JvmStatic external fun focusEvent(requested: Boolean, temporary: Boolean, clear: Boolean, tracked: Boolean): Int
    @JvmStatic external fun liveStartNative(waiting:Long,now:Long,bufferedUs:Long,requiredMs:Long):Long
    @JvmStatic external fun liveRejoinNative(pausedMs:Long,transient:Boolean):Int
    @JvmStatic external fun sharedLinkNative(text:String,kind:Int):Long
    fun available():Boolean=ready
    fun process(input:ByteBuffer,out:ByteBuffer,count:Int,channels:Int,isFloat:Boolean,
                enabled:Boolean,engine:SoundEngine,state:FloatArray):Boolean {
        if(!input.isDirect||!out.isDirect||out.isReadOnly||input.order()!=ByteOrder.nativeOrder()||
            out.order()!=ByteOrder.nativeOrder()||count !in 1..MAX_BYTES||count>input.remaining()||count>out.remaining()||!ready) return false
        engine.snapshot(state)
        if(!try{processDirect(input,input.position(),out,out.position(),count,channels,isFloat,enabled,state)}
            catch(_:LinkageError){false}catch(_:SecurityException){false})return false
        engine.restore(state)
        input.position(input.position()+count);out.position(out.position()+count)
        return true
    }
}
