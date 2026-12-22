package com.zichen.yueams.parse

import com.zichen.yueams.data.EvaluationConflict
import com.zichen.yueams.data.EvaluationForm
import com.zichen.yueams.data.EvaluationLessonItem
import com.zichen.yueams.data.EvaluationListData
import com.zichen.yueams.data.EvaluationOption
import com.zichen.yueams.data.EvaluationQuestion
import com.zichen.yueams.data.EvaluationTarget
import com.zichen.yueams.net.Eams
import org.jsoup.Jsoup
import java.math.BigDecimal
import java.net.URLDecoder

sealed class EvaluationValidationResult {
    data class Valid(val formFields: Map<String, String>, val totalScore: Double) : EvaluationValidationResult()
    data class Invalid(
        val missingQuestionIds: Set<Int>,
        val conflictMessages: List<String>,
    ) : EvaluationValidationResult()
}

/**
 * Pure-Kotlin parser and form builder for Supwisdom EAMS teaching evaluation pages
 * (`/eams/quality/stdEvaluate.action` and `/eams/quality/stdEvaluate!answer.action`).
 *
 * Keeps zero Android / `org.json` dependencies so it can be thoroughly verified via JVM unit tests.
 */
object EvaluationParser {

    fun parseEvaluationList(html: String): EvaluationListData {
        val doc = Jsoup.parse(html)
        val semesterId = EamsParser.parseDefaultSemesterId(html)
        val semesterLabel = doc.selectFirst("input.calendar-text")?.attr("value")?.trim()?.takeIf { it.isNotBlank() }

        val table = doc.select("table.gridtable").firstOrNull { t ->
            val headText = t.select("thead th, thead td, tr th").text()
            headText.contains("课程名称") && (headText.contains("问卷") || headText.contains("操作"))
        } ?: doc.select("table").firstOrNull { t ->
            val headText = t.select("thead th, tr th").text()
            headText.contains("课程名称") && headText.contains("操作")
        }

        if (table == null) {
            val notice = extractPageNotice(doc)
            return EvaluationListData(semesterId, semesterLabel, emptyList(), notice)
        }

        val headerCells = table.select("thead th, thead td")
            .ifEmpty { table.select("tr").firstOrNull()?.select("> th, > td").orEmpty() }
            .map { it.text().replace('\u00a0', ' ').trim() }

        fun findCol(fallback: Int, vararg keys: String): Int {
            for (k in keys) {
                val exact = headerCells.indexOfFirst { it == k }
                if (exact >= 0) return exact
            }
            for (k in keys) {
                val fuzzy = headerCells.indexOfFirst { it.contains(k) }
                if (fuzzy >= 0) return fuzzy
            }
            return fallback
        }

        val colNo = findCol(0, "课程序号", "序号")
        val colName = findCol(1, "课程名称")
        val colCat = findCol(2, "课程类别", "类别")
        val colTeacher = findCol(3, "教师", "授课教师")
        val colQuest = findCol(4, "问卷名称", "问卷")
        val colOp = findCol(5, "操作", "状态")

        val items = mutableListOf<EvaluationLessonItem>()
        val bodyRows = table.select("tbody tr").ifEmpty { table.select("tr").drop(1) }
        for (tr in bodyRows) {
            if (tr.parent()?.tagName() == "thead") continue
            val tds = tr.select("> td")
            if (tds.size < 2) continue
            fun cellText(idx: Int): String =
                if (idx in tds.indices) tds[idx].text().replace('\u00a0', ' ').trim() else ""

            val courseName = cellText(colName)
            if (courseName.isBlank()) continue
            val lessonNo = cellText(colNo)
            val category = cellText(colCat)
            val teachers = cellText(colTeacher)
            val questionnaire = cellText(colQuest)
            val opCell = tds.getOrNull(colOp)
            val statusText = opCell?.text()?.replace('\u00a0', ' ')?.trim().orEmpty()

            val targets = opCell?.select("a[href]")
                .orEmpty()
                .mapNotNull { a ->
                    val href = a.attr("href").trim()
                    if (!href.contains("answer.action")) return@mapNotNull null
                    val (path, params) = parseHref(href)
                    val label = a.text().replace('\u00a0', ' ').trim()
                    val teacher = label
                        .replace(Regex("""[（(]?\s*进行评教\s*[)）]?"""), "")
                        .replace(Regex("""[（(]?\s*评教\s*[)）]?"""), "")
                        .trim()
                        .ifBlank { teachers }
                    EvaluationTarget(
                        label = label.ifBlank { "$teacher(进行评教)" },
                        teacherName = teacher,
                        path = path,
                        params = params,
                    )
                }

            val completed = targets.isEmpty() && (
                statusText.contains("评教完成") ||
                    statusText.contains("已评") ||
                    statusText.contains("完成")
                )

            items += EvaluationLessonItem(
                lessonNo = lessonNo,
                courseName = courseName,
                courseCategory = category,
                teachers = teachers,
                questionnaireName = questionnaire,
                completed = completed,
                statusText = statusText,
                targets = targets,
            )
        }

        val notice = if (items.isEmpty()) extractPageNotice(doc) else null
        return EvaluationListData(semesterId, semesterLabel, items, notice)
    }

    fun parseEvaluationForm(html: String): EvaluationForm {
        val doc = Jsoup.parse(html)
        val title = doc.selectFirst("#base-info h3")?.text()?.trim()?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst(".toolbar-title strong")?.text()?.trim()?.takeIf { it.isNotBlank() }
            ?: "教学质量评价"

        val baseP = doc.selectFirst("#base-info p")?.text()?.replace('\u00a0', ' ')?.trim().orEmpty()
        val taskSummary = Regex("""评教任务\s*[：:]\s*(.+?)(?:\s+被评人\s*[：:]|$)""")
            .find(baseP)?.groupValues?.get(1)?.trim().orEmpty()
        val teacherName = Regex("""被评人\s*[：:]\s*(.+)$""")
            .find(baseP)?.groupValues?.get(1)?.trim().orEmpty()

        val actionForm = doc.selectFirst("form#actionForm") ?: doc.selectFirst("form[name=actionForm]")
        val submitAction = actionForm?.attr("action")?.trim()?.takeIf { it.isNotBlank() } ?: Eams.EVALUATE_SUBMIT
        val hiddenFields = LinkedHashMap<String, String>()
        actionForm?.select("input[type=hidden][name]")?.forEach { input ->
            val name = input.attr("name").trim()
            if (name.isNotBlank()) {
                hiddenFields[name] = input.attr("value")
            }
        }

        val questionsJson = extractJsJsonArray(html, "QUESTIONS", "Questions")
            ?: throw IllegalStateException("未能从评教页面解析问卷题目（QUESTIONS）")
        val questions = parseQuestionsJson(questionsJson)
        if (questions.none { !it.isSubtitle }) {
            throw IllegalStateException("评教问卷中没有可作答题目")
        }

        val conflictsJson = extractJsJsonArray(html, "CONFLICTS", "QuestionConflicts")
        val conflicts = if (!conflictsJson.isNullOrBlank()) parseConflictsJson(conflictsJson) else emptyList()

        return EvaluationForm(
            title = title,
            taskSummary = taskSummary,
            teacherName = teacherName,
            submitAction = submitAction,
            hiddenFields = hiddenFields,
            questions = questions,
            conflicts = conflicts,
        )
    }

    fun calculateTotalScore(form: EvaluationForm, selectedOptions: Map<Int, Int>): Double {
        var total = BigDecimal.ZERO
        for (q in form.objectiveQuestions) {
            val qid = q.id ?: continue
            val optIdx = selectedOptions[qid] ?: continue
            val opt = q.options.firstOrNull { it.index == optIdx } ?: continue
            total = total.add(scoreBigDecimal(q.proportion, opt.proportion))
        }
        return total.toDouble()
    }

    fun formatScore(questionProportion: Double, optionProportion: Double): String {
        val bd = scoreBigDecimal(questionProportion, optionProportion).stripTrailingZeros()
        return if (bd.compareTo(BigDecimal.ZERO) == 0) "0" else bd.toPlainString()
    }

    private fun scoreBigDecimal(questionProportion: Double, optionProportion: Double): BigDecimal =
        BigDecimal.valueOf(questionProportion)
            .multiply(BigDecimal.valueOf(optionProportion))
            .multiply(BigDecimal("100"))

    /**
     * Mirrors EAMS `AppView.js` validation and `submit()` payload construction.
     */
    fun validateAndBuildSubmission(
        form: EvaluationForm,
        selectedOptions: Map<Int, Int>,
        textAnswers: Map<Int, String>,
    ): EvaluationValidationResult {
        val missing = linkedSetOf<Int>()
        for (q in form.objectiveQuestions) {
            val qid = q.id ?: continue
            val chosen = selectedOptions[qid]
            if (q.required && (chosen == null || q.options.none { it.index == chosen })) {
                missing += qid
            }
        }
        for (q in form.subjectiveQuestions) {
            val qid = q.id ?: continue
            if (q.required && textAnswers[qid].isNullOrBlank()) {
                missing += qid
            }
        }

        val qById = form.questions.mapNotNull { q -> q.id?.let { it to q } }.toMap()
        val conflictMsgs = mutableListOf<String>()
        for (c in form.conflicts) {
            if (selectedOptions[c.question1Id] == c.option1Index && selectedOptions[c.question2Id] == c.option2Index) {
                val q1 = qById[c.question1Id]
                val q2 = qById[c.question2Id]
                val o1 = q1?.options?.firstOrNull { it.index == c.option1Index }?.name ?: "#${c.option1Index}"
                val o2 = q2?.options?.firstOrNull { it.index == c.option2Index }?.name ?: "#${c.option2Index}"
                conflictMsgs += "当「${q1?.displayNumber ?: c.question1Id}」选择「$o1」时，「${q2?.displayNumber ?: c.question2Id}」不能选择「$o2」"
            }
        }

        if (missing.isNotEmpty() || conflictMsgs.isNotEmpty()) {
            return EvaluationValidationResult.Invalid(missing, conflictMsgs)
        }

        val fields = LinkedHashMap<String, String>()
        fields.putAll(form.hiddenFields)

        var result1Num = 0
        var totalScore = BigDecimal.ZERO
        for (q in form.objectiveQuestions) {
            val qid = q.id ?: continue
            val optIdx = selectedOptions[qid] ?: continue
            val opt = q.options.firstOrNull { it.index == optIdx } ?: continue
            fields["result1_$result1Num.questionName"] = q.name
            fields["result1_$result1Num.content"] = opt.name
            fields["result1_$result1Num.score"] = formatScore(q.proportion, opt.proportion)
            totalScore = totalScore.add(scoreBigDecimal(q.proportion, opt.proportion))
            result1Num++
        }

        var result2Num = 0
        for (q in form.subjectiveQuestions) {
            val qid = q.id ?: continue
            val content = textAnswers[qid].orEmpty().trim()
            fields["result2_$result2Num.questionName"] = q.name
            fields["result2_$result2Num.content"] = content
            result2Num++
        }

        fields["result1Num"] = result1Num.toString()
        fields["result2Num"] = result2Num.toString()
        return EvaluationValidationResult.Valid(fields, totalScore.toDouble())
    }

    /** Returns an error message if `finishAnswer.action` returned a failure page, or null on success. */
    fun detectSubmissionError(html: String): String? {
        val doc = Jsoup.parse(html)
        val explicitErr = doc.select(".actionError, .errorMessage, #validate-result .err")
            .text().replace('\u00a0', ' ').trim()
        if (explicitErr.isNotBlank()) return explicitErr
        if (html.contains("gridtable") || html.contains("评教完成") || html.contains("评教成功")) {
            return null
        }
        val bodyText = doc.body().text().replace('\u00a0', ' ').trim()
        if (bodyText.contains("失败") || bodyText.contains("错误") || bodyText.contains("已评") || bodyText.contains("不能")) {
            return bodyText.take(120)
        }
        return null
    }

    private fun extractPageNotice(doc: org.jsoup.nodes.Document): String? {
        val explicit = doc.select(".actionMessage, .actionError, .errorMessage, .info")
            .text().replace('\u00a0', ' ').trim()
        if (explicit.isNotBlank()) return explicit.take(160)
        val body = doc.body().text().replace('\u00a0', ' ').trim()
        val keywords = listOf("不在评教", "没有开放", "暂无", "未开始", "已结束", "无评教")
        return if (keywords.any { body.contains(it) }) body.take(160) else null
    }

    internal fun parseHref(href: String): Pair<String, Map<String, String>> {
        val qIdx = href.indexOf('?')
        val rawPath = if (qIdx >= 0) href.substring(0, qIdx) else href
        val path = when {
            rawPath.startsWith("http://") || rawPath.startsWith("https://") -> {
                val slash = rawPath.indexOf('/', rawPath.indexOf("://") + 3)
                if (slash >= 0) rawPath.substring(slash) else Eams.EVALUATE_ANSWER
            }
            rawPath.startsWith("/") -> rawPath
            else -> "/eams/quality/$rawPath"
        }
        val params = LinkedHashMap<String, String>()
        if (qIdx >= 0 && qIdx + 1 < href.length) {
            val query = href.substring(qIdx + 1).substringBefore('#')
            for (pair in query.split('&')) {
                if (pair.isBlank()) continue
                val eq = pair.indexOf('=')
                if (eq > 0) {
                    val k = decodeUrlPart(pair.substring(0, eq))
                    val v = decodeUrlPart(pair.substring(eq + 1))
                    if (k.isNotBlank()) params[k] = v
                }
            }
        }
        return path to params
    }

    private fun decodeUrlPart(s: String): String =
        runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)

    internal fun extractJsJsonArray(html: String, varName: String, ctorName: String): String? {
        val anchor = Regex("""\b$varName\s*=\s*new\s+$ctorName\s*\(""")
            .find(html) ?: return null
        var i = anchor.range.last + 1
        while (i < html.length && html[i].isWhitespace()) i++
        if (i >= html.length) return null

        // Case 1: eval('...') or eval("...")
        if (html.startsWith("eval", i)) {
            i += 4
            while (i < html.length && html[i].isWhitespace()) i++
            if (i < html.length && html[i] == '(') {
                i++
                while (i < html.length && html[i].isWhitespace()) i++
                if (i < html.length && (html[i] == '\'' || html[i] == '"')) {
                    val (decoded, _) = readJsStringLiteral(html, i)
                    return decoded.trim()
                }
            }
        }

        // Case 2: direct JS/JSON array [...]
        if (html[i] == '[') {
            return readBalancedArray(html, i)
        }
        return null
    }

    private fun readJsStringLiteral(src: String, quotePos: Int): Pair<String, Int> {
        val quote = src[quotePos]
        val sb = StringBuilder()
        var i = quotePos + 1
        while (i < src.length) {
            val c = src[i]
            if (c == quote) return sb.toString() to (i + 1)
            if (c == '\\' && i + 1 < src.length) {
                i++
                when (val esc = src[i]) {
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    '\\' -> sb.append('\\')
                    '\'' -> sb.append('\'')
                    '"' -> sb.append('"')
                    'u' -> {
                        if (i + 4 < src.length) {
                            val hex = src.substring(i + 1, i + 5)
                            val code = hex.toIntOrNull(16)
                            if (code != null) {
                                sb.append(code.toChar())
                                i += 4
                            } else {
                                sb.append("\\u")
                            }
                        }
                    }
                    else -> sb.append(esc)
                }
            } else {
                sb.append(c)
            }
            i++
        }
        return sb.toString() to i
    }

    private fun readBalancedArray(src: String, start: Int): String? {
        var depth = 0
        var inStr: Char? = null
        var i = start
        while (i < src.length) {
            val c = src[i]
            if (inStr != null) {
                if (c == '\\') {
                    i += 2
                    continue
                }
                if (c == inStr) inStr = null
            } else {
                when (c) {
                    '"', '\'' -> inStr = c
                    '[' -> depth++
                    ']' -> {
                        depth--
                        if (depth == 0) return src.substring(start, i + 1)
                    }
                }
            }
            i++
        }
        return null
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseQuestionsJson(json: String): List<EvaluationQuestion> {
        val root = MiniJson.parse(json) as? List<*> ?: return emptyList()
        return root.mapNotNull { item ->
            val map = item as? Map<String, Any?> ?: return@mapNotNull null
            val rawOptions = map["options"] as? List<*> ?: emptyList<Any?>()
            val options = rawOptions.mapNotNull { o ->
                val om = o as? Map<String, Any?> ?: return@mapNotNull null
                val index = (om["index"] as? Number)?.toInt() ?: return@mapNotNull null
                val name = om["name"]?.toString()?.trim().orEmpty()
                val prop = (om["proportion"] as? Number)?.toDouble() ?: 0.0
                EvaluationOption(index = index, name = name, proportion = prop)
            }.sortedBy { it.index }

            val type = map["type"]?.toString()?.trim().orEmpty().ifBlank { "question" }
            val objective = when (val obj = map["objective"]) {
                is Boolean -> obj
                is String -> obj.equals("true", ignoreCase = true)
                else -> options.isNotEmpty()
            }
            val required = when (val req = map["required"]) {
                is Boolean -> req
                is String -> req.equals("true", ignoreCase = true)
                else -> true
            }
            EvaluationQuestion(
                id = (map["id"] as? Number)?.toInt(),
                type = type,
                orderNo = (map["orderNo"] as? Number)?.toInt() ?: 0,
                sectionNo = map["sectionNo"]?.toString()?.trim().orEmpty(),
                indexNo = map["indexNo"]?.toString()?.trim()?.takeIf { it.isNotBlank() },
                name = map["name"]?.toString()?.trim().orEmpty(),
                objective = objective,
                required = required,
                proportion = (map["proportion"] as? Number)?.toDouble() ?: 0.0,
                maxLength = (map["maxLength"] as? Number)?.toInt() ?: 500,
                options = options,
            )
        }.sortedBy { it.orderNo }
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseConflictsJson(json: String): List<EvaluationConflict> {
        val root = MiniJson.parse(json) as? List<*> ?: return emptyList()
        return root.mapNotNull { item ->
            val map = item as? Map<String, Any?> ?: return@mapNotNull null
            val q1 = (map["question1Id"] as? Number)?.toInt() ?: return@mapNotNull null
            val o1 = (map["option1Index"] as? Number)?.toInt() ?: return@mapNotNull null
            val q2 = (map["question2Id"] as? Number)?.toInt() ?: return@mapNotNull null
            val o2 = (map["option2Index"] as? Number)?.toInt() ?: return@mapNotNull null
            EvaluationConflict(q1, o1, q2, o2)
        }
    }

    /** Minimal pure-Kotlin JSON parser (handles standard JSON + single-quoted keys/strings from JS literals). */
    private class MiniJson(private val src: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWs()
            if (pos >= src.length) return null
            return when (src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"', '\'' -> parseString()
                't' -> { expectWord("true"); true }
                'f' -> { expectWord("false"); false }
                'n' -> { expectWord("null"); null }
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
                val key = if (src[pos] == '"' || src[pos] == '\'') parseString() else parseBareKey()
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
            val quote = src[pos++]
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                if (c == quote) return sb.toString()
                if (c == '\\' && pos < src.length) {
                    when (val esc = src[pos++]) {
                        '"' -> sb.append('"')
                        '\'' -> sb.append('\'')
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

        private fun parseBareKey(): String {
            val start = pos
            while (pos < src.length && (src[pos].isLetterOrDigit() || src[pos] == '_' || src[pos] == '$')) pos++
            return src.substring(start, pos)
        }

        private fun parseNumber(): Number {
            val start = pos
            if (pos < src.length && src[pos] == '-') pos++
            while (pos < src.length && (src[pos].isDigit() || src[pos] == '.' || src[pos] == 'e' || src[pos] == 'E' || src[pos] == '+' || src[pos] == '-')) {
                if ((src[pos] == '+' || src[pos] == '-') && pos > start && src[pos - 1] != 'e' && src[pos - 1] != 'E') break
                pos++
            }
            val token = src.substring(start, pos)
            return if (token.contains('.') || token.contains('e', true)) {
                token.toDoubleOrNull() ?: 0.0
            } else {
                token.toLongOrNull() ?: 0L
            }
        }

        private fun expectWord(word: String) {
            if (src.startsWith(word, pos)) pos += word.length else pos++
        }

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        companion object {
            fun parse(json: String): Any? = MiniJson(json).parseValue()
        }
    }
}
