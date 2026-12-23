package com.zichen.yueams.parse

import com.zichen.yueams.data.Activity
import com.zichen.yueams.data.CourseTableData
import com.zichen.yueams.data.CurriculumCourseStatus
import com.zichen.yueams.data.GradeHistory
import com.zichen.yueams.data.TableData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CurriculumParserTest {

    @Test
    fun parseIndexAndAutoMatchByProfile() {
        val json = """
            {
              "school": "长江大学",
              "sourceEditionsInScope": ["2026级", "2023版"],
              "curricula": [
                {
                  "file": "curricula/2026级/01/01_示例专业A.json",
                  "sha256": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
                  "college": "示例理学院",
                  "major": "示例专业A",
                  "majorCode": "070101",
                  "edition": "2026级",
                  "courses": 42,
                  "warnings": 0,
                  "sourceId": 1
                },
                {
                  "file": "curricula/2023版/10/02_示例专业A.json",
                  "sha256": "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",
                  "college": "示例理学院",
                  "major": "示例专业A",
                  "majorCode": null,
                  "edition": "2023版",
                  "courses": 40,
                  "warnings": 1,
                  "sourceId": 10
                }
              ]
            }
        """.trimIndent()

        val index = CurriculumParser.parseIndex(json)
        assertEquals(2, index.entries.size)
        assertNull(index.entries[1].majorCode)

        val match2026 = CurriculumParser.findBestMatchingEntry(
            entries = index.entries,
            profileCollege = "示例理学院",
            profileMajor = "示例专业A",
            studentNo = "2026001234",
        )
        assertNotNull(match2026)
        assertEquals("2026级", match2026!!.edition)

        val match2024 = CurriculumParser.findBestMatchingEntry(
            entries = index.entries,
            profileCollege = "示例理学院",
            profileMajor = "示例专业A",
            studentNo = "2024001234",
        )
        assertNotNull(match2024)
        assertEquals("2023版", match2024!!.edition)
    }

    @Test
    fun parseDetailAndMatchProgressWithGradesAndTimetable() {
        val json = """
            {
              "schemaVersion": 1,
              "meta": {
                "school": "长江大学",
                "college": "示例学院",
                "major": "示例专业",
                "majorCode": "080901",
                "edition": "2026级",
                "degree": "工学学士",
                "durationYears": 4,
                "totalRequiredCredits": 160.0,
                "graduationNotes": ["修满 160 学分方可毕业"]
              },
              "creditRequirements": [
                {
                  "moduleName": "学科基础课",
                  "category": "必修",
                  "requiredCredits": 10.0,
                  "minCourses": null,
                  "notes": "含核心基础",
                  "subModules": [
                    { "subModuleName": "数学基础", "requiredCredits": 6.0, "notes": "" }
                  ]
                }
              ],
              "courses": [
                {
                  "courseCode": "MATH101",
                  "courseName": "高等数学（上）",
                  "moduleName": "学科基础课",
                  "subModuleName": "数学基础",
                  "category": "必修",
                  "credits": 5.0,
                  "totalHours": 80,
                  "lectureHours": 80,
                  "labOrPracticeHours": null,
                  "recommendedTerms": [1],
                  "examType": "考试",
                  "isCore": true,
                  "prerequisites": [],
                  "notes": null
                },
                {
                  "courseCode": "CS102",
                  "courseName": "程序设计基础",
                  "moduleName": "学科基础课",
                  "subModuleName": null,
                  "category": "必修",
                  "credits": 3.5,
                  "totalHours": 56,
                  "lectureHours": 40,
                  "labOrPracticeHours": 16,
                  "recommendedTerms": [1, 2],
                  "examType": "考试",
                  "isCore": false,
                  "prerequisites": [],
                  "notes": "含实验"
                },
                {
                  "courseCode": null,
                  "courseName": "综合实训",
                  "moduleName": "学科基础课",
                  "subModuleName": null,
                  "category": "实践",
                  "credits": 2.0,
                  "totalHours": null,
                  "lectureHours": null,
                  "labOrPracticeHours": null,
                  "recommendedTerms": [],
                  "examType": "考查",
                  "isCore": false,
                  "prerequisites": [],
                  "notes": "集中实践 2 周"
                }
              ],
              "warnings": ["示例校验提醒"]
            }
        """.trimIndent()

        val detail = CurriculumParser.parseDetail(json)
        assertEquals("示例专业", detail.meta.major)
        assertEquals(3, detail.courses.size)
        assertEquals(listOf(1, 2), detail.courses[1].recommendedTerms)
        assertNull(detail.courses[2].totalHours)

        val history = GradeHistory(
            summary = null,
            grades = TableData(
                headers = listOf("学年学期", "课程代码", "课程名称", "学分", "最终"),
                rows = listOf(
                    listOf("2026-2027-1", "MATH101", "高等数学(上)", "5", "88"),
                ),
            ),
        )
        val courseTable = CourseTableData(
            unitCount = 12,
            activities = listOf(
                Activity("程序设计基础", "001", "张老师", "12教101", BooleanArray(18) { true }),
            ),
            lessons = null,
        )

        val progress = CurriculumParser.matchProgress(detail, history, null, courseTable)
        assertEquals(CurriculumCourseStatus.PASSED, progress.courseMatches[0].status)
        assertTrue(progress.courseMatches[0].matchedByCode)
        assertEquals(CurriculumCourseStatus.IN_PROGRESS, progress.courseMatches[1].status)
        assertEquals(CurriculumCourseStatus.NOT_TAKEN, progress.courseMatches[2].status)
        assertEquals(5.0, progress.earnedCredits, 0.001)
        assertEquals(3.5, progress.inProgressCredits, 0.001)
        assertEquals(1, progress.moduleStats.size)
        assertEquals(5.0, progress.moduleStats[0].earnedCredits, 0.001)
    }

    @Test
    fun buildFileUrlEncodesCjkAndPunctuationSegmentsSafely() {
        val url = CurriculumParser.buildFileUrl(
            "https://example.com/database/",
            "curricula/2026级/01/02_示例专业（“卓越计划”）.json",
        )
        assertTrue(url.startsWith("https://example.com/database/curricula/"))
        assertTrue(url.endsWith(".json"))
        assertTrue(!url.contains(" "))
        assertTrue(!url.contains("级"))
    }
}
