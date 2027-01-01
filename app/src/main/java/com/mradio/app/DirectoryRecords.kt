package com.mradio.app

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

/** Field order is the native projection ABI. Only conventional scalar values
 * are projected. Other representations retain the platform's exact coercions. */
internal interface StationFields {
    fun text(field:Int):String
    fun number(field:Int):Int
}

internal class DirectoryRecords private constructor(
    private val source:String?,private val spans:IntArray?,private val managed:JSONArray?,
    private val projected:Boolean=false
) {
    val native:Boolean get()=spans!=null
    val directStationFields:Boolean get()=projected
    val size:Int get()=spans?.size?.div(if(projected) STRIDE else 2)?:managed!!.length()

    private fun has(row:Int,field:Int)=spans!![row] and (1 shl field)!=0
    private fun fieldText(row:Int,field:Int):String {
        if(!has(row,field))return ""
        val start=spans!![row+1+field*2];val end=spans[row+2+field*2]
        val input=source!!
        // No JSON object construction or parsing on the normal path.
        // Escaped scalars use the platform tokenizer to preserve its exact
        // UTF-16 decoding behavior; the native scanner already validated them.
        return if(spans[row] and (1 shl (10+field))==0)input.substring(start+1,end-1)
            else JSONTokener(input.substring(start,end)).nextValue() as String
    }
    private fun fieldNumber(row:Int,field:Int):Int =
        if(has(row,field))spans!![row+1+field*2] else 0

    fun stationRows():Sequence<StationFields> = (0 until size).asSequence().map { i ->
        if(projected) {
            val row=i*STRIDE
            object:StationFields {
                override fun text(field:Int)=fieldText(row,field)
                override fun number(field:Int)=fieldNumber(row,field)
            }
        } else {
            val record=get(i)
            object:StationFields {
                override fun text(field:Int)=record.optString(KEYS[field])
                override fun number(field:Int)=record.optInt(KEYS[field])
            }
        }
    }

    operator fun get(i:Int):JSONObject {
        if(spans==null)return managed!!.getJSONObject(i)
        if(!projected)return JSONObject(source!!.substring(spans[2*i],spans[2*i+1]))
        val row=i*STRIDE
        return JSONObject().apply {
            for(field in KEYS.indices)if(has(row,field))
                put(KEYS[field],if(field<8)fieldText(row,field) else fieldNumber(row,field))
        }
    }
    fun objects():Sequence<JSONObject> = (0 until size).asSequence().map { get(it) }

    companion object {
        private const val STRIDE=21
        private val KEYS=arrayOf("stationuuid","name","url","url_resolved","favicon","tags","countrycode","state","lastcheckok","bitrate")
        @JvmStatic private external fun scan(input:String):IntArray?
        @JvmStatic private external fun project(input:String):IntArray?
        private val ready by lazy {
            try {
                System.loadLibrary("mradio_pcm")
                scan("[{}, {\"a\":true}]")?.contentEquals(intArrayOf(1,3,5,15))==true &&
                    scan("[{},]")==null && project("[{}, {\"name\":\"A\"}]")?.let {
                        it.size==42&&it[0]==0&&it[21]==2&&it[24]==13&&it[25]==16
                    }==true
            }catch(_:LinkageError){false}catch(_:SecurityException){false}
        }
        fun parse(input:String,useNative:Boolean=true,stationFieldsOnly:Boolean=false):DirectoryRecords {
            if(stationFieldsOnly&&useNative&&input.length<=BoundedRadioInput.DIRECTORY_JSON_BYTES&&ready){
                val selected=try{project(input)}catch(_:LinkageError){null}catch(_:SecurityException){null}
                if(selected!=null&&selected.size<=512*STRIDE&&selected.size%STRIDE==0){
                    var valid=true
                    var previousEnd=0
                    for(row in selected.indices step STRIDE){
                        val mask=selected[row]
                        if(mask !in 0..262143 || ((mask ushr 10) and mask.inv())!=0){valid=false;break}
                        var last=previousEnd
                        for(field in 0..7)if(mask and (1 shl field)!=0){
                            val a=selected[row+1+2*field];val b=selected[row+2+2*field]
                            if(a<previousEnd||a>input.length-2||b<a+2||b>input.length||input[a]!='"'||input[b-1]!='"'){valid=false;break}
                            last=maxOf(last,b)
                            // Distinct string spans must never overlap.
                            for(other in 0 until field)if(mask and (1 shl other)!=0){
                                val x=selected[row+1+2*other];val y=selected[row+2+2*other]
                                if(a<y&&x<b){valid=false;break}
                            }
                            if(!valid)break
                        }
                        if(!valid)break
                        previousEnd=last
                    }
                    if(valid)return DirectoryRecords(input,selected,null,true)
                }
                return DirectoryRecords(null,null,JSONArray(input))
            }
            val spans=if(useNative&&input.length<=BoundedRadioInput.DIRECTORY_JSON_BYTES&&ready)
                try{scan(input)}catch(_:LinkageError){null}catch(_:SecurityException){null}
                else null
            if(spans!=null&&spans.size<=8192&&spans.size%2==0){
                var previous=0;var valid=true
                for(i in spans.indices step 2){
                    val a=spans[i];val b=spans[i+1]
                    if(a<previous||b<=a||b>input.length||input[a]!='{'||input[b-1]!='}') {valid=false;break}
                    previous=b
                }
                if(valid)return DirectoryRecords(input,spans,null)
            }
            return DirectoryRecords(null,null,JSONArray(input))
        }
    }
}
