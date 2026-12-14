# seulgae-pomo
슬개 뽀모도로, 탁상 시계 어플

배터리를 최대한 아끼도록 만든 안드로이드 앱입니다. 기능은 두 가지입니다.

- **탁상시계:** 폰을 세워 두면 큰 시계가 켜진 채로 있습니다. 순수 검정 배경, 밝기 조절, 밤에 어둡게, 충전 중일 때만 켜 두기를 지원합니다.
- **뽀모도로:** 집중 25분, 휴식 5분, 4회마다 긴 휴식 15분입니다(설정에서 변경 가능). 화면을 끄거나 앱을 닫아도 종료 시각에 알림과 진동이 옵니다.

배터리 확인 방법은 [docs/battery-check.md](docs/battery-check.md)를 보세요.

## 폰에 설치하기

1. `app/build/outputs/apk/debug/app-debug.apk` 파일을 폰으로 옮깁니다(카카오톡 나에게 보내기, 구글 드라이브, USB 등).
2. 폰에서 파일을 열고, "출처를 알 수 없는 앱 설치"를 허용한 뒤 설치합니다.
3. 처음 뽀모도로를 시작할 때 알림 권한을 허용하세요.

## 빌드

JDK 17과 Android SDK(`local.properties`의 `sdk.dir`)가 필요합니다.

```
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # 단위 테스트
```
