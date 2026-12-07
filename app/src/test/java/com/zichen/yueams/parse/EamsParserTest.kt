package com.zichen.yueams.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EamsParserTest {

    @Test
    fun parseIdsAndDefaultSemester() {
        val html = """
            <form id="courseTableForm">
              <input type="hidden" name="semester.id" value="409"/>
            </form>
            <script>
              bg.form.addInput(form,"ids","123456");
              jQuery("#semesterBar998123").semesterCalendar({empty:"false",value:"409"});
            </script>
        """.trimIndent()
        assertEquals("123456", EamsParser.parseIds(html))
        assertEquals("409", EamsParser.parseDefaultSemesterId(html))
        assertEquals("semesterBar998123", EamsParser.parseSemesterTagId(html))
    }

    @Test
    fun parseSemestersJsLiteral() {
        val raw = """
            {yearDom:"<tr></tr>",semesters:{y0:[{id:409,schoolYear:"2026-2027",name:"1"},{id:429,schoolYear:"2026-2027",name:"2"}]},semesterId:"409"}
        """.trimIndent()
        val parsed = EamsParser.parseSemesters(raw)
        assertEquals(2, parsed.semesters.size)
        assertEquals("2026-2027 第1学期", parsed.semesters[0].label)
        assertEquals("409", parsed.currentId)
    }

    @Test
    fun parseCourseTableActivities() {
        val weeks = "0" + "1".repeat(16) + "0".repeat(36)
        val html = """
            <script>
              var unitCount = 12;
              var actTeachers = [{id:1,name:"张老师",lab:false}];
              activity = new TaskActivity(actTeacherId.join(','),actTeacherName.join(','),"101","高等数学(A)(0101)","201","东校区12教301","$weeks",null,null,"","","");
              index = 0 * unitCount + 0;
              table0.activities[index][table0.activities[index].length] = activity;
              index = 0 * unitCount + 1;
              table0.activities[index][table0.activities[index].length] = activity;
            </script>
        """.trimIndent()
        val table = EamsParser.parseCourseTable(html)
        assertEquals(12, table.unitCount)
        assertEquals(1, table.activities.size)
        val act = table.activities[0]
        assertEquals("高等数学(A)", act.courseName)
        assertEquals("0101", act.lessonNo)
        assertEquals("张老师", act.teachers)
        assertEquals("东校区12教301", act.room)
        assertTrue(act.activeIn(1))
        assertEquals("1-16周", act.weekText)
        val blocks = table.blocks()
        assertEquals(1, blocks.size)
        assertEquals(0, blocks[0].day)
        assertEquals(0, blocks[0].startUnit)
        assertEquals(1, blocks[0].endUnit)
    }

    @Test
    fun parseExamsAndBatches() {
        val entry = """
            <select id="examBatchId" name="examBatch.id">
              <option value="1683" selected>2026-2027-1期末考试</option>
            </select>
        """.trimIndent()
        val batches = EamsParser.parseExamBatches(entry)
        assertEquals(1, batches.size)
        assertEquals("1683", batches[0].id)
        assertTrue(batches[0].selected)

        val tableHtml = """
            <table class="gridtable">
              <thead><tr><th>课程序号</th><th>课程名称</th><th>考试日期</th><th>考试安排</th><th>考试地点</th><th>考场座位号</th></tr></thead>
              <tbody><tr><td>0101</td><td>高等数学</td><td>2027-01-10</td><td>09:00-11:00</td><td>12教201</td><td>18</td></tr></tbody>
            </table>
        """.trimIndent()
        val exams = EamsParser.parseExams(tableHtml)
        assertNotNull(exams)
        assertEquals(1, exams!!.rows.size)
        assertEquals("18", exams.cell(exams.rows[0], exams.col("考场座位号")))
    }
}
