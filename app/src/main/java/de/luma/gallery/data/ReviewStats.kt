package de.luma.gallery.data

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.TimeZone

data class ReviewTally(val bytes:Long=0,val count:Int=0) {
    operator fun plus(other:ReviewTally)=ReviewTally(bytes+other.bytes,count+other.count)
}
data class ReviewStatsSummary(val month:ReviewTally,val total:ReviewTally)

// Bilanz des Aussortierens je Monat (freigegebener Platz und Anzahl), nur nach bestätigtem Löschen fortgeschrieben
class ReviewStats(private val file:AtomicFile,private val zone:TimeZone=TimeZone.getDefault()) {
    constructor(context:Context):this(AtomicFile(File(context.applicationContext.filesDir,"gimbo-review-stats.json")))

    fun months():Map<String,ReviewTally> = synchronized(lock) {
        if(!file.baseFile.exists() && !File(file.baseFile.path+".bak").exists()) return emptyMap()
        // Beschädigte Datei zählt als leer, die Bilanz ist kein Grund für einen Absturz
        runCatching {
            val months=file.readJson().getJSONObject("months")
            months.keys().asSequence().associateWith {key->months.getJSONObject(key).let {ReviewTally(it.optLong("bytes"),it.optInt("count"))}}
        }.getOrDefault(emptyMap())
    }

    // Negative Werte nehmen einen Eintrag zurück (Rückgängig), nie unter null
    fun record(time:Long,bytes:Long,count:Int) {
        if(count==0) return
        synchronized(lock) {
            val months=months().toMutableMap();val key=monthKey(time,zone)
            val old=months[key] ?: ReviewTally()
            val next=ReviewTally((old.bytes+if(count>0) bytes.coerceAtLeast(0) else bytes).coerceAtLeast(0),(old.count+count).coerceAtLeast(0))
            if(next.count>0) months[key]=next else months.remove(key)
            val json=JSONObject();months.forEach {(month,tally)->json.put(month,JSONObject().put("bytes",tally.bytes).put("count",tally.count))}
            file.writeJson(JSONObject().put("months",json))
        }
        version.value++
    }

    // null, solange noch nie aussortiert wurde
    fun summary(time:Long):ReviewStatsSummary? {
        val months=months().takeIf {it.isNotEmpty()} ?: return null
        return ReviewStatsSummary(months[monthKey(time,zone)] ?: ReviewTally(),months.values.fold(ReviewTally()) {sum,tally->sum+tally})
    }

    companion object {
        private val lock=Any()
        private val version=MutableStateFlow(0)
        // Zählt bei jedem Eintrag hoch, damit die Startseite neu liest
        val changes:StateFlow<Int> get()=version
        fun monthKey(time:Long,zone:TimeZone=TimeZone.getDefault())=monthKey(Calendar.getInstance(zone).apply {timeInMillis=time})
        // Gleicher Schlüssel wie die Monatsübersicht der Galerie
        fun monthKey(calendar:Calendar):String="%04d-%02d".format(java.util.Locale.ROOT,calendar.get(Calendar.YEAR),calendar.get(Calendar.MONTH)+1)
    }
}
