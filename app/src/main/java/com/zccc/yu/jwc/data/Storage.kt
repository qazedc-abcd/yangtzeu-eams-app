package com.zccc.yu.jwc.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Stores raw server responses so the timetable etc. stay readable offline. */
class RawCache(context: Context) {
    private val dir = File(context.filesDir, "eams-cache").apply { mkdirs() }

    private val invalidKeyChars = Regex("[^A-Za-z0-9_.-]")
    private fun file(key: String) = File(dir, key.replace(invalidKeyChars, "_") + ".txt")

    fun put(key: String, text: String) = file(key).writeText(text)
    fun contains(key: String): Boolean = file(key).isFile
    fun get(key: String): String? = file(key).takeIf { it.exists() }?.readText()
    fun time(key: String): Long = file(key).takeIf { it.exists() }?.lastModified() ?: 0L
    fun clear() = dir.listFiles()?.forEach { it.delete() }
    fun keys(): List<String> = dir.listFiles()?.map { it.nameWithoutExtension }.orEmpty()
}

class Prefs(context: Context) {
    private val sp: SharedPreferences = context.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    var paletteKey: String?
        get() = sp.getString("palette", null)
        set(v) = sp.edit { putString("palette", v) }

    var showNextClass: Boolean
        get() = sp.getBoolean("showNextClass", true)
        set(v) = sp.edit { putBoolean("showNextClass", v) }

    var semesterId: String?
        get() = sp.getString("semesterId", null)
        set(v) = sp.edit().putString("semesterId", v).apply()

    var studentIds: String?
        get() = sp.getString("ids", null)
        set(v) = sp.edit().putString("ids", v).apply()

    var rememberEamsPassword: Boolean
        get() = sp.getBoolean("rememberEams", false)
        set(v) = sp.edit().putBoolean("rememberEams", v).apply()

    var showWeekend: Boolean
        get() = sp.getBoolean("showWeekend", false)
        set(v) = sp.edit().putBoolean("showWeekend", v).apply()

    var liveNotifyEnabled: Boolean
        get() = sp.getBoolean("liveNotifyEnabled", false)
        set(v) = sp.edit().putBoolean("liveNotifyEnabled", v).apply()

    var hideDuringClass: Boolean
        get() = sp.getBoolean("hideDuringClass", false)
        set(v) = sp.edit().putBoolean("hideDuringClass", v).apply()

    var showHolidayBadges: Boolean
        get() = sp.getBoolean("showHolidayBadges", false)
        set(v) = sp.edit { putBoolean("showHolidayBadges", v) }

    fun weekPromptDismissed(key: String) = sp.getBoolean("weekPromptDismissed_$key", false)
    fun dismissWeekPrompt(key: String) = sp.edit { putBoolean("weekPromptDismissed_$key", true) }

    var autoSkipHoliday: Boolean
        get() = sp.getBoolean("autoSkipHoliday", true)
        set(v) = sp.edit().putBoolean("autoSkipHoliday", v).apply()

    var dayOverrides: List<DayOverride>
        get() = HolidayScheduler.overridesFromJson(sp.getString("dayOverrides", null))
        set(v) = sp.edit().putString("dayOverrides", HolidayScheduler.overridesToJson(v)).apply()

    var onboardingDone: Boolean
        get() = sp.getBoolean("onboardingDone", false)
        set(v) = sp.edit().putBoolean("onboardingDone", v).apply()

    var scheduleConfig: ScheduleConfig
        get() = ScheduleConfig.fromJson(sp.getString("scheduleConfig", null))
        set(v) = sp.edit().putString("scheduleConfig", v.toJson()).apply()

    var ignoredUpdateVersionCode: Long
        get() = sp.getLong("ignoredUpdateVersionCode", 0L)
        set(v) = sp.edit().putLong("ignoredUpdateVersionCode", v).apply()

    var lastUpdateCheckAt: Long
        get() = sp.getLong("lastUpdateCheckAt", 0L)
        set(v) = sp.edit().putLong("lastUpdateCheckAt", v).apply()

    var dismissedNoticeId: String?
        get() = sp.getString("dismissedNoticeId", null)
        set(v) = sp.edit().putString("dismissedNoticeId", v).apply()

    var selectedCurriculumFile: String?
        get() = sp.getString("selected_curriculum_file", null)
        set(v) = sp.edit().putString("selected_curriculum_file", v).apply()

    /** Epoch day of the Monday of teaching week 1, per semester. */
    fun termStart(semesterId: String): Long? = sp.getLong("start_$semesterId", Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }
    fun setTermStart(semesterId: String, epochDay: Long) = sp.edit().putLong("start_$semesterId", epochDay).apply()

    /** User-selected exam batch per semester, shared between UI and LiveClassNotifier. */
    fun selectedExamBatch(semesterId: String): String? = sp.getString("exambatch_sel_$semesterId", null)
    fun setSelectedExamBatch(semesterId: String, batchId: String?) {
        sp.edit().apply {
            if (batchId.isNullOrBlank()) remove("exambatch_sel_$semesterId")
            else putString("exambatch_sel_$semesterId", batchId)
        }.apply()
    }

    /** Per-semester user course rescheduling overlay patches. */
    fun courseAdjustments(semesterId: String): List<CourseAdjustment> =
        CourseAdjustmentEngine.fromJson(sp.getString("course_adj_$semesterId", null))

    fun setCourseAdjustments(semesterId: String, list: List<CourseAdjustment>) {
        sp.edit().apply {
            if (list.isEmpty()) remove("course_adj_$semesterId")
            else putString("course_adj_$semesterId", CourseAdjustmentEngine.toJson(list))
        }.apply()
    }

    /** Per-semester user-created custom courses. */
    fun customCourses(semesterId: String): List<CustomCourse> =
        CourseAdjustmentEngine.customCoursesFromJson(sp.getString("custom_course_$semesterId", null))

    fun setCustomCourses(semesterId: String, list: List<CustomCourse>) {
        sp.edit().apply {
            if (list.isEmpty()) remove("custom_course_$semesterId")
            else putString("custom_course_$semesterId", CourseAdjustmentEngine.customCoursesToJson(list))
        }.apply()
    }

    /** Clears per-account selection pointers and course adjustments without wiping global schedule/holiday prefs. */
    fun clearAccountState() {
        val editor = sp.edit()
            .remove("ids")
            .remove("semesterId")
            .remove("selected_curriculum_file")
        sp.all.keys
            .filter { it.startsWith("weekPromptDismissed_") || it.startsWith("exambatch_sel_") || it.startsWith("course_adj_") || it.startsWith("custom_course_") }
            .forEach { editor.remove(it) }
        editor.apply()
    }
}

/**
 * EAMS (教务系统) credentials only – the CAS / aTrust password is never stored; that login,
 * including the SMS check, is always completed by the user inside the WebView.
 * Encrypted with an AES-GCM key held in the Android Keystore.
 */
class CredentialStore(context: Context) {
    private val sp = context.getSharedPreferences("eams_cred", Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val out = c.iv + c.doFinal(plain.toByteArray())
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    private fun decrypt(enc: String): String? = runCatching {
        val raw = Base64.decode(enc, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12))
        String(c.doFinal(raw, 12, raw.size - 12))
    }.getOrNull()

    fun save(user: String, password: String) {
        sp.edit().putString("u", encrypt(user)).putString("p", encrypt(password)).apply()
    }

    fun load(): Pair<String, String>? {
        val u = sp.getString("u", null)?.let(::decrypt) ?: return null
        val p = sp.getString("p", null)?.let(::decrypt) ?: return null
        return u to p
    }

    fun clear() = sp.edit().clear().apply()

    private companion object { const val ALIAS = "yueams_cred" }
}
