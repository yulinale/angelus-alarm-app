package com.joseph.angelus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 정해진 시각에 AlarmManager가 보내는 브로드캐스트를 받아 종소리 서비스를 시작한다. */
class AlarmReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_RING = "com.joseph.angelus.action.RING_ALARM"
        const val EXTRA_SLOT = "slot"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_RING) return

        val slot = intent.getIntExtra(EXTRA_SLOT, 1)

        // setAlarmClock은 일회성 예약이므로, 다음 날 같은 시각으로 곧바로 다시 예약한다.
        AlarmScheduler.scheduleSlot(context, slot)

        AlarmService.startRing(context, slot)
    }
}
