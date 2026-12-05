package gr.seemsfunny.activitybridge

import android.util.Xml
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ActivityRecord(
    val source: String,
    val type: String,
    val start: String,
    val end: String,
    val value: Double,
    val id: String
)

data class ActivityImportResult(val records: List<ActivityRecord>, val skipped: Int)
data class ActivitySummary(val value: Double?, val count: Int, val overlap: Boolean, val minimum: Double?, val maximum: Double?)
data class ActivityRideSummary(val count: Int, val mean: Double?, val minimum: Double?, val maximum: Double?)

object ActivityData {
    private val bounds = mapOf(
        "steps" to (0.0..1_000_000.0),
        "heart_rate" to (1.0..300.0),
        "resting_heart_rate" to (1.0..300.0),
        "spo2" to (0.0..100.0),
        "sleep" to (0.0..1440.0),
        "active_calories" to (0.0..30_000.0),
        "cycling_distance" to (0.0..2_000.0)
    )
    private val totals = setOf("steps", "sleep", "active_calories", "cycling_distance")

    fun normalize(record: ActivityRecord): ActivityRecord {
        require(record.source.isNotBlank() && record.source.length <= 120) { "Invalid source" }
        require(record.type in bounds) { "Unsupported measurement type" }
        val start = Instant.parse(record.start)
        val end = Instant.parse(record.end)
        require(!end.isBefore(start)) { "Invalid measurement interval" }
        if (record.type in totals) require(end.isAfter(start)) { "Invalid interval" }
        if (record.type == "sleep") require(record.value <= java.time.Duration.between(start, end).toMillis() / 60000.0 + 0.001) { "Invalid sleep duration" }
        require(record.value.isFinite() && record.value in bounds.getValue(record.type)) { "Invalid measurement value" }
        if (record.type == "steps") require(record.value % 1.0 == 0.0) { "Steps must be an integer" }
        require(record.id.length <= 200) { "Invalid measurement id" }
        return record.copy(source = record.source.trim(), id = record.id.ifBlank { "interval:${record.start}:${record.end}" })
    }

    fun parseJson(raw: String): List<ActivityRecord> {
        require(raw.length <= 20 * 1024 * 1024) { "Το αρχείο υπερβαίνει τα 20 MB." }
        val root = JSONObject(raw)
        require(root.optInt("version") == 1) { "Μη υποστηριζόμενη έκδοση JSON." }
        val rows = root.optJSONArray("records") ?: error("Δεν βρέθηκε λίστα μετρήσεων.")
        require(rows.length() <= 250_000) { "Υπερβολικά πολλές μετρήσεις." }
        val parsed = ArrayList<ActivityRecord>(rows.length())
        for (i in 0 until rows.length()) {
            val item = rows.optJSONObject(i) ?: continue
            val record = runCatching {
                normalize(
                    ActivityRecord(
                        item.getString("source"), item.getString("type"), item.getString("start"),
                        item.getString("end"), item.getDouble("value"), item.optString("id")
                    )
                )
            }.getOrNull()
            if (record != null) parsed += record
        }
        return merge(emptyList(), parsed)
    }

    fun merge(existing: List<ActivityRecord>, incoming: List<ActivityRecord>): List<ActivityRecord> {
        require(existing.size + incoming.size <= 500_000)
        val merged = LinkedHashMap<String, ActivityRecord>()
        (existing + incoming).forEach { raw ->
            val record = normalize(raw)
            val key = if (record.id.isNotBlank()) {
                JSONArray().put(record.source).put(record.type).put(record.id).toString()
            } else {
                JSONArray().put(record.source).put(record.type).put(record.start).put(record.end).toString()
            }
            merged[key] = record
        }
        require(merged.size <= 250_000) { "Υπερβολικά πολλές μετρήσεις." }
        return merged.values.toList()
    }

    fun toJson(records: List<ActivityRecord>): String {
        val rows = JSONArray()
        records.forEach { r ->
            rows.put(
                JSONObject().put("source", r.source).put("type", r.type).put("start", r.start)
                    .put("end", r.end).put("value", r.value).put("id", r.id)
            )
        }
        return JSONObject().put("version", 1).put("records", rows).toString(2)
    }

    fun csv(records: List<ActivityRecord>): String {
        fun quote(value: Any?): String {
            var text = value?.toString().orEmpty()
            if (text.trimStart().startsWith("=") || text.trimStart().startsWith("+") ||
                text.trimStart().startsWith("-") || text.trimStart().startsWith("@")) text = "'$text"
            return "\"" + text.replace("\"", "\"\"") + "\""
        }
        return buildString {
            appendLine("source,type,start,end,value,id")
            records.forEach { r ->
                append(listOf(r.source, r.type, r.start, r.end, r.value, r.id).joinToString(",") { quote(it) })
                append("\r\n")
            }
        }
    }

    fun importAppleXml(xml: String): ActivityImportResult {
        require(xml.length <= 20 * 1024 * 1024) { "Το XML υπερβαίνει τα 20 MB." }
        val parser = Xml.newPullParser()
        runCatching { parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false) }
        parser.setInput(xml.reader())
        val records = mutableListOf<ActivityRecord>()
        var skipped = 0
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "Record") {
                val typeName = parser.getAttributeValue(null, "type").orEmpty()
                val start = parser.getAttributeValue(null, "startDate").orEmpty()
                val end = parser.getAttributeValue(null, "endDate").orEmpty()
                val unit = parser.getAttributeValue(null, "unit").orEmpty()
                val rawValue = parser.getAttributeValue(null, "value").orEmpty()
                val source = parser.getAttributeValue(null, "sourceName").orEmpty().ifBlank { "Unknown" }
                val converted = appleType(typeName, unit, rawValue)
                if (converted == null) {
                    skipped++
                } else {
                    val record = runCatching {
                        normalize(
                            ActivityRecord(
                                "Apple Health/$source", converted.first,
                                appleDate(start), appleDate(end), converted.second,
                                "apple:$typeName:$start:$end:$source"
                            )
                        )
                    }.getOrNull()
                    if (record == null) skipped++ else records += record
                }
                require(records.size <= 250_000) { "Πάρα πολλές εγγραφές. Επίλεξε μικρότερο export." }
            }
            event = parser.next()
        }
        return ActivityImportResult(merge(emptyList(), records), skipped)
    }

    private fun appleType(type: String, unit: String, raw: String): Pair<String, Double>? {
        val value = raw.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
        return when (type) {
            "HKQuantityTypeIdentifierStepCount" -> if (unit == "count") "steps" to value else null
            "HKQuantityTypeIdentifierHeartRate" -> if (unit == "count/min") "heart_rate" to value else null
            "HKQuantityTypeIdentifierRestingHeartRate" -> if (unit == "count/min") "resting_heart_rate" to value else null
            "HKQuantityTypeIdentifierOxygenSaturation" -> if (unit == "%") "spo2" to (value * 100.0) else null
            "HKQuantityTypeIdentifierActiveEnergyBurned" -> when (unit) {
                "kcal" -> "active_calories" to value
                "kJ" -> "active_calories" to (value / 4.184)
                else -> null
            }
            "HKQuantityTypeIdentifierDistanceCycling" -> when (unit) {
                "km" -> "cycling_distance" to value
                "m" -> "cycling_distance" to (value / 1000.0)
                else -> null
            }
            else -> null
        }
    }

    private fun appleDate(value: String): String {
        val normalized = value.replace(Regex("([+-]\\\\d{2})(\\\\d{2})$"), "$1:$2")
        return runCatching { Instant.parse(normalized).toString() }.getOrElse {
            val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss Z", Locale.US)
            java.time.OffsetDateTime.parse(value, formatter).toInstant().toString()
        }
    }

    fun summarize(records: List<ActivityRecord>): Map<String, ActivitySummary> =
        bounds.keys.associateWith { type ->
            val rows = records.filter { it.type == type }.sortedBy { it.start }
            if (rows.isEmpty()) return@associateWith ActivitySummary(null, 0, false, null, null)
            var latestEnd = ""
            var overlap = false
            rows.forEach { row ->
                if (row.start < latestEnd) overlap = true
                if (row.end > latestEnd) latestEnd = row.end
            }
            val values = rows.map { it.value }
            val value = when {
                type in totals && overlap -> null
                type in totals -> values.sum()
                else -> values.average()
            }
            ActivitySummary(value, rows.size, type in totals && overlap, values.minOrNull(), values.maxOrNull())
        }

    fun select(records: List<ActivityRecord>, source: String?, from: LocalDate, to: LocalDate): List<ActivityRecord> =
        records.filter { row ->
            (source.isNullOrBlank() || row.source == source) &&
                runCatching {
                    val date = dateOf(row)
                    !date.isBefore(from) && !date.isAfter(to)
                }.getOrDefault(false)
        }

    fun rideSummary(records: List<ActivityRecord>, source: String, start: String, end: String): ActivityRideSummary {
        val startInstant = Instant.parse(start)
        val endInstant = Instant.parse(end)
        require(startInstant < endInstant) { "Invalid ride interval" }
        val samples = records.filter { row ->
            row.source == source && row.type == "heart_rate" &&
                Instant.parse(row.start) >= startInstant && Instant.parse(row.start) <= endInstant
        }.map { it.value }
        return ActivityRideSummary(samples.size, samples.average().takeIf { samples.isNotEmpty() }, samples.minOrNull(), samples.maxOrNull())
    }

    fun latestByType(records: List<ActivityRecord>): Map<String, ActivityRecord> =
        records.groupBy { it.type }.mapValues { (_, rows) -> rows.maxBy { it.end } }

    fun dateOf(record: ActivityRecord, zone: ZoneId = ZoneId.of("Europe/Athens")) =
        Instant.parse(if (record.type == "sleep") record.end else record.start).atZone(zone).toLocalDate()
}
