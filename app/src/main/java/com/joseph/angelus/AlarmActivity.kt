package com.joseph.angelus

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * 잠금화면 위에 바로 뜨는 알람 화면.
 * - 종이 울리는 중: bg_bell 배경화면 + 큰 버튼 3개(종소리 끄기 · 기도 시작 / 종소리만 끄기 / 실행 멈추기)
 * - 기도 재생 중: bg_prayer 배경화면 + 삼종기도(부활 시기에는 부활 삼종기도) 기도문.
 *   낭송 위치에 맞춰 현재 구절을 황금빛으로 강조하고, 구절이 바뀔 때마다 자동으로 그 구절의
 *   첫 줄이 화면 맨 위에 딱 붙도록 부드럽게 스크롤한다. 이때 기도문 영역을 넓게 쓰기 위해
 *   ‘기도 낭송 중’·‘종소리만 끄기’ 버튼은 숨기고 슬림한 ‘실행 멈추기’ 버튼만 남긴다.
 */
class AlarmActivity : Activity() {

    companion object {
        /** 현재 구절을 화면 맨 위에서 살짝 띄우는 여백 (카드 테두리가 잘리지 않을 정도). */
        private const val SCROLL_TOP_GAP_DP = 4

        /**
         * 알람 화면이 지금 사용자 앞에 떠 있는지. (v1.8.0)
         * AlarmService가 handleRing() 400ms 뒤 자동 실행을 한 번 더 시도할지 판단할 때 읽는다.
         * onResume()에서 true, onPause()·onDestroy()에서 false로 갱신된다.
         */
        @Volatile
        var isVisible: Boolean = false
            private set
    }

    private lateinit var bgImage: ImageView
    private lateinit var scrim: View
    private lateinit var slotPill: TextView
    private lateinit var titleText: TextView
    private lateinit var stateText: TextView
    private lateinit var hintText: TextView
    private lateinit var bellSpacer: View
    private lateinit var prayerScroll: ScrollView
    private lateinit var prayerButton: TextView
    private lateinit var bellOffButton: TextView
    private lateinit var stopButton: TextView

    private val prayerBlocks = ArrayList<PrayerBlockUi>()
    private var currentBlockIndex = -1

    private val progressHandler = Handler(Looper.getMainLooper())

    /** 기도 낭송 중 250ms마다 서비스의 재생 위치를 읽어 현재 구절을 강조·자동 스크롤한다. */
    private val progressPoller = object : Runnable {
        override fun run() {
            if (AlarmService.state != AlarmService.State.PRAYING) return
            updatePrayerProgress(forceScroll = false)
            progressHandler.postDelayed(this, AlarmService.PRAYER_PROGRESS_INTERVAL_MS)
        }
    }

    private var sawActive = false
    private var currentBgBell: Boolean? = null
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
        // super.onCreate() 전에 창 플래그부터 잡아 화면이 꺼진 잠금화면에서도 즉시 켜지도록 한다.
        applyWakeFlags()
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        buildUi()
        updateLabel(intent?.getStringExtra(AlarmService.EXTRA_LABEL))
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        // 같은 알람이 다시 들어올 때도 화면 켜기·잠금화면 표시를 다시 보장한다.
        showOverLockScreen()
        updateLabel(intent?.getStringExtra(AlarmService.EXTRA_LABEL))
    }

    override fun onResume() {
        super.onResume()
        isVisible = true
        showOverLockScreen()
        AlarmService.addListener(stateListener)
    }

    override fun onPause() {
        super.onPause()
        isVisible = false
        AlarmService.removeListener(stateListener)
        progressHandler.removeCallbacks(progressPoller)
    }

    override fun onDestroy() {
        isVisible = false
        stopPulse()
        progressHandler.removeCallbacks(progressPoller)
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
        }
        applyWakeFlags()
    }

    /** 잠금화면 위 표시 + 화면 켜기 + 화면 유지 플래그를 한 번에 건다. */
    @Suppress("DEPRECATION")
    private fun applyWakeFlags() {
        try {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        } catch (_: Exception) {
        }
    }

    private fun updateLabel(label: String?, st: AlarmService.State = AlarmService.state) {
        if (!label.isNullOrBlank()) {
            slotPill.text = label
        }
        // 상단 배지(pill)는 정시 알람의 종소리 중에만 보여 준다.
        // 미리 듣기이거나 기도 낭송 중에는 숨겨 기도문 공간을 더 확보한다.
        val pillText = slotPill.text?.toString().orEmpty()
        val showPill = st == AlarmService.State.RINGING && pillText != AlarmService.PREVIEW_LABEL
        slotPill.visibility = if (showPill) View.VISIBLE else View.GONE
    }

    private fun buildUi() {
        val easter = LiturgicalSeason.isEasterSeason()

        val root = FrameLayout(this)
        setContentView(root)

        // 배경화면 (전체화면) + 가독성용 어두운 그라데이션 스크림
        bgImage = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageResource(R.drawable.bg_prayer)
        }
        root.addView(
            bgImage,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        scrim = View(this).apply { setBackgroundResource(R.drawable.scrim_prayer) }
        root.addView(
            scrim,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            setPadding(dp(22), dp(14), dp(22), dp(12))
        }
        root.addView(
            content,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        slotPill = tv("삼종기도", 15f, R.color.gold, true, Gravity.CENTER).apply {
            setBackgroundResource(R.drawable.bg_pill)
            setPadding(dp(16), dp(4), dp(16), dp(4))
        }
        content.addView(slotPill, content.paramsWrap(gravity = Gravity.CENTER_HORIZONTAL))

        titleText = tv(LiturgicalSeason.prayerTitle(), 31f, R.color.cream, true, Gravity.CENTER)
        content.addView(titleText, content.paramsMatch(topDp = 4))

        stateText = tv("종소리가 울리고 있습니다", 21f, R.color.gold, true, Gravity.CENTER)
        content.addView(stateText, content.paramsMatch(topDp = 4))

        hintText = tv("", 14f, R.color.cream_muted, false, Gravity.CENTER).apply {
            setLineSpacing(0f, 1.25f)
        }
        content.addView(hintText, content.paramsMatch(topDp = 4))

        // 가운데 영역: 종소리 중엔 배경화면의 종을 보여 주고, 기도 중엔 기도문을 보여 준다.
        val middleArea = FrameLayout(this)
        val middleLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        middleLp.topMargin = dp(4)
        middleLp.bottomMargin = dp(4)

        bellSpacer = View(this)
        middleArea.addView(
            bellSpacer,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        prayerScroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setBackgroundResource(R.drawable.bg_verse)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        val prayerContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        prayerScroll.addView(
            prayerContainer,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        renderPrayer(this, prayerContainer, 15f, easter, highlightable = true).also { blocks ->
            prayerBlocks.clear()
            prayerBlocks.addAll(blocks)
        }
        middleArea.addView(
            prayerScroll,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        prayerScroll.visibility = View.GONE

        content.addView(middleArea, middleLp)

        prayerButton = btn(
            "종소리 끄기 · 기도 시작",
            22f,
            R.drawable.bg_button_primary,
            R.color.gold_ink,
            72
        )
        prayerButton.setOnClickListener {
            AlarmService.send(this, AlarmService.ACTION_START_PRAYER)
        }
        // 고정 높이 대신 WRAP_CONTENT + minHeight(72dp)라 큰 글씨 설정에서도 글자가 잘리지 않는다.
        content.addView(prayerButton, content.paramsMatch(topDp = 6))

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        bellOffButton = btn(
            "종소리만 끄기",
            16f,
            R.drawable.bg_button_secondary,
            R.color.cream,
            56
        )
        bellOffButton.setOnClickListener {
            AlarmService.send(this, AlarmService.ACTION_BELL_OFF)
            finish()
        }
        stopButton = btn(
            "실행 멈추기",
            16f,
            R.drawable.bg_button_danger,
            R.color.danger_text,
            56
        )
        stopButton.setOnClickListener {
            AlarmService.send(this, AlarmService.ACTION_STOP_ALL)
            finish()
        }
        row.addView(bellOffButton, row.paramsWeight(1f, rightDp = 5))
        row.addView(stopButton, row.paramsWeight(1f, leftDp = 5))
        content.addView(row, content.paramsMatch(topDp = 8))

        val source = tv(Prayer.SOURCE, 11f, R.color.cream_muted, false, Gravity.CENTER)
        content.addView(source, content.paramsMatch(topDp = 8))
    }

    private fun applyState(st: AlarmService.State, label: String) {
        updateLabel(label, st)
        val easter = LiturgicalSeason.isEasterSeason()
        val title = LiturgicalSeason.prayerTitle()

        when (st) {
            AlarmService.State.RINGING -> {
                stopPrayerTracking()
                switchBackground(true)
                titleText.text = title
                stateText.text = "종소리가 울리고 있습니다"
                hintText.text = "‘종소리 끄기 · 기도 시작’을 누르면 종소리가 바로 멈추고\n" +
                    "선택한 배경음악으로 ${if (easter) "부활 삼종기도" else "삼종기도"}가 시작됩니다."
                bellSpacer.visibility = View.VISIBLE
                prayerScroll.visibility = View.GONE
                setPrayingControls(false)
                prayerButton.alpha = 1f
                prayerButton.isClickable = true
                prayerButton.text = "종소리 끄기 · 기도 시작"
                startPulse()
            }
            AlarmService.State.PRAYING -> {
                switchBackground(false)
                titleText.text = title
                stateText.text = if (easter) "부활 삼종기도를 바치고 있습니다" else "삼종기도를 바치고 있습니다"
                hintText.text = "기도 낭송이 끝나면 저절로 멈춥니다."
                bellSpacer.visibility = View.GONE
                prayerScroll.visibility = View.VISIBLE
                // 기도문이 최대한 넓게 보이도록 ‘기도 낭송 중’·‘종소리만 끄기’ 버튼은 숨기고
                // 슬림한 ‘실행 멈추기’ 버튼 하나만 하단에 남긴다.
                setPrayingControls(true)
                prayerButton.alpha = 0.45f
                prayerButton.isClickable = false
                prayerButton.text = "기도 낭송 중"
                stopPulse()
                startPrayerTracking()
            }
            AlarmService.State.IDLE -> {
                stopPrayerTracking()
                switchBackground(false)
                titleText.text = title
                stateText.text = "대기 중"
                hintText.text = ""
                stopPulse()
            }
        }
    }

    /** 기도 낭송 중에는 하단에 ‘실행 멈추기’ 버튼 하나만 슬림하게 남긴다. */
    private fun setPrayingControls(praying: Boolean) {
        prayerButton.visibility = if (praying) View.GONE else View.VISIBLE
        bellOffButton.visibility = if (praying) View.GONE else View.VISIBLE
        val lp = stopButton.layoutParams as LinearLayout.LayoutParams
        val margin = dp(if (praying) 0 else 5)
        if (lp.leftMargin != margin) {
            lp.leftMargin = margin
            stopButton.layoutParams = lp
        }
        stopButton.minimumHeight = dp(if (praying) 52 else 56)
    }

    // ---- 기도문 자동 스크롤 · 현재 구절 강조 ---------------------------------
    private fun startPrayerTracking() {
        progressHandler.removeCallbacks(progressPoller)
        // 화면에 막 들어왔을 때(또는 중간에 다시 켜졌을 때) 현재 재생 위치의 구절로 바로 맞춘다.
        updatePrayerProgress(forceScroll = true)
        progressHandler.postDelayed(progressPoller, AlarmService.PRAYER_PROGRESS_INTERVAL_MS)
    }

    private fun stopPrayerTracking() {
        progressHandler.removeCallbacks(progressPoller)
    }

    private fun updatePrayerProgress(forceScroll: Boolean) {
        if (prayerBlocks.isEmpty()) return
        val easter = AlarmService.prayerEaster
        val idx = Prayer.blockIndexAt(AlarmService.prayerPositionMs, easter)
            .coerceIn(0, prayerBlocks.size - 1)
        if (idx == currentBlockIndex && !forceScroll) return
        val changed = idx != currentBlockIndex
        currentBlockIndex = idx

        for (i in prayerBlocks.indices) {
            val block = prayerBlocks[i].root
            val active = i == idx
            // 현재 구절은 밝게 + 황금빛 테두리, 지나간 구절은 차분하게, 아직 읽지 않은 구절은 중간 톤.
            block.alpha = when {
                active -> 1f
                i < idx -> 0.5f
                else -> 0.7f
            }
            block.setBackgroundResource(
                if (active) R.drawable.bg_verse_block_active else R.drawable.bg_verse_block
            )
        }

        if (changed || forceScroll) scrollBlockIntoView(idx, smooth = !forceScroll)
    }

    /**
     * 현재 구절의 첫 줄이 화면 맨 위에 딱 붙도록 자동 스크롤한다.
     * (구절을 바꿀 때는 부드럽게, 화면에 막 들어왔을 때는 바로 그 위치로 이동)
     */
    private fun scrollBlockIntoView(index: Int, smooth: Boolean = true, attempt: Int = 0) {
        val block = prayerBlocks.getOrNull(index)?.root ?: return
        prayerScroll.post {
            val viewport = prayerScroll.height
            val content = prayerScroll.getChildAt(0)?.height ?: 0
            if (viewport <= 0 || content <= 0) {
                // 아직 화면 배치가 끝나지 않았으면 잠시 뒤 다시 시도한다.
                if (attempt < 8) {
                    prayerScroll.postDelayed({ scrollBlockIntoView(index, smooth, attempt + 1) }, 80)
                }
                return@post
            }
            val maxScroll = (prayerScroll.paddingTop + content + prayerScroll.paddingBottom - viewport)
                .coerceAtLeast(0)
            val target = (prayerScroll.paddingTop + block.top - dp(SCROLL_TOP_GAP_DP))
                .coerceIn(0, maxScroll)
            if (smooth) {
                prayerScroll.smoothScrollTo(0, target)
            } else {
                prayerScroll.scrollTo(0, target)
            }
        }
    }

    private fun switchBackground(bell: Boolean) {
        if (currentBgBell == bell) return
        currentBgBell = bell
        bgImage.setImageResource(if (bell) R.drawable.bg_bell else R.drawable.bg_prayer)
        scrim.setBackgroundResource(if (bell) R.drawable.scrim_bell else R.drawable.scrim_prayer)
    }

    private fun startPulse() {
        if (pulse != null) return
        val anim = ObjectAnimator.ofFloat(stateText, View.ALPHA, 1f, 0.55f).apply {
            duration = 700
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
        }
        anim.start()
        pulse = anim
    }

    private fun stopPulse() {
        pulse?.cancel()
        pulse = null
        stateText.alpha = 1f
    }
}
