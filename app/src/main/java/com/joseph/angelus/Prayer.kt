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

    /** 부활 삼종기도 (Regina Caeli) — 부활 시기용. */
    val REGINA_CAELI: List<PrayerBlock> = listOf(
        PrayerBlock(
            listOf(
                Verse("○", "하늘의 모후님, 기뻐하소서. 알렐루야.", false),
                Verse("●", "태중에 모시던 아드님께서, 알렐루야.", true)
            )
        ),
        PrayerBlock(
            listOf(
                Verse("○", "말씀하신 대로 부활하셨나이다. 알렐루야.", false),
                Verse("●", "저희를 위하여 하느님께 빌어 주소서. 알렐루야.", true)
            )
        ),
        PrayerBlock(
            listOf(
                Verse("○", "동정 마리아님, 기뻐하시며 즐거워하소서. 알렐루야.", false),
                Verse("●", "주님께서 참으로 부활하셨나이다. 알렐루야.", true)
            )
        ),
        PrayerBlock(
            listOf(Verse("┼", "기도합시다.", false)),
            "하느님, 성자 우리 주 예수 그리스도의 부활로 온 세상을 기쁘게 하셨으니, " +
                "성자의 어머니 동정 마리아의 도움으로 영생의 즐거움을 얻게 하소서. " +
                "우리 주 그리스도를 통하여 비나이다."
        ),
        PrayerBlock(
            listOf(
                Verse("◎", "아멘.", true)
            )
        )
    )

    /**
     * 기도 낭송 타임라인 — 각 블록이 시작되는 시각(ms)과, 배열의 마지막 값(낭송이 끝나는 시각).
     *
     * res/raw의 낭송 파일 6종(prayer_organ/gregorian/voice, regina_organ/gregorian/voice)은
     * 목소리가 시작되는 시점과 문장별 속도가 모두 같도록 믹싱되어 있다(voice 트랙과 각 반주 트랙의
     * 소리 크기 곡선을 대조해 지연 0ms 확인). 그래서 파일 종류와 관계없이 같은 시각을 쓴다.
     * 시각은 voice 트랙(prayer_voice.mp3 104.25초, regina_voice.mp3 44.05초)의 문장 사이
     * 조용한 구간을 측정해 정했다(organ/gregorian 트랙은 같은 낭송 뒤에 반주만 약 4초 더 이어진다).
     * 배열 길이 = 블록 수 + 1.
     */
    val ANGELUS_TIMELINE_MS: LongArray = longArrayOf(
        0L,        // 1. 주님의 천사가 마리아께 아뢰니 … (성령으로 잉태하셨나이다 + 성모송)
        27_050L,   // 2. “주님의 종이오니 … (그대로 제게 이루어지소서 + 성모송)
        52_400L,   // 3. 이에 말씀이 사람이 되시어 … (저희 가운데 계시나이다 + 성모송)
        77_900L,   // 4. 천주의 성모님, 저희를 위하여 빌어 주시어 …
        86_900L,   // 5. 기도합시다. (기도 본문)
        103_550L,  // 6. 아멘.
        104_250L   // 낭송 끝
    )

    val REGINA_TIMELINE_MS: LongArray = longArrayOf(
        0L,        // 1. 하늘의 모후님, 기뻐하소서 … (태중에 모시던 아드님께서)
        7_850L,    // 2. 말씀하신 대로 부활하셨나이다 … (저희를 위하여 하느님께 빌어 주소서)
        16_600L,   // 3. 동정 마리아님, 기뻐하시며 즐거워하소서 … (주님께서 참으로 부활하셨나이다)
        26_700L,   // 4. 기도합시다. (기도 본문)
        43_200L,   // 5. 아멘.
        44_050L    // 낭송 끝
    )

    /** 낭송 시각(ms)에 해당하는 현재 블록 번호(0부터). 낭송이 끝난 뒤에는 마지막 블록(아멘)을 유지한다. */
    fun blockIndexAt(positionMs: Long, easterSeason: Boolean): Int {
        val timeline = if (easterSeason) REGINA_TIMELINE_MS else ANGELUS_TIMELINE_MS
        val blockCount = timeline.size - 1
        var idx = 0
        for (i in 0 until blockCount) {
            if (positionMs >= timeline[i]) idx = i
        }
        return idx
    }

    /** 전례 시기에 맞는 기도문 블록. */
    fun blocksFor(easterSeason: Boolean): List<PrayerBlock> =
        if (easterSeason) REGINA_CAELI else ANGELUS
}
