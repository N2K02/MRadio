package com.mradio.app

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDateTime
import kotlin.math.pow

/**
 * A small model that learns on the phone which station is usually played at this time.
 *
 * Each station has 48 weights: 24 hours on weekdays and 24 at weekends. Every minute of real
 * listening strengthens the current hour, and all weights fade day by day, so the model follows
 * new habits and forgets old ones. A prediction also looks at the neighbouring hours and, a
 * little, at the other kind of day. Nothing leaves the phone.
 */
internal class ListeningHabits private constructor(
    private val weights: MutableMap<String, DoubleArray>,
    private var day: Long,
) {
    constructor() : this(LinkedHashMap(), NO_DAY)

    data class Pick(val stationId: String, val confidence: Double)

    /** Learns from [durationMs] of listening to [stationId] that ended at [now]. */
    fun learn(stationId: String, durationMs: Long, now: LocalDateTime) {
        if (durationMs <= 0L || durationMs > MAX_STEP_MS || stationId.isBlank()) return
        val today=now.toLocalDate().toEpochDay()
        if (learnNative(stationId,durationMs,today,slot(now))) return
        learnReference(stationId,durationMs,now)
    }

    internal fun learnReference(stationId: String, durationMs: Long, now: LocalDateTime) {
        if (durationMs <= 0L || durationMs > MAX_STEP_MS || stationId.isBlank()) return
        fade(now.toLocalDate().toEpochDay())
        val slots = weights.getOrPut(stationId) { DoubleArray(SLOTS) }
        slots[slot(now)] += durationMs / 60_000.0
        while (weights.size > MAX_STATIONS) {
            weights.entries.filter { it.key != stationId }.minByOrNull { it.value.sum() }
                ?.let { weights.remove(it.key) } ?: break
        }
    }

    private fun learnNative(stationId:String,duration:Long,today:Long,slot:Int):Boolean {
        // Larger legacy models retain the exact managed path and its eviction.
        if(weights.size>MAX_STATIONS)return false
        val passed=if(day==NO_DAY)0L else today-day
        val fade=passed>0
        // Ordinary checkpoint updates only one row, not the whole model.
        if(!fade&&(stationId in weights||weights.size<MAX_STATIONS)){
            val row=weights[stationId]?.copyOf()?:DoubleArray(SLOTS)
            val kept=NativeListeningModel.learn(row,1,0,slot,duration/60_000.0,1.0,false)?:return false
            if(!kept.contentEquals(intArrayOf(0)))return false
            weights[stationId]=row;day=today
            return true
        }
        val ids=weights.keys.toMutableList()
        if(stationId !in weights)ids.add(stationId)
        val target=ids.indexOf(stationId)
        val rows=DoubleArray(ids.size*SLOTS)
        for((i,id) in ids.withIndex())weights[id]?.copyInto(rows,i*SLOTS)
        val factor=if(fade)DAILY_FADE.pow(passed.toDouble()) else 1.0
        val keep=NativeListeningModel.learn(rows,ids.size,target,slot,duration/60_000.0,factor,fade)?:return false
        val result=LinkedHashMap<String,DoubleArray>(keep.size)
        for(i in keep)result[ids[i]]=rows.copyOfRange(i*SLOTS,(i+1)*SLOTS)
        weights.clear();weights.putAll(result);day=today
        return true
    }

    /** The usual station around [now] among [available], or null while there is no clear habit. */
    fun predict(now: LocalDateTime, available: Set<String>): Pick? {
        if(weights.size in 1..MAX_STATIONS){
            val ids=weights.keys.toList()
            val rows=DoubleArray(ids.size*SLOTS)
            val mask=IntArray(ids.size)
            for((i,id) in ids.withIndex()){
                weights.getValue(id).copyInto(rows,i*SLOTS)
                mask[i]=if(id in available)1 else 0
            }
            NativeListeningModel.predict(rows,mask,now.hour,weekend(now))?.let {
                return if(it.index<0)null else Pick(ids[it.index],it.confidence)
            }
        }
        return predictReference(now,available)
    }

    internal fun predictReference(now:LocalDateTime,available:Set<String>):Pick? {
        val scores = weights.filterKeys { it in available }.mapValues { (_, slots) -> score(slots, now) }
        val best = scores.maxByOrNull { it.value } ?: return null
        val total = scores.values.sum()
        if (best.value < MIN_MINUTES || total <= 0.0) return null
        val confidence = best.value / total
        return if (confidence >= MIN_CONFIDENCE) Pick(best.key, confidence) else null
    }

    private fun score(slots: DoubleArray, now: LocalDateTime): Double {
        val own = if (weekend(now)) HOURS else 0
        val other = HOURS - own
        return listOf(-1 to 0.5, 0 to 1.0, 1 to 0.5).sumOf { (offset, weight) ->
            val hour = Math.floorMod(now.hour + offset, HOURS)
            weight * (slots[own + hour] + OTHER_DAY_WEIGHT * slots[other + hour])
        }
    }

    private fun fade(today: Long) {
        val passed = if (day == NO_DAY) 0L else today - day
        // A clock set backwards must not strengthen old habits.
        if (passed > 0L) {
            val factor = DAILY_FADE.pow(passed.toDouble())
            weights.values.forEach { slots -> for (i in slots.indices) slots[i] *= factor }
            weights.entries.removeAll { it.value.sum() < FORGET_BELOW }
        }
        day = today
    }

    fun toJson(): String = JSONObject()
        .put("day", day)
        .put("stations", JSONObject().apply {
            weights.forEach { (id, slots) ->
                put(id, JSONArray().apply { slots.forEach { put(Math.round(it * 100.0) / 100.0) } })
            }
        }).toString()

    companion object {
        private const val HOURS = 24
        private const val SLOTS = HOURS * 2
        private const val NO_DAY = Long.MIN_VALUE
        private const val MAX_STEP_MS = 5 * 60_000L
        private const val MAX_STATIONS = 40
        private const val DAILY_FADE = 0.97
        private const val FORGET_BELOW = 0.5
        private const val OTHER_DAY_WEIGHT = 0.25
        private const val MIN_MINUTES = 15.0
        private const val MIN_CONFIDENCE = 0.5

        private fun weekend(now: LocalDateTime) =
            now.dayOfWeek == DayOfWeek.SATURDAY || now.dayOfWeek == DayOfWeek.SUNDAY

        private fun slot(now: LocalDateTime) = (if (weekend(now)) HOURS else 0) + now.hour

        /** Damaged data starts a new model instead of failing. */
        fun fromJson(json: String?): ListeningHabits = runCatching {
            val root = JSONObject(json!!)
            val stations = root.getJSONObject("stations")
            val weights = LinkedHashMap<String, DoubleArray>()
            stations.keys().forEach { id ->
                val values = stations.getJSONArray(id)
                require(values.length() == SLOTS)
                weights[id] = DoubleArray(SLOTS) { i ->
                    values.getDouble(i).also { require(it.isFinite() && it >= 0.0) }
                }
            }
            ListeningHabits(weights, root.getLong("day"))
        }.getOrElse { ListeningHabits() }
    }
}

/** What to start when the app or Android Auto starts playback by itself. */
internal object AutoPlayChoice {
    /** Coming back within this time continues the same station instead of following the habit. */
    const val CONTINUE_WITHIN_MS = 60 * 60_000L

    fun choose(lastPlayed: String?, sinceLastPlayedMs: Long?, usual: String?): String? = when {
        usual == null -> lastPlayed
        lastPlayed != null && sinceLastPlayedMs != null &&
            sinceLastPlayedMs in 0..CONTINUE_WITHIN_MS -> lastPlayed
        else -> usual
    }
}
