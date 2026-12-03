# 걸고 (Geolgo) — Android 앱

## 화면 미리보기

<table><tr><td width="240" valign="top"><img src="docs/screenshots/start.jpg" width="220"></td><td valign="middle"><b>새끼손가락 걸고, 토큰 걸고!</b><br><br>보호자와 자녀가 함께 서명한 약속으로<br>앱 사용 시간을 토큰으로 관리하는 앱이에요.<br>귀여운 마스코트 핑키와 함께 약속을 지켜 보세요.</td></tr></table>

새끼손가락 걸고, 토큰 걸고. 보호자와 자녀가 함께 서명한 약속으로 앱 사용 시간을 토큰으로 관리하는 앱입니다.
소프트웨어공학 1조 프로젝트 — **제출본 v26 · ERD v6.1 · 요구 44개 체계 · 앱구현 기준서 v1.1** 기준, 핵심 6기능 구현.
구현 · 테스트 문서는 [`docs/00_시작_여기부터.md`](docs/00_시작_여기부터.md) 부터.

- 언어/화면: Kotlin 2.0 + Jetpack Compose (Material 3)
- 최소 Android 8.0 (API 26), 목표 API 34
- 저장: **기기 안 저장**(기본) 또는 **Firebase Firestore**(설정 파일을 넣으면 자동 전환)

---

## 1. 실행하기 (Android Studio)

1. Android Studio(최신 안정판)에서 **File → Open** → 이 폴더(`gelgo-android`) 선택
2. Gradle 동기화가 끝날 때까지 기다림 (처음엔 몇 분 걸림, 인터넷 필요)
3. 실기기(USB 디버깅) 또는 에뮬레이터를 고르고 ▶ Run

처음 화면에서 이름을 넣고 시작하면 됩니다. 기기 안 저장 모드에서는 한 폰에서 **설정(톱니바퀴) → 화면 바꾸기**로
보호자/자녀 화면을 오가며 시연할 수 있습니다. **시연 도구는 debug 빌드에서만 보입니다**(원장 불변식 보호).

### 단위 시험

```
./gradlew test
```

| 파일 | 건수 | 내용 |
|---|---:|---|
| `app/src/test/.../domain/FamilyCommandsTest.kt` | 28 | 원장 불변식 · 기능 1~6 수용 기준 (시험 이름 앞에 기준서 번호) |
| `app/src/test/.../service/ServicesTest.kt` | 11 | «control» 서비스 흐름 · 부모 DTO에 앱 이름 없음 · AI 30초 제한 · 서버 시계 |

---

## 2. 두 폰 동기화 (Firebase, 선택)

1. [Firebase 콘솔](https://console.firebase.google.com)에서 프로젝트 만들기
2. **Android 앱 추가** → 패키지 이름 `com.geolgo.app` → `google-services.json` 다운로드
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

## 3. 관리 기기 등록 (UC-04 · 앱 감지·차단)

1. **보호자 홈 → 관리 기기 등록 시작** (부모만 시작할 수 있음, D-170)
2. 자녀 폰 걸고 → 설정에서 권한 3개 허용 → **감시 켜기**

| 권한 | 왜 필요한가 |
|---|---|
| ① 사용 정보 접근 | 지금 켜진 앱 감지 (UsageStatsManager), 화면 꺼짐 = 사용 없음 |
| ② 접근성 | 앱 전환 즉시 감지(3초 이내) · 차단 시 홈 강제 복귀. 화면 내용은 읽지 않음 |
| ③ 다른 앱 위에 표시 | 3초 고뇌 팝업 · 잔액 경고 · 차단 화면 |

기기 관리자 권한은 받지 않습니다(우회 감지는 범위 밖). 권한 3개가 모두 허용되면 보호자 화면에 "등록 완료"가 뜹니다.

- 1초마다 지금 켜진 앱 확인 → 약속에 있는 앱이면 `앱 배수 × 시간대 배수 ÷ 60` 토큰을 잠정 누적
- 1분마다 사용 기록 한 묶음을 오프라인 큐 → `UsageService.receiveBatch` 로 확정 정산 (배치 키로 중복 차감 방지)
- 앱 배수 ×2 이상 앱을 새로 열면 "잠깐! 정말 열까?" 3초 팝업
- 잔액 **1~3토큰이면 경고**, **0 이하면 홈 복귀 + 차단 화면** (112 · 119 · 보호자 전화는 항상 가능), 결과는 `osResult` 로 기록
- 약속에 없는 앱, 전화·설정·홈 화면은 감시하지 않음

> 일반 Play 설치 앱은 다른 앱을 OS 수준에서 정지시킬 수 없어서(PoC 명세 B-3) 접근성 홈 복귀 + 차단 화면 방식입니다.
> 제조사별 배터리 최적화가 서비스를 멈출 수 있으니, 시연 기기에서는 걸고를 배터리 최적화 예외로 두세요.

## 4. 시연 도구 (설정 → 시연 도구, debug 빌드에서만)

| 도구 | 쓰임 |
|---|---|
| 가상 시각 | 밤(×2) 같은 시간대 배수를 바로 보여 줌 |
| 토큰 +10 / +50 / 6으로 / 0으로 | 잔액 경고(3 이하)·차단 화면 시연 |
| 가상 사용 10분 기록 | 실제 앱 없이 차감·사용 기록 확인 |
| AI 확인 횟수 초기화 | 체험 주 3회 다시 쓰기 |
| 24시간 지났다고 치기 | 자동 지급 바로 실행 (D-162 · D-168) |
| 잠금 화면 바로 보기 | 잠금 화면 확인 |
| 공부 화면 "+10분" | 스톱워치 건너뛰기 |

---

## 5. 코드 구조 (제출본 v26 계층 그대로)

```
app/src/main/java/com/geolgo/app/
├─ ui/        Compose 화면 · GelgoViewModel — service 만 부른다
├─ service/   «control» 서비스: PolicyService · ApprovalService · UsageService · UsageQueryService ·
│             HomeworkService · TokenGrantService · DeviceControlService · DeviceManagementService ·
│             RewardService · SubscriptionService · FamilyLinkService
├─ domain/    도메인 모델(ERD v6.1) · 규칙(FamilyCommands) · [전략] 검토 · [브리지] TokenLedger ·
│             AsyncJobWorker · 포트 — android · firebase · 다른 계층 import 금지
├─ infra/     [브리지 구현자] LocalFamilyStore · FirestoreFamilyStore(서버 시각 보정) ·
│             [어댑터] LLMReviewAdapter(stripExif) · AndroidUsageStatsAdapter · 결제 · 푸시 ·
│             [싱글톤] OfflineEventQueue · LocalPolicyCache · [추상 팩토리] ExternalServiceFactory
└─ device/    UsageMonitorService · GelgoAccessibilityService · BlockController ·
              차단 화면 · 3초 팝업 · 경고 팝업 · 권한
```

UC 대응: UC-01·02(시작 화면 간소화) · UC-03(약속) · UC-04(관리 기기 등록) · UC-05(공부) · UC-06(추가 토큰, 사유 필수) ·
UC-07(감시 서비스) · UC-08(사용 기록 · 부모는 전체 시간만) · UC-09(보상 마켓 · 수령 확인) · UC-10(구독 상태, 결제는 가짜).

이번 범위에서 뺀 것: 카카오·구글 로그인, 실제 결제·Vision LLM(가짜 어댑터), FCM 푸시(대신 Firestore 실시간 구독),
우회 감지 · 기기 관리자 권한, 숏폼 분리 감지, 강제 집중 모드, 동의 기록 화면, 위기관리 서버, 탈퇴.
