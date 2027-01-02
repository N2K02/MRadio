package com.mradio.app

/** Original local M3U structural scan. No URL parsing, file I/O or mutation.
 * Source spans preserve Java UTF-16 including lone surrogates. */
internal object NativePlaylist {
    @JvmStatic private external fun scan(content: String): IntArray?
    private val ready by lazy {
        try {
            System.loadLibrary("mradio_pcm")
            val sample="#EXTINF:-1, A\nhttps://example.test"
            scan(sample)?.contentEquals(intArrayOf(12,13,14,34))==true
        } catch (_: LinkageError) { false } catch (_: SecurityException) { false }
    }
    fun offsets(content:String):IntArray? {
        if(content.length>BoundedRadioInput.LOCAL_PLAYLIST_BYTES||!ready)return null
        val result=try { scan(content) } catch (_: LinkageError) { null } catch (_: SecurityException) { null } ?:return null
        if(result.size>501*4||result.size%4!=0)return null
        var previous=0
        for (i in result.indices step 4) {
            val a=result[i]; val b=result[i+1]; val u=result[i+2]; val v=result[i+3]
            if(u<previous||u>=v||v>content.length)return null
            if(!(a==-1&&b==-1) && (a<previous||b<=a||b-a>100||b>u))return null
            previous=v
        }
        return result
    }
}
