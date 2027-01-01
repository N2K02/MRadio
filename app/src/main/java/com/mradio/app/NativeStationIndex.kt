package com.mradio.app

import android.util.Log

/** One bounded batch of local genre tags and exclusion flags. Station ids,
 * names, URLs and Unicode sorting remain managed. */
internal object NativeStationIndex {
    private external fun filterNative(tags:String,offsets:IntArray,exclude:IntArray,genre:String):IntArray?
    private val ready by lazy {
        try{
            System.loadLibrary("mradio_pcm")
            val ok=filterNative(" News, jazzJAZZblues",intArrayOf(0,11,15,20),intArrayOf(0,0,1),"jAzZ")?.contentEquals(intArrayOf(0,1))==true
            if(ok)runCatching{Log.i("MRADIO-HABITS","RUST_STATION_INDEX_PARITY_OK")}
            ok
        }catch(_:LinkageError){false}catch(_:SecurityException){false}
    }
    fun verified():Boolean=ready
    fun filter(stations:List<Station>,genre:String,workingOnly:Boolean,broken:Set<String>):List<Station>?{
        if(stations.size !in 16..4096||genre.length>128||genre=="All genres"||!ready)return null
        val offsets=IntArray(stations.size+1)
        val exclude=IntArray(stations.size)
        val tags=StringBuilder()
        for(i in stations.indices){
            val s=stations[i]
            if(s.tags.length>1_048_576-tags.length)return null
            tags.append(s.tags);offsets[i+1]=tags.length
            exclude[i]=if(workingOnly&&s.id in broken)1 else 0
        }
        val result=try{filterNative(tags.toString(),offsets,exclude,genre)}catch(_:LinkageError){null}catch(_:SecurityException){null}?:return null
        var previous=-1
        for(i in result){if(i<=previous||i !in stations.indices||exclude[i]!=0)return null;previous=i}
        return result.map{stations[it]}
    }
}
