# 걸고 (Geolgo) — Android 앱

새끼손가락 걸고, 토큰 걸고. 보호자와 자녀가 함께 서명한 약속으로 앱 사용 시간을 토큰으로 관리하는 앱입니다.
소프트웨어공학 1조 프로젝트 — 공통문서 v1.15 · 프로토타입 v3 기준 구현.

- 언어/화면: Kotlin 2.0 + Jetpack Compose (Material 3)
- 최소 Android 8.0 (API 26), 목표 API 34
- 저장: **기기 안 저장**(기본) 또는 **Firebase Firestore**(설정 파일을 넣으면 자동 전환)

---

## 1. 실행하기 (Android Studio)

1. Android Studio(최신 안정판)에서 **File → Open** → 이 폴더(`gelgo-android`) 선택
2. Gradle 동기화가 끝날 때까지 기다림 (처음엔 몇 분 걸림, 인터넷 필요)
3. 실기기(USB 디버깅) 또는 에뮬레이터를 고르고 ▶ Run

처음 화면에서 이름을 넣고 시작하면 됩니다. 기기 안 저장 모드에서는 한 폰에서 **설정(톱니바퀴) → 화면 바꾸기**로
보호자/자녀 화면을 오가며 시연할 수 있습니다.

### 단위 시험

```
./gradlew test
```

`app/src/test/.../FamilyCommandsTest.kt` — 업무 규칙 13개(중복 차감 0건, 음수 잔액 0건, 50% 선지급, 24시간 자동 지급,
체험 주 3회, 보상 반환, 약속 양쪽 서명 등).

---

## 2. 두 폰 동기화 (Firebase, 선택)

1. [Firebase 콘솔](https://console.firebase.google.com)에서 프로젝트 만들기
2. **Android 앱 추가** → 패키지 이름 `com.gelgo.app` → `google-services.json` 다운로드
3. 파일을 **`app/google-services.json`** 에 넣기
4. Firebase 콘솔 → **Firestore Database 만들기 → 테스트 모드로 시작**
5. 다시 빌드·설치

이제 시작 화면에서 보호자폰은 **보호자로 시작하기(가족 만들기)** → 6자리 초대 코드가 나오고,
자녀폰은 **자녀로 시작하기(초대 코드 입력)** 로 연결합니다.

> 과목 프로젝트라 로그인·보안 규칙 없이 테스트 모드로 씁니다. 테스트 모드는 30일 뒤 막히니 시연 전에 날짜를 확인하세요.

Firestore 구조:

| 경로 | 내용 |
|---|---|
| `families/{familyId}` | 가족 상태 문서 하나(약정 버전·토큰 거래·사용 기록·공부 인증·보상·교환·구독) |
| `families/{familyId}/photos/{인증ID}` | 공부 인증 사진(JPEG, 긴 변 720px) |
| `invites/{초대코드}` | 초대 코드 → familyId |

---

## 3. 자녀폰을 관리 기기로 설정 (앱 감지·차단)

자녀 화면 → 설정 → **이 폰을 자녀 관리 기기로**

| 권한 | 왜 필요한가 |
|---|---|
| ① 사용정보 접근 | 지금 켜진 앱 감지 (UsageStatsManager) |
| ② 다른 앱 위에 표시 | 잠금 화면·3초 고민 화면을 다른 앱 위에 띄움 |
| 알림 | 잔액 20%·10% 경고, 감시 중 표시 |

권한을 켜고 **감시 켜기**를 누르면 포그라운드 서비스가 돌기 시작합니다.

- 1초마다 지금 켜진 앱 확인 → 약속에 있는 앱이면 `앱 배수 × 시간대 배수 ÷ 60` 토큰을 쌓음
- 1분마다 사용 기록 한 묶음을 저장(오프라인 큐 경유, 묶음 ID로 중복 차감 방지)
- 유료 배수 앱을 새로 열면 "3초만 생각해요" 화면
- 잔액이 0이면 잠금 화면 (112 · 119 · 보호자 전화는 항상 가능)
- 약속에 없는 앱, 전화·설정·홈 화면은 감시하지 않음

기본 약속의 앱: 유튜브 ×2, 인스타그램 ×3, 카카오톡 ×1, 브롤스타즈 ×2, 네이버 웹툰 ×1, 듀오링고 무료.
약속 화면에서 자녀폰에 설치된 앱을 추가할 수 있습니다.

> 일반 Play 설치 앱은 다른 앱을 OS 수준에서 정지시킬 수 없어서(PoC 명세 B항) 잠금 화면을 위에 띄우는 방식입니다.
> 제조사별 배터리 최적화가 서비스를 멈출 수 있으니, 시연 기기에서는 걸고를 배터리 최적화 예외로 두세요.

---

## 4. 시연 도구 (설정 → 시연 도구)

| 도구 | 쓰임 |
|---|---|
| 가상 시각 | 밤(×2) 같은 시간대 배수를 바로 보여 줌 |
| 토큰 +10 / +50 / 6으로 / 0으로 | 잔액 경고·잠금 화면 시연 |
| 가상 사용 10분 기록 | 실제 앱 없이 차감·사용 기록 확인 |
| AI 확인 횟수 초기화 | 체험 주 3회 다시 쓰기 |
| 24시간 지났다고 치기 | D-162 자동 지급 바로 실행 |
| 잠금 화면 바로 보기 | 잠금 화면 확인 |
| 공부 화면 "+10분" | 스톱워치 건너뛰기 |

---

## 5. 코드 구조

```
app/src/main/java/com/gelgo/app/
├─ GelgoApplication.kt   앱 시작 시 AppContainer 초기화
├─ domain/   업무 규칙 (Android 의존 없음)
│   ├─ Model.kt            ERD v6.0 엔티티 (토큰 거래·약정 버전·합의 요청·서명 기록·사용 기록·인증 제출·보상·교환·구독)
│   ├─ Ledger.kt           LedgerMath(잔액=거래 합계), TimeKeys, Signatures(SHA-256), Defaults
│   ├─ FamilyCommands.kt   모든 상태 변경 규칙 (순수 함수)
│   ├─ HomeworkReview.kt   [전략] AI 검토 / 부모 검토
│   ├─ AsyncJobWorker.kt   AI 판독, 24시간 자동 지급, 하루 기본 토큰
│   └─ Ports.kt            포트 인터페이스 + [브리지] TokenLedger
├─ infra/    기반 계층
│   ├─ LocalFamilyStore.kt / FirestoreFamilyStore.kt   [브리지 구현]
│   ├─ Adapters.kt         [어댑터] FakeVisionJudge, FakePayment, AndroidUsageStats
│   ├─ Singletons.kt       [싱글톤] OfflineEventQueue, LocalPolicyCache / SessionStore
│   ├─ ServiceFactory.kt   [추상 팩토리] ProductionFactory / StubFactory, AppContainer
│   └─ JsonCodec.kt        JSON ↔ Firestore 맵
├─ device/   UsageMonitorService, LockActivity, PauseActivity, 권한·알림
└─ ui/       Compose 화면, GelgoViewModel, 달토(마스코트), 테마
```

UC 대응: UC-01·02(시작 화면 간소화) · UC-03(약속) · UC-04(관리 기기 설정) · UC-05(공부) · UC-06(칭찬 토큰) ·
UC-07(감시 서비스) · UC-08(사용 기록) · UC-09(보상 마켓) · UC-10(구독 상태, 결제는 가짜).

이번 범위에서 뺀 것: 카카오·구글 로그인, 실제 결제·Vision LLM(가짜 어댑터), FCM 푸시(대신 Firestore 실시간 구독),
우회 감지, 동의 기록 화면, 위기관리 서버, 탈퇴.
