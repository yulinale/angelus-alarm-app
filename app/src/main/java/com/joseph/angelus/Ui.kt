package com.joseph.angelus

import android.content.Context
import android.graphics.Typeface
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

/** 화면 공용 UI 도우미 (어르신도 보기 편한 큰 글씨·큰 버튼). */
fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

fun Context.tv(
    text: String,
    sizeSp: Float,
    colorRes: Int,
    bold: Boolean = false,
    gravity: Int = Gravity.START
): TextView =
    TextView(this).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(getColor(colorRes))
        if (bold) setTypeface(Typeface.DEFAULT_BOLD)
        this.gravity = gravity
        includeFontPadding = false
    }

fun Context.btn(
    text: String,
    sizeSp: Float,
    bgRes: Int,
    textColorRes: Int,
    heightDp: Int,
    bold: Boolean = true
): TextView =
    TextView(this).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(getColor(textColorRes))
        if (bold) setTypeface(Typeface.DEFAULT_BOLD)
        gravity = Gravity.CENTER
        setBackgroundResource(bgRes)
        isClickable = true
        isFocusable = true
        minimumHeight = dp(heightDp)
        // 위아래 여백을 넉넉히 두고 WRAP_CONTENT로 배치해 큰 글씨 설정에서도 글자가 잘리지 않는다.
        setPadding(dp(12), dp(10), dp(12), dp(10))
    }

fun LinearLayout.paramsMatch(
    topDp: Int = 0,
    bottomDp: Int = 0,
    heightPx: Int = ViewGroup.LayoutParams.WRAP_CONTENT,
    gravity: Int = Gravity.NO_GRAVITY
): LinearLayout.LayoutParams {
    val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, heightPx)
    lp.setMargins(0, context.dp(topDp), 0, context.dp(bottomDp))
    lp.gravity = gravity
    return lp
}

fun LinearLayout.paramsWrap(
    topDp: Int = 0,
    bottomDp: Int = 0,
    gravity: Int = Gravity.NO_GRAVITY
): LinearLayout.LayoutParams {
    val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    lp.setMargins(0, context.dp(topDp), 0, context.dp(bottomDp))
    lp.gravity = gravity
    return lp
}

fun LinearLayout.paramsWeight(
    weight: Float,
    leftDp: Int = 0,
    rightDp: Int = 0,
    heightPx: Int = ViewGroup.LayoutParams.WRAP_CONTENT
): LinearLayout.LayoutParams {
    val lp = LinearLayout.LayoutParams(0, heightPx, weight)
    lp.setMargins(context.dp(leftDp), 0, context.dp(rightDp), 0)
    return lp
}

private fun Context.verseView(
    symbol: String,
    text: String,
    textColorRes: Int,
    sizeSp: Float,
    bold: Boolean,
    lineSpacing: Float = 1.22f
): TextView {
    val ssb = SpannableStringBuilder()
    ssb.append(symbol).append("  ").append(text)
    val sp = SpannableString(ssb)
    sp.setSpan(ForegroundColorSpan(getColor(R.color.gold)), 0, symbol.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    return TextView(this).apply {
        this.text = sp
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(getColor(textColorRes))
        if (bold) setTypeface(Typeface.DEFAULT_BOLD)
        includeFontPadding = false
        setLineSpacing(0f, lineSpacing)
    }
}

/** 기도문 블록(view) 하나 — 현재 구절 강조·자동 스크롤을 위해 루트 뷰를 보관한다. */
class PrayerBlockUi(val root: LinearLayout, val textViews: List<TextView>)

/**
 * 삼종기도(또는 부활 삼종기도) 기도문을 컨테이너에 그립니다.
 * highlightable = true이면 각 블록을 테두리 카드 모양으로 그려 AlarmActivity에서 현재 구절을 강조할 수 있습니다.
 */
fun renderPrayer(
    ctx: Context,
    container: LinearLayout,
    sizeSp: Float = 16f,
    easterSeason: Boolean = LiturgicalSeason.isEasterSeason(),
    highlightable: Boolean = false
): List<PrayerBlockUi> {
    val blocks = ArrayList<PrayerBlockUi>()
    for (block in Prayer.blocksFor(easterSeason)) {
        val blockView = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            if (highlightable) {
                // 알람 화면(스크롤 영역)에서는 한 블록이 한눈에 들어오도록 여백을 살짝 줄인다.
                setPadding(ctx.dp(10), ctx.dp(6), ctx.dp(10), ctx.dp(6))
                setBackgroundResource(R.drawable.bg_verse_block)
            }
        }
        val textViews = ArrayList<TextView>()

        for (verse in block.verses) {
            val v = ctx.verseView(
                symbol = verse.symbol,
                text = verse.text,
                textColorRes = R.color.cream,
                sizeSp = sizeSp + 1f,
                bold = !verse.isResponse,
                lineSpacing = if (highlightable) 1.18f else 1.22f
            )
            textViews.add(v)
            blockView.addView(
                v,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = ctx.dp(if (highlightable) 3 else 4) }
            )
        }

        if (block.body != null) {
            val body = TextView(ctx).apply {
                text = block.body
                setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
                setTextColor(ctx.getColor(R.color.hail_text))
                setLineSpacing(0f, if (highlightable) 1.28f else 1.35f)
                includeFontPadding = false
                setBackgroundResource(R.drawable.bg_verse)
                if (highlightable) {
                    setPadding(ctx.dp(10), ctx.dp(8), ctx.dp(10), ctx.dp(8))
                } else {
                    setPadding(ctx.dp(12), ctx.dp(10), ctx.dp(12), ctx.dp(10))
                }
            }
            textViews.add(body)
            blockView.addView(
                body,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = ctx.dp(if (highlightable) 3 else 4)
                    bottomMargin = ctx.dp(if (highlightable) 3 else 4)
                }
            )
        }

        container.addView(
            blockView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = ctx.dp(if (highlightable) 10 else 14) }
        )
        blocks.add(PrayerBlockUi(blockView, textViews))
    }
    return blocks
}
