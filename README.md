# seulgae-pomo
슬개 뽀모도로, 탁상 시계 어플

## 빌드

JDK 17과 Android SDK(`local.properties`의 `sdk.dir`)가 필요합니다.

```
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # 단위 테스트
```
