package com.joseph.angelus

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.util.Calendar

/** AlarmManager.setAlarmClock()으로 정확한 알람을 예약한다. */
object AlarmScheduler {
    private const val REQ_SLOT_BASE = 1100
    private const val REQ_SHOW_BASE = 1500

    /** 지금 이후 가장 가까운 해당 시각(오늘 또는 내일). */
    fun nextTriggerMillis(hour: Int, minute: Int): Long {
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        // 이미 지난 시각(방금 울려서 다시 예약하는 경우 포함)이면 내일로 넘긴다.
        // (이전에는 30초 이내면 무조건 내일로 넘겨서, 알람 30초 전에 앱을 열면 그날 알람을 건너뛰는 문제가 있었다.)
        if (cal.timeInMillis <= now) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    private fun alarmPendingIntent(ctx: Context, slot: Int): PendingIntent {
        val intent = Intent(ctx, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_RING
            putExtra(AlarmReceiver.EXTRA_SLOT, slot)
        }
        return PendingIntent.getBroadcast(
            ctx,
            REQ_SLOT_BASE + slot,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun scheduleSlot(ctx: Context, slot: Int) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = alarmPendingIntent(ctx, slot)

        if (!Prefs.isScheduleEnabled(ctx) || !Prefs.isSlotEnabled(ctx, slot)) {
            am.cancel(pi)
            return
        }

        val triggerAt = nextTriggerMillis(Prefs.hour(ctx, slot), Prefs.minute(ctx, slot))

        val showIntent = Intent(ctx, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val showPi = PendingIntent.getActivity(
            ctx,
            REQ_SHOW_BASE + slot,
            showIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            // setAlarmClock = Doze 모드 완전 돌파 + 최고 우선순위 + 상태바 상단 알람 시계 아이콘 표시.
            am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, showPi), pi)
        } catch (e: SecurityException) {
            // 정확한 알람 권한이 아직 없으면 최대한 가깝게라도 예약해 둔다.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }

    fun scheduleAll(ctx: Context) {
        for (slot in Prefs.SLOT_MIN..Prefs.SLOT_MAX) scheduleSlot(ctx, slot)
    }

    /** 가장 먼저 울릴 알람 (시각 밀리초, 슬롯번호). 없으면 null. */
    fun nextAlarm(ctx: Context): Pair<Long, Int>? {
        if (!Prefs.isScheduleEnabled(ctx)) return null
        var best: Pair<Long, Int>? = null
        for (slot in Prefs.SLOT_MIN..Prefs.SLOT_MAX) {
            if (!Prefs.isSlotEnabled(ctx, slot)) continue
            val t = nextTriggerMillis(Prefs.hour(ctx, slot), Prefs.minute(ctx, slot))
            if (best == null || t < best.first) best = t to slot
        }
        return best
    }
}
