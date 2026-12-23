package com.joseph.angelus

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * 잠금화면 위에 바로 뜨는 알람 화면.
 * 큰 버튼 3개(종소리 끄기 · 기도 시작 / 종소리만 끄기 / 실행 멈추기)와 삼종기도 기도문 표시.
 */
class AlarmActivity : Activity() {

    private lateinit var slotPill: TextView
    private lateinit var stateText: TextView
    private lateinit var hintText: TextView
    private lateinit var bellImage: ImageView

    private var sawActive = false
    private var pulse: ObjectAnimator? = null

    private val stateListener: (AlarmService.State, String) -> Unit = { st, label ->
        runOnUiThread {
            if (st != AlarmService.State.IDLE) sawActive = true
            if (st == AlarmService.State.IDLE && sawActive) {
                finish()
            } else {
                applyState(st, label)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        buildUi()
        updateLabel(intent?.getStringExtra(AlarmService.EXTRA_LABEL))
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        updateLabel(intent?.getStringExtra(AlarmService.EXTRA_LABEL))
    }

    override fun onResume() {
        super.onResume()
        AlarmService.addListener(stateListener)
    }

    override fun onPause() {
        super.onPause()
        AlarmService.removeListener(stateListener)
    }

    override fun onDestroy() {
        stopPulse()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // 실수로 뒤로 가서 알람 화면이 닫히지 않도록 막는다. (종료는 '실행 멈추기')
    }

    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun updateLabel(label: String?) {
        if (!label.isNullOrBlank()) {
            slotPill.text = label
        }
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_alarm)
            fitsSystemWindows = true
            setPadding(dp(22), dp(18), dp(22), dp(18))
        }
        setContentView(root)

        slotPill = tv("삼종기도", 15f, R.color.gold, true, Gravity.CENTER).apply {
            setBackgroundResource(R.drawable.bg_pill)
            setPadding(dp(16), dp(6), dp(16), dp(6))
        }
        root.addView(slotPill, root.paramsWrap(gravity = Gravity.CENTER_HORIZONTAL))

        val title = tv("삼종기도", 31f, R.color.cream, true, Gravity.CENTER)
        root.addView(title, root.paramsMatch(topDp = 8))

        bellImage = ImageView(this).apply {
            setImageResource(R.drawable.ic_bell_large)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        root.addView(bellImage, root.paramsMatch(topDp = 6, heightPx = dp(88)))

        stateText = tv("종소리가 울리고 있습니다", 21f, R.color.gold, true, Gravity.CENTER)
        root.addView(stateText, root.paramsMatch(topDp = 8))

        hintText = tv("", 14f, R.color.cream_muted, false, Gravity.CENTER).apply {
            setLineSpacing(0f, 1.3f)
        }
        root.addView(hintText, root.paramsMatch(topDp = 6))

        val prayerButton = btn(
            "종소리 끄기 · 기도 시작",
            22f,
            R.drawable.bg_button_primary,
            R.color.gold_ink,
            72
        )
        prayerButton.setOnClickListener {
            AlarmService.send(this, AlarmService.ACTION_START_PRAYER)
        }
        root.addView(prayerButton, root.paramsMatch(topDp = 16, heightPx = dp(72)))

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val bellOffButton = btn(
            "종소리만 끄기",
            16f,
            R.drawable.bg_button_secondary,
            R.color.cream,
            60
        )
        bellOffButton.setOnClickListener {
            AlarmService.send(this, AlarmService.ACTION_BELL_OFF)
            finish()
        }
        val stopButton = btn(
            "실행 멈추기",
            16f,
            R.drawable.bg_button_danger,
            R.color.danger_text,
            60
        )
        stopButton.setOnClickListener {
            AlarmService.send(this, AlarmService.ACTION_STOP_ALL)
            finish()
        }
        row.addView(bellOffButton, row.paramsWeight(1f, rightDp = 5, heightPx = dp(60)))
        row.addView(stopButton, row.paramsWeight(1f, leftDp = 5, heightPx = dp(60)))
        root.addView(row, root.paramsMatch(topDp = 10, heightPx = dp(60)))

        val divider = View(this).apply { setBackgroundColor(getColor(R.color.border)) }
        root.addView(divider, root.paramsMatch(topDp = 16, heightPx = dp(1)))

        val prayerTitle = tv("삼종기도 기도문", 14f, R.color.gold, true, Gravity.CENTER)
        root.addView(prayerTitle, root.paramsMatch(topDp = 12))

        val scroll = ScrollView(this).apply { isFillViewport = true }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(8))
        }
        scroll.addView(
            container,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        renderPrayer(this, container, 16f)

        val scrollLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            0,
            1f
        )
        scrollLp.topMargin = dp(6)
        root.addView(scroll, scrollLp)

        val source = tv(Prayer.SOURCE, 11f, R.color.cream_muted, false, Gravity.CENTER)
        root.addView(source, root.paramsMatch(topDp = 4))
    }

    private fun applyState(st: AlarmService.State, label: String) {
        updateLabel(label)
        when (st) {
            AlarmService.State.RINGING -> {
                stateText.text = "종소리가 울리고 있습니다"
                hintText.text = "‘종소리 끄기 · 기도 시작’을 누르면 종소리가 바로 멈추고\n선택한 배경음악으로 삼종기도가 시작됩니다."
                startPulse()
            }
            AlarmService.State.PRAYING -> {
                stateText.text = "삼종기도를 바치고 있습니다"
                hintText.text = "기도 낭송이 끝나면 저절로 멈춥니다.\n‘실행 멈추기’를 누르면 바로 멈춥니다."
                stopPulse()
            }
            AlarmService.State.IDLE -> {
                stateText.text = "대기 중"
                hintText.text = ""
                stopPulse()
            }
        }
    }

    private fun startPulse() {
        if (pulse != null) return
        val anim = ObjectAnimator.ofPropertyValuesHolder(
            bellImage,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.10f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.10f)
        ).apply {
            duration = 650
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
        }
        anim.start()
        pulse = anim
    }

    private fun stopPulse() {
        pulse?.cancel()
        pulse = null
        bellImage.scaleX = 1f
        bellImage.scaleY = 1f
    }
}
