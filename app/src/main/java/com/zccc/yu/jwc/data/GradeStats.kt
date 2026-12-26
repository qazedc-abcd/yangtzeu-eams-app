package com.zccc.yu.jwc.data

internal data class GradeStats(val totalCredit: Double, val avgGpa: Double?)

internal fun TableData.gradeStats(): GradeStats {
    val creditCol = col("学分")
    val gpaCol = col("绩点")
    var totalCredit = 0.0
    var gradedCredit = 0.0
    var points = 0.0
    var hasGpa = false
    for (row in rows) {
        val credit = cell(row, creditCol).toDoubleOrNull() ?: continue
        totalCredit += credit
        val gpa = cell(row, gpaCol).toDoubleOrNull() ?: continue
        hasGpa = true
        gradedCredit += credit
        points += credit * gpa
    }
    val average = when {
        !hasGpa -> null
        gradedCredit > 0 -> points / gradedCredit
        else -> points
    }
    return GradeStats(totalCredit, average)
}
