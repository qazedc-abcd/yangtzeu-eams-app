package com.zichen.yueams.parse

import com.zichen.yueams.data.EvaluationConflict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EvaluationParserTest {

    @Test
    fun parseEvaluationListHandlesCompletedPendingAndMultiTeacherRows() {
        val html = """
            <form id="semesterForm" action="/eams/quality/stdEvaluate.action" method="post">
              <input id="semesterBar1Semester" class="calendar-text" type="text" value="2026-2027学年1学期" readonly="true">
              <input id="semesterCalendar_target" type="hidden" name="semester.id" value="409">
            </form>
            <table id="grid1" class="gridtable">
              <thead class="gridhead">
                <tr>
                  <th>课程序号</th><th>课程名称</th><th>课程类别</th><th>教师</th><th>问卷名称</th><th>操作</th>
                </tr>
              </thead>
              <tbody>
                <tr class="griddata-even">
                  <td>804842</td><td>军事技能</td><td>实践</td><td>黄鹏</td><td>实践教学质量评价</td><td>评教完成</td>
                </tr>
                <tr class="griddata-odd">
                  <td>804936</td><td>形势与政策1</td><td>必修</td><td>黄鹏</td><td>课堂教学质量评价</td>
                  <td><a href="/eams/quality/stdEvaluate!answer.action?evaluationLesson.id=186489"><span class="eval"> 黄鹏(进行评教) </span></a></td>
                </tr>
                <tr class="griddata-even">
                  <td>804999</td><td>实验综合</td><td>实践</td><td>张三,李四</td><td>实践教学质量评价</td>
                  <td>
                    <a href="/eams/quality/stdEvaluate!answer.action?evaluationLesson.id=190001&amp;teacher.id=11"><span class="eval">张三(进行评教)</span></a>
                    <a href="/eams/quality/stdEvaluate!answer.action?evaluationLesson.id=190001&amp;teacher.id=22"><span class="eval">李四(进行评教)</span></a>
                  </td>
                </tr>
              </tbody>
            </table>
        """.trimIndent()

        val list = EvaluationParser.parseEvaluationList(html)
        assertEquals("409", list.semesterId)
        assertEquals("2026-2027学年1学期", list.semesterLabel)
        assertEquals(3, list.totalCount)
        assertEquals(1, list.completedCount)
        assertEquals(2, list.pendingCount)

        assertTrue(list.items[0].completed)
        assertTrue(list.items[0].targets.isEmpty())

        assertFalse(list.items[1].completed)
        assertEquals(1, list.items[1].targets.size)
        assertEquals("黄鹏", list.items[1].targets[0].teacherName)
        assertEquals("/eams/quality/stdEvaluate!answer.action", list.items[1].targets[0].path)
        assertEquals("186489", list.items[1].targets[0].params["evaluationLesson.id"])

        assertFalse(list.items[2].completed)
        assertEquals(2, list.items[2].targets.size)
        assertEquals("11", list.items[2].targets[0].params["teacher.id"])
        assertEquals("22", list.items[2].targets[1].params["teacher.id"])
    }

    @Test
    fun parseEvaluationFormAndBuildExactSubmissionPayload() {
        val html = """
            <script>
              QUESTIONS = new Questions(eval('[{\"type\":\"subtitle\",\"orderNo\":1,\"sectionNo\":\"1\",\"indexNo\":null,\"id\":null,\"name\":\"理论课堂教学质量评价\",\"objective\":true,\"required\":true,\"proportion\":0,\"maxLength\":500,\"options\":[]},{\"options\":[{\"index\":0,\"name\":\"非常满意\",\"proportion\":1},{\"index\":1,\"name\":\"比较满意\",\"proportion\":0.85},{\"index\":2,\"name\":\"一般\",\"proportion\":0.65},{\"index\":3,\"name\":\"不满意\",\"proportion\":0.5}],\"id\":152,\"name\":\"教学严谨，为人师表\",\"objective\":true,\"type\":\"question\",\"orderNo\":2,\"sectionNo\":\"1\",\"indexNo\":\"1\",\"required\":true,\"maxLength\":500,\"proportion\":0.1},{\"options\":[{\"index\":0,\"name\":\"非常满意\",\"proportion\":1},{\"index\":1,\"name\":\"满意\",\"proportion\":0.85}],\"id\":122,\"name\":\"教师遵守教学纪律\",\"objective\":true,\"type\":\"question\",\"orderNo\":3,\"sectionNo\":\"1\",\"indexNo\":\"2\",\"required\":true,\"maxLength\":500,\"proportion\":0.1},{\"options\":[],\"id\":300,\"name\":\"其他建议\",\"objective\":false,\"type\":\"question\",\"orderNo\":4,\"sectionNo\":\"2\",\"indexNo\":\"1\",\"required\":false,\"maxLength\":200,\"proportion\":0}]'));
              CONFLICTS = new QuestionConflicts([{"question1Id":152,"option1Index":0,"question2Id":122,"option2Index":1}]);
            </script>
            <div id="app-main">
              <div id="base-info">
                <h3>课堂教学质量评价</h3>
                <p><font>评教任务</font>：804936&nbsp;形势与政策1&nbsp;&nbsp;<font>被评人</font>：黄鹏</p>
              </div>
              <form id="actionForm" name="actionForm" action="/eams/quality/stdEvaluate!finishAnswer.action" method="post">
                <input type="hidden" value="" name="teacher.id">
                <input type="hidden" value="409" name="semester.id">
                <input type="hidden" value="186489" name="evaluationLesson.id">
              </form>
            </div>
        """.trimIndent()

        val form = EvaluationParser.parseEvaluationForm(html)
        assertEquals("课堂教学质量评价", form.title)
        assertEquals("804936 形势与政策1", form.taskSummary)
        assertEquals("黄鹏", form.teacherName)
        assertEquals("/eams/quality/stdEvaluate!finishAnswer.action", form.submitAction)
        assertEquals("409", form.hiddenFields["semester.id"])
        assertEquals("186489", form.hiddenFields["evaluationLesson.id"])
        assertEquals(2, form.objectiveQuestions.size)
        assertEquals(1, form.subjectiveQuestions.size)
        assertEquals(listOf(EvaluationConflict(152, 0, 122, 1)), form.conflicts)

        // Missing required question
        val missingRes = EvaluationParser.validateAndBuildSubmission(form, mapOf(152 to 0), emptyMap())
        assertTrue(missingRes is EvaluationValidationResult.Invalid)
        assertEquals(setOf(122), (missingRes as EvaluationValidationResult.Invalid).missingQuestionIds)

        // Conflict violation
        val conflictRes = EvaluationParser.validateAndBuildSubmission(form, mapOf(152 to 0, 122 to 1), emptyMap())
        assertTrue(conflictRes is EvaluationValidationResult.Invalid)
        assertEquals(1, (conflictRes as EvaluationValidationResult.Invalid).conflictMessages.size)

        // Valid submission
        val validRes = EvaluationParser.validateAndBuildSubmission(
            form = form,
            selectedOptions = mapOf(152 to 1, 122 to 0),
            textAnswers = mapOf(300 to "老师讲课很清晰"),
        )
        assertTrue(validRes is EvaluationValidationResult.Valid)
        val valid = validRes as EvaluationValidationResult.Valid
        assertEquals("186489", valid.formFields["evaluationLesson.id"])
        assertEquals("409", valid.formFields["semester.id"])
        assertEquals("教学严谨，为人师表", valid.formFields["result1_0.questionName"])
        assertEquals("比较满意", valid.formFields["result1_0.content"])
        assertEquals("8.5", valid.formFields["result1_0.score"])
        assertEquals("教师遵守教学纪律", valid.formFields["result1_1.questionName"])
        assertEquals("非常满意", valid.formFields["result1_1.content"])
        assertEquals("10", valid.formFields["result1_1.score"])
        assertEquals("2", valid.formFields["result1Num"])
        assertEquals("其他建议", valid.formFields["result2_0.questionName"])
        assertEquals("老师讲课很清晰", valid.formFields["result2_0.content"])
        assertEquals("1", valid.formFields["result2Num"])
        assertEquals(18.5, valid.totalScore, 0.001)
    }

    @Test
    fun detectSubmissionErrorRecognizesSuccessAndErrorPages() {
        assertNull(EvaluationParser.detectSubmissionError("<table class=\"gridtable\"><tr><td>评教完成</td></tr></table>"))
        val err = EvaluationParser.detectSubmissionError("<div class=\"actionError\">该课程已完成评教，不能重复提交</div>")
        assertEquals("该课程已完成评教，不能重复提交", err)
    }
}
