package com.joseph.angelus

import java.time.LocalDate

/**
 * 전례 시기 자동 판정 — 부활 시기(주님 부활 대축일 ~ 성령 강림 대축일, 양 끝 포함).
 * 주님 부활 대축일은 Meeus/Jones/Butcher 그레고리력 부활절 계산법(Computus)으로 매년 계산한다.
 * 성령 강림 대축일(Pentecost)은 부활 대축일 + 49일.
 */
object LiturgicalSeason {

    /** 주님 부활 대축일 (Gregorian Easter Sunday). */
    fun easterSunday(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = ((h + l - 7 * m + 114) % 31) + 1
        return LocalDate.of(year, month, day)
    }

    /** 성령 강림 대축일 (Pentecost). */
    fun pentecost(year: Int): LocalDate = easterSunday(year).plusDays(49)

    /** 오늘이 부활 시기인지 (부활 대축일 ~ 성령 강림 대축일, 양 끝 포함). */
    fun isEasterSeason(date: LocalDate = LocalDate.now()): Boolean {
        val easter = easterSunday(date.year)
        val pentecost = easter.plusDays(49)
        return !date.isBefore(easter) && !date.isAfter(pentecost)
    }

    /** 계절 표시용 이름: "부활 삼종기도" / "삼종기도". */
    fun prayerTitle(date: LocalDate = LocalDate.now()): String =
        if (isEasterSeason(date)) "부활 삼종기도" else "삼종기도"

    /** 안내 배지 문구. */
    fun seasonBadgeText(date: LocalDate = LocalDate.now()): String =
        if (isEasterSeason(date)) {
            "부활 시기 · 부활 삼종기도 자동 적용"
        } else {
            "연중·기타 시기 · 삼종기도 자동 적용"
        }
}
