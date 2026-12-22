package com.zichen.yueams.data

/** A single teacher evaluation action link inside an evaluation table row. */
data class EvaluationTarget(
    val label: String,
    val teacherName: String,
    val path: String,
    val params: Map<String, String>,
) {
    val stableKey: String
        get() = buildString {
            append(path)
            if (params.isNotEmpty()) {
                append('?')
                append(params.entries.sortedBy { it.key }.joinToString("&") { "${it.key}=${it.value}" })
            }
        }
}

/** One course row in `/eams/quality/stdEvaluate.action`. */
data class EvaluationLessonItem(
    val lessonNo: String,
    val courseName: String,
    val courseCategory: String,
    val teachers: String,
    val questionnaireName: String,
    val completed: Boolean,
    val statusText: String,
    val targets: List<EvaluationTarget>,
)

/** Parsed semester evaluation list page. */
data class EvaluationListData(
    val semesterId: String?,
    val semesterLabel: String?,
    val items: List<EvaluationLessonItem>,
    val notice: String? = null,
) {
    val totalCount: Int get() = items.size
    val completedCount: Int get() = items.count { it.completed }
    val pendingCount: Int get() = items.count { !it.completed }
}

data class EvaluationOption(
    val index: Int,
    val name: String,
    val proportion: Double,
)

data class EvaluationQuestion(
    val id: Int?,
    val type: String,
    val orderNo: Int,
    val sectionNo: String,
    val indexNo: String?,
    val name: String,
    val objective: Boolean,
    val required: Boolean,
    val proportion: Double,
    val maxLength: Int,
    val options: List<EvaluationOption>,
) {
    val isSubtitle: Boolean get() = type.equals("subtitle", ignoreCase = true)

    val displayNumber: String
        get() = when {
            isSubtitle -> sectionNo
            !indexNo.isNullOrBlank() && sectionNo.isNotBlank() -> "$sectionNo.$indexNo"
            !indexNo.isNullOrBlank() -> indexNo
            else -> orderNo.toString()
        }
}

data class EvaluationConflict(
    val question1Id: Int,
    val option1Index: Int,
    val question2Id: Int,
    val option2Index: Int,
)

/** Parsed questionnaire form from `/eams/quality/stdEvaluate!answer.action`. */
data class EvaluationForm(
    val title: String,
    val taskSummary: String,
    val teacherName: String,
    val submitAction: String,
    val hiddenFields: Map<String, String>,
    val questions: List<EvaluationQuestion>,
    val conflicts: List<EvaluationConflict>,
) {
    val objectiveQuestions: List<EvaluationQuestion>
        get() = questions.filter { !it.isSubtitle && it.objective && it.id != null }

    val subjectiveQuestions: List<EvaluationQuestion>
        get() = questions.filter { !it.isSubtitle && !it.objective && it.id != null }
}
