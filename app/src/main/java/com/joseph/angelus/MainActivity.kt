package com.joseph.angelus

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** 메인 화면: 종 울려보기(미리 듣기), 배경음악 선택, 3개 슬롯 시각 조정, 예약 중단/다시 켜기, 권한 안내, 기도문. */
class MainActivity : Activity() {

    companion object {
        private const val REQ_NOTIFICATION = 101
    }

    private lateinit var clockText: TextView
    private lateinit var statusBadge: TextView
    private lateinit var seasonBadge: TextView
    private lateinit var bgmLabel: TextView
    private lateinit var masterButton: TextView
    private lateinit var nextText: TextView
    private lateinit var btnNotif: TextView
    private lateinit var btnExact: TextView
    private lateinit var btnBattery: TextView
    private lateinit var btnFullScreen: TextView
    private lateinit var btnOverlay: TextView

    private val bgmButtons = LinkedHashMap<String, LinearLayout>()
    private val bgmChecks = LinkedHashMap<String, TextView>()
    private val slotCards = arrayOfNulls<LinearLayout>(3)
    private val slotTimeViews = arrayOfNulls<TextView>(3)
    private val slotToggleViews = arrayOfNulls<TextView>(3)

    private val handler = Handler(Looper.getMainLooper())
    private val clockFormat = SimpleDateFormat("HH:mm:ss", Locale.KOREA)

    /** 알람 화면(AlarmActivity)을 이미 띄웠는지 — 같은 알람에 두 번 띄우지 않는다. */
    private var alarmScreenShown = false

    /**
     * 앱이 화면에 떠 있는 동안(설정 화면을 보고 있을 때) 정시 알람이 울리면
     * 곧바로 종소리 화면(AlarmActivity)으로 넘어가도록 서비스 상태를 지켜본다.
     * (Android 10+에서는 앱이 앞에 떠 있으면 Full-Screen Intent만으로는 화면이 넘어가지 않는다.)
     */
    private val alarmStateListener: (AlarmService.State, String) -> Unit = { st, label ->
        runOnUiThread { onAlarmServiceState(st, label) }
    }

    private val ticker = object : Runnable {
        override fun run() {
            clockText.text = clockFormat.format(Date())
            refreshNextText()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        ensureNotificationPermission()
    }

    override fun onStart() {
        super.onStart()
        // 화면이 보일 때마다 등록한다. addListener는 현재 상태를 즉시 한 번 알려 주므로,
        // 앱을 열었을 때 이미 종이 울리는 중이거나 기도 중이면 바로 알람 화면으로 넘어간다.
        alarmScreenShown = false
        AlarmService.addListener(alarmStateListener)
    }

    override fun onStop() {
        super.onStop()
        AlarmService.removeListener(alarmStateListener)
        alarmScreenShown = false
    }

    override fun onResume() {
        super.onResume()
        AlarmScheduler.scheduleAll(this)
        refreshAll()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(ticker)
    }

    private fun onAlarmServiceState(st: AlarmService.State, label: String) {
        if (st == AlarmService.State.RINGING || st == AlarmService.State.PRAYING) {
            if (isFinishing || isDestroyed) return
            if (!alarmScreenShown) {
                alarmScreenShown = true
                openAlarmScreen(label)
            }
        } else {
            alarmScreenShown = false
        }
    }

    /** 종소리·기도 화면(AlarmActivity)을 앞으로 바로 띄운다. */
    private fun openAlarmScreen(label: String) {
        try {
            startActivity(
                Intent(this, AlarmActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                    .putExtra(AlarmService.EXTRA_LABEL, label)
            )
        } catch (_: Exception) {
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshPermissionUi()
    }

    // ---- 화면 구성 -----------------------------------------------------------
    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundResource(R.drawable.bg_card)
        setPadding(dp(16), dp(16), dp(16), dp(16))
    }

    private fun buildUi() {
        val easter = LiturgicalSeason.isEasterSeason()

        // 배경화면(bg_prayer) + 가독성용 스크림 위에 내용을 올린다.
        val frame = FrameLayout(this)
        setContentView(frame)

        val bg = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageResource(R.drawable.bg_prayer)
        }
        frame.addView(
            bg,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        val scrim = View(this).apply { setBackgroundResource(R.drawable.scrim_prayer) }
        frame.addView(
            scrim,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(20), dp(44))
        }
        scroll.addView(root)
        frame.addView(
            scroll,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        // ---- 헤더 ----
        clockText = tv("--:--:--", 26f, R.color.gold, true, Gravity.CENTER)
        root.addView(clockText, root.paramsMatch())

        val title = tv(LiturgicalSeason.prayerTitle(), 38f, R.color.cream, true, Gravity.CENTER)
        root.addView(title, root.paramsMatch(topDp = 6))

        val sub = tv(
            if (easter) {
                "부활 시기입니다 · 정해진 시간에 종이 계속 울리고,\n종소리를 끄면 바로 부활 삼종기도가 시작됩니다"
            } else {
                "정해진 시간에 종이 계속 울리고,\n종소리를 끄면 바로 기도가 시작됩니다"
            },
            15f,
            R.color.cream_muted,
            false,
            Gravity.CENTER
        ).apply { setLineSpacing(0f, 1.3f) }
        root.addView(sub, root.paramsMatch(topDp = 8))

        statusBadge = tv("예약 실행 켜짐", 13f, R.color.gold, true, Gravity.CENTER).apply {
            setBackgroundResource(R.drawable.bg_pill)
            setPadding(dp(16), dp(6), dp(16), dp(6))
        }
        root.addView(statusBadge, root.paramsWrap(topDp = 12, gravity = Gravity.CENTER_HORIZONTAL))

        seasonBadge = tv(LiturgicalSeason.seasonBadgeText(), 13f, R.color.gold, true, Gravity.CENTER).apply {
            setBackgroundResource(R.drawable.bg_pill_off)
            setPadding(dp(16), dp(6), dp(16), dp(6))
        }
        root.addView(seasonBadge, root.paramsWrap(topDp = 8, gravity = Gravity.CENTER_HORIZONTAL))

        val previewButton = btn("지금 바로 종 울려보기", 20f, R.drawable.bg_button_primary, R.color.gold_ink, 64)
        previewButton.setOnClickListener { startPreviewRing() }
        // 고정 높이 대신 WRAP_CONTENT + minHeight(64dp) — 큰 글씨 설정에서도 글자가 잘리지 않는다.
        root.addView(previewButton, root.paramsMatch(topDp = 22))

        // ---- 배경음악 선택 ----
        val bgmCard = card()
        root.addView(bgmCard, root.paramsMatch(topDp = 18))

        val bgmHead = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        bgmHead.addView(
            tv("배경음악 선택", 18f, R.color.cream, true),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        bgmLabel = tv("성당 오르간", 14f, R.color.gold, true, Gravity.END)
        bgmHead.addView(bgmLabel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        bgmCard.addView(bgmHead)

        // 배경음악 선택 버튼 3개 — 가로 3등분 대신 세로 1줄 전체 너비 버튼 3개로 배치한다.
        // 큰 글씨 설정(130%~200%)에서도 글자가 줄바꿈·잘림 없이 한 줄로 보이고 누르기도 쉽다.
        val bgmList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val options = listOf(
            Prefs.BGM_ORGAN to "성당 오르간",
            Prefs.BGM_GREGORIAN to "그레고리오 성가",
            Prefs.BGM_VOICE to "목소리만"
        )
        for ((i, option) in options.withIndex()) {
            // 버튼 하나 = 전체 너비 행. 왼쪽에 이름, 선택되면 오른쪽에 ✓ 표시.
            val rowButton = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.bg_bgm_selector)
                isClickable = true
                isFocusable = true
                // 고정 높이 대신 minHeight + WRAP_CONTENT + 위아래 12dp 여백 → 큰 글씨에서도 잘리지 않는다.
                minimumHeight = dp(52)
                setPadding(dp(16), dp(12), dp(16), dp(12))
                setOnClickListener {
                    Prefs.setBgm(this@MainActivity, option.first)
                    refreshBgmUi()
                }
            }
            val label = TextView(this).apply {
                text = option.second
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                setTextColor(getColorStateList(R.color.bgm_text))
                setTypeface(Typeface.DEFAULT_BOLD)
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                maxLines = 2
                includeFontPadding = true
                // 부모 행의 selected 상태를 그대로 물려받아 선택 시 어두운 글씨로 바뀐다.
                isDuplicateParentStateEnabled = true
            }
            rowButton.addView(
                label,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            val check = TextView(this).apply {
                text = "✓"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                setTextColor(getColorStateList(R.color.bgm_text))
                setTypeface(Typeface.DEFAULT_BOLD)
                gravity = Gravity.CENTER
                includeFontPadding = true
                isDuplicateParentStateEnabled = true
            }
            rowButton.addView(
                check,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { leftMargin = dp(10) }
            )
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            if (i > 0) lp.topMargin = dp(8)
            bgmList.addView(rowButton, lp)
            bgmButtons[option.first] = rowButton
            bgmChecks[option.first] = check
        }
        bgmCard.addView(bgmList, root.paramsMatch(topDp = 10))

        val bgmHint = tv(
            "부활 시기(주님 부활 대축일 ~ 성령 강림 대축일)에는 부활 삼종기도 음성과 기도문이 자동으로 선택됩니다.",
            12f,
            R.color.cream_muted
        ).apply { setLineSpacing(0f, 1.3f) }
        bgmCard.addView(bgmHint, root.paramsMatch(topDp = 10))

        // ---- 매일 예약 실행 · 시간 조정 ----
        val schedCard = card()
        root.addView(schedCard, root.paramsMatch(topDp = 14))

        val schedHead = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        schedHead.addView(
            tv("매일 예약 실행 · 시간 조정", 18f, R.color.cream, true),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        masterButton = btn("예약 실행 중단", 14f, R.drawable.bg_button_ghost, R.color.cream, 48)
        masterButton.setOnClickListener {
            Prefs.setScheduleEnabled(this, !Prefs.isScheduleEnabled(this))
            AlarmScheduler.scheduleAll(this)
            refreshAll()
            Toast.makeText(
                this,
                if (Prefs.isScheduleEnabled(this)) "예약 실행을 다시 켰습니다." else "예약 실행을 중단했습니다.",
                Toast.LENGTH_SHORT
            ).show()
        }
        val masterLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        masterLp.leftMargin = dp(6)
        schedHead.addView(masterButton, masterLp)
        schedCard.addView(schedHead)

        for (i in 0 until 3) {
            val slot = i + 1
            val slotCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_slot)
                setPadding(dp(14), dp(8), dp(14), dp(8))
            }
            schedCard.addView(slotCard, root.paramsMatch(topDp = 10))

            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val name = tv(Prefs.slotLabel(slot), 16f, R.color.cream_muted, true)
            topRow.addView(name, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            val toggle = TextView(this).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTypeface(Typeface.DEFAULT_BOLD)
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                minWidth = dp(78)
                minimumHeight = dp(48)
                setPadding(dp(12), dp(8), dp(12), dp(8))
                setOnClickListener {
                    Prefs.setSlotEnabled(this@MainActivity, slot, !Prefs.isSlotEnabled(this@MainActivity, slot))
                    AlarmScheduler.scheduleAll(this@MainActivity)
                    refreshAll()
                }
            }
            topRow.addView(toggle, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            slotCard.addView(topRow)

            val timeView = tv("06:00", 34f, R.color.gold, true).apply {
                isClickable = true
                isFocusable = true
                setPadding(0, dp(2), 0, 0)
                setOnClickListener { openTimePicker(slot) }
            }
            slotCard.addView(timeView, root.paramsMatch())

            val hint = tv("눌러서 시각 변경", 12f, R.color.cream_muted)
            slotCard.addView(hint, root.paramsMatch(bottomDp = 4))

            slotCards[i] = slotCard
            slotTimeViews[i] = timeView
            slotToggleViews[i] = toggle
        }

        nextText = tv("다음 예약: 계산 중…", 15f, R.color.gold, true, Gravity.CENTER)
        schedCard.addView(nextText, root.paramsMatch(topDp = 12))

        val note = tv(
            "정해진 시각이 되면 종소리가 계속 반복해서 울립니다.\n" +
                "‘종소리 끄기 · 기도 시작’을 누르면 종소리가 바로 멈추고 선택한 배경음악으로 삼종기도가 낭송됩니다.\n" +
                "‘종소리만 끄기’는 종만 멈추고, ‘실행 멈추기’는 모든 소리와 실행을 멈춥니다.",
            13f,
            R.color.cream_muted
        ).apply {
            setLineSpacing(0f, 1.35f)
            setBackgroundResource(R.drawable.bg_button_ghost)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        schedCard.addView(note, root.paramsMatch(topDp = 12))

        // ---- 권한 · 백그라운드 설정 ----
        val permCard = card()
        root.addView(permCard, root.paramsMatch(topDp = 14))
        permCard.addView(tv("권한 · 백그라운드 설정", 18f, R.color.cream, true))

        // Android 14+ / 삼성 필수: 잠금화면이 꺼져 있어도 종소리 화면을 바로 띄우려면 '전체 화면 알림' 허용이 필요하다.
        btnFullScreen = btn("전체 화면 알림 · ! 설정 필요", 15f, R.drawable.bg_button_secondary, R.color.gold, 52)
        btnFullScreen.setOnClickListener { openFullScreenIntentSettings() }
        permCard.addView(btnFullScreen, root.paramsMatch(topDp = 10))

        btnOverlay = btn("다른 앱 위에 표시 · ! 설정 필요", 15f, R.drawable.bg_button_secondary, R.color.gold, 52)
        btnOverlay.setOnClickListener { openOverlaySettings() }
        permCard.addView(btnOverlay, root.paramsMatch(topDp = 8))

        btnNotif = btn("알림 허용 · ! 설정 필요", 15f, R.drawable.bg_button_secondary, R.color.gold, 52)
        btnNotif.setOnClickListener { requestNotificationPermission() }
        permCard.addView(btnNotif, root.paramsMatch(topDp = 8))

        btnExact = btn("정확한 알람 · ! 설정 필요", 15f, R.drawable.bg_button_secondary, R.color.gold, 52)
        btnExact.setOnClickListener { openExactAlarmSettings() }
        permCard.addView(btnExact, root.paramsMatch(topDp = 8))

        btnBattery = btn("배터리 최적화 제외('제한 없음') · ! 설정 필요", 15f, R.drawable.bg_button_secondary, R.color.gold, 52)
        btnBattery.setOnClickListener { openBatterySettings() }
        permCard.addView(btnBattery, root.paramsMatch(topDp = 8))

        val permHint = tv(
            "기기가 잠겨 있거나 화면이 꺼져 있어도 정확한 시각에 종이 울리고\n" +
                "잠금화면에 바로 종소리 화면이 뜨도록, 위 다섯 가지를 모두 ✓ 허용됨으로 만들어 주세요.\n" +
                "버튼을 누르면 해당 설정 화면으로 바로 이동합니다. (특히 전체 화면 알림 · 다른 앱 위에 표시가 잠금화면 표시의 핵심입니다.)",
            12f,
            R.color.cream_muted
        ).apply { setLineSpacing(0f, 1.3f) }
        permCard.addView(permHint, root.paramsMatch(topDp = 10))

        // ---- 삼종기도 / 부활 삼종기도 기도문 (전례 시기 자동) ----
        val prayerCard = card()
        root.addView(prayerCard, root.paramsMatch(topDp = 14))
        prayerCard.addView(tv(if (easter) "부활 삼종기도 기도문" else "삼종기도 기도문", 18f, R.color.cream, true))
        val pNote = tv(
            if (easter) {
                "지금은 부활 시기입니다 — 별도로 선택하지 않아도 부활 삼종기도 기도문과 음성이 자동으로 바뀝니다. (성령 강림 대축일까지)"
            } else {
                "부활 시기(주님 부활 대축일 ~ 성령 강림 대축일)에는 자동으로 부활 삼종기도로 바뀝니다."
            },
            12f,
            if (easter) R.color.gold else R.color.cream_muted
        ).apply { setLineSpacing(0f, 1.3f) }
        prayerCard.addView(pNote, root.paramsMatch(topDp = 4, bottomDp = 12))

        val prayerContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        prayerCard.addView(prayerContainer)
        renderPrayer(this, prayerContainer, 16f, easter)

        val src = tv(Prayer.SOURCE, 11f, R.color.cream_muted, false, Gravity.CENTER)
        prayerCard.addView(src, root.paramsMatch(topDp = 4))

        // ---- 함께 기도하기 ----
        val shareCard = card()
        root.addView(shareCard, root.paramsMatch(topDp = 14))
        shareCard.addView(tv("함께 기도하기", 18f, R.color.cream, true))
        val shareText = tv(
            "가족·교우분께 이 앱(APK 파일)을 전달하면 누구나 같은 앱을 설치해 함께 기도할 수 있어요.\n" +
                "계정이나 개인정보 없이 오프라인에서도 그대로 동작합니다.",
            14f,
            R.color.cream_muted
        ).apply { setLineSpacing(0f, 1.35f) }
        shareCard.addView(shareText, root.paramsMatch(topDp = 8))
    }

    // ---- 동작 ---------------------------------------------------------------
    private fun startPreviewRing() {
        // 아래에서 AlarmActivity를 직접 띄우므로 리스너의 중복 실행은 막는다.
        alarmScreenShown = true
        AlarmService.startRing(this, 0, AlarmService.PREVIEW_LABEL)
        startActivity(
            Intent(this, AlarmActivity::class.java)
                .putExtra(AlarmService.EXTRA_LABEL, AlarmService.PREVIEW_LABEL)
        )
    }

    private fun openTimePicker(slot: Int) {
        TimePickerDialog(
            this,
            { _, hour, minute ->
                Prefs.setSlotTime(this, slot, hour, minute)
                AlarmScheduler.scheduleAll(this)
                refreshAll()
            },
            Prefs.hour(this, slot),
            Prefs.minute(this, slot),
            true
        ).show()
    }

    private fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIFICATION)
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIFICATION)
        } else {
            Toast.makeText(this, "알림이 이미 허용되어 있습니다.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openExactAlarmSettings() {
        val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
            Toast.makeText(this, "정확한 알람이 이미 허용되어 있습니다.", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            startActivity(
                Intent(
                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:$packageName")
                )
            )
        } catch (e: Exception) {
            openAppDetailsSettings()
        }
    }

    /** 전체 화면 알림 허용(Android 14+): 잠금화면이 꺼진 상태에서도 종소리 화면을 바로 띄우게 해 준다. */
    private fun openFullScreenIntentSettings() {
        if (isFullScreenIntentAllowed()) {
            Toast.makeText(this, "전체 화면 알림이 이미 허용되어 있습니다.", Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                        Uri.parse("package:$packageName")
                    )
                )
                return
            } catch (_: Exception) {
            }
        }
        // 설정 화면이 없는 기기에서는 알림 설정 → 앱 정보 순으로 물러난다.
        try {
            startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            )
        } catch (e: Exception) {
            openAppDetailsSettings()
        }
    }

    /** 다른 앱 위에 표시(SYSTEM_ALERT_WINDOW): 잠금화면 상태에서도 종소리 화면을 직접 띄울 수 있게 해 준다. */
    private fun openOverlaySettings() {
        if (Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "다른 앱 위에 표시가 이미 허용되어 있습니다.", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        } catch (e: Exception) {
            openAppDetailsSettings()
        }
    }

    private fun openAppDetailsSettings() {
        try {
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName")
                )
            )
        } catch (_: Exception) {
        }
    }

    /** Android 14 미만은 전체 화면 알림이 자동 허용되므로 항상 true로 본다. */
    private fun isFullScreenIntentAllowed(): Boolean {
        if (Build.VERSION.SDK_INT < 34) return true
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        return nm.canUseFullScreenIntent()
    }

    private fun openBatterySettings() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (pm.isIgnoringBatteryOptimizations(packageName)) {
            Toast.makeText(this, "이미 배터리 최적화에서 제외되어 있습니다.", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            startActivity(
                Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:$packageName")
                )
            )
        } catch (e: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (_: Exception) {
            }
        }
    }

    // ---- 화면 갱신 -----------------------------------------------------------
    private fun refreshAll() {
        clockText.text = clockFormat.format(Date())
        seasonBadge.text = LiturgicalSeason.seasonBadgeText()
        refreshBgmUi()
        refreshScheduleUi()
        refreshPermissionUi()
        refreshNextText()
    }

    private fun refreshBgmUi() {
        val current = Prefs.bgm(this)
        for ((key, b) in bgmButtons) b.isSelected = key == current
        for ((key, check) in bgmChecks) {
            check.visibility = if (key == current) View.VISIBLE else View.INVISIBLE
        }
        bgmLabel.text = Prefs.bgmLabel(current)
    }

    private fun refreshScheduleUi() {
        val master = Prefs.isScheduleEnabled(this)
        if (master) {
            statusBadge.text = "예약 실행 켜짐"
            statusBadge.setBackgroundResource(R.drawable.bg_pill)
            statusBadge.setTextColor(getColor(R.color.gold))
            masterButton.text = "예약 실행 중단"
            masterButton.setBackgroundResource(R.drawable.bg_button_ghost)
            masterButton.setTextColor(getColor(R.color.cream))
        } else {
            statusBadge.text = "예약 실행 중단됨"
            statusBadge.setBackgroundResource(R.drawable.bg_pill_off)
            statusBadge.setTextColor(getColor(R.color.cream_muted))
            masterButton.text = "다시 켜기"
            masterButton.setBackgroundResource(R.drawable.bg_button_primary)
            masterButton.setTextColor(getColor(R.color.gold_ink))
        }

        for (i in 0 until 3) {
            val slot = i + 1
            val enabled = Prefs.isSlotEnabled(this, slot)
            val active = enabled && master

            slotTimeViews[i]?.text = Prefs.formatTime(Prefs.hour(this, slot), Prefs.minute(this, slot))
            slotTimeViews[i]?.setTextColor(getColor(if (active) R.color.gold else R.color.cream_muted))

            val toggle = slotToggleViews[i]
            toggle?.text = if (enabled) "켜짐" else "꺼짐"
            toggle?.setBackgroundResource(if (enabled) R.drawable.bg_toggle_on else R.drawable.bg_toggle_off)
            toggle?.setTextColor(getColor(if (enabled) R.color.gold else R.color.cream_muted))

            slotCards[i]?.alpha = if (active) 1f else 0.55f
        }
    }

    private fun refreshNextText() {
        val next = AlarmScheduler.nextAlarm(this)
        if (next == null) {
            nextText.text = "다음 예약: 없음"
            return
        }
        val cal = Calendar.getInstance().apply { timeInMillis = next.first }
        val now = Calendar.getInstance()
        val dayLabel = when {
            cal.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
                cal.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR) -> "오늘"
            cal.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
                cal.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR) + 1 -> "내일"
            else -> "${cal.get(Calendar.MONTH) + 1}월 ${cal.get(Calendar.DAY_OF_MONTH)}일"
        }
        nextText.text = "다음 예약: $dayLabel ${Prefs.slotShortLabel(next.second)} " +
            Prefs.formatTime(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
    }

    private fun refreshPermissionUi() {
        val notifGranted = Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        stylePerm(
            btnNotif,
            "알림 허용 · ${if (notifGranted) "✓ 허용됨" else "! 설정 필요"}",
            notifGranted
        )

        val fullScreenGranted = isFullScreenIntentAllowed()
        stylePerm(
            btnFullScreen,
            "전체 화면 알림 · ${if (fullScreenGranted) "✓ 허용됨" else "! 설정 필요"}",
            fullScreenGranted
        )

        val overlayGranted = Settings.canDrawOverlays(this)
        stylePerm(
            btnOverlay,
            "다른 앱 위에 표시 · ${if (overlayGranted) "✓ 허용됨" else "! 설정 필요"}",
            overlayGranted
        )

        val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val exactGranted = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        stylePerm(
            btnExact,
            "정확한 알람 · ${if (exactGranted) "✓ 허용됨" else "! 설정 필요"}",
            exactGranted
        )

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val batteryIgnored = pm.isIgnoringBatteryOptimizations(packageName)
        stylePerm(
            btnBattery,
            "배터리 최적화 제외('제한 없음') · ${if (batteryIgnored) "✓ 허용됨" else "! 설정 필요"}",
            batteryIgnored
        )
    }

    private fun stylePerm(b: TextView, text: String, ok: Boolean) {
        b.text = text
        if (ok) {
            b.setBackgroundResource(R.drawable.bg_toggle_on)
            b.setTextColor(getColor(R.color.ok_text))
        } else {
            b.setBackgroundResource(R.drawable.bg_button_secondary)
            b.setTextColor(getColor(R.color.gold))
        }
    }
}
