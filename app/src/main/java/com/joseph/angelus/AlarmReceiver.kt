package com.joseph.angelus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager

/** 정해진 시각에 AlarmManager가 보내는 브로드캐스트를 받아 종소리 서비스를 시작한다. */
class AlarmReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_RING = "com.joseph.angelus.action.RING_ALARM"
        const val EXTRA_SLOT = "slot"

        /** 서비스가 뜨기 전까지 CPU가 다시 잠들지 않게 잡아 두는 짧은 WakeLock 타임아웃. */
        private const val WAKE_TIMEOUT_MS = 10_000L
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_RING) return

        val slot = intent.getIntExtra(EXTRA_SLOT, 1)

        // onReceive가 끝나는 즉시 프로세스가 잠들 수 있으므로, 서비스 기동 전까지 CPU를 깨워 둔다.
        // (타임아웃 10초 — 서비스가 시작되면 AlarmService의 WakeLock이 이어받는다.)
        acquireShortWakeLock(context)

        // setAlarmClock은 일회성 예약이므로, 다음 날 같은 시각으로 곧바로 다시 예약한다.
        AlarmScheduler.scheduleSlot(context, slot)

        AlarmService.startRing(context, slot)
    }

    @Suppress("WakelockTimeout")
    private fun acquireShortWakeLock(context: Context) {
        try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "angelus:alarm-receiver")
            wl.setReferenceCounted(false)
            wl.acquire(WAKE_TIMEOUT_MS)
        } catch (_: Exception) {
        }
    }
}
