# 슬개 뽀모 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 배터리를 거의 쓰지 않는 탁상시계 + 뽀모도로 안드로이드 앱을 만들어 debug APK로 사용자 폰에 설치할 수 있게 한다.

**Architecture:** 시간 계산(뽀모도로 상태 기계, 시계 갱신 시점)은 안드로이드에 의존하지 않는 순수 Kotlin으로 두고 단위 테스트한다. 뽀모도로는 종료 시각에 `AlarmManager` 정확 알람 1개만 걸고 앱은 잠든다. 시계는 순수 검정 배경에 필요한 순간에만 다시 그린다.

**Tech Stack:** Kotlin, Jetpack Compose (Material3), DataStore Preferences, AlarmManager, JUnit4. Gradle Kotlin DSL, JDK 17(설치됨). 라이브러리/플러그인 버전은 Task 1에서 Context7로 최신 안정 버전을 확인해 `gradle/libs.versions.toml`에 고정한다.

**Spec:** `docs/superpowers/specs/2026-12-14-seulgae-pomo-design.md`

## Global Constraints

- 패키지명 `com.seulgae.pomo`, 앱 이름 "슬개 뽀모", minSdk 26, 한국어(기본)/영어 문자열 리소스.
- 네트워크, 계정, 광고, 분석 SDK 없음. 권한은 `POST_NOTIFICATIONS`, `VIBRATE`, `USE_EXACT_ALARM`(API 33+), `SCHEDULE_EXACT_ALARM`(`maxSdkVersion=32`)만.
- 시계 화면 배경 `#000000`, 애니메이션/그라디언트/그림자 없음. WakeLock 사용 금지, 화면 유지는 `FLAG_KEEP_SCREEN_ON`만.
- 뽀모도로에 포그라운드 서비스, 틱 반복, 부팅 리시버 없음. 진행 표시는 크로노미터 ongoing 알림.
- 기본값: 집중 25분, 휴식 5분, 긴 휴식 15분, 긴 휴식 주기 4회.
- 키스토어, 비밀번호는 저장소에 커밋하지 않는다. Play 출시 자료는 이번 범위가 아니다.
- 각 Task 끝에 커밋. 커밋 메시지 끝에 `Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>`.

## Review Focus

- 알람이 울린 시각 이후에 앱이 늦게 깨어나도(기기 절전) 남은 시간이 음수/오표시가 되지 않고 종료로 처리됨 (Task 2).
- 일시정지 후 재개 시 남은 시간이 정확히 보존됨 (Task 2).
- 자정을 넘기면 "오늘 완료 횟수"가 0으로 리셋됨 (Task 4).
- 초 표시 꺼짐일 때 다음 갱신이 정확히 다음 분 경계이고, 시스템 시간/시간대가 바뀌면 다시 계산됨 (Task 3).
- 알림 권한 거부 / 정확 알람 권한 미허용 상태에서도 앱이 죽지 않고 안내만 표시함 (Task 5).

---

### Task 1: 환경 준비와 빈 Compose 앱

**Files:**
- Create: Gradle 프로젝트 일체(`settings.gradle.kts`, `build.gradle.kts`, `app/build.gradle.kts`, `gradle/libs.versions.toml`, wrapper, `.gitignore`), `app/src/main/AndroidManifest.xml`, `app/src/main/java/com/seulgae/pomo/MainActivity.kt`, `app/src/main/res/values/strings.xml`, `app/src/main/res/values-en/strings.xml`
- Modify: `README.md`(빌드 방법 한 단락)

**Interfaces:**
- Produces: `MainActivity : ComponentActivity` (Compose `setContent`), 모듈 `:app`, `namespace = "com.seulgae.pomo"`.

- [ ] **Step 1:** Android command-line tools를 `C:\Users\r1605\Android\Sdk`에 설치하고 `ANDROID_HOME`을 사용자 환경변수로 설정, `sdkmanager`로 `platform-tools`, 최신 안정 `platforms;android-N`, `build-tools;N.x`와 라이선스 수락(`sdkmanager --licenses`). 다운로드 출처는 `dl.google.com`의 공식 파일만 사용.
- [ ] **Step 2:** Context7로 AGP, Kotlin, Compose BOM, DataStore, Gradle 최신 안정 버전을 확인해 버전 카탈로그에 기록하고 Gradle wrapper를 생성한다.
- [ ] **Step 3:** 빈 Compose 화면("슬개 뽀모")이 뜨는 앱을 만든다. `compileSdk`/`targetSdk`는 설치한 최신 플랫폼, `.gitignore`에 `local.properties`, `build/`, `*.jks`, `keystore.properties` 포함.
- [ ] **Step 4:** Run: `./gradlew assembleDebug testDebugUnitTest` — Expected: BUILD SUCCESSFUL, `app/build/outputs/apk/debug/app-debug.apk` 존재.
- [ ] **Step 5:** 커밋 `chore: scaffold compose app`.

### Task 2: 뽀모도로 상태 기계 (순수 Kotlin)

**Files:**
- Create: `app/src/main/java/com/seulgae/pomo/pomodoro/PomodoroEngine.kt`
- Test: `app/src/test/java/com/seulgae/pomo/pomodoro/PomodoroEngineTest.kt`

**Interfaces:**
- Produces:
  - `enum class Phase { FOCUS, SHORT_BREAK, LONG_BREAK }`
  - `data class PomodoroConfig(val focusMin: Int = 25, val shortBreakMin: Int = 5, val longBreakMin: Int = 15, val longBreakEvery: Int = 4)`
  - `data class PomodoroState(val phase: Phase, val running: Boolean, val endAtMs: Long?, val remainingMs: Long, val completedFocus: Int)` — 실행 중이면 `endAtMs` 기준, 정지 중이면 `remainingMs` 보존.
  - `class PomodoroEngine(config: PomodoroConfig)`: `fun initial(): PomodoroState`, `fun start(s: PomodoroState, nowMs: Long): PomodoroState`, `fun pause(s, nowMs): PomodoroState`, `fun skip(s): PomodoroState`(정지 상태로 다음 단계), `fun reset(s): PomodoroState`(현재 단계 처음으로), `fun remaining(s, nowMs): Long`(0 이상), `fun onElapsed(s, nowMs): PomodoroState`(종료 시각 지났으면 다음 단계로 전환, 집중 종료면 `completedFocus+1`, 전환 후 정지 상태).

- [ ] **Step 1:** 실패하는 테스트 작성: `focus ends then short break`, `fourth focus ends then long break`, `pause then start preserves remaining`(10분 남기고 일시정지 → 1시간 뒤 재개해도 10분), `remaining never negative when now is after endAt`, `onElapsed before endAt does nothing`, `skip from focus does not count completion`, `reset restores full phase length`, 커스텀 설정(`focusMin=1`) 반영.
- [ ] **Step 2:** Run: `./gradlew testDebugUnitTest --tests "*PomodoroEngineTest"` — Expected: FAIL (컴파일 실패).
- [ ] **Step 3:** 위 Interfaces대로 `PomodoroEngine.kt` 구현. 시간은 전부 인자로 받는 `nowMs`로만 계산(시스템 시계 직접 호출 금지).
- [ ] **Step 4:** 같은 명령 재실행 — Expected: PASS.
- [ ] **Step 5:** 커밋 `feat: pomodoro state machine`.

### Task 3: 시계 갱신 시점 계산 (순수 Kotlin)

**Files:**
- Create: `app/src/main/java/com/seulgae/pomo/clock/ClockSchedule.kt`
- Test: `app/src/test/java/com/seulgae/pomo/clock/ClockScheduleTest.kt`

**Interfaces:**
- Produces:
  - `fun nextTickDelayMs(nowMs: Long, showSeconds: Boolean): Long` — 초 표시면 다음 초 경계까지, 아니면 다음 분 경계까지(1~60000/1000 사이, 경계 정각이면 한 주기 전체).
  - `fun formatTime(hour: Int, minute: Int, second: Int, use24h: Boolean, showSeconds: Boolean): String`
  - `fun pixelShift(minuteOfDay: Int, rangePx: Int): Pair<Int, Int>` — 번인 방지 위치 오프셋, 같은 10분 구간에서는 같은 값, `[-range, range]` 안.

- [ ] **Step 1:** 실패하는 테스트: `delay to next minute at 12:00:30 is 30000`, `at exact minute boundary returns 60000`, `seconds mode delay at x.250s is 750`, `12h format 00:05 shows 12:05`, `12h format 13:07 shows 1:07`, `24h pads 07:05`, `pixelShift stable within 10 minutes and within range`.
- [ ] **Step 2:** Run: `./gradlew testDebugUnitTest --tests "*ClockScheduleTest"` — Expected: FAIL.
- [ ] **Step 3:** 위 시그니처대로 구현.
- [ ] **Step 4:** 재실행 — Expected: PASS.
- [ ] **Step 5:** 커밋 `feat: clock schedule helpers`.

### Task 4: 설정과 오늘 기록 저장

**Files:**
- Create: `app/src/main/java/com/seulgae/pomo/data/Settings.kt`, `app/src/main/java/com/seulgae/pomo/data/SettingsRepository.kt`, `app/src/main/java/com/seulgae/pomo/data/TodayCounter.kt`
- Test: `app/src/test/java/com/seulgae/pomo/data/TodayCounterTest.kt`

**Interfaces:**
- Consumes: `PomodoroConfig`, `PomodoroState` (Task 2).
- Produces:
  - `data class Settings(val pomodoro: PomodoroConfig, val use24h: Boolean = true, val showSeconds: Boolean = false, val brightness: Float = 0.1f, val dimAtNight: Boolean = false)`
  - `class SettingsRepository(context: Context)`: `val settings: Flow<Settings>`, `suspend fun update(transform: (Settings) -> Settings)`, `val pomodoroState: Flow<PomodoroState>`, `suspend fun savePomodoroState(s: PomodoroState)`, `val todayCount: Flow<Int>`, `suspend fun addCompletion(nowMs: Long, zone: ZoneId)`.
  - 순수 함수 `object TodayCounter { fun countFor(storedDate: LocalDate?, storedCount: Int, today: LocalDate): Int; fun increment(storedDate: LocalDate?, storedCount: Int, today: LocalDate): Pair<LocalDate, Int> }` — 날짜가 다르면 0부터.

- [ ] **Step 1:** 실패하는 테스트: `count is zero when stored date is yesterday`, `increment on a new day starts from one`, `increment same day adds one`, `null stored date treated as zero`.
- [ ] **Step 2:** Run: `./gradlew testDebugUnitTest --tests "*TodayCounterTest"` — Expected: FAIL.
- [ ] **Step 3:** `TodayCounter` 구현 후 DataStore 기반 `SettingsRepository` 구현(DataStore 접근 자체는 단위 테스트하지 않고 빌드로 확인).
- [ ] **Step 4:** 테스트 PASS와 `./gradlew assembleDebug` 성공 확인.
- [ ] **Step 5:** 커밋 `feat: settings and daily counter storage`.

### Task 5: 알람, 알림, 진동

**Files:**
- Create: `app/src/main/java/com/seulgae/pomo/pomodoro/PomodoroController.kt`, `app/src/main/java/com/seulgae/pomo/pomodoro/AlarmReceiver.kt`, `app/src/main/java/com/seulgae/pomo/pomodoro/Notifier.kt`
- Modify: `AndroidManifest.xml`(권한, 리시버), `strings.xml`(한/영)

**Interfaces:**
- Consumes: `PomodoroEngine`, `SettingsRepository` (Task 2, 4).
- Produces: `class PomodoroController(context: Context)` — `suspend fun start()`, `suspend fun pause()`, `suspend fun skip()`, `suspend fun reset()`, `fun canScheduleExact(): Boolean`. 시작 시 `setExactAndAllowWhileIdle` 알람 1개 등록(정확 알람 불가 시 `setAndAllowWhileIdle`로 폴백하고 UI에 안내 플래그), 일시정지/리셋/건너뛰기 시 취소·재등록. `AlarmReceiver`는 `onElapsed` 적용 → 상태 저장 → 완료 횟수 증가 → 알림 + 진동(`goAsync`로 짧게 처리). `Notifier`: 채널 2개(진행 `ongoing` 크로노미터 `setUsesChronometer(true)`+`setChronometerCountDown(true)`+`setWhen(endAt)`, 종료 알림) — 알림 권한이 없어도 예외 없이 생략.

- [ ] **Step 1:** 실패하는 테스트(Robolectric 없이 가능한 범위): `Notifier`가 쓰는 종료 문구 생성 함수 `fun phaseEndedText(phase: Phase, ko: Boolean): String`을 순수 함수로 두고 테스트 `focus end says take a break`, `break end says back to focus`.
- [ ] **Step 2:** Run: `./gradlew testDebugUnitTest` — Expected: FAIL.
- [ ] **Step 3:** 위 Interfaces대로 구현. 알람 `PendingIntent`는 `FLAG_IMMUTABLE`, 요청 코드 고정 1개. 알림/정확 알람 권한이 없으면 예외 대신 `false`/무시.
- [ ] **Step 4:** `./gradlew testDebugUnitTest assembleDebug lintDebug` — Expected: 모두 성공, lint에 오류 없음.
- [ ] **Step 5:** 커밋 `feat: exact alarm based pomodoro with notifications`.

### Task 6: 시계 화면

**Files:**
- Create: `app/src/main/java/com/seulgae/pomo/ui/ClockScreen.kt`, `app/src/main/java/com/seulgae/pomo/ui/ScreenBrightness.kt`

**Interfaces:**
- Consumes: `nextTickDelayMs`, `formatTime`, `pixelShift` (Task 3), `Settings` (Task 4).
- Produces: `@Composable fun ClockScreen(settings: Settings, onOpenSettings: () -> Unit)`; `@Composable fun KeepScreenOn(enabled: Boolean, brightness: Float)` — 진입 시 `FLAG_KEEP_SCREEN_ON`과 `screenBrightness` 설정, 이탈/`onStop` 시 원복.

- [ ] **Step 1:** 시계 화면 구현: 검정 배경, 어두운 회색 큰 숫자(화면 폭에 맞춰 크기 자동), 날짜 한 줄, 가로/세로 대응. 갱신은 `LaunchedEffect`에서 `delay(nextTickDelayMs(...))`로만, 생명주기가 `STARTED` 아래면 중단(`repeatOnLifecycle`). 시스템 시간/시간대 변경 브로드캐스트를 받아 즉시 재계산. 애니메이션 없음. 위치는 `pixelShift` 적용.
- [ ] **Step 2:** Compose 단위 테스트 없이 빌드로 검증: `./gradlew assembleDebug lintDebug` — Expected: 성공.
- [ ] **Step 3:** 커밋 `feat: low power desk clock screen`.

### Task 7: 뽀모도로 화면, 설정 화면, 탭

**Files:**
- Create: `app/src/main/java/com/seulgae/pomo/ui/PomodoroScreen.kt`, `app/src/main/java/com/seulgae/pomo/ui/SettingsScreen.kt`, `app/src/main/java/com/seulgae/pomo/ui/AppRoot.kt`
- Modify: `MainActivity.kt`

**Interfaces:**
- Consumes: `PomodoroController`, `SettingsRepository`, `PomodoroEngine.remaining` (Task 2, 4, 5).
- Produces: `@Composable fun AppRoot()` — 하단 탭(시계/뽀모도로) + 설정 진입.

- [ ] **Step 1:** 뽀모도로 화면: 단계 이름, 남은 시간 큰 숫자(화면이 보일 때만 1초 갱신, 숨겨지면 중단), 시작/일시정지, 건너뛰기, 리셋, 오늘 완료 횟수, 정확 알람 폴백 시 안내 문구, 알림 권한 요청(Android 13+, 첫 시작 시 1회).
- [ ] **Step 2:** 설정 화면: 집중/휴식/긴 휴식 분, 긴 휴식 주기, 24시간, 초 표시, 밝기, 밤 시간 어둡게, 배터리 최적화 제외 안내 버튼(시스템 설정 화면으로 이동만, 강제 아님).
- [ ] **Step 3:** 앱을 다시 열었을 때 저장된 상태에서 `onElapsed`를 적용해 이어서 표시함을 확인하는 단위 테스트는 Task 2의 `onElapsed`가 다룬다. 이 Task는 `./gradlew testDebugUnitTest assembleDebug lintDebug` 성공으로 검증.
- [ ] **Step 4:** 커밋 `feat: pomodoro screen, settings, navigation`.

### Task 8: 배터리 확인 문서와 설치용 APK

**Files:**
- Create: `docs/battery-check.md`
- Modify: `README.md`

- [ ] **Step 1:** `docs/battery-check.md`: 폰에서 확인하는 법 — 설정 > 배터리 > 앱별 사용량, `adb shell dumpsys batterystats --reset` 후 사용하고 `adb shell dumpsys batterystats com.seulgae.pomo` 확인, 시계 모드 1시간 비교 방법, 제조사 절전 제외 설정 방법.
- [ ] **Step 2:** README에 기능, 설치 방법(APK를 폰에 옮겨 설치, 출처를 알 수 없는 앱 허용), 빌드 명령 추가.
- [ ] **Step 3:** Run: `./gradlew clean testDebugUnitTest lintDebug assembleDebug` — Expected: 전부 성공, `app-debug.apk` 생성. APK 경로를 사용자에게 전달.
- [ ] **Step 4:** 커밋 `docs: battery check guide and readme`. 푸시는 사용자 확인 후.
