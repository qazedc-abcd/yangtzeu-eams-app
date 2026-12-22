package com.zichen.yueams.net

/** Endpoints of the Supwisdom EAMS instance, reached through the Sangfor aTrust web proxy. */
object Eams {
    const val HOST = "jwc3-yangtzeu-edu-cn-s.atrust.yangtzeu.edu.cn"
    const val BASE = "https://$HOST"
    const val HOME = "$BASE/eams/home.action"

    const val ATRUST_HOST = "atrust.yangtzeu.edu.cn"
    const val ATRUST_DOMAIN_SUFFIX = ".atrust.yangtzeu.edu.cn"
    const val ATRUST_PORTAL = "https://atrust.yangtzeu.edu.cn:4443/"
    const val CAS_HOST = "cas-yangtzeu-edu-cn.atrust.yangtzeu.edu.cn"
    /** Direct CAS SSO entry for EAMS via aTrust (same target as the portal "教务系统" card). */
    const val CAS_JWC_SSO = "$BASE/eams/localLogin.action"

    fun isTrustedAuthHost(host: String): Boolean {
        val h = host.lowercase()
        return h == ATRUST_HOST || h == CAS_HOST
    }

    fun isAllowedWebHost(host: String): Boolean {
        val h = host.lowercase()
        return h == ATRUST_HOST || h.endsWith(ATRUST_DOMAIN_SUFFIX) || h == "jwc3.yangtzeu.edu.cn"
    }

    /** Standard desktop Chrome UA so Sangfor aTrust portal SPA renders reliably without mobile blank screen. */
    const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    const val COURSE_ENTRY = "/eams/courseTableForStd.action"
    const val COURSE_TABLE = "/eams/courseTableForStd!courseTable.action"
    const val DATA_QUERY = "/eams/dataQuery.action"
    const val GRADE_ENTRY = "/eams/teach/grade/course/person.action"
    const val GRADE_SEARCH = "/eams/teach/grade/course/person!search.action"
    const val GRADE_HISTORY = "/eams/teach/grade/course/person!historyCourseGrade.action"
    const val EXAM_ENTRY = "/eams/stdExamTable.action"
    const val EXAM_TABLE = "/eams/stdExamTable!examTable.action"
    const val STD_DETAIL = "/eams/stdDetail.action"
    const val PLAN_COMPL = "/eams/myPlanCompl.action"
    const val EVALUATE_LIST = "/eams/quality/stdEvaluate.action"
    const val EVALUATE_ANSWER = "/eams/quality/stdEvaluate!answer.action"
    const val EVALUATE_SUBMIT = "/eams/quality/stdEvaluate!finishAnswer.action"
    const val LOGOUT = "/eams/logout.action"
}
