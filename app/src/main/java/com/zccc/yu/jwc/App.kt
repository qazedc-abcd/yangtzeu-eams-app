package com.zccc.yu.jwc

import android.app.Application
import com.zccc.yu.jwc.data.CredentialStore
import com.zccc.yu.jwc.data.CurriculumRepository
import com.zccc.yu.jwc.data.HolidayStore
import com.zccc.yu.jwc.data.Prefs
import com.zccc.yu.jwc.data.RawCache
import com.zccc.yu.jwc.data.ScheduleRepository
import com.zccc.yu.jwc.net.CloudJson
import com.zccc.yu.jwc.net.EamsClient
import com.zccc.yu.jwc.update.AppUpdater

class App : Application() {
    val client by lazy { EamsClient(this) }
    val cache by lazy { RawCache(this) }
    val creds by lazy { CredentialStore(this) }
    lateinit var prefs: Prefs private set
    private val cloud by lazy { CloudJson.create(this) }
    val schedules by lazy { ScheduleRepository.create(this, cloud) }
    val holidays by lazy { HolidayStore(this) }
    val updater by lazy { AppUpdater(cloud) }
    val curricula by lazy { CurriculumRepository(this) }

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = Prefs(this)
    }

    companion object {
        lateinit var instance: App private set
    }
}
