package com.zichen.yueams.data

data class CurriculumIndexEntry(
    val file: String,
    val sha256: String,
    val college: String,
    val major: String,
    val majorCode: String?,
    val edition: String,
    val coursesCount: Int,
    val warningsCount: Int,
    val sourceId: Int,
) {
    val displayTitle: String
        get() = if (edition.isNotBlank()) "$major（$edition）" else major
}

data class CurriculumIndex(
    val school: String,
    val editions: List<String>,
    val entries: List<CurriculumIndexEntry>,
)

data class CurriculumMeta(
    val school: String,
    val college: String,
    val major: String,
    val majorCode: String?,
    val edition: String,
    val degree: String?,
    val durationYears: Int?,
    val totalRequiredCredits: Double?,
    val graduationNotes: List<String>,
)

data class CurriculumSubModule(
    val subModuleName: String,
    val requiredCredits: Double?,
    val notes: String?,
)

data class CurriculumCreditRequirement(
    val moduleName: String,
    val category: String,
    val requiredCredits: Double?,
    val minCourses: Int?,
    val notes: String?,
    val subModules: List<CurriculumSubModule>,
)

data class CurriculumCourse(
    val courseCode: String?,
    val courseName: String,
    val moduleName: String,
    val subModuleName: String?,
    val category: String,
    val credits: Double?,
    val totalHours: Int?,
    val lectureHours: Double?,
    val labOrPracticeHours: Double?,
    val recommendedTerms: List<Int>,
    val examType: String?,
    val isCore: Boolean,
    val notes: String?,
)

data class CurriculumDetail(
    val schemaVersion: Int,
    val meta: CurriculumMeta,
    val creditRequirements: List<CurriculumCreditRequirement>,
    val courses: List<CurriculumCourse>,
    val warnings: List<String>,
)

enum class CurriculumCourseStatus {
    PASSED,
    IN_PROGRESS,
    FAILED,
    NOT_TAKEN,
}

data class CourseProgressMatch(
    val status: CurriculumCourseStatus,
    val scoreText: String? = null,
    val termText: String? = null,
    val matchedByCode: Boolean = false,
)

data class ModuleProgressStat(
    val requirement: CurriculumCreditRequirement,
    val totalCourses: Int,
    val passedCount: Int,
    val inProgressCount: Int,
    val earnedCredits: Double,
    val inProgressCredits: Double,
)

data class CurriculumProgressSummary(
    val courseMatches: List<CourseProgressMatch>,
    val moduleStats: List<ModuleProgressStat>,
    val earnedCredits: Double,
    val inProgressCredits: Double,
    val passedCount: Int,
    val inProgressCount: Int,
    val failedCount: Int,
    val hasGradeData: Boolean,
)
