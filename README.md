# Health

헬스와 러닝 기록을 한 앱에서 관리하는 **개인용** Android 앱입니다.
로그인 · 회원가입 · 친구 · 랭킹 · 결제 같은 기능은 없고, 서버도 쓰지 않습니다.
모든 데이터는 기기 안의 Room DB 에만 저장되는 **오프라인 우선** 구조입니다.

가장 중요한 UX 원칙은 **운동 중 스마트폰 조작 횟수를 최소화**하는 것입니다.

---

## 기술 스택

| 영역 | 사용 기술 |
| --- | --- |
| 언어 | Kotlin 2.0.21 |
| UI | Jetpack Compose + Material 3 |
| 구조 | MVVM (UI / ViewModel / Repository / Database) |
| DB | Room 2.6.1 (KSP) |
| 설정 | DataStore (Preferences) |
| DI | Hilt 2.52 |
| 위치 | Fused Location Provider + Foreground Service |
| 지도 | 네이버 지도 SDK (Client ID 필요) |
| 걸음 수 | 기기 걸음 센서 (TYPE_STEP_COUNTER) |
| 건강 데이터 | Health Connect 1.2.0-alpha03 (운동·종목·세트·중량 내보내기 · 심박/체중 읽기) |
| minSdk | **26** (Health Connect 클라이언트 요구사항) |
| targetSdk / compileSdk | 35 / 36 (SDK extension 19) |

---

## 아키텍처

```
UI (Compose)  →  ViewModel  →  Repository(interface)  →  RepositoryImpl  →  DAO  →  Room
                                       ↑                                          DataStore
                                  domain/model
```

* **UI 는 domain 모델만 안다.** Room 엔티티는 `data` 패키지 밖으로 나가지 않습니다.
* **ViewModel 은 Repository 인터페이스에만 의존**하므로 테스트에서 쉽게 바꿔 끼울 수 있습니다.
* 화면은 **DB Flow 를 구독**하고, 모든 변경은 즉시 DB 에 기록됩니다.
  덕분에 운동 중 앱이 죽어도 진행 상황이 남습니다.
* 계산식(예상 1RM, 볼륨)은 **Kotlin 한 곳에만** 둡니다. SQL 로 중복 구현하지 않습니다.

### 폴더 구조

```
app/src/main/java/com/windowhyun/health/
├── HealthApplication.kt          # Hilt 엔트리 포인트, 알림 채널 생성
├── MainActivity.kt               # 단일 Activity + Compose
├── core/
│   ├── model/                    # BodyPart, ExerciseCategory, WeightUnit, PersonalRecord …
│   ├── util/                     # 포맷터, 날짜 확장, Epley 1RM · 볼륨 · Haversine · 페이스
│   ├── notification/             # 휴식 타이머 진동 · 알림
│   └── designsystem/theme/       # Material 3 Light / Dark 테마, 타이포그래피
├── data/
│   ├── local/
│   │   ├── HealthDatabase.kt     # @Database (v1)
│   │   ├── Converters.kt         # enum ↔ String
│   │   ├── entity/               # 테이블 정의
│   │   ├── dao/                  # 쿼리
│   │   └── relation/             # @Relation 조회 결과
│   ├── location/                 # FusedLocationTracker
│   ├── healthconnect/            # Health Connect 변환 · 저장소 · 보내기 정책
│   ├── sensor/                   # SensorStepCounter (걸음 수)
│   ├── tracking/                 # RunMetricsAccumulator, RunTracker
│   ├── datastore/                # SettingsRepositoryImpl
│   ├── mapper/                   # Entity ↔ Domain 변환
│   ├── repository/               # Repository 구현
│   └── seed/                     # 기본 운동 종목 296개 + 시드 콜백
├── domain/
│   ├── model/                    # Exercise, Routine, Workout, Run, RunTrackingState …
│   ├── repository/               # Repository / LocationTracker 인터페이스
│   └── usecase/                  # PersonalRecordCalculator
├── service/                      # RunTrackingService(Foreground), RunServiceController
├── di/                           # Hilt 모듈 (App / Database / Repository / Location)
└── ui/
    ├── navigation/               # Routes, 하단 탭, NavHost
    ├── components/               # 공통 Composable
    ├── home/                     # 홈
    ├── gym/                      # 루틴 목록 · 루틴 편집 · 운동 선택 시트
    ├── session/                  # 운동 진행 · 세트 입력 · 휴식 타이머 · 종료 요약
    ├── history/                  # 기록 목록 · 기록 상세
    ├── running/                  # 러닝 시작 · 진행(숫자/지도) · 결과 · 지도
    └── settings/                 # 설정
```

### 러닝 기록 구조

```
RunTrackingService (Foreground)
      │  GPS 샘플          1초 타이머
      ▼                        ▼
   RunTracker ──► RunMetricsAccumulator   (거리 · 페이스 · Lap 계산)
      │  StateFlow                │
      ▼                           ▼
  ViewModel / UI            RunRepository ──► Room (5초마다 증분 저장)
```

* 화면은 서비스에 **바인딩하지 않고** `RunTracker.state` 만 구독한다.
  화면이 꺼지거나 회전해도 기록에 영향이 없다.
* 계산기는 `android.location.Location` 대신 자체 `LocationSample` 을 받아서
  **거리 · 페이스 · Lap 로직 전체를 JVM 단위 테스트로 검증**한다.
* GPS 노이즈 대응(v0.10.0): 정확도 30m 초과 · 직전보다 오래된 샘플 · 12m/s 초과 속도 · 기기가 잰 속도와 어긋나게 튄 좌표는 버리고,
  구간의 첫 위치는 정확도 20m 이하가 될 때까지 잠깐(3번) 기다린다. 남은 좌표는 **등속 칼만 필터**(`GpsSmoother`)로 다듬어
  거리와 경로에 쓰고, 다듬은 위치가 3m 미만 움직인 것은 거리에 넣지 않는다. 위치는 1초마다 받는다.
* 일시정지 구간은 거리에 넣지 않고 경로도 끊어서 그린다. 걸음 수도 같은 방식으로
  정지 구간을 건너뛴다(센서 누적값의 기준점을 다시 잡는다).
* 지도는 **네이버 지도 SDK**(Dynamic Map)로 그린다. 네이버 클라우드 플랫폼에서 Maps 애플리케이션을 등록하고
  Android 패키지명(`com.windowhyun.health`, 디버그는 `.debug` 도)을 넣은 뒤, 발급된 Client ID 를
  `local.properties` 에 `naver.map.client.id=...` 로 적는다(저장소에 올리지 않는다. CI 에서는 환경 변수
  `NAVER_MAP_CLIENT_ID`). 키가 없으면 지도 자리에 "지도 키가 설정되지 않았습니다" 안내가 뜨고 나머지 기능은 그대로 쓴다.
  앱의 라이트/다크 설정을 따라 다크에서는 야간 지도를 쓴다. 로고와 저작권 표시는 SDK 가 지도 위에 그린다.

---

## 데이터 모델

```
exercise ──┬── routine_exercise ──── routine
           │
           ├── workout_exercise ──── workout ──── (routineId, SET NULL)
           │        └── workout_set
           └── personal_record ───── workout

run ──┬── run_lap
      └── run_location
```

| 테이블 | 설명 | 주요 삭제 규칙 |
| --- | --- | --- |
| `exercise` | 운동 종목 사전 (기본 제공 + 사용자 추가). 기록 방식(중량×횟수 / 횟수 / 시간)을 가짐 | — |
| `routine` | 루틴. 요일은 비트마스크로 저장 | — |
| `routine_exercise` | 루틴 안의 운동 + 순서 + 기본 세트 + 휴식시간 | routine CASCADE |
| `workout` | 운동 세션. `endTime = null` 이면 진행 중 | routine **SET NULL** (루틴을 지워도 기록은 남음) |
| `workout_exercise` | 세션 안의 운동 | workout CASCADE |
| `workout_set` | 세트(중량 kg, 반복, 시간, 세트 종류, 완료 여부) | workout_exercise CASCADE |
| `personal_record` | 그 세션에서 **새로 세운** PR | workout CASCADE |
| `run` / `run_lap` / `run_location` | 러닝 기록 · Lap · GPS 경로 | run CASCADE |

저장 단위는 항상 **kg / meter** 이고, kg↔lb · km↔mile 변환은 화면에서만 합니다.

### 스키마 버전

| 버전 | 내용 |
| --- | --- |
| v1 | 최초 스키마 (헬스 + 러닝 테이블 전체) |
| v2 | `run.steps` 컬럼 추가 |
| v3 | `workout_set.setType` · `workout_set.durationSeconds` · `exercise.trackingType` 추가. 기존 세트는 본세트, 기본 종목은 이름으로 기록 방식을 채움 |

스키마를 바꿀 때는 `HealthDatabase.MIGRATIONS` 에 마이그레이션을 추가하고
`MigrationTest` 에 케이스를 넣습니다. 마이그레이션이 깨지면 업데이트하는 순간
기존 기록이 사라지기 때문입니다.

---

## 개발 단계

| Phase | 내용 | 상태 |
| --- | --- | --- |
| **Phase 1** | Room DB · 운동 종목 · 루틴 · 운동 진행 · 세트 기록 · 휴식 타이머 · 운동 저장 · PR · 과거 기록 | ✅ 완료 |
| **Phase 2** | GPS 권한 · Foreground Service · 러닝 기록 · 거리/페이스 · 자동 Lap · 경로 · 러닝 저장 | ✅ 완료 |
| Phase 3 | 캘린더 · 종목별 성장 그래프 · 종목별 전체 이력 | ✅ v0.6.0 (주/월 통계는 예정) |
| Phase 4 | Health Connect · UI/UX 개선 | ✅ Health Connect v0.10.0 |

Phase 사이에, 다른 운동 앱과 비교해 빠져 있던 것 중 개인 앱에 꼭 필요한
항목을 우선순위대로 채웠습니다(v0.4.0). 남은 목록은
[docs/ROADMAP.md](docs/ROADMAP.md) 에 있습니다.

| 항목 | 상태 |
| --- | --- |
| 백업 / 복원 · CSV 내보내기 | ✅ v0.4.0 |
| 러닝 기록 상세 · 헬스+러닝 통합 기록 목록 | ✅ v0.4.0 |
| 세트 타입(워밍업 구분) | ✅ v0.4.0 |
| 시간·횟수 기반 운동 | ✅ v0.4.0 |
| 루틴 템플릿 5종 | ✅ v0.4.1 |
| 캘린더 · 종목별 성장 그래프 · 종목별 전체 이력 | ✅ v0.6.0 |
| 러닝 자동 일시정지 · 진동 안내 · 슈퍼셋 · 자동 백업 | ✅ v0.9.x |
| 종목 296개 · 자세 영상 링크 · GPS 필터 · Health Connect | ✅ v0.10.0 |
| 러닝 음성 안내 · 원판 계산기 | ⬜ 예정 |

각 Phase 가 끝날 때마다 앱은 항상 실행 가능한 상태를 유지합니다.
러닝 관련 테이블은 마이그레이션을 줄이기 위해 스키마 v1 에 미리 포함했습니다.

> 저장된 러닝은 **기록 탭**과 홈 화면의 "최근 러닝 기록"에서 열어 볼 수 있습니다.
> 기록 탭은 목록 · 캘린더 · 종목 세 가지로 볼 수 있습니다. 종목을 누르면 성장 그래프와 전체 기록이 나옵니다.

---

## 실행 방법

1. Android Studio(Ladybug 이상)로 프로젝트를 엽니다.
2. `local.properties` 의 `sdk.dir` 이 로컬 Android SDK 경로를 가리키는지 확인합니다.
3. Android 8.0(API 26) 이상 기기 또는 에뮬레이터를 연결합니다.
4. `Run ▶` 또는 터미널에서:

```bash
./gradlew :app:installDebug
```

APK 만 만들려면:

```bash
./gradlew :app:assembleDebug     # app/build/outputs/apk/debug/app-debug.apk
```

### 릴리즈 APK

기기에 설치해서 쓰려면 서명된 릴리즈 APK 가 필요합니다.
키스토어 준비부터 서명 검증까지의 전체 과정과 실제 빌드 기록은
**[docs/RELEASE.md](docs/RELEASE.md)** 에 정리해 두었습니다.

```bash
./gradlew clean :app:testDebugUnitTest :app:lintRelease :app:assembleRelease
# -> app/build/outputs/apk/release/app-release.apk
```

버전별 변경 내용은 [CHANGELOG.md](CHANGELOG.md) 를 참고하세요.

---

## 테스트 방법

```bash
./gradlew :app:testDebugUnitTest      # 단위 테스트 (Robolectric 포함, 기기 불필요)
./gradlew :app:lintDebug              # 정적 분석
```

테스트 리포트: `app/build/reports/tests/testDebugUnitTest/index.html`

| 테스트 | 확인하는 것 |
| --- | --- |
| `OneRepMaxTest` | Epley 1RM, 세트 볼륨 계산 |
| `FormattersTest` | 시간 · 중량 · 거리 · 페이스 표기, 단위 왕복 변환 |
| `PersonalRecordCalculatorTest` | 최고 중량 / 최고 볼륨 / 예상 1RM PR 판정 |
| `DayMaskTest` | 루틴 요일 비트마스크 변환 |
| `WorkoutRepositoryTest` | 인메모리 Room 으로 "시작 → 기록 → 종료" 전체 흐름 |
| `RoutineRepositoryTest` | 루틴 순서 유지, 요일별 조회, 수정 시 정렬 보존 |
| `ExerciseSeedTest` | 첫 실행 시 기본 종목 시드 |
| `GeoUtilsTest` | Haversine 거리, 페이스, 칼로리 추정 |
| `RunMetricsAccumulatorTest` | 거리 누적, GPS 노이즈 제거, 자동 Lap, 일시정지, 최고 페이스 |
| `RunRepositoryTest` | 러닝 증분 저장, 걸음 수·케이던스, 개인 기록 판정 |
| `MigrationTest` | 옛 버전 DB 를 최신 스키마로 올려도 기록이 남는지 |

### 손으로 확인해 볼 시나리오

1. 헬스 탭 → **루틴 만들기** → 이름 입력 → 종목 추가 → 순서 변경(↑ ↓, 종목의 ⋮ 메뉴에서 슈퍼셋 · 빼기) → 저장.
   이름이나 종목을 비워 두고 저장을 눌러, 무엇이 빠졌는지 빨간 글씨로 알려 주는지도 확인
2. 루틴의 **운동 시작** → 세트 완료 → 휴식 타이머가 자동으로 뜨는지 확인. 처음 뜰 때 알림 허용을 이유와 함께 묻는지,
   숫자 입력으로 키보드가 올라와 있을 때는 아래 막대 대신 위쪽에 "휴식 1:30" 칩이 뜨는지(누르면 키보드가 닫힙니다)
3. 세트 번호(1, 2, …)를 누르면 세트 종류와 "세트 삭제"가 메뉴로 열리는지. 횟수를 비운 채 ✓ 를 누르면 그 칸으로 커서가
   가는지. 360dp 폭 폰이나 글자 크기 최대에서 중량 "102.5" 가 칸 안에 다 보이는지
4. 운동 중 폰의 **뒤로 가기** → "계속하기 / 나중에 이어하기 / 운동 종료" 중에서 고르는지. "나중에 이어하기"로 나간 뒤 홈이나
   헬스 탭의 "이어하기"로 돌아와 기록이 그대로인지
5. **운동 종료** → 총 볼륨 / 세트 수 / 새 PR 확인 → 메모를 쓰고 아래에 고정된 **완료**
6. 같은 루틴을 **다시 시작** → 지난 중량·횟수가 기본값으로 채워져 있는지, 입력칸에 "지난번" 값이 흐리게 보이는지 확인
7. 앱을 강제 종료한 뒤 다시 실행 → 홈에 **이어하기** 카드가 뜨는지 확인
8. 기록 탭 → 기록 선택 → 세트 수정 · 메모 수정 · 삭제

러닝(Phase 2, **실제 기기 권장** — 에뮬레이터는 위치를 모의 주입해야 합니다):

9. 러닝 탭 → 위치 권한 허용 → GPS 준비됨 확인
10. 모드 선택(자유 / 목표 거리 / 목표 시간) → **러닝 시작**
11. 걷거나 달리면서 거리·현재 페이스가 갱신되는지 확인
12. **화면을 끄고** 몇 분 뒤 다시 켜기 → 시간과 거리가 계속 쌓였는지 확인
13. 일시정지 → 자리를 옮긴 뒤 계속 → 옮긴 거리가 더해지지 않고 경로가 끊겼는지 확인
14. 1km 를 넘기면 Lap 이 자동으로 생기는지 확인
15. 우측 상단 **숫자 | 지도** 스위치에서 **지도** → 지도 위에 달린 경로가 따라 그려지는지 확인.
    지도를 손으로 옮기면 따라가기가 멈추고 **현재 위치** 버튼이 뜨는지, 누르면 돌아오는지 확인.
    **숫자**로 갔다가 **지도**로 돌아와도 확대한 정도와 보던 자리가 그대로인지, 앱을 나갔다 돌아오면 지도가 아니라
    **숫자** 화면이 먼저 나오는지 확인
16. 걸음 수와 케이던스가 올라가는지 확인(걸음 센서가 있는 기기)
17. 종료 → 결과 화면에서 지도·Lap·걸음·칼로리·개인기록 확인 → 메모 후 **완료**
18. 목표 거리/시간 모드로 시작해 목표에 도달하면 자동으로 종료되는지 확인

> 에뮬레이터에서는 Extended Controls → Location 에서 GPX/KML 경로를 재생하면
> 실제 이동과 비슷하게 테스트할 수 있습니다.
