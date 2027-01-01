package com.mradio.app

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl

@OptIn(UnstableApi::class)
internal class AdaptiveLoadControl(private val buffer: AdaptiveBuffer) : DefaultLoadControl() {
    // Stations send at most a few seconds ahead, so waiting has a limit even on a bad connection.
    private var waitingSince = 0L

    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean {
        if (!super.shouldStartPlayback(parameters)) return false
        val now = android.os.SystemClock.elapsedRealtime()
        val required = buffer.requiredMs()
        val decision = LiveStartPolicy.decide(waitingSince, now, parameters.bufferedDurationUs, required)
        waitingSince = if (decision == LiveStartPolicy.START) 0L else decision
        return decision == LiveStartPolicy.START
    }
}

/** Native policy with an exact reference for missing linkage or invalid input. */
internal object LiveStartPolicy {
    const val START = -1L
    fun decide(waiting:Long,now:Long,bufferedUs:Long,requiredMs:Long,allowNative:Boolean=true):Long {
        if(allowNative && NativePcm.available()) {
            val result=try { NativePcm.liveStartNative(waiting,now,bufferedUs,requiredMs) }
                catch(_:LinkageError){-2L} catch(_:SecurityException){-2L}
            if(result==START || (result>=0 && result==(if(waiting==0L) now else waiting))) return result
        }
        return managed(waiting,now,bufferedUs,requiredMs)
    }
    fun managed(waiting:Long,now:Long,bufferedUs:Long,requiredMs:Long):Long {
        if(bufferedUs/1000>=requiredMs)return START
        val since=if(waiting==0L)now else waiting
        return if(now-since>=requiredMs)START else since
    }
}

/** A radio paused for a while continues live, not with the sound that was buffered back then. */
internal object LiveResume {
    const val AFTER_MS = 30_000L
    fun shouldRejoin(pausedForMs: Long?, transient: Boolean, allowNative:Boolean=true): Boolean {
        if(allowNative && NativePcm.available()) {
            val result=try { NativePcm.liveRejoinNative(pausedForMs?:-1L,transient) }
                catch(_:LinkageError){-1} catch(_:SecurityException){-1}
            if(result==0 || result==1)return result==1
        }
        return !transient && pausedForMs != null && pausedForMs >= AFTER_MS
    }
}
