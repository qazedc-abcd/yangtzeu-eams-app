package com.zichen.yueams

import android.app.Application
import android.content.pm.ApplicationInfo
import android.webkit.WebView
import com.zichen.yueams.data.CredentialStore
import com.zichen.yueams.data.CurriculumRepository
import com.zichen.yueams.data.HolidayStore
import com.zichen.yueams.data.Prefs
import com.zichen.yueams.data.RawCache
import com.zichen.yueams.net.EamsClient
import com.zichen.yueams.update.AppUpdater

class App : Application() {
    lateinit var client: EamsClient private set
    lateinit var cache: RawCache private set
    lateinit var creds: CredentialStore private set
    lateinit var prefs: Prefs private set
    lateinit var holidays: HolidayStore private set
    lateinit var updater: AppUpdater private set
    lateinit var curricula: CurriculumRepository private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        if ((applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            WebView.setWebContentsDebuggingEnabled(true)
        }
        client = EamsClient(this)
        cache = RawCache(this)
        creds = CredentialStore(this)
        prefs = Prefs(this)
        holidays = HolidayStore(this)
        updater = AppUpdater()
        curricula = CurriculumRepository(this)
    }

    companion object {
        lateinit var instance: App private set
    }
}
