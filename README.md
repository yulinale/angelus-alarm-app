# 삼종기도 (angelus-alarm-app)

조요셉님을 위한 안드로이드 삼종기도 알람 앱입니다. 패키지명 `com.joseph.angelus`, `minSdk 26`, `targetSdk 34`, Kotlin.

## 기능

- **정확한 백그라운드 알람**: `AlarmManager.setAlarmClock()` 사용. 화면이 꺼져 있거나 앱이 종료되어 있어도 정확한 시각에 울리며, `RECEIVE_BOOT_COMPLETED` 리시버로 재부팅 후에도 자동 재등록합니다.
- **알람 시각 직접 조정**: 기본 아침 `06:00` · 낮 `12:00` · 저녁 `18:00`. 각 슬롯의 시각을 눌러 `TimePickerDialog`로 자유롭게 변경, 슬롯별 켜짐/꺼짐, 전체 **예약 실행 중단 / 다시 켜기** 버튼 제공.
- **종소리 → 기도 자동 전환**:
  - 정해진 시각(또는 `지금 바로 종 울려보기` 버튼)이 되면 종소리(`bell_loop.mp3`)가 **무한 반복**으로 울립니다.
  - **종소리 끄기 · 기도 시작**: 종소리가 끊기지 않고 기도 낭송이 먼저 시작된 뒤 종소리가 부드럽게 페이드아웃하며 기도(선택한 배경음악의 삼종기도 음성)로 넘어갑니다(v1.7.0).
  - **기도문 자동 스크롤 · 현재 구절 강조**: 기도 낭송이 진행되면 `AlarmService`가 250ms마다 재생 위치를 알려 주고, `AlarmActivity`가 낭송 시각에 맞는 구절을 은은한 황금빛 테두리로 강조하며 그 구절의 첫 줄이 화면 맨 위에 딱 붙도록 부드럽게 자동 스크롤합니다. 기도 낭송 중에는 기도문 영역을 최대한 넓게 쓰기 위해 `기도 낭송 중`·`종소리만 끄기` 버튼은 숨기고 슬림한 `실행 멈추기` 버튼 하나만 남깁니다. 낭송 시각은 voice 트랙 문장 사이의 조용한 구간을 측정해 정한 타임라인(`Prayer.ANGELUS_TIMELINE_MS` 104.25초 구간, `Prayer.REGINA_TIMELINE_MS` 44.05초 구간)을 쓰며, organ/gregorian/voice 세 트랙이 같은 시점에 같은 문장을 읽도록 믹싱되어 있어 파일 종류와 관계없이 같습니다.
  - **알람 볼륨 재생**: 종소리와 기도 낭송 모두 `AudioAttributes.USAGE_ALARM`으로 재생합니다. 폰이 진동·무음 모드이거나 미디어 볼륨이 0이어도 알람 볼륨으로 들립니다.
  - **종소리만 끄기**: 기도를 시작하지 않고 종소리만 멈춥니다.
  - **실행 멈추기**: 종소리·기도 음성·서비스 전체를 즉시 멈추고 대기 상태로 돌아갑니다.
- **배경음악 3종 택1** (`SharedPreferences` 저장): 성당 오르간(`prayer_organ.mp3`), 그레고리오 성가(`prayer_gregorian.mp3`), 목소리만(`prayer_voice.mp3`). 세 버튼은 가로 3등분이 아니라 **세로 1줄 전체 너비 버튼 3개**로 배치해(간격 8dp, 최소 높이 52dp, 좌측 정렬) 큰 글씨 설정에서도 글자가 잘리지 않으며, 선택된 항목은 골드 배경 + 어두운 글씨 + 우측 `✓`로 표시됩니다(v1.3.0).
- **전례 시기 자동 인식(`LiturgicalSeason`)**: Meeus/Jones/Butcher 부활절 계산법(Computus)으로 매년 주님 부활 대축일과 성령 강림 대축일(+49일)을 계산해, 그 기간에는 별도 선택 없이 자동으로 **부활 삼종기도**(기도문·제목·안내 배지·`regina_organ/gregorian/voice.mp3` 음성)로 바뀝니다. 그 밖의 시기에는 일반 삼종기도(`prayer_*.mp3`).
- **배경화면**: 종이 울리는 중에는 `bg_bell`(성당 종탑의 종), 기도 중·대기 화면에는 `bg_prayer`(촛불 밝힌 성당 내부) 배경화면 + 가독성용 어두운 그라데이션 스크림.
- **잠금화면/전체화면 알람 UI**: `AlarmActivity`에 `setShowWhenLocked` + `setTurnScreenOn` + `FLAG_KEEP_SCREEN_ON`/`SHOW_WHEN_LOCKED`/`TURN_SCREEN_ON`/`DISMISS_KEYGUARD`, 알림의 Full-Screen Intent 사용. 종소리 중에는 큰 버튼 3개(`종소리 끄기 · 기도 시작` / `종소리만 끄기` / `실행 멈추기`), 기도 낭송 중에는 슬림한 `실행 멈추기` 버튼 하나와 삼종기도 기도문(한국천주교주교회의 『가톨릭 기도서』 개정판)을 표시합니다. 버튼은 고정 높이 대신 `minHeight` + `WRAP_CONTENT`라 큰 글씨 설정에서도 글자가 잘리지 않습니다(v1.2.0).
- **잠금화면 즉시 실행 보강(v1.4.0)**: 갤럭시(Android 14+ One UI)에서 화면이 꺼진 잠금화면에 종소리 화면이 뜨지 않던 문제를 고치기 위해 ① `AlarmReceiver`가 10초 WakeLock으로 CPU를 보호, ② `AlarmService.handleRing()`이 `SCREEN_BRIGHT_WAKE_LOCK | ACQUIRE_CAUSES_WAKEUP | ON_AFTER_RELEASE` 15초 Screen WakeLock으로 꺼진 액정을 강제 점등, ③ 알림 `IMPORTANCE_HIGH` + `CATEGORY_ALARM` + `VISIBILITY_PUBLIC` + `setFullScreenIntent(full, true)` 유지, ④ `SYSTEM_ALERT_WINDOW` 선언 및 허용 시 `startActivity(AlarmActivity)` 직접 실행, ⑤ `AlarmActivity`가 `super.onCreate()` 전에 창 플래그 적용 · `onResume`/`onNewIntent`에서도 `setTurnScreenOn(true)` 재적용, ⑥ `AlarmScheduler.nextTriggerMillis()`가 알람 30초 전에 앱을 열면 그날 알람을 건너뛰던 버그 수정(이미 지난 경우에만 내일로 이동). 메인 화면 권한 카드에 **전체 화면 알림** · **다른 앱 위에 표시** 버튼과 5개 권한의 `✓ 허용됨` / `! 설정 필요` 상태 표시를 추가했습니다.
- **음성·아이콘·플립 다듬기(v1.5.0)**: ① 기도 시작 직후 첫 구절 “주님의 천사가 마리아께 아뢰니…” 목소리가 작게 들리던 문제를 고쳐, 낭송 첫 6초를 **+4.0 dB**로 키우고 6→9초에 걸쳐 부드럽게 원래 음량으로 복귀시켰습니다(`prayer_voice`, `prayer_organ`, `prayer_gregorian`). ② 오르간·그레고리오 성가 배경음악은 시작 볼륨을 35%로 낮춘 뒤 3→9.5초에 걸쳐 서서히 올라오게(페이드인) 해서 첫 목소리를 묻지 않습니다. 앞 무음(0.805초)과 전체 길이(104.25초/108초)는 그대로라 `Prayer.ANGELUS_TIMELINE_MS`·`REGINA_TIMELINE_MS` 구절 강조 타이밍은 변하지 않습니다. ③ `ic_launcher.png` 5개 해상도를 **투명 배경 + 둥근 모서리(반지름 22%, 안티앨리어싱)**로 다시 만들었습니다(`ic_launcher_round.png`는 원형 유지). ④ 갤럭시 Z 플립 커버 화면(Flex Window) 보완: `AndroidManifest.xml`에 `android:resizeableActivity="true"`, `AlarmActivity`의 `configChanges`, `<meta-data android:name="android.allow_multiple_resumed_activities" android:value="true"/>`를 추가해 접고 펴는 전환에서도 알람 화면이 끊기지 않도록 했습니다(커버 화면 위 전체화면 실행은 삼성 OS 정책상 사용자 설정이 필요 — 아래 설치 안내 참고).
- **음량 정규화·전환 보강(v1.6.0)**: ① 오르간·그레고리오 성가 트랙이 목소리만 트랙보다 약 9 dB, 종소리보다 약 12 dB 작았던 것을 바로잡아 `prayer_voice/organ/gregorian.mp3` 세 트랙을 모두 **약 -15.6 ~ -15.7 LUFS**(true peak -1.1 ~ -1.4 dBFS)로 정규화하고 `alimiter`로 클리핑 0건을 확인했습니다(+6.2 / +12.2 / +12.1 dB). ② 첫 문장 “주님의 천사가”(0.805~3.3초)에 **+2.5 dB** 미세 부스트를 더했습니다. 배경음악 35% 시작 → 9.5초 페이드인, 앞 무음 0.805초, 길이(104.25초/108초)는 그대로입니다. ③ 부활 삼종기도 `regina_voice/organ/gregorian.mp3`도 같은 기준으로 정규화했습니다(-16.0 ~ -16.2 LUFS). ④ `AlarmService.handleStartPrayer()`는 종소리를 멈춘 뒤 기도 플레이어를 `prepare()`만 해 두고 **400ms 숨고른 뒤 `start()`** 해 오디오 전환 중 첫 음절이 먹히지 않게 했습니다(도중에 `실행 멈추기`가 오면 예약을 취소).
- **무공백 전환·앞 무음 제거(v1.7.0)**: ① `AlarmService`에서 400ms 숨고르기와 종소리 선정지를 없애고, 기도 낭송을 먼저 `prepare()`+`start()` 한 뒤 종소리를 **1.0→0.0으로 부드럽게 페이드아웃**해 정지·해제하는 **끊김 없는(Zero-Gap) 교차 페이드**로 바꿨습니다(배경음악 트랙 200ms, 목소리만 트랙 800ms — 곡 앞 무음 길이에 맞춤). ② 종소리와 기도가 **같은 AudioAttributes(USAGE_ALARM + CONTENT_TYPE_MUSIC)**를 써서 Android AudioFlinger·삼성 Audio HAL이 출력 경로를 닫았다 다시 열지 않게 하여(스피커 앰프 램핑으로 첫 구절이 작게 들리던 문제) 같은 경로를 그대로 유지합니다. ③ `AudioManager` 오디오 포커스(USAGE_ALARM)를 요청·해제해 다른 앱 소리·덕킹 간섭을 막습니다. ④ `prayer_organ.mp3`·`prayer_gregorian.mp3`의 0.000~0.805초 무음 공백(원본 배경음악 앞쪽 디지털 무음 0.635초/3.034초)을 잘라내어 **0.000초부터 배경음악이 약 -26 dBFS로 바로 흘러나오고**, 0.52~0.805초에 기존 35% 덕킹으로 내려가며 0.805초에 “주님의 천사가”가 그대로 최대 음량(-15.6 LUFS, true peak -1.1 dBFS)으로 시작합니다. 길이·타임라인·첫 구절 음량·`prayer_voice`·`regina_*` 트랙은 v1.6.0 그대로입니다.
- **화면 자동 실행 보강(v1.8.0)**: 정시 알람 때 종소리는 울리는데 알람 화면(`AlarmActivity`)이 자동으로 뜨지 않던 상황을 막기 위해 ① `AlarmService.launchAlarmActivity()`가 `canDrawOverlays` 여부와 관계없이 포기하지 않고 직접 `startActivity(AlarmActivity)`를 항상 시도하고(알람 브로드캐스트 직후의 백그라운드 Activity 시작 허용 창 활용), ② Android 14(API 34)+에서는 `ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED` 옵션을 붙여 전체 화면 알림 `PendingIntent.send()`도 시도하며, ③ 알림은 `setFullScreenIntent(full, true)`·`CATEGORY_ALARM`·`PRIORITY_MAX`(채널 IMPORTANCE_HIGH 유지) 그대로 두고, ④ `handleRing()` 400ms 뒤에도 종소리 중이고 `AlarmActivity.isVisible`이 false면 한 번 더 실행을 시도합니다(기도 시작·전체 정지 시 취소).
- **정시 알람 시 화면 자동 전환(v1.3.0)**: Android 10+에서는 앱이 앞에 떠 있으면 Full-Screen Intent만으로 화면이 넘어가지 않으므로 3중으로 보완합니다 — ① `MainActivity`가 `onStart`/`onStop`에서 `AlarmService` 상태 리스너를 등록해 `RINGING`/`PRAYING`이 되면 즉시 `AlarmActivity`로 전환, ② `AlarmService.handleRing()`에서 알림 직후 `startActivity(AlarmActivity)` 직접 시도, ③ 알림 Full-Screen Intent 유지. `AlarmActivity`는 `launchMode="singleTop"` · `showWhenLocked="true"` · `turnScreenOn="true"`.
- **알람 화면 상단 배지(v1.3.0)**: 기도 낭송 중(`PRAYING`)에는 상단 pill 배지를 숨겨 기도문 공간을 넓히고, `미리 듣기`(지금 바로 종 울려보기) 중에도 숨깁니다. 정시 알람 종소리 중에만 `아침 삼종` / `낮 삼종` / `저녁 삼종` 배지가 보입니다.
- **포그라운드 서비스**: `AlarmService` — `MediaPlayer`(종소리·기도 모두 `USAGE_ALARM`), WakeLock(15분 타임아웃), 알림 액션 버튼, Android 13+ `POST_NOTIFICATIONS`·`SCHEDULE_EXACT_ALARM` 안내/요청.
- **디자인**: 성당 네이비 `#171C2B` + 촛불 골드 `#E4BE6E` + 크림 텍스트 `#F7F1E3`, 큰 글씨와 48dp 이상 버튼. 앱 아이콘은 황금 종이며 `mipmap-*/ic_launcher.png`는 투명 배경의 둥근 모서리(반지름 22%), `ic_launcher_round.png`는 원형입니다.
- **나눔**: 계정·개인정보 없이 오프라인 완전 독립 동작. APK 파일을 가족·교우분께 전달하면 누구나 같은 앱을 설치해 함께 기도할 수 있습니다.

## 빌드 (GitHub Actions)

`.github/workflows/android-build.yml`이 push 시마다 Java 17 + Gradle 8.9로 `gradle assembleDebug`를 실행하고 `app/build/outputs/apk/debug/app-debug.apk`를 아티팩트 `angelus-alarm-debug-apk`로 업로드합니다. debug APK는 자동 서명되어 기기에 바로 설치할 수 있습니다.

## 기기에 설치한 뒤 할 일

1. 앱을 열면 **알림 허용**을 묻습니다 → 허용.
2. 메인 화면의 **권한 · 백그라운드 설정**에서 다섯 항목을 모두 초록색(`✓ 허용됨`)으로 만들어 주세요. 각 버튼을 누르면 해당 설정 화면으로 바로 이동합니다.
   - **전체 화면 알림** (Android 14+ 필수 — 잠금화면에 종소리 화면을 바로 띄우는 핵심 권한)
   - **다른 앱 위에 표시** (잠금화면에서 종소리 화면을 직접 띄우는 보조 권한)
   - 알림 허용
   - 정확한 알람 · 리마인더 허용
   - 배터리 최적화 제외('제한 없음')
3. 삼성 갤럭시는 추가로 **설정 > 배터리 > 백그라운드 사용 제한 > ‘중지하지 않는 앱’**(또는 절전 제외 앱)에 `삼종기도`를 넣어 주세요. (기종·One UI 버전에 따라 메뉴 이름이 다를 수 있습니다.)
4. 종소리·기도 소리가 나도록 **알람 음량**을 올려 두세요(종소리와 기도 낭송 모두 알람 볼륨으로 재생됩니다).
5. `지금 바로 종 울려보기` 버튼으로 종소리 → `종소리 끄기 · 기도 시작` → 기도 낭송(기도문 자동 스크롤) → `실행 멈추기`를 한 번 확인해 보세요.
6. **갤럭시 Z 플립을 접은(커버 화면) 상태에서 알람을 받으려면**: 삼성 OS 정책상 서드파티 앱은 커버 화면에 전체화면 창을 직접 띄울 수 없습니다. 접힌 상태에서는 알림으로 종소리를 알리고, 알림을 펼쳐 **`종소리 끄기 · 기도 시작`** 버튼을 누르면 기도가 시작됩니다. 커버 화면에서 앱 화면 자체를 띄우려면 `설정 > 유용한 기능 > 실험실 > 커버 화면에서 앱 사용`(삼성이 지원 목록에 넣은 앱만) 또는 **Good Lock 앱 → MultiStar → I ♡ Galaxy Foldable → 런처 위젯**에서 `삼종기도`를 추가해 주세요(정식 지원 기능이 아니어서 기기에 따라 동작이 다를 수 있음).

## 구조

```
app/src/main/java/com/joseph/angelus/
  MainActivity.kt      메인 화면 (시각 설정, 배경음악, 예약 ON/OFF, 권한 안내, 기도문)
  AlarmActivity.kt     잠금화면 위 알람 화면 (종소리 중 버튼 3개 · 기도 중에는 실행 멈추기 1개 + 기도문)
  AlarmService.kt      포그라운드 서비스 (종소리 루프 → 기도 재생)
  AlarmScheduler.kt    AlarmManager.setAlarmClock 예약
  AlarmReceiver.kt     알람 시각 수신 → 서비스 시작 + 다음 날 재예약
  BootReceiver.kt      재부팅/시간 변경 후 재등록
  Prefs.kt             SharedPreferences 저장소
  Prayer.kt            삼종기도 · 부활 삼종기도 기도문 + 낭송 타임라인
  LiturgicalSeason.kt  부활 시기 자동 판정 (부활 대축일 ~ 성령 강림 대축일)
  Ui.kt                공용 UI 도우미 (기도문 블록 렌더링 포함)
app/src/main/res/raw/
  bell_loop.mp3, prayer_organ.mp3, prayer_gregorian.mp3, prayer_voice.mp3,
  regina_organ.mp3, regina_gregorian.mp3, regina_voice.mp3
app/src/main/res/drawable-nodpi/
  bg_bell.jpg, bg_prayer.jpg
```
