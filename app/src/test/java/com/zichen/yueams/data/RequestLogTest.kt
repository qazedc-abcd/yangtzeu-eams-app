package com.zichen.yueams.data

import org.junit.Assert.assertEquals
import org.junit.Test

class RequestLogTest {
    @Test
    fun sanitizeUrlStripsTicketQueryFragmentAndJsessionId() {
        val raw = "https://jwc3-yangtzeu-edu-cn-s.atrust.yangtzeu.edu.cn/eams/localLogin.action;jsessionid=E0BCE810592D?ticket=ST-123456-abcdef&token=xyz#section"
        assertEquals(
            "https://jwc3-yangtzeu-edu-cn-s.atrust.yangtzeu.edu.cn/eams/localLogin.action",
            RequestLog.sanitizeUrl(raw),
        )
    }

    @Test
    fun sanitizeUrlHandlesEmptyAndFragmentOnly() {
        assertEquals("", RequestLog.sanitizeUrl(null))
        assertEquals("", RequestLog.sanitizeUrl("   "))
        assertEquals(
            "https://atrust.yangtzeu.edu.cn:4443/portal/",
            RequestLog.sanitizeUrl("https://atrust.yangtzeu.edu.cn:4443/portal/#/app_center?foo=bar"),
        )
    }
}
