package com.zccc.yu.jwc.parse

import com.zccc.yu.jwc.data.Activity
import com.zccc.yu.jwc.data.CourseTableData
import com.zccc.yu.jwc.data.ExamBatch
import com.zccc.yu.jwc.data.GradeHistory
import com.zccc.yu.jwc.data.Semester
import com.zccc.yu.jwc.data.SemesterList
import com.zccc.yu.jwc.data.TableData
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/** Parsers for the HTML / inline-JS fragments returned by Supwisdom EAMS. */
object EamsParser {

    // ---------------------------------------------------------------- course table entry

    /** The student id used by the timetable query (`bg.form.addInput(form,"ids","…")`). */
    fun parseIds(html: String): String? {
        Regex("""addInput\(\s*form\s*,\s*["']ids["']\s*,\s*["'](\d+)["']""").find(html)?.let { return it.groupValues[1] }
        Regex("""["']ids["']\s*,\s*["'](\d+)["']""").find(html)?.let { return it.groupValues[1] }
        val input = Jsoup.parse(html).selectFirst("input[name=ids]")?.attr("value")
        return input?.takeIf { it.isNotBlank() && it.all(Char::isDigit) }
    }

    /** Default semester id embedded in pages that use the semesterCalendar widget. */
    fun parseDefaultSemesterId(html: String): String? {
        Regex("""semesterCalendar\(\{[^}]*?value\s*:\s*["'](\d+)["']""").find(html)?.let { return it.groupValues[1] }
        val doc = Jsoup.parse(html)
        doc.selectFirst("input[name=semester.id]")?.attr("value")?.takeIf { it.all(Char::isDigit) && it.isNotEmpty() }
            ?.let { return it }
        return null
    }

    fun parseSemesterTagId(html: String): String =
        Regex("""jQuery\(\s*["']#(semesterBar\w*)["']\s*\)\s*\.semesterCalendar""").find(html)?.groupValues?.get(1)
            ?: "semesterBar"

    // ---------------------------------------------------------------- dataQuery semesters

    fun parseSemesters(text: String): SemesterList {
        val list = Regex("""\{\s*id\s*:\s*(\d+)\s*,\s*schoolYear\s*:\s*"([^"]+)"\s*,\s*name\s*:\s*"([^"]+)"\s*\}""")
            .findAll(text)
            .map { Semester(it.groupValues[1], it.groupValues[2], it.groupValues[3]) }
            .distinctBy { it.id }
            .toList()
        val current = Regex("""semesterId\s*:\s*"?(\d+)"?""").find(text)?.groupValues?.get(1)
        return SemesterList(list, current)
    }

    // ---------------------------------------------------------------- timetable

    private val teacherName = Regex("""name\s*:\s*"([^"]*)"""")
    private val lessonSuffix = Regex("""\(([^()]*)\)\s*$""")

    fun parseCourseTable(html: String): CourseTableData {
        val unitCount = Regex("""unitCount\s*=\s*(\d+)""").find(html)?.groupValues?.get(1)?.toIntOrNull() ?: 12

        // Walk through the inline script in order: teacher declarations, activities, slot indices.
        val event = Regex(
            """(?:var\s+)?actTeachers\s*=\s*(\[[^\]]*\])""" +           // 1: teachers array
                """|new\s+TaskActivity\s*\(""" +                         // activity start
                """|index\s*=\s*(\d+)\s*\*\s*unitCount\s*\+\s*(\d+)""" + // 2,3: day, unit
                """|index\s*=\s*(\d+)\s*;"""                             // 4: absolute index
        )
        val activities = mutableListOf<Activity>()
        var teachers = ""
        var current: Activity? = null
        var pos = 0
        while (true) {
            val m = event.find(html, pos) ?: break
            pos = m.range.last + 1
            when {
                m.groupValues[1].isNotEmpty() -> {
                    teachers = teacherName.findAll(m.groupValues[1])
                        .map { it.groupValues[1] }.filter { it.isNotBlank() }.distinct().joinToString(",")
                }
                m.value.startsWith("new") || m.value.contains("TaskActivity") -> {
                    val (args, end) = readArgs(html, m.range.last + 1)
                    pos = end
                    current = buildActivity(args, teachers)?.also { activities += it }
                }
                m.groupValues[2].isNotEmpty() -> {
                    current?.slots?.add(m.groupValues[2].toInt() to m.groupValues[3].toInt())
                }
                m.groupValues[4].isNotEmpty() -> {
                    val abs = m.groupValues[4].toInt()
                    if (abs < unitCount * 7) current?.slots?.add(abs / unitCount to abs % unitCount)
                }
            }
        }

        val merged = mergeSameActivities(activities)
        val lessons = Jsoup.parse(html).select("table").asSequence().map { tableOf(it) }
            .firstOrNull { t -> t.headers.any { it.contains("课程名称") } && t.rows.isNotEmpty() }
        return CourseTableData(unitCount, merged, lessons)
    }

    private fun buildActivity(args: List<String?>, teachersFromVar: String): Activity? {
        if (args.size < 7) return null
        val teacherArg = args[1]
        val teachers = when {
            teacherArg == null -> teachersFromVar
            teacherArg.startsWith("\u0000") -> teacherArg.drop(1).let { if (it.contains("join")) teachersFromVar else it }
            else -> teacherArg
        }
        val rawName = args[3]?.removePrefix("\u0000").orEmpty()
        val suffix = lessonSuffix.find(rawName)
        val lessonNo = suffix?.groupValues?.get(1).orEmpty()
        val name = rawName.take(suffix?.range?.first ?: rawName.length).trim()
        val room = args[5]?.removePrefix("\u0000").orEmpty()
        val weekStr = args[6]?.removePrefix("\u0000").orEmpty()
        val weeks = BooleanArray(weekStr.length) { weekStr[it] == '1' }
        return Activity(name.ifBlank { rawName }, lessonNo, teachers, room, weeks)
    }

    /** Same course/room/teacher/weeks may appear as several TaskActivity objects – merge their slots. */
    private fun mergeSameActivities(list: List<Activity>): List<Activity> {
        val map = LinkedHashMap<String, Activity>()
        for (a in list) {
            val key = listOf(a.courseName, a.lessonNo, a.teachers, a.room, a.weeks.joinToString("") { if (it) "1" else "0" }).joinToString("|")
            val existing = map[key]
            if (existing == null) map[key] = a else existing.slots.addAll(a.slots)
        }
        return map.values.filter { it.slots.isNotEmpty() }
    }

    /**
     * Reads a JS argument list starting right after "(". String literals are returned unquoted;
     * other expressions are returned prefixed with \u0000 so callers can tell them apart; `null` → null.
     */
    internal fun readArgs(src: String, start: Int): Pair<List<String?>, Int> {
        val args = mutableListOf<String?>()
        val sb = StringBuilder()
        var i = start
        var depth = 0
        var isLiteral = false
        var hadContent = false
        fun push() {
            val raw = sb.toString().trim()
            args += when {
                isLiteral -> sb.toString()
                raw == "null" || raw.isEmpty() && !hadContent -> null
                else -> "\u0000" + raw
            }
            sb.clear(); isLiteral = false; hadContent = false
        }
        while (i < src.length) {
            val c = src[i]
            when {
                (c == '"' || c == '\'') && depth == 0 && sb.isBlank() && !isLiteral -> {
                    val q = c
                    i++
                    val lit = StringBuilder()
                    while (i < src.length && src[i] != q) {
                        if (src[i] == '\\' && i + 1 < src.length) { i++; lit.append(unescape(src[i])) } else lit.append(src[i])
                        i++
                    }
                    sb.clear(); sb.append(lit); isLiteral = true; hadContent = true
                }
                c == '(' || c == '[' || c == '{' -> { depth++; sb.append(c); hadContent = true }
                (c == ')' || c == ']' || c == '}') && depth > 0 -> { depth--; sb.append(c) }
                c == ')' && depth == 0 -> { push(); return args to i + 1 }
                c == ',' && depth == 0 -> push()
                else -> if (!isLiteral) { sb.append(c); if (!c.isWhitespace()) hadContent = true }
            }
            i++
        }
        push()
        return args to i
    }

    private fun unescape(c: Char) = when (c) { 'n' -> '\n'; 't' -> '\t'; else -> c }

    // ---------------------------------------------------------------- generic tables

    fun tableOf(table: Element): TableData {
        val rows = table.select("tr")
        var headers = table.select("thead th, thead td").map { it.text().trim() }
        val bodyRows = mutableListOf<List<String>>()
        for (tr in rows) {
            val ths = tr.select("> th")
            if (headers.isEmpty() && ths.isNotEmpty() && tr.select("> td").isEmpty()) {
                headers = ths.map { it.text().trim() }; continue
            }
            if (tr.parent()?.tagName() == "thead") continue
            val cells = tr.select("> td, > th").map { it.text().replace('\u00a0', ' ').trim() }
            if (cells.isNotEmpty() && cells.any { it.isNotEmpty() }) bodyRows += cells
        }
        return TableData(headers, bodyRows)
    }

    fun gridTables(html: String): List<TableData> {
        val doc = Jsoup.parse(html)
        val grids = doc.select("table.gridtable")
        val src = if (grids.isNotEmpty()) grids else doc.select("table")
        return src.map { tableOf(it) }.filter { it.headers.isNotEmpty() }
    }

    // ---------------------------------------------------------------- grades

    fun parseGrades(html: String): TableData? =
        gridTables(html).firstOrNull { t -> t.headers.any { it.contains("课程名称") } }

    fun parseGradeHistory(html: String): GradeHistory {
        val tables = gridTables(html)
        val summary = tables.firstOrNull { t -> t.headers.any { it.contains("绩点") } && t.headers.none { it.contains("课程名称") } }
        val grades = tables.firstOrNull { t -> t.headers.any { it.contains("课程名称") } }
        return GradeHistory(summary, grades)
    }

    // ---------------------------------------------------------------- exams

    fun parseExamBatches(html: String): List<ExamBatch> {
        val doc = Jsoup.parse(html)
        val select = doc.selectFirst("select[name=examBatch.id]") ?: doc.selectFirst("#examBatchId") ?: return emptyList()
        return select.select("option").filter { it.attr("value").isNotBlank() }
            .map { ExamBatch(it.attr("value"), it.text().trim(), it.hasAttr("selected")) }
    }

    fun parseExams(html: String): TableData? =
        gridTables(html).firstOrNull { t -> t.headers.any { it.contains("考试") } }

    // ---------------------------------------------------------------- key/value pages

    /** Pairs like `<td class="title">学号：</td><td>…</td>` from student-detail style pages. */
    fun parseKeyValues(html: String, selector: String = "table"): List<Pair<String, String>> {
        val doc: Document = Jsoup.parse(html)
        val out = mutableListOf<Pair<String, String>>()
        for (cell in doc.select("$selector td, $selector th")) {
            val key = cell.text().trim()
            if (key.length !in 2..16 || !(key.endsWith("：") || key.endsWith(":"))) continue
            val value = cell.nextElementSibling() ?: continue
            if (value.tagName() != "td") continue
            val v = value.text().replace('\u00a0', ' ').trim()
            out += key.trimEnd('：', ':') to v
        }
        return out.distinctBy { it.first }
    }
}
