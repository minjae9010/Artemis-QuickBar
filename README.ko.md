# Artemis QuickBar

[English](README.md) · 한국어

Artemis QuickBar는 Moonlight Android v12.2를 기반으로 만든 안드로이드 스트리밍 클라이언트입니다. Artemis의 입력 기능과 Apollo 연동을 유지하고, Moonlit Artemis의 퀵바와 터치 제스처를 이식했습니다. 원본 저장소와 사용한 버전은 [기반 프로젝트](#기반-프로젝트)에서 확인할 수 있습니다.

## 설치 및 업데이트

[GitHub Releases](https://github.com/minjae9010/Artemis-QuickBar/releases/latest)에서 서명된 비루트 APK를 내려받으세요. 릴리스 앱의 패키지 ID는 `com.limelight.artemisquickbar`이며, Moonlight, Artemis, Moonlit Artemis 및 이 프로젝트의 디버그 빌드와 별개로 설치됩니다. 디버그 빌드에서 옮겨오는 경우 호스트와 다시 페어링해야 합니다.

릴리스 앱은 컴퓨터 목록을 열 때 하루에 최대 한 번 GitHub에서 업데이트를 확인합니다. 설정에서 수동으로 확인하거나 자동 확인을 끌 수 있습니다. 새 버전이 있으면 다운로드할지 묻고, 다운로드한 APK의 GitHub 체크섬, 패키지 ID, 버전 코드, 서명자를 검증한 뒤 안드로이드 설치 화면을 엽니다. 설치는 사용자가 직접 승인해야 합니다. 디버그 및 루트 빌드는 이 업데이트 기능을 사용하지 않습니다.

## 퀵바와 터치 조작

- 퀵바 버튼을 드래그하면 퀵바를 옮길 수 있습니다. 모니터 버튼을 누르면 다음 화면으로 전환되고, 길게 누르면 화면을 선택할 수 있습니다. 스트리밍 중 메뉴의 **모니터 전환(Switch Monitor)** 항목도 사용할 수 있습니다. 키보드 버튼은 안드로이드 화면 키보드를 표시하거나 숨깁니다.
- **호스트 모니터 수(Host Monitor Count)**를 1~12로 설정하고 Sunshine 또는 Apollo 호스트 로그에 표시된 화면 순서를 따르세요. 앱은 `Ctrl+Alt+Shift+F1`부터 `Ctrl+Alt+Shift+F12`까지의 단축키를 보냅니다. 앱은 자신이 마지막으로 전환을 요청한 화면만 기억하며, 호스트가 현재 표시하는 화면은 조회할 수 없습니다.
- 멀티터치 모드에서 **두 손가락으로 확대/축소(Two-finger pinch to zoom)**를 켜면 두 손가락을 오므리거나 벌려 확대·축소하고, 함께 움직여 화면을 이동할 수 있습니다. 첫 번째 손가락을 약 300ms 동안 같은 위치에 댄 뒤 두 번째 손가락을 대면 화면 이동 대신 스크롤할 수 있습니다. 이 설정을 끄면 두 손가락 제스처가 호스트로 전달됩니다.
- 설정에서 퀵바를 숨길 수 있습니다. 기존 화면 이동·확대/축소 전용 토글도 필요에 따라 사용할 수 있습니다.

## 로컬 디버그 빌드

JDK 21, Android SDK Platform 37.0, NDK 29.0.14206865, 저장소에 포함된 Gradle 9.7.1 래퍼를 사용합니다. `ANDROID_HOME`을 설정하거나 로컬 `local.properties`에 `sdk.dir`을 지정하세요. AGP의 기본 Build-Tools 버전은 36.0.0입니다.

```sh
git submodule update --init --recursive
./gradlew :app:testNonRoot_gameDebugUnitTest :app:assembleNonRoot_gameDebug
```

Windows에서는 `gradlew.bat`를 사용하세요. 비루트 디버그 APK는 `app/build/outputs/apk/nonRoot_game/debug/app-nonRoot_game-debug.apk`에 생성됩니다. 앱 ID는 `com.limelight.artemisquickbar.debug`이며 기존 배포판과 설정 및 페어링 데이터를 공유하지 않습니다.

## CI와 Moonlight 업데이트

[Android CI](https://github.com/minjae9010/Artemis-QuickBar/actions/workflows/android-ci.yml)는 `main`에 푸시하거나 PR을 열 때 실행됩니다. JVM 테스트, 비루트 디버그·릴리스 APK 빌드, 패키지 ID 확인을 수행합니다. Android API 35 에뮬레이터에는 디버그 APK를 설치해 컴퓨터 목록과 설정 화면이 열리는지 확인합니다. 실행 결과에서 디버그 APK와 테스트 보고서를 받을 수 있습니다. 실제 Sunshine·Apollo 호스트에 연결해 스트리밍을 검증하지는 않습니다.

[Moonlight 릴리스 동기화](https://github.com/minjae9010/Artemis-QuickBar/actions/workflows/moonlight-sync.yml)는 공식 안정판을 3시간마다 확인하며 수동 실행도 가능합니다. 마지막으로 적용한 태그와 커밋은 [`ci/moonlight-upstream.txt`](ci/moonlight-upstream.txt)에 기록합니다. QuickBar의 워크플로와 앱 ID는 유지하고 버전을 갱신한 뒤, 테스트를 통과한 병합 커밋만 `main`에 반영합니다. 충돌하거나 테스트에 실패하거나 실행 중 다른 커밋이 `main`에 들어오면 `main`을 변경하지 않습니다. 서명 설정을 마치면 검증된 비루트 APK를 서명해 GitHub Releases에 최신 안정 버전으로 자동 배포합니다.

## 릴리스 배포

자동 배포를 켜려면 GitHub Actions에 `apk-release` 환경을 만들고, **기존 릴리스에 사용한 키스토어**를 Base64로 인코딩해 `QUICKBAR_KEYSTORE_BASE64` 시크릿에 등록하세요. 같은 환경에 `QUICKBAR_KEYSTORE_PASSWORD`와 `QUICKBAR_KEY_ALIAS`도 등록합니다. 키 비밀번호가 키스토어 비밀번호와 다를 때만 `QUICKBAR_KEY_PASSWORD`를 추가하세요. 키스토어와 시크릿 값은 저장소에 커밋하지 마세요. 이 환경의 배포 브랜치를 `main`으로 제한할 수 있습니다.

기존에 배포한 QuickBar APK에 `apksigner verify --print-certs`를 실행하고, APK 파일 자체가 아닌 **서명 인증서의 SHA-256 지문**을 저장소의 Actions 변수 `QUICKBAR_RELEASE_CERT_SHA256`에 등록하세요. 이 변수가 없으면 소스 동기화와 테스트만 진행합니다. 자동 배포는 APK의 패키지 ID, 버전, 서명 인증서를 확인하고, GitHub에 업로드된 APK의 SHA-256이 일치할 때만 공개합니다. `main`이 갱신된 뒤 배포에 실패하면 실패한 작업을 다시 실행하세요. 새 Moonlight 릴리스를 기다리지 않고 현재 `main`을 검증해 배포하려면 **Run workflow**에서 `publish_current`를 켜세요. 새 릴리스에는 새 태그와 더 높은 `versionCode`가 필요하며, 이미 공개된 APK는 덮어쓰지 않습니다.

수동 배포가 필요한 경우에도 같은 서명 키를 사용하세요.

키 설정만 확인하려면 **Run workflow**에서 `verify_only`를 켜세요. 현재 `main`을 빌드하고 서명을 검증하되 태그나 릴리스는 만들지 않습니다.

QuickBar 자체 릴리스는 Moonlight 버전을 유지하고 `versionName`의 `-quickbar.N`에서 `N`만 올립니다. 예를 들어 `12.2-quickbar.2`의 다음 버전은 `12.2-quickbar.3`입니다. `versionCode`는 `app/build.gradle`에서 마지막으로 공개한 APK보다 큰 값으로 올리며(예: `316` → `317`), Moonlight 기반 버전이 바뀌어도 초기화하지 않습니다. 새 Moonlight 버전을 동기화할 때만 자체 릴리스 번호를 `.1`부터 시작합니다.

수동으로 빌드하려면 `./gradlew :app:assembleNonRoot_gameRelease`를 실행한 다음 Android SDK Build-Tools의 `zipalign`과 `apksigner`로 APK를 정렬하고 서명·검증하세요. 기존 설치를 업데이트하려면 같은 릴리스 서명 인증서를 계속 사용해야 합니다. 개인 키는 저장소 밖에 백업하세요.

소스와 일치하는 태그(예: `v12.2-quickbar.2`)로 안정 버전 GitHub Release를 게시하고, 범용 APK를 `Artemis-QuickBar-<versionCode>.apk` 형식(예: `Artemis-QuickBar-316.apk`)으로 첨부하세요. 업데이트 기능은 GitHub가 제공하는 APK의 SHA-256 체크섬을 사용하며, 설치된 버전보다 `versionCode`가 높은 경우만 허용합니다. 이 저장소는 [최신 안정 릴리스](https://github.com/minjae9010/Artemis-QuickBar/releases/latest)를 확인합니다. 이 저장소를 바탕으로 별도로 배포하는 경우 `UpdateRelease.java`에서 업데이트 확인 대상을 변경하세요.

## 기반 프로젝트

Artemis QuickBar는 GitHub에서 별도 저장소로 만들어져 원본을 가리키는 ‘forked from’ 링크가 표시되지 않습니다. 아래 프로젝트의 공식 배포판은 아닙니다.

| 원본 프로젝트 | 사용한 버전 | 가져온 부분 |
| --- | --- | --- |
| [Moonlight Android](https://github.com/moonlight-stream/moonlight-android) | [v12.2](https://github.com/moonlight-stream/moonlight-android/releases/tag/v12.2) (`b48494c`) | 안드로이드 클라이언트의 기반과 네이티브 스트리밍 코어 |
| [Artemis (ClassicOldSong)](https://github.com/ClassicOldSong/moonlight-android) | [v20.2.6](https://github.com/ClassicOldSong/moonlight-android/releases/tag/v20.2.6) (`4de0227`) | Artemis 입력 기능과 Apollo 연동 |
| [Moonlit Artemis (4had45)](https://github.com/4had45/moonlit-artemis) | [v20.2.6-moonlit.1](https://github.com/4had45/moonlit-artemis/releases/tag/v20.2.6-moonlit.1), 기능 커밋 [`8b1f8a10`](https://github.com/4had45/moonlit-artemis/commit/8b1f8a109a85db1528a770d350dcd66935bda72b) | 퀵바, 모니터 전환, 두 손가락 제스처, 확대 상태에서의 포인터 좌표 보정 |

원본 프로젝트의 릴리스 태그를 기준으로 통합했으며, Moonlit 릴리스의 병합 기준은 Artemis v20.2.6입니다. Moonlight v12.2와 Artemis v20.2.6의 병합 기준이 되는 공통 조상 커밋은 `27ded2ad`와 `f10085f5`입니다. Artemis 개발 브랜치와 Moonlit의 릴리스 서명 및 패키지 변경 사항은 포함하지 않았습니다. 네이티브 코어와 하위 서브모듈은 Moonlight v12.2에서 사용한 버전으로 고정했고, Apollo 서버 명령 어댑터는 Artemis 코어를 바탕으로 별도로 적용했습니다.

## 라이선스

Artemis QuickBar는 [GNU GPL v3](LICENSE.txt) 라이선스를 따릅니다. 원본 프로젝트의 저작자와 네이티브 구성 요소의 버전은 [출처 고지](app/src/main/assets/licenses/Artemis-QuickBar.txt)에서 확인할 수 있습니다.
