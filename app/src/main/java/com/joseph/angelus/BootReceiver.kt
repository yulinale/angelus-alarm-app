package com.joseph.angelus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 재부팅·시간 변경·앱 업데이트 후 알람을 자동 재등록한다. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> AlarmScheduler.scheduleAll(context)
        }
    }
}
