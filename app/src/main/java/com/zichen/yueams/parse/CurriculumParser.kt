package com.zichen.yueams.parse

import com.zichen.yueams.data.CourseProgressMatch
import com.zichen.yueams.data.CourseTableData
import com.zichen.yueams.data.CurriculumCourse
import com.zichen.yueams.data.CurriculumCourseStatus
import com.zichen.yueams.data.CurriculumCreditRequirement
import com.zichen.yueams.data.CurriculumDetail
import com.zichen.yueams.data.CurriculumIndex
import com.zichen.yueams.data.CurriculumIndexEntry
import com.zichen.yueams.data.CurriculumMeta
import com.zichen.yueams.data.CurriculumProgressSummary
import com.zichen.yueams.data.CurriculumSubModule
import com.zichen.yueams.data.GradeHistory
import com.zichen.yueams.data.ModuleProgressStat
import com.zichen.yueams.data.TableData
import java.net.URLEncoder
import java.util.Locale

/**
 * Pure-Kotlin JSON parser, major matcher, URL encoder, and grade/course progress matcher
 * for YangtzeU structured curriculum JSON files (zero Android / org.json dependencies).
 */
object CurriculumParser {

    @Suppress("UNCHECKED_CAST")
    fun parseIndex(json: String): CurriculumIndex {
        val root = JsonReader(json).parseValue() as? Map<String, Any?>
            ?: throw IllegalArgumentException("培养方案索引格式异常")
        val school = root["school"]?.toString()?.trim().orEmpty().ifBlank { "长江大学" }
        val editions = (root["sourceEditionsInScope"] as? List<*>)
            .orEmpty()
            .mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotBlank) }
            .distinct()
        val rawList = root["curricula"] as? List<*> ?: emptyList<Any?>()
        val entries = rawList.mapNotNull { item ->
            val map = item as? Map<String, Any?> ?: return@mapNotNull null
            val file = map["file"]?.toString()?.trim()?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val major = map["major"]?.toString()?.trim()?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            CurriculumIndexEntry(
                file = file,
                sha256 = map["sha256"]?.toString()?.trim().orEmpty().lowercase(Locale.ROOT),
                college = map["college"]?.toString()?.trim().orEmpty(),
                major = major,
                majorCode = map["majorCode"]?.toString()?.trim()?.takeIf(String::isNotBlank),
                edition = map["edition"]?.toString()?.trim().orEmpty(),
                coursesCount = (map["courses"] as? Number)?.toInt() ?: 0,
                warningsCount = (map["warnings"] as? Number)?.toInt() ?: 0,
                sourceId = (map["sourceId"] as? Number)?.toInt() ?: 0,
            )
        }
        val finalEditions = editions.ifEmpty { entries.map { it.edition }.filter(String::isNotBlank).distinct() }
        return CurriculumIndex(school = school, editions = finalEditions, entries = entries)
    }

    @Suppress("UNCHECKED_CAST")
    fun parseDetail(json: String): CurriculumDetail {
        val root = JsonReader(json).parseValue() as? Map<String, Any?>
            ?: throw IllegalArgumentException("培养方案内容格式异常")
        val schemaVersion = (root["schemaVersion"] as? Number)?.toInt() ?: 1
        val metaMap = root["meta"] as? Map<String, Any?>
            ?: throw IllegalArgumentException("培养方案缺少 meta 字段")

        val meta = CurriculumMeta(
            school = metaMap["school"]?.toString()?.trim().orEmpty().ifBlank { "长江大学" },
            college = metaMap["college"]?.toString()?.trim().orEmpty(),
            major = metaMap["major"]?.toString()?.trim().orEmpty(),
            majorCode = metaMap["majorCode"]?.toString()?.trim()?.takeIf(String::isNotBlank),
            edition = metaMap["edition"]?.toString()?.trim().orEmpty(),
            degree = metaMap["degree"]?.toString()?.trim()?.takeIf(String::isNotBlank),
            durationYears = (metaMap["durationYears"] as? Number)?.toInt(),
            totalRequiredCredits = (metaMap["totalRequiredCredits"] as? Number)?.toDouble(),
            graduationNotes = (metaMap["graduationNotes"] as? List<*>)
                .orEmpty()
                .mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotBlank) },
        )

        val creditRequirements = (root["creditRequirements"] as? List<*>)
            .orEmpty()
            .mapNotNull { item ->
                val map = item as? Map<String, Any?> ?: return@mapNotNull null
                val moduleName = map["moduleName"]?.toString()?.trim()?.takeIf(String::isNotBlank)
                    ?: return@mapNotNull null
                val subModules = (map["subModules"] as? List<*>)
                    .orEmpty()
                    .mapNotNull { sub ->
                        val sm = sub as? Map<String, Any?> ?: return@mapNotNull null
                        val subName = sm["subModuleName"]?.toString()?.trim()?.takeIf(String::isNotBlank)
                            ?: return@mapNotNull null
                        CurriculumSubModule(
                            subModuleName = subName,
                            requiredCredits = (sm["requiredCredits"] as? Number)?.toDouble(),
                            notes = sm["notes"]?.toString()?.trim()?.takeIf(String::isNotBlank),
                        )
                    }
                CurriculumCreditRequirement(
                    moduleName = moduleName,
                    category = map["category"]?.toString()?.trim().orEmpty(),
                    requiredCredits = (map["requiredCredits"] as? Number)?.toDouble(),
                    minCourses = (map["minCourses"] as? Number)?.toInt(),
                    notes = map["notes"]?.toString()?.trim()?.takeIf(String::isNotBlank),
                    subModules = subModules,
                )
            }

        val courses = (root["courses"] as? List<*>)
            .orEmpty()
            .mapNotNull { item ->
                val map = item as? Map<String, Any?> ?: return@mapNotNull null
                val courseName = map["courseName"]?.toString()?.trim()?.takeIf(String::isNotBlank)
                    ?: return@mapNotNull null
                val terms = (map["recommendedTerms"] as? List<*>)
                    .orEmpty()
                    .mapNotNull { (it as? Number)?.toInt() }
                    .filter { it > 0 }
                    .distinct()
                    .sorted()
                val isCore = when (val rawCore = map["isCore"]) {
                    is Boolean -> rawCore
                    is String -> rawCore.equals("true", ignoreCase = true)
                    else -> false
                }
                CurriculumCourse(
                    courseCode = map["courseCode"]?.toString()?.trim()?.takeIf(String::isNotBlank),
                    courseName = courseName,
                    moduleName = map["moduleName"]?.toString()?.trim().orEmpty(),
                    subModuleName = map["subModuleName"]?.toString()?.trim()?.takeIf(String::isNotBlank),
                    category = map["category"]?.toString()?.trim().orEmpty(),
                    credits = (map["credits"] as? Number)?.toDouble(),
                    totalHours = (map["totalHours"] as? Number)?.toInt(),
                    lectureHours = (map["lectureHours"] as? Number)?.toDouble(),
                    labOrPracticeHours = (map["labOrPracticeHours"] as? Number)?.toDouble(),
                    recommendedTerms = terms,
                    examType = map["examType"]?.toString()?.trim()?.takeIf(String::isNotBlank),
                    isCore = isCore,
                    notes = map["notes"]?.toString()?.trim()?.takeIf(String::isNotBlank),
                )
            }

        val warnings = (root["warnings"] as? List<*>)
            .orEmpty()
            .mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotBlank) }

        return CurriculumDetail(
            schemaVersion = schemaVersion,
            meta = meta,
            creditRequirements = creditRequirements,
            courses = courses,
            warnings = warnings,
        )
    }

    /**
     * Safely encodes a relative POSIX file path (containing CJK / full-width brackets / quotes)
     * onto a base HTTPS URL while rejecting path traversal.
     */
    fun buildFileUrl(baseUrl: String, relativeFile: String): String {
        val cleanBase = baseUrl.trimEnd('/')
        val segments = relativeFile.trim().trimStart('/').split('/').filter { it.isNotBlank() }
        require(segments.isNotEmpty() && segments.none { it == "." || it == ".." }) {
            "非法的培养方案文件路径"
        }
        val encoded = segments.joinToString("/") { seg ->
            URLEncoder.encode(seg, "UTF-8").replace("+", "%20")
        }
        return "$cleanBase/$encoded"
    }

    /** Recommends the best matching major entry from EAMS student profile fields. */
    fun findBestMatchingEntry(
        entries: List<CurriculumIndexEntry>,
        profileCollege: String?,
        profileMajor: String?,
        studentNo: String?,
    ): CurriculumIndexEntry? {
        if (entries.isEmpty()) return null
        val normMajor = normalizeName(profileMajor.orEmpty())
        val normCollege = normalizeName(profileCollege.orEmpty())
        if (normMajor.isBlank() && normCollege.isBlank()) return null

        val enrollYear = Regex("""^(20\d{2})""").find(studentNo.orEmpty().trim())?.groupValues?.get(1)?.toIntOrNull()
        val prefer2026 = enrollYear != null && enrollYear >= 2026

        var best: CurriculumIndexEntry? = null
        var bestScore = 0
        for (entry in entries) {
            val eMajor = normalizeName(entry.major)
            val eBaseMajor = stripParens(eMajor)
            val pBaseMajor = stripParens(normMajor)
            var score = 0
            if (normMajor.isNotBlank()) {
                when {
                    eMajor == normMajor -> score += 100
                    eBaseMajor.isNotBlank() && eBaseMajor == pBaseMajor -> score += 85
                    eMajor.contains(normMajor) || normMajor.contains(eMajor) -> score += 65
                    eBaseMajor.isNotBlank() && pBaseMajor.isNotBlank() &&
                        (eBaseMajor.contains(pBaseMajor) || pBaseMajor.contains(eBaseMajor)) -> score += 50
                }
            }
            if (score == 0) continue

            val eCollege = normalizeName(entry.college)
            if (normCollege.isNotBlank() && eCollege.isNotBlank()) {
                when {
                    eCollege == normCollege -> score += 30
                    eCollege.contains(normCollege) || normCollege.contains(eCollege) -> score += 20
                }
            }

            if (prefer2026 && entry.edition.contains("2026")) {
                score += 12
            } else if (!prefer2026 && entry.edition.contains("2023")) {
                score += 12
            }

            if (score > bestScore) {
                bestScore = score
                best = entry
            }
        }
        return best
    }

    /** Cross-references curriculum courses with EAMS history grades, current grades, and current timetable. */
    fun matchProgress(
        detail: CurriculumDetail,
        history: GradeHistory?,
        currentGrades: TableData?,
        currentCourseTable: CourseTableData?,
    ): CurriculumProgressSummary {
        data class GradeRecord(
            val passed: Boolean,
            val scoreText: String,
            val termText: String?,
        )

        val gradeByCode = HashMap<String, GradeRecord>()
        val gradeByName = HashMap<String, GradeRecord>()
        var hasGradeData = false

        fun ingestGrades(table: TableData?) {
            if (table == null || table.rows.isEmpty()) return
            hasGradeData = true
            val codeCol = table.col("课程代码", "代码")
            val nameCol = table.col("课程名称")
            val scoreCol = table.col("最终", "最终成绩", "总评成绩", "总评", "成绩")
            val termCol = table.col("学年学期")
            for (row in table.rows) {
                val rawName = table.cell(row, nameCol)
                val rawCode = table.cell(row, codeCol)
                val scoreText = table.cell(row, scoreCol).trim()
                val termText = table.cell(row, termCol).trim().takeIf(String::isNotBlank)
                val passed = isPassingScore(scoreText)
                val rec = GradeRecord(passed = passed, scoreText = scoreText, termText = termText)

                val normCode = normalizeCode(rawCode)
                if (normCode.isNotBlank()) {
                    val prev = gradeByCode[normCode]
                    if (prev == null || (!prev.passed && rec.passed)) {
                        gradeByCode[normCode] = rec
                    }
                }
                val normName = normalizeName(rawName)
                if (normName.isNotBlank()) {
                    val prev = gradeByName[normName]
                    if (prev == null || (!prev.passed && rec.passed)) {
                        gradeByName[normName] = rec
                    }
                }
            }
        }

        ingestGrades(history?.grades)
        ingestGrades(currentGrades)

        val currentCodes = HashSet<String>()
        val currentNames = HashSet<String>()
        currentCourseTable?.activities?.forEach { act ->
            val n = normalizeName(act.courseName)
            if (n.isNotBlank()) currentNames += n
        }
        currentCourseTable?.lessons?.let { lessons ->
            val codeCol = lessons.col("课程代码", "代码")
            val nameCol = lessons.col("课程名称")
            for (row in lessons.rows) {
                val c = normalizeCode(lessons.cell(row, codeCol))
                if (c.isNotBlank()) currentCodes += c
                val n = normalizeName(lessons.cell(row, nameCol))
                if (n.isNotBlank()) currentNames += n
            }
        }

        val matches = detail.courses.map { course ->
            val cCode = normalizeCode(course.courseCode.orEmpty())
            val cName = normalizeName(course.courseName)
            val byCode = if (cCode.isNotBlank()) gradeByCode[cCode] else null
            val byName = if (byCode == null && cName.isNotBlank()) gradeByName[cName] else null
            val gradeRec = byCode ?: byName
            when {
                gradeRec != null && gradeRec.passed -> CourseProgressMatch(
                    status = CurriculumCourseStatus.PASSED,
                    scoreText = gradeRec.scoreText.takeIf(String::isNotBlank),
                    termText = gradeRec.termText,
                    matchedByCode = byCode != null,
                )
                (cCode.isNotBlank() && cCode in currentCodes) || (cName.isNotBlank() && cName in currentNames) ->
                    CourseProgressMatch(
                        status = CurriculumCourseStatus.IN_PROGRESS,
                        matchedByCode = cCode.isNotBlank() && cCode in currentCodes,
                    )
                gradeRec != null && !gradeRec.passed -> CourseProgressMatch(
                    status = CurriculumCourseStatus.FAILED,
                    scoreText = gradeRec.scoreText.takeIf(String::isNotBlank),
                    termText = gradeRec.termText,
                    matchedByCode = byCode != null,
                )
                else -> CourseProgressMatch(CurriculumCourseStatus.NOT_TAKEN)
            }
        }

        var earnedTotal = 0.0
        var inProgTotal = 0.0
        var passedCount = 0
        var inProgCount = 0
        var failedCount = 0

        val byModule = detail.courses.indices.groupBy { detail.courses[it].moduleName }
        detail.courses.forEachIndexed { idx, c ->
            val cr = c.credits ?: 0.0
            when (matches[idx].status) {
                CurriculumCourseStatus.PASSED -> {
                    passedCount++
                    earnedTotal += cr
                }
                CurriculumCourseStatus.IN_PROGRESS -> {
                    inProgCount++
                    inProgTotal += cr
                }
                CurriculumCourseStatus.FAILED -> failedCount++
                CurriculumCourseStatus.NOT_TAKEN -> Unit
            }
        }

        val moduleStats = detail.creditRequirements.map { req ->
            val idxs = byModule[req.moduleName].orEmpty()
            var mPassed = 0
            var mInProg = 0
            var mEarned = 0.0
            var mInProgCr = 0.0
            for (i in idxs) {
                val cr = detail.courses[i].credits ?: 0.0
                when (matches[i].status) {
                    CurriculumCourseStatus.PASSED -> {
                        mPassed++
                        mEarned += cr
                    }
                    CurriculumCourseStatus.IN_PROGRESS -> {
                        mInProg++
                        mInProgCr += cr
                    }
                    else -> Unit
                }
            }
            ModuleProgressStat(
                requirement = req,
                totalCourses = idxs.size,
                passedCount = mPassed,
                inProgressCount = mInProg,
                earnedCredits = mEarned,
                inProgressCredits = mInProgCr,
            )
        }

        return CurriculumProgressSummary(
            courseMatches = matches,
            moduleStats = moduleStats,
            earnedCredits = earnedTotal,
            inProgressCredits = inProgTotal,
            passedCount = passedCount,
            inProgressCount = inProgCount,
            failedCount = failedCount,
            hasGradeData = hasGradeData,
        )
    }

    internal fun isPassingScore(score: String): Boolean {
        val t = score.trim()
        if (t.isBlank()) return false
        val num = t.toDoubleOrNull()
        if (num != null) return num >= 60.0
        val upper = t.uppercase(Locale.ROOT)
        if (upper in setOf("不及格", "不合格", "不通过", "缺考", "缓考", "取消资格", "作弊", "F", "NP")) {
            return false
        }
        return upper in setOf("优秀", "优", "良好", "良", "中等", "中", "及格", "合格", "通过", "免修", "A", "A+", "A-", "B", "B+", "B-", "C", "C+", "C-", "D", "P")
    }

    internal fun normalizeCode(raw: String): String =
        raw.trim().uppercase(Locale.ROOT).replace(Regex("""\s+"""), "")

    internal fun normalizeName(raw: String): String =
        raw.trim()
            .replace('（', '(')
            .replace('）', ')')
            .replace('－', '-')
            .replace('—', '-')
            .replace('　', ' ')
            .replace(Regex("""\s+"""), "")
            .lowercase(Locale.ROOT)

    private fun stripParens(norm: String): String =
        norm.replace(Regex("""\([^)]*\)"""), "")

    /** Pure-Kotlin RFC-8259 JSON parser (zero Android dependency). */
    private class JsonReader(private val src: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWs()
            if (pos >= src.length) return null
            return when (src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> { expect("true"); true }
                'f' -> { expect("false"); false }
                'n' -> { expect("null"); null }
                else -> parseNumber()
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // '{'
            val map = LinkedHashMap<String, Any?>()
            skipWs()
            if (pos < src.length && src[pos] == '}') { pos++; return map }
            while (pos < src.length) {
                skipWs()
                if (pos >= src.length || src[pos] != '"') break
                val key = parseString()
                skipWs()
                if (pos < src.length && src[pos] == ':') pos++
                map[key] = parseValue()
                skipWs()
                if (pos < src.length && src[pos] == ',') { pos++; continue }
                if (pos < src.length && src[pos] == '}') { pos++; break }
                break
            }
            return map
        }

        private fun parseArray(): List<Any?> {
            pos++ // '['
            val list = mutableListOf<Any?>()
            skipWs()
            if (pos < src.length && src[pos] == ']') { pos++; return list }
            while (pos < src.length) {
                list += parseValue()
                skipWs()
                if (pos < src.length && src[pos] == ',') { pos++; continue }
                if (pos < src.length && src[pos] == ']') { pos++; break }
                break
            }
            return list
        }

        private fun parseString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                if (c == '"') return sb.toString()
                if (c == '\\' && pos < src.length) {
                    when (val esc = src[pos++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 <= src.length) {
                                val code = src.substring(pos, pos + 4).toIntOrNull(16)
                                if (code != null) {
                                    sb.append(code.toChar())
                                    pos += 4
                                }
                            }
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(c)
                }
            }
            return sb.toString()
        }

        private fun parseNumber(): Number {
            val start = pos
            if (pos < src.length && src[pos] == '-') pos++
            while (pos < src.length) {
                val c = src[pos]
                if (c.isDigit() || c == '.' || c == 'e' || c == 'E' ||
                    ((c == '+' || c == '-') && pos > start && (src[pos - 1] == 'e' || src[pos - 1] == 'E'))
                ) {
                    pos++
                } else {
                    break
                }
            }
            val token = src.substring(start, pos)
            return if (token.contains('.') || token.contains('e', true)) {
                token.toDoubleOrNull() ?: 0.0
            } else {
                token.toLongOrNull() ?: 0L
            }
        }

        private fun expect(word: String) {
            if (src.startsWith(word, pos)) pos += word.length else pos++
        }

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }
    }
}
