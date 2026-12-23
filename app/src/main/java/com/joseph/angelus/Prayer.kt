package com.joseph.angelus

/** 삼종기도 기도문 — 한국천주교주교회의 『가톨릭 기도서』(개정판). */
data class Verse(val symbol: String, val text: String, val isResponse: Boolean)

data class PrayerBlock(val verses: List<Verse>, val body: String? = null)

object Prayer {
    const val HAIL_MARY =
        "은총이 가득하신 마리아님, 기뻐하소서! 주님께서 함께 계시니 여인 중에 복되시며 " +
            "태중의 아들 예수님 또한 복되시나이다. 천주의 성모 마리아님, 이제와 저희 죽을 때에 " +
            "저희 죄인을 위하여 빌어 주소서. 아멘."

    val ANGELUS: List<PrayerBlock> = listOf(
        PrayerBlock(
            listOf(
                Verse("○", "주님의 천사가 마리아께 아뢰니", false),
                Verse("●", "성령으로 잉태하셨나이다.", true)
            ),
            HAIL_MARY
        ),
        PrayerBlock(
            listOf(
                Verse("○", "\u201C주님의 종이오니", false),
                Verse("●", "그대로 제게 이루어지소서!\u201D", true)
            ),
            HAIL_MARY
        ),
        PrayerBlock(
            listOf(
                Verse("○", "이에 말씀이 사람이 되시어", false),
                Verse("●", "저희 가운데 계시나이다.", true)
            ),
            HAIL_MARY
        ),
        PrayerBlock(
            listOf(
                Verse("○", "천주의 성모님, 저희를 위하여 빌어 주시어", false),
                Verse("●", "그리스도께서 약속하신 영원한 생명을 얻게 하소서.", true)
            )
        ),
        PrayerBlock(
            listOf(Verse("┼", "기도합시다.", false)),
            "하느님, 천사의 아룀으로 성자께서 사람이 되심을 알았으니, 성자의 수난과 십자가로 " +
                "부활의 영광에 이르는 은총을 저희에게 내려 주소서. 우리 주 그리스도를 통하여 비나이다."
        ),
        PrayerBlock(
            listOf(
                Verse("◎", "아멘.", true)
            )
        )
    )

    const val SOURCE = "기도문 출처: 한국천주교주교회의 『가톨릭 기도서』(개정판)"
}
