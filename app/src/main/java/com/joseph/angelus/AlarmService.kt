package com.joseph.angelus

import android.app.ActivityOptions
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import java.util.concurrent.CopyOnWriteArraySet
import kotlin.math.cos

/**
 * 종소리 무한 반복 → (종소리 끄기 · 기도 시작) → 선택한 배경음악 낭송 재생.
 * 포그라운드 서비스 + 알람 오디오(USAGE_ALARM) + WakeLock으로 화면이 꺼져 있어도 계속 울린다.
 */
class AlarmService : Service() {

    enum class State { IDLE, RINGING, PRAYING }

    companion object {
        const val ACTION_RING = "com.joseph.angelus.action.SERVICE_RING"
        const val ACTION_START_PRAYER = "com.joseph.angelus.action.START_PRAYER"
        const val ACTION_BELL_OFF = "com.joseph.angelus.action.BELL_OFF"
        const val ACTION_STOP_ALL = "com.joseph.angelus.action.STOP_ALL"

        const val EXTRA_SLOT = "slot"
        const val EXTRA_LABEL = "label"

        /** ‘지금 바로 종 울려보기’(미리 듣기) 때 쓰는 라벨. 알람 화면 상단 배지에서 숨긴다. */
        const val PREVIEW_LABEL = "미리 듣기"

        private const val CHANNEL_ID = "angelus_alarm_channel"
        private const val NOTIF_ID = 20261

        private const val WAKE_TIMEOUT_MS = 15 * 60 * 1000L

        /** 화면이 꺼진 잠금화면을 깨우는 Screen WakeLock 타임아웃(15초). 이후에는 AlarmActivity의 KEEP_SCREEN_ON이 유지한다. */
        private const val SCREEN_WAKE_TIMEOUT_MS = 15_000L

        /** 기도 낭송 재생 위치를 갱신하는 간격(250ms). AlarmActivity의 현재 구절 강조·자동 스크롤에 쓴다. */
        const val PRAYER_PROGRESS_INTERVAL_MS = 250L

        /** 종소리 → 기도 교차 페이드 시간(ms).
         *  v1.7.0: 종소리를 먼저 끊지 않고 기도 낭송을 먼저 시작한 뒤 종소리를 이 시간 동안 1.0 → 0.0으로 줄인다.
         *  (같은 AudioAttributes·같은 출력 경로를 계속 쓰므로 무음 공백 없이 스피커 앰프가 깨어 있다.)
         *  - prayer_organ / prayer_gregorian: 0.000초부터 배경음악이 흘러나오므로 짧게 200ms.
         *  - prayer_voice: 0.805초 앞 무음 동안 종소리 여운이 자연스럽게 이어지도록 800ms.
         *  - 부활 시기(regina_*) 트랙은 아직 앞쪽 무음이 남아 있어 모두 800ms로 덮는다. */
        const val BELL_FADE_VOICE_MS = 800L
        const val BELL_FADE_BGM_MS = 200L

        /** 종소리 페이드아웃 볼륨을 갱신하는 간격(ms). */
        private const val BELL_FADE_STEP_MS = 20L

        /** v1.8.0: 알람 화면(AlarmActivity)이 아직 앞에 올라오지 않았을 때 한 번 더 실행을 시도하는 지연(ms). */
        private const val LAUNCH_RETRY_DELAY_MS = 400L

        @Volatile
        var state: State = State.IDLE
            private set

        @Volatile
        var currentLabel: String = "삼종기도"
            private set

        /** 기도 낭송의 현재 재생 위치(ms). 기도 재생 중에만 갱신된다. */
        @Volatile
        var prayerPositionMs: Long = 0L
            private set

        /** 기도 낭송 파일의 전체 길이(ms). */
        @Volatile
        var prayerDurationMs: Long = 0L
            private set

        /** 현재 재생 중인 기도가 부활 삼종기도(부활 시기)인지. */
        @Volatile
        var prayerEaster: Boolean = false
            private set

        /** 화면(AlarmActivity)이 서비스 상태 변화를 받도록 등록한다. */
        private val listeners = CopyOnWriteArraySet<(State, String) -> Unit>()

        fun addListener(listener: (State, String) -> Unit) {
            listeners.add(listener)
            listener(state, currentLabel)
        }

        fun removeListener(listener: (State, String) -> Unit) {
            listeners.remove(listener)
        }

        internal fun publish(newState: State, label: String) {
            state = newState
            currentLabel = label
            for (l in listeners) l(newState, label)
        }

        /** 종소리 시작 (미리 듣기 버튼 또는 AlarmReceiver). */
        fun startRing(context: Context, slot: Int, label: String = Prefs.slotLabel(slot)) {
            val i = Intent(context, AlarmService::class.java).apply {
                action = ACTION_RING
                putExtra(EXTRA_SLOT, slot)
                putExtra(EXTRA_LABEL, label)
            }
            context.startForegroundService(i)
        }

        /** 이미 실행 중인 서비스에 명령(기도 시작/종소리만 끄기/전체 멈추기)을 보낸다. */
        fun send(context: Context, action: String) {
            val i = Intent(context, AlarmService::class.java).setAction(action)
            context.startService(i)
        }
    }

    private var bellPlayer: MediaPlayer? = null
    private var prayerPlayer: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var screenWakeLock: PowerManager.WakeLock? = null

    private var currentSlot: Int = 0
    private var currentText: String = "삼종기도"

    private val progressHandler = Handler(Looper.getMainLooper())

    /** 종소리 페이드아웃(1.0 → 0.0)을 진행하는 메인 스레드 핸들러. */
    private val bellFadeHandler = Handler(Looper.getMainLooper())

    /** 진행 중인 종소리 페이드아웃 Runnable. STOP_ALL·BELL_OFF·재진입이 오면 즉시 취소한다. */
    private var bellFadeRunnable: Runnable? = null

    /** v1.8.0: 알람 화면(AlarmActivity) 자동 실행 재시도를 예약하는 메인 스레드 핸들러. */
    private val launchHandler = Handler(Looper.getMainLooper())

    /** v1.8.0: 400ms 뒤 화면 자동 실행 1회 재시도 Runnable. STOP/PRAYING 전환·재진입 시 취소한다. */
    private var launchRetryRunnable: Runnable? = null

    /** v1.7.0: 종소리·기도 모두 같은 AudioAttributes(USAGE_ALARM + CONTENT_TYPE_MUSIC)로 재생한다.
     *  예전에는 종소리 CONTENT_TYPE_SONIFICATION / 기도 CONTENT_TYPE_SPEECH 로 서로 달라
     *  Android AudioFlinger·삼성 Audio HAL이 출력 경로를 닫았다가 다시 열며 첫 1~1.5초를
     *  스피커 앰프 보호 페이드인(소프트 램핑)으로 작게 재생했다. 두 플레이어가 완전히
     *  같은 경로를 쓰면 같은 출력 스트림·앰프 상태를 그대로 이어 간다. */
    private fun alarmAudioAttributes(): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

    /** 알람 오디오 포커스(USAGE_ALARM) — 다른 앱의 소리·덕킹 간섭으로 전환부가 끊기지 않게 잡아 둔다. */
    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { _ -> }
    private var audioFocusRequest: AudioFocusRequest? = null

    /** 기도 낭송 중 250ms마다 재생 위치를 갱신해 화면(AlarmActivity)이 현재 구절을 따라가게 한다. */
    private val progressTicker = object : Runnable {
        override fun run() {
            val mp = prayerPlayer
            if (mp == null || state != State.PRAYING) return
            try {
                prayerPositionMs = mp.currentPosition.toLong().coerceAtLeast(0L)
                val d = mp.duration
                if (d > 0) prayerDurationMs = d.toLong()
            } catch (_: Exception) {
            }
            progressHandler.postDelayed(this, PRAYER_PROGRESS_INTERVAL_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        when (action) {
            ACTION_RING -> {
                val slot = intent.getIntExtra(EXTRA_SLOT, 0)
                val label = intent.getStringExtra(EXTRA_LABEL) ?: Prefs.slotLabel(slot)
                handleRing(slot, label)
            }
            ACTION_START_PRAYER -> handleStartPrayer()
            ACTION_BELL_OFF, ACTION_STOP_ALL -> finishAll()
            else -> {
                if (state == State.IDLE) stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    // ---- 종소리 -------------------------------------------------------------
    private fun handleRing(slot: Int, label: String) {
        cancelLaunchRetry()
        releasePlayers()
        currentSlot = slot
        currentText = label

        publish(State.RINGING, label)

        // CPU를 깨워 두고(PARTIAL), 꺼진 액정 자체도 강제로 켠다(SCREEN_BRIGHT + ACQUIRE_CAUSES_WAKEUP).
        acquireWakeLock(WAKE_TIMEOUT_MS)
        acquireScreenWakeLock()
        requestAlarmAudioFocus()

        ensureChannel()
        goForeground(buildNotification(State.RINGING))
        // Android 10+에서는 알림의 Full-Screen Intent가 자동 실행되지 않는 경우가 많아
        // 서비스에서 직접 알람 화면을 띄워 본다. (v1.8.0: 4중 강화 — 아래 launchAlarmActivity 참고)
        launchAlarmActivity()
        // v1.8.0 4단계: 400ms 뒤에도 종소리 중이고 화면이 아직 안 보이면 한 번 더 시도한다.
        scheduleLaunchRetry()

        bellPlayer = playRaw(
            resId = R.raw.bell_loop,
            looping = true,
            onDone = null
        )
    }

    // ---- 알람 화면 바로 띄우기 (v1.8.0 4중 강화) -------------------------------
    private fun alarmActivityIntent(): Intent =
        Intent(this, AlarmActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_NO_USER_ACTION
            )
            putExtra(EXTRA_LABEL, currentText)
        }

    /**
     * 알람 화면을 띄우기 위해 쓸 수 있는 경로를 차례로 모두 시도한다. (v1.8.0)
     *  1단계: 직접 startActivity() — 앱이 앞에 있거나 SYSTEM_ALERT_WINDOW가 허용돼 있으면 바로 열린다.
     *         v1.8.0부터는 canDrawOverlays()가 false여도 포기하지 않고 시도한다.
     *         AlarmManager.setAlarmClock() 브로드캐스트 직후에는 백그라운드 Activity 시작(BAL) 허용 창이
     *         열려 있어 이 직접 호출이 통할 수 있다.
     *  2단계: 전체 화면 알림 PendingIntent.send() — Android 14(API 34)+에서는
     *         MODE_BACKGROUND_ACTIVITY_START_ALLOWED 옵션을 붙여 백그라운드 시작 허용을 명시한다.
     *         (API < 34는 기본 send()만 시도.)
     *  두 경로 모두 막혀도 예외를 삼키고, 알림의 setFullScreenIntent(full, true)가 마지막으로 담당한다.
     *  AlarmActivity는 singleTop + REORDER_TO_FRONT라 연달아 호출돼도 한 인스턴스로 깜박임 없이 유지된다.
     */
    private fun launchAlarmActivity() {
        try {
            startActivity(alarmActivityIntent())
        } catch (_: Exception) {
        }
        try {
            val full = fullScreenIntent()
            if (Build.VERSION.SDK_INT >= 34) {
                val opts = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                    .toBundle()
                full.send(this, 0, null, null, null, null, opts)
            } else {
                full.send()
            }
        } catch (_: Exception) {
        }
    }

    /**
     * v1.8.0 4단계: handleRing() 후 400ms가 지났는데도 아직 종소리 중이고
     * AlarmActivity가 앞에 보이지 않으면(=isVisible == false) launchAlarmActivity()를 한 번 더 시도한다.
     * 기도 시작(PRAYING)·전체 정지(STOP)·서비스 종료 시 cancelLaunchRetry()로 취소된다.
     */
    private fun scheduleLaunchRetry() {
        cancelLaunchRetry()
        val runnable = Runnable {
            launchRetryRunnable = null
            if (state == State.RINGING && !AlarmActivity.isVisible) {
                launchAlarmActivity()
            }
        }
        launchRetryRunnable = runnable
        launchHandler.postDelayed(runnable, LAUNCH_RETRY_DELAY_MS)
    }

    private fun cancelLaunchRetry() {
        launchRetryRunnable?.let { launchHandler.removeCallbacks(it) }
        launchRetryRunnable = null
    }

    // ---- 종소리 끄기 · 기도 시작 ---------------------------------------------
    private fun handleStartPrayer() {
        cancelLaunchRetry()
        val bgm = Prefs.bgm(this)
        // 부활 시기(주님 부활 대축일 ~ 성령 강림 대축일)에는 부활 삼종기도 음성을 자동 선택
        val easter = LiturgicalSeason.isEasterSeason()
        val resId = Prefs.prayerRawRes(bgm, easter)

        // 새 낭송 시작 — 재생 위치를 0으로 초기화한다.
        releasePrayerPlayer()
        stopProgressTicker()
        prayerPositionMs = 0L
        prayerDurationMs = 0L
        prayerEaster = easter

        if (state == State.IDLE) {
            currentText = "삼종기도"
            publish(State.PRAYING, currentText)
            ensureChannel()
            goForeground(buildNotification(State.PRAYING))
        } else {
            publish(State.PRAYING, currentText)
            notifyState(buildNotification(State.PRAYING))
        }

        acquireWakeLock(WAKE_TIMEOUT_MS)
        requestAlarmAudioFocus()

        // v1.7.0 — 끊김 없는(Zero-Gap) 동일 경로 핸드오프.
        // 종소리를 먼저 끊지 않는다! 기도 낭송을 같은 AudioAttributes(USAGE_ALARM + CONTENT_TYPE_MUSIC)로
        // 바로 prepare() + start() 해 출력 스트림·스피커 앰프 상태를 그대로 이어 가고, 종소리는 그 위에서
        // 1.0 → 0.0으로 부드럽게 페이드아웃한 뒤 정지/해제한다. (무음 공백 0ms, 400ms 숨고르기 제거.)
        // 종소리와 같은 알람 볼륨(USAGE_ALARM)으로 재생 — 폰이 진동·무음 모드이거나
        // 미디어 볼륨이 0이어도 기도 낭송이 알람 볼륨으로 들린다.
        val mp = prepareRaw(
            resId = resId,
            looping = false,
            onDone = { finishAll() }
        )
        if (mp == null) {
            if (state != State.IDLE) finishAll()
            return
        }
        prayerPlayer = mp
        try {
            mp.setVolume(1f, 1f)
            mp.start()
            val d = mp.duration
            if (d > 0) prayerDurationMs = d.toLong()
        } catch (_: Exception) {
            finishAll()
            return
        }
        prayerPositionMs = 0L
        progressHandler.removeCallbacks(progressTicker)
        progressHandler.post(progressTicker)

        if (bellPlayer != null) {
            crossfadeBellOut(bellFadeDurationMs(bgm, easter))
        } else {
            stopBellOnly()
        }
    }

    /**
     * 기도 트랙 파일 앞쪽의 무음 길이에 맞춘 종소리 페이드아웃 시간(ms).
     *  - prayer_organ / prayer_gregorian(v1.7.0): 0.000초부터 배경음악이 흘러나오므로 짧게 200ms.
     *  - prayer_voice: 0.805초 앞 무음 동안 종소리 여운이 자연스럽게 이어지도록 800ms.
     *  - 부활 시기(regina_*) 트랙은 아직 앞쪽 무음(약 0.8초)이 남아 있어 모두 800ms로 덮는다.
     */
    private fun bellFadeDurationMs(bgm: String, easter: Boolean): Long =
        if (!easter && bgm != Prefs.BGM_VOICE) BELL_FADE_BGM_MS else BELL_FADE_VOICE_MS

    /** 종소리를 durationMs 동안 1.0 → 0.0(등출력 cos 곡선)으로 줄인 뒤 정지/해제한다. 진행 중 STOP이 오면 즉시 취소된다. */
    private fun crossfadeBellOut(durationMs: Long) {
        cancelBellFade()
        val mp = bellPlayer ?: return
        if (durationMs <= 0L) {
            stopBellOnly()
            return
        }
        val startedAt = SystemClock.uptimeMillis()
        val runnable = object : Runnable {
            override fun run() {
                if (bellPlayer !== mp || state != State.PRAYING) {
                    bellFadeRunnable = null
                    return
                }
                val p = ((SystemClock.uptimeMillis() - startedAt).toFloat() / durationMs.toFloat())
                    .coerceIn(0f, 1f)
                val vol = cos(p * (Math.PI / 2.0)).toFloat().coerceIn(0f, 1f)
                try {
                    mp.setVolume(vol, vol)
                } catch (_: Exception) {
                }
                if (p >= 1f) {
                    bellFadeRunnable = null
                    stopBellOnly()
                } else {
                    bellFadeHandler.postDelayed(this, BELL_FADE_STEP_MS)
                }
            }
        }
        bellFadeRunnable = runnable
        bellFadeHandler.postDelayed(runnable, BELL_FADE_STEP_MS)
    }

    private fun cancelBellFade() {
        bellFadeRunnable?.let { bellFadeHandler.removeCallbacks(it) }
        bellFadeRunnable = null
    }

    private fun stopProgressTicker() {
        progressHandler.removeCallbacks(progressTicker)
    }

    // ---- 전체 정지 -----------------------------------------------------------
    private fun finishAll() {
        cancelLaunchRetry()
        stopProgressTicker()
        releasePlayers()
        prayerPositionMs = 0L
        prayerDurationMs = 0L
        abandonAlarmAudioFocus()
        releaseWakeLock()
        releaseScreenWakeLock()
        val label = currentText
        publish(State.IDLE, label)
        stopForegroundCompat()
        stopSelf()
    }

    override fun onDestroy() {
        cancelLaunchRetry()
        stopProgressTicker()
        releasePlayers()
        prayerPositionMs = 0L
        prayerDurationMs = 0L
        abandonAlarmAudioFocus()
        releaseWakeLock()
        releaseScreenWakeLock()
        if (state != State.IDLE) publish(State.IDLE, currentText)
        super.onDestroy()
    }

    // ---- MediaPlayer --------------------------------------------------------
    private fun playRaw(
        resId: Int,
        looping: Boolean,
        onDone: (() -> Unit)?
    ): MediaPlayer? {
        val mp = prepareRaw(resId, looping, onDone) ?: return null
        return try {
            mp.start()
            mp
        } catch (e: Exception) {
            try {
                mp.release()
            } catch (_: Exception) {
            }
            onDone?.invoke()
            null
        }
    }

    /** MediaPlayer를 prepare() 상태로만 만들어 돌려준다(아직 start()하지 않음).
     *  종소리·기도 모두 alarmAudioAttributes()(USAGE_ALARM + CONTENT_TYPE_MUSIC)를 쓴다. */
    private fun prepareRaw(
        resId: Int,
        looping: Boolean,
        onDone: (() -> Unit)?
    ): MediaPlayer? {
        return try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(alarmAudioAttributes())
            resources.openRawResourceFd(resId).use { afd ->
                mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            }
            mp.isLooping = looping
            mp.setVolume(1f, 1f)
            mp.setOnCompletionListener { onDone?.invoke() }
            mp.setOnErrorListener { _, _, _ ->
                onDone?.invoke()
                true
            }
            mp.prepare()
            mp
        } catch (e: Exception) {
            onDone?.invoke()
            null
        }
    }

    private fun stopBellOnly() {
        cancelBellFade()
        try {
            bellPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            bellPlayer?.release()
        } catch (_: Exception) {
        }
        bellPlayer = null
    }

    private fun releasePrayerPlayer() {
        val mp = prayerPlayer
        prayerPlayer = null
        try {
            mp?.stop()
        } catch (_: Exception) {
        }
        try {
            mp?.release()
        } catch (_: Exception) {
        }
    }

    private fun releasePlayers() {
        stopProgressTicker()
        stopBellOnly()
        releasePrayerPlayer()
    }

    // ---- AudioFocus ---------------------------------------------------------
    /** 알람 오디오 포커스(USAGE_ALARM)를 요청해 다른 앱 소리·덕킹 간섭을 막는다. */
    private fun requestAlarmAudioFocus() {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(alarmAudioAttributes())
                .setAcceptsDelayedFocusGain(false)
                .setWillPauseWhenDucked(false)
                .setOnAudioFocusChangeListener(audioFocusListener)
                .build()
            audioFocusRequest = req
            am.requestAudioFocus(req)
        } catch (_: Exception) {
        }
    }

    private fun abandonAlarmAudioFocus() {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
        } catch (_: Exception) {
        }
        audioFocusRequest = null
    }

    // ---- WakeLock -----------------------------------------------------------
    @Suppress("WakelockTimeout")
    private fun acquireWakeLock(timeoutMs: Long) {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val wl = wakeLock ?: pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "angelus:alarm").also {
            it.setReferenceCounted(false)
            wakeLock = it
        }
        wl.acquire(timeoutMs)
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {
        }
    }

    /**
     * 꺼져 있는 액정을 강제로 켜는 짧은 Screen WakeLock.
     * ACQUIRE_CAUSES_WAKEUP 없이 SCREEN_BRIGHT만 잡으면 화면이 켜지지 않으므로 반드시 함께 사용한다.
     * 타임아웃(15초) 뒤에는 AlarmActivity의 FLAG_KEEP_SCREEN_ON이 화면을 유지한다.
     */
    @Suppress("WakelockTimeout", "DEPRECATION")
    private fun acquireScreenWakeLock() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            val wl = screenWakeLock ?: pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
                "angelus:screen"
            ).also {
                it.setReferenceCounted(false)
                screenWakeLock = it
            }
            if (wl.isHeld) wl.release()
            wl.acquire(SCREEN_WAKE_TIMEOUT_MS)
        } catch (_: Exception) {
        }
    }

    private fun releaseScreenWakeLock() {
        try {
            if (screenWakeLock?.isHeld == true) screenWakeLock?.release()
        } catch (_: Exception) {
        }
    }

    // ---- 알림 ---------------------------------------------------------------
    // 채널은 v1.0.0부터 계속 IMPORTANCE_HIGH(angelus_alarm_channel)로 만들어 왔으므로 ID를 유지한다.
    // (채널 ID를 바꾸면 기존 사용자의 알림 설정이 새 채널에 이어지지 않는다.)
    private fun ensureChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "삼종기도 알람",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "삼종기도 종소리와 기도 낭송 알림"
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }
    }

    private fun fullScreenIntent(): PendingIntent {
        val i = alarmActivityIntent()
        return PendingIntent.getActivity(
            this,
            21,
            i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun actionIntent(action: String): PendingIntent =
        PendingIntent.getService(
            this,
            action.hashCode(),
            Intent(this, AlarmService::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun action(title: String, action: String): Notification.Action =
        Notification.Action.Builder(
            Icon.createWithResource(this, R.drawable.ic_stat_bell),
            title,
            actionIntent(action)
        ).build()

    @Suppress("DEPRECATION")
    private fun buildNotification(st: State): Notification {
        val full = fullScreenIntent()
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_bell)
            .setContentTitle(if (st == State.RINGING) "삼종기도 — 종소리" else "${LiturgicalSeason.prayerTitle()} — 기도 낭송")
            .setContentText(
                if (st == State.RINGING) {
                    "$currentText · 종소리가 울리고 있습니다"
                } else {
                    "$currentText · ${LiturgicalSeason.prayerTitle()} · ${Prefs.bgmLabel(Prefs.bgm(this))} 배경음악으로 낭송 중"
                }
            )
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            // API 26+에서는 채널 importance(IMPORTANCE_HIGH)가 우선이고, 이 값은 보조 설정이다.
            .setPriority(Notification.PRIORITY_MAX)
            .setContentIntent(full)

        if (Build.VERSION.SDK_INT >= 31) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }

        if (st == State.RINGING) {
            // Android 14+: '전체 화면 알림 허용'이 켜져 있을 때만 잠금화면 위로 이 화면이 바로 뜬다.
            // (꺼져 있으면 헤드업 알림만 표시된다. MainActivity의 권한 카드에서 1탭으로 켤 수 있다.)
            builder.setFullScreenIntent(full, true)
            builder.addAction(action("종소리 끄기 · 기도 시작", ACTION_START_PRAYER))
            builder.addAction(action("종소리만 끄기", ACTION_BELL_OFF))
            builder.addAction(action("실행 멈추기", ACTION_STOP_ALL))
        } else {
            builder.addAction(action("실행 멈추기", ACTION_STOP_ALL))
        }
        return builder.build()
    }

    private fun goForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun notifyState(notification: Notification) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, notification)
    }

    private fun stopForegroundCompat() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NOTIF_ID)
    }
}
