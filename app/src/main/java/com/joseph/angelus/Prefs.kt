package com.joseph.angelus

import android.content.Context
import android.content.SharedPreferences

/** SharedPreferences 저장소 (알람 시각·켜짐 상태·배경음악 선택). */
object Prefs {
    private const val NAME = "angelus_prefs"

    const val SLOT_MIN = 1
    const val SLOT_MAX = 3

    private val DEFAULT_HOURS = intArrayOf(6, 12, 18)
    private val DEFAULT_MINUTES = intArrayOf(0, 0, 0)

    const val BGM_ORGAN = "organ"
    const val BGM_GREGORIAN = "gregorian"
    const val BGM_VOICE = "voice"

    private fun sp(ctx: Context): SharedPreferences = ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    // ---- 슬롯 시각 ---------------------------------------------------------
    fun hour(ctx: Context, slot: Int): Int =
        sp(ctx).getInt("slot${slot}_hour", DEFAULT_HOURS[slot - 1])

    fun minute(ctx: Context, slot: Int): Int =
        sp(ctx).getInt("slot${slot}_minute", DEFAULT_MINUTES[slot - 1])

    fun setSlotTime(ctx: Context, slot: Int, hour: Int, minute: Int) {
        sp(ctx).edit()
            .putInt("slot${slot}_hour", hour)
            .putInt("slot${slot}_minute", minute)
            .apply()
    }

    // ---- 슬롯 개별 ON/OFF --------------------------------------------------
    fun isSlotEnabled(ctx: Context, slot: Int): Boolean =
        sp(ctx).getBoolean("slot${slot}_enabled", true)

    fun setSlotEnabled(ctx: Context, slot: Int, enabled: Boolean) {
        sp(ctx).edit().putBoolean("slot${slot}_enabled", enabled).apply()
    }

    // ---- 전체 예약 실행 -----------------------------------------------------
    fun isScheduleEnabled(ctx: Context): Boolean =
        sp(ctx).getBoolean("schedule_enabled", true)

    fun setScheduleEnabled(ctx: Context, enabled: Boolean) {
        sp(ctx).edit().putBoolean("schedule_enabled", enabled).apply()
    }

    // ---- 배경음악 -----------------------------------------------------------
    fun bgm(ctx: Context): String =
        sp(ctx).getString("bgm", BGM_ORGAN) ?: BGM_ORGAN

    fun setBgm(ctx: Context, key: String) {
        sp(ctx).edit().putString("bgm", key).apply()
    }

    fun bgmRawRes(key: String): Int = when (key) {
        BGM_GREGORIAN -> R.raw.prayer_gregorian
        BGM_VOICE -> R.raw.prayer_voice
        else -> R.raw.prayer_organ
    }

    /** 전례 시기에 맞는 낭송 음성: 부활 시기에는 부활 삼종기도 음성(regina_*). */
    fun prayerRawRes(key: String, easterSeason: Boolean): Int {
        if (!easterSeason) return bgmRawRes(key)
        return when (key) {
            BGM_GREGORIAN -> R.raw.regina_gregorian
            BGM_VOICE -> R.raw.regina_voice
            else -> R.raw.regina_organ
        }
    }

    fun bgmLabel(key: String): String = when (key) {
        BGM_GREGORIAN -> "그레고리오 성가"
        BGM_VOICE -> "목소리만"
        else -> "성당 오르간"
    }

    // ---- 라벨/표시 ----------------------------------------------------------
    fun slotLabel(slot: Int): String = when (slot) {
        1 -> "아침 삼종"
        2 -> "낮 삼종"
        3 -> "저녁 삼종"
        else -> "삼종기도"
    }

    fun slotShortLabel(slot: Int): String = when (slot) {
        1 -> "아침"
        2 -> "낮"
        3 -> "저녁"
        else -> "삼종"
    }

    fun formatTime(hour: Int, minute: Int): String =
        String.format(java.util.Locale.US, "%02d:%02d", hour, minute)

    fun nextSlotStartNumber(): Int = SLOT_MIN
}
