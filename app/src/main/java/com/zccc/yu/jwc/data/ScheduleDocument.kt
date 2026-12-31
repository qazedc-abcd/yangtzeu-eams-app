package com.zccc.yu.jwc.data

import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.StringReader

/** A semester replaces complete weekdays. No day inherits its times from another day. */
data class ScheduleDocument(
    val revision: Long,
    val week: List<List<PeriodTime>>,
    val semesters: Map<String, Map<Int, List<PeriodTime>>>,
) {
    fun weekFor(semester: Semester?): List<List<PeriodTime>> {
        val changes = semester?.let { semesters["${it.schoolYear.trim()}-${it.term.trim()}"] } ?: return week
        return week.mapIndexed { day, periods -> changes[day] ?: periods }
    }

    companion object {
        private val weekdays = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")
        private val termKey = Regex("""(\d{4})-(\d{4})-[1-9]\d?""")
        private val range = Regex("""(?:[01]\d|2[0-3]):[0-5]\d-(?:[01]\d|2[0-3]):[0-5]\d""")

        val bundled by lazy {
            val input = checkNotNull(ScheduleDocument::class.java.getResourceAsStream("/schedule.json"))
            parse(input.bufferedReader().use { it.readText() })
        }

        fun restored(raw: String?): ScheduleDocument =
            raw?.let { runCatching { parse(it) }.getOrNull() }?.takeIf { it.revision >= bundled.revision } ?: bundled

        fun parse(raw: String): ScheduleDocument = JsonReader(StringReader(raw)).use { reader ->
            reader.strictness = Strictness.STRICT
            var revision = 0L
            var week = emptyMap<Int, List<PeriodTime>>()
            val semesters = mutableMapOf<String, Map<Int, List<PeriodTime>>>()
            val fields = reader.readFields { field ->
                when (field) {
                    "schema" -> require(reader.peek() == JsonToken.NUMBER && reader.nextString() == "1")
                    "revision" -> {
                        require(reader.peek() == JsonToken.NUMBER)
                        revision = reader.nextString().toLong()
                        require(revision > 0)
                    }
                    "week" -> week = reader.readDays()
                    "semesters" -> reader.readFields { key ->
                        val match = requireNotNull(termKey.matchEntire(key))
                        require(match.groupValues[1].toInt() + 1 == match.groupValues[2].toInt())
                        semesters[key] = reader.readDays()
                    }
                    else -> error("Unknown schedule field")
                }
            }
            require(fields.size == 4 && week.size == weekdays.size && reader.peek() == JsonToken.END_DOCUMENT)
            ScheduleDocument(revision, weekdays.indices.map { week.getValue(it) }, semesters)
        }

        private fun JsonReader.readFields(readValue: (String) -> Unit): Set<String> {
            val fields = mutableSetOf<String>()
            beginObject()
            while (hasNext()) {
                val name = nextName()
                require(fields.add(name))
                readValue(name)
            }
            endObject()
            return fields
        }

        private fun JsonReader.readDays(): Map<Int, List<PeriodTime>> {
            val days = mutableMapOf<Int, List<PeriodTime>>()
            readFields { name ->
                val day = weekdays.indexOf(name)
                require(day >= 0)
                val periods = mutableListOf<PeriodTime>()
                beginArray()
                while (hasNext()) {
                    val text = nextString()
                    require(range.matches(text))
                    val (start, end) = text.split('-')
                    require(start < end && (periods.isEmpty() || periods.last().end <= start))
                    periods += PeriodTime(periods.size + 1, start, end)
                }
                endArray()
                require(periods.size in 6..16)
                days[day] = periods
            }
            require(days.isNotEmpty())
            return days
        }
    }
}
