package com.mradio.app

/**
 * Extract stream and app-deep-link URLs from text shared by messaging apps and browsers.
 * Regex escaping is deliberately single-backslash here: Kotlin raw strings do not
 * process backslashes, so \s matches whitespace and \? matches a literal question mark.
 */
internal object StreamLinkParser {
    private val deepLink = Regex("""mradio://open\?[^\s<>"'`]+""", RegexOption.IGNORE_CASE)
    private val httpUrl = Regex("""https?://[^\s<>"'`]+""", RegexOption.IGNORE_CASE)

    fun deepLinkFromSharedText(text: String): String? = extract(text,1)
    fun httpUrlFromText(text: String): String? = extract(text,0)

    internal fun managed(text:String,kind:Int):String? =
        (if(kind==1)deepLink else httpUrl).find(text)?.value?.trimEnd('.', ',', ')', ']', '}')

    internal fun extract(text:String,kind:Int,allowNative:Boolean=true):String? {
        if(allowNative&&text.length<=65_536&&NativePcm.available()){
            val packed=try{NativePcm.sharedLinkNative(text,kind)}
                catch(_:LinkageError){-2L} catch(_:SecurityException){-2L}
            if(packed==-1L)return null
            if(packed>=0L){
                val start=(packed ushr 32).toInt()
                val end=packed.toInt()
                if(start in text.indices&&end in start+1..text.length)
                    return text.substring(start,end)
            }
        }
        return managed(text,kind)
    }
}
