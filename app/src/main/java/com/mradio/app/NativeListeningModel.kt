package com.mradio.app

import android.util.Log

/** One batched numeric operation; all station identities, dates and JSON remain
 * managed. Caller only commits returned scratch rows after validation. */
internal object NativeListeningModel {
    const val SLOTS=48
    const val MAX=41
    private external fun predictNative(rows:DoubleArray, eligible:IntArray, hour:Int, weekend:Boolean):DoubleArray?
    private external fun learnNative(rows:DoubleArray, count:Int, target:Int, slot:Int, minutes:Double, factor:Double, fade:Boolean):IntArray?
    private val ready by lazy {
        try {
            System.loadLibrary("mradio_pcm")
            val rows=DoubleArray(2*SLOTS).apply{this[0]=25.0;this[SLOTS]=25.0}
            val pick=predictNative(rows,intArrayOf(1,1),0,false)
            val learning=DoubleArray(2*SLOTS).apply{this[0]=0.1;this[SLOTS]=5.0}
            val kept=learnNative(learning,2,0,5,1.0,0.5,true)
            val good=pick?.contentEquals(doubleArrayOf(0.0,0.5))==true&&
                kept?.contentEquals(intArrayOf(1,0))==true&&learning[0]==0.0&&learning[5]==1.0
            if(good)runCatching{Log.i("MRADIO-HABITS","RUST_LISTENING_MODEL_PARITY_OK")}
            good
        }catch(_:LinkageError){false}catch(_:SecurityException){false}
    }
    fun verified():Boolean=ready
    private val productionLogged=java.util.concurrent.atomic.AtomicBoolean()
    data class Prediction(val index:Int,val confidence:Double)
    fun predict(rows:DoubleArray,mask:IntArray,hour:Int,weekend:Boolean):Prediction?{
        if(mask.size !in 1..MAX||rows.size!=mask.size*SLOTS||hour !in 0..23||!ready)return null
        val out=try{predictNative(rows,mask,hour,weekend)}catch(_:LinkageError){null}catch(_:SecurityException){null}?:return null
        if(out.size!=2||!out[0].isFinite()||!out[1].isFinite()||out[0]!=out[0].toInt().toDouble())return null
        val i=out[0].toInt();val conf=out[1]
        if(i==-1&&conf==0.0)return Prediction(i,conf)
        return if(i in mask.indices&&mask[i]==1&&conf in 0.5..1.0) Prediction(i,conf) else null
    }
    fun learn(rows:DoubleArray,count:Int,target:Int,slot:Int,minutes:Double,factor:Double,fade:Boolean):IntArray?{
        if(count !in 1..MAX||rows.size!=count*SLOTS||target !in 0 until count||slot !in 0 until SLOTS||!ready)return null
        val result=try{learnNative(rows,count,target,slot,minutes,factor,fade)}catch(_:LinkageError){null}catch(_:SecurityException){null}?:return null
        if(result.size !in 1..40||target !in result||result.any{it !in 0 until count}||result.toSet().size!=result.size||
            rows.any{!it.isFinite()||it<0.0})return null
        if(productionLogged.compareAndSet(false,true))runCatching{Log.i("MRADIO-HABITS","RUST_LISTENING_MODEL_PRODUCTION_OK")}
        return result
    }
}
