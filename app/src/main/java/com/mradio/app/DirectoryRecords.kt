package com.mradio.app

import org.json.JSONArray
import org.json.JSONObject

/** A full-document validated record index; original JSONObject conversion
 * remains authoritative. Noncanonical JSON uses the old JSONArray path. */
internal class DirectoryRecords private constructor(
    private val source: String?, private val spans: IntArray?, private val managed: JSONArray?,
    private val projected: Boolean = false
) {
    val native: Boolean get() = spans != null
    val size: Int get() = spans?.size?.div(if(projected) 21 else 2) ?: managed!!.length()
    operator fun get(i: Int): JSONObject = if (spans == null) managed!!.getJSONObject(i)
        else if (!projected) JSONObject(source!!.substring(spans[2*i], spans[2*i+1]))
        else JSONObject(buildString {
            append('{')
            val at=21*i
            repeat(spans[at]) { field ->
                if(field>0)append(',')
                append(source!!, spans[at+1+2*field], spans[at+2+2*field])
            }
            append('}')
        })
    fun objects(): Sequence<JSONObject> = (0 until size).asSequence().map { get(it) }

    companion object {
        @JvmStatic private external fun scan(input: String): IntArray?
        @JvmStatic private external fun project(input: String): IntArray?
        private val ready by lazy {
            try {
                System.loadLibrary("mradio_pcm")
                scan("[{}, {\"a\":true}]")?.contentEquals(intArrayOf(1,3,5,15)) == true &&
                    scan("[{},]") == null && project("[{}, {\"name\":\"A\"}]")?.let { it.size==42 && it[0]==0 && it[21]==1 && it[22]==6 && it[23]==16 } == true
            } catch (_: LinkageError) { false } catch (_: SecurityException) { false }
        }
        fun parse(input: String, useNative: Boolean = true, stationFieldsOnly: Boolean = false): DirectoryRecords {
            if(stationFieldsOnly && useNative && input.length<=BoundedRadioInput.DIRECTORY_JSON_BYTES && ready) {
                val selected=try{project(input)}catch(_:LinkageError){null}catch(_:SecurityException){null}
                if(selected!=null&&selected.size<=512*21&&selected.size%21==0) {
                    var previous=0;var valid=true
                    for(i in selected.indices step 21) {
                        val fields=selected[i]
                        if(fields !in 0..10){valid=false;break}
                        for(field in 0 until fields) {
                            val a=selected[i+1+2*field];val b=selected[i+2+2*field]
                            if(a<previous||b<=a||b>input.length||input[a]!='"'){valid=false;break}
                            previous=b
                        }
                        if(!valid)break
                    }
                    if(valid)return DirectoryRecords(input,selected,null,true)
                }
                // Noncanonical/complex station JSON must use the existing
                // full parser, rather than retrying a less strict projection.
                return DirectoryRecords(null,null,JSONArray(input))
            }
            val spans = if(useNative && input.length<=BoundedRadioInput.DIRECTORY_JSON_BYTES && ready) {
                try { scan(input) } catch (_: LinkageError) { null } catch (_: SecurityException) { null }
            } else null
            if(spans != null && spans.size<=8192 && spans.size%2==0) {
                var previous=0
                var valid=true
                for(i in spans.indices step 2) {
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
