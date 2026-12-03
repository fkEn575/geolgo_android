import sys; sys.path.insert(0,'/home/claude/scripts')
from seq23 import seq
O='/home/claude/v23/'
# UC-05
P=[('c','자녀','actor',0),('ca','ChildApp','b',0),('hs','HomeworkService','b',0),('sb','submission:\nHomeworkSubmission','b',0),
   ('sub','subscription:\nSubscription','b',0),('ctx',':HomeworkReview\nContext','b',1),('wk',':AsyncJobWorker','b',1),('llm',':LLMReview\nAdapter','b',1),('led',':TokenLedger','b',1),
   ('pa','ParentApp','b',0),('p','부모','actor',0)]
S=[('m','c','ca','숙제 사진 제출','s',0),('m','ca','hs','submitHomework(id, images)','s',0),('m','hs','sb','«create» (T 고정)','create',0),
   ('m','hs','ctx','requestReview(submissionId)','s',1),('m','ctx','sub','canUseLLM(now)','s',1),
   ('alt','opt','canUseLLM = true','ctx','led',1),('m','ctx','wk','enqueue(job)','s',1),('m','wk','llm','judge(image)','s',1),('self','llm','stripExif(image)',1),
   ('m','llm','wk','PASS / FAIL (30초 제한)','ret',1),('m','wk','ctx','onResult(result)','s',1),('end',),
   ('alt','alt','PASS','hs','led',1),('m','ctx','led','postOnce(+A, key)','s',1),('m','ctx','sb','markAdvancePaid(A)','s',1),
   ('else','FAIL ∨ 30초 초과 ∨ LLM 자격 없음'),('m','ctx','sb','markParentReview()  (A = 0)','s',1),('end',),
   ('m','hs','pa','검토 요청 알림','s',0),
   ('alt','alt','24시간 안에 부모 결정','hs','p',0),('m','p','pa','승인 / 거부','s',0),('m','pa','hs','recordParentDecision(id, decision)','s',0),
   ('alt','alt','승인','hs','led',1),('m','hs','led','postOnce(+(T − A), key)','s',1),('m','hs','sb','approve()','s',1),
   ('else','거부'),('m','hs','led','postOnce(−A, key)','s',1),('m','hs','sb','reject(reason)','s',1),('end',),
   ('else','24시간 동안 결정 없음 (서버 시각)'),('self','wk','autoPayOnTimeout(id)',1),('m','wk','led','postOnce(+(T − A), key)','s',1),('m','wk','sb','autoPay(AUTO_24H)','s',1),('end',),
   ('m','hs','ca','처리 결과','ret',0)]
print('05',seq(P,S,O+'SQ05.png',W=2950,gap=40))
# UC-03
P=[('p','부모','actor',0),('pa','ParentApp','b',0),('ps','PolicyService','b',0),('ap','ApprovalService','b',0),('rq','request:\nApprovalRequest','b',0),
   ('av','agreement:\nAgreementVersion','b',0),('push',':PushAdapter','b',1),('ca','ChildApp','b',0),('c','자녀','actor',0)]
S=[('m','p','pa','규칙 제안 (기본 토큰 · 배수)','s',0),('m','pa','ps','proposeRule(childId, rules)','s',0),('m','ps','rq','«create»','create',0),
   ('m','ps','push','send(자녀, 합의 요청)','s',1),('m','push','ca','푸시 알림','s',1),
   ('m','p','pa','확인 · 서명','s',0),('m','pa','ap','approve(requestId, version, signature)','s',0),('m','c','ca','확인 · 서명','s',0),('m','ca','ap','approve(requestId, version, signature)','s',0),
   ('m','ap','rq','isFullyApproved()','s',1),
   ('alt','alt','부모 · 자녀 모두 서명','ap','push',0),('m','ap','av','«create» 새 버전 (불변)','create',0),('m','ap','push','send(양쪽, 확정)','s',1),
   ('else','한쪽 거부'),('m','ap','rq','close(거부)','s',0),('end',)]
print('03',seq(P,S,O+'SQ03.png'))
# UC-07
P=[('os','Android OS','b',0),('ad',':AndroidUsage\nStatsAdapter','b',1),('ca','ChildApp','b',0),('q',':OfflineEventQueue','b',1),('us','UsageService','b',0),
   ('av','agreement:\nAgreementVersion','b',0),('led',':TokenLedger','b',1),('dc','DeviceControl\nService','b',0)]
S=[('m','ca','ad','getUsageEvents(1분)','s',1),('m','ad','os','queryEvents()','s',1),
   ('alt','alt','오프라인','ca','us',1),('m','ca','q','enqueue(events, key)','s',1),('m','q','us','연결 복구 시 flush()','s',1),
   ('else','온라인'),('m','ca','us','receiveBatch(events)','s',0),('end',),
   ('m','us','av','getMultiplier(app, time)','s',0),('m','us','led','postOnce(−차감, key)','s',1),('m','led','us','잔액','ret',1),
   ('alt','alt','잔액 1~3','os','dc',0),('m','us','ca','경고 표시','s',0),
   ('else','잔액 0'),('m','us','dc','requestBlock(childId)','s',0),('m','dc','ad','sendBlockCommand(deviceId)','s',1),('m','ad','os','앱 차단','s',1),('end',)]
print('07',seq(P,S,O+'SQ07.png'))
# UC-09
P=[('c','자녀','actor',0),('ca','ChildApp','b',0),('rs','RewardService','b',0),('rd','redemption:\nRewardRedemption','b',0),('led',':TokenLedger','b',1),
   ('pa','ParentApp','b',0),('p','부모','actor',0)]
S=[('m','c','ca','보상 신청','s',0),('m','ca','rs','requestRedemption(childId, rewardId, key)','s',0),('m','rs','led','isKeyUsed(key)','s',1),
   ('alt','alt','이미 처리된 키','ca','led',1),('m','rs','ca','기존 결과 반환 (중복 차감 없음)','ret',1),
   ('else','처음 요청'),('m','rs','led','postOnce(−가격, key)','s',1),('m','rs','rd','«create»','create',0),('end',),
   ('m','rs','pa','제공 요청 알림','s',0),('m','p','pa','제공함 / 거부','s',0),
   ('alt','alt','제공함','c','p',0),('m','pa','rs','reportProvided(id)','s',0),('m','c','ca','수령 확인','s',0),('m','ca','rs','confirmReceipt(id)','s',0),('m','rs','rd','complete()','s',0),
   ('else','거부'),('m','rs','led','postOnce(+가격 환불, key)','s',1),('end',)]
print('09',seq(P,S,O+'SQ09.png'))
# UC-02
P=[('p','부모','actor',0),('pa','ParentApp','b',0),('fs','FamilyLinkService','b',0),('iv','invite:\nFamilyInvite','b',0),('lk','link:\nFamilyLink','b',0),('ca','ChildApp','b',0),('c','자녀','actor',0)]
S=[('m','p','pa','초대 코드 만들기','s',0),('m','pa','fs','issueInvite(parentId)','s',0),('m','fs','iv','«create»','create',0),('m','fs','pa','코드 · QR','ret',0),
   ('m','c','ca','QR 촬영 또는 코드 입력','s',0),('m','ca','fs','redeemInvite(code, childId)','s',0),('m','fs','iv','isValid(now)','s',0),
   ('alt','alt','유효','pa','c',0),('m','fs','lk','«create» activate()','create',0),('m','fs','ca','연결 완료','ret',0),('m','fs','pa','연결 알림','s',0),
   ('else','만료 ∨ 틀린 코드'),('m','fs','ca','오류 안내','ret',0),('end',)]
print('02',seq(P,S,O+'SQ02.png'))
# UC-01
P=[('m','회원','actor',0),('app',':App','b',0),('as','AuthService','b',0),('la',':LoginAdapter','b',1),('so','소셜 로그인','b',0),('ac','account:\nUserAccount','b',0)]
S=[('m','m','app','카카오 · 구글 로그인','s',0),('m','app','as','login(provider, credential)','s',0),('m','as','la','verify(provider, credential)','s',1),
   ('m','la','so','토큰 검증','s',1),('m','so','la','본인 확인 결과','ret',1),
   ('alt','alt','처음 가입','app','ac',0),('m','as','ac','«create» (역할 선택)','create',0),('m','as','app','만 14세 미만이면 보호자 동의 요청','ret',0),
   ('else','기존 회원'),('m','as','ac','getRole()','s',0),
   ('else','인증 실패'),('m','as','app','다시 로그인 안내','ret',0),('end',),
   ('m','as','app','역할별 홈 화면 (성공 시)','ret',0)]
print('01',seq(P,S,O+'SQ01.png'))
# UC-04
P=[('p','부모','actor',0),('pa','ParentApp','b',0),('dm','DeviceManagement\nService','b',0),('dv','device:\nManagedDevice','b',0),('ca','ChildApp','b',0),('os','Android OS','b',0)]
S=[('m','p','pa','관리 기기 등록 (자녀 · 기기 선택)','s',0),('m','pa','dm','registerDevice(childId, deviceId)','s',0),('m','dm','dv','«create» (대기)','create',0),
   ('m','dm','ca','권한 허용 요청','s',0),('m','ca','os','사용 정보 · 접근성 권한 요청','s',0),
   ('alt','alt','권한 허용','pa','os',0),('m','os','ca','허용','ret',0),('m','ca','dm','reportPermission(deviceId, 허용)','s',0),('m','dm','dv','activate()','s',0),('m','dm','pa','등록 완료','ret',0),
   ('else','권한 거부'),('m','os','ca','거부','ret',0),('m','dm','pa','등록 대기 알림','ret',0),('end',)]
print('04',seq(P,S,O+'SQ04.png'))
# UC-06
P=[('p','부모','actor',0),('pa','ParentApp','b',0),('tg','TokenGrantService','b',0),('led',':TokenLedger','b',1),('tx','txn:\nTokenTransaction','b',0),('push',':PushAdapter','b',1),('ca','ChildApp','b',0)]
S=[('m','p','pa','토큰 · 사유 입력 후 확인','s',0),('m','pa','tg','grant(childId, amount, reason, key)','s',0),
   ('alt','alt','사유 없음','pa','ca',0),('m','tg','pa','지급 불가 안내','ret',0),
   ('else','정상'),('m','tg','led','postOnce(+amount, key)','s',1),('m','led','tx','«create» (같은 키면 생략)','create',1),
   ('m','tg','push','send(자녀, 지급 알림)','s',1),('m','push','ca','푸시 알림','s',1),('m','tg','pa','지급 완료','ret',0),('end',)]
print('06',seq(P,S,O+'SQ06.png'))
# UC-08
P=[('m','회원','actor',0),('app',':App','b',0),('uq','UsageQueryService','b',0),('tx','txn:\nTokenTransaction','b',0),('ur','usage:\nUsageRecord','b',0)]
S=[('m','m','app','사용 현황 화면 열기','s',0),('m','app','uq','getUsageReport(childId, period)','s',0),
   ('m','uq','tx','findByPeriod(childId, from, to)','s',0),('m','uq','ur','findByPeriod(childId, from, to)','s',0),
   ('alt','alt','자녀','m','ur',0),('m','uq','app','잔액 · 앱별 기록 · 7일 그래프','ret',0),
   ('else','부모'),('m','uq','app','잔액 · 전체 사용 시간만 (앱별 비공개)','ret',0),('end',)]
print('08',seq(P,S,O+'SQ08.png'))
# UC-10
P=[('p','부모','actor',0),('pa','ParentApp','b',0),('ss','SubscriptionService','b',0),('sb','subscription:\nSubscription','b',0),('ad',':PaymentVerification\nAdapter','b',1),('gp','외부 결제\n(Google Play)','b',0)]
S=[('m','p','pa','유료 구독 선택','s',0),('m','pa','gp','결제 요청','s',0),('m','gp','pa','결제 토큰','ret',0),
   ('m','pa','ss','purchase(parentId, purchaseToken)','s',0),('m','ss','ad','verifyAttempt(attemptId, token)','s',1),('m','ad','gp','영수증 검증','s',1),('m','gp','ad','검증 결과','ret',1),
   ('alt','alt','검증 성공','pa','gp',0),('m','ss','sb','activate(until)','s',0),('m','ss','pa','유료 활성 (LLM 무제한)','ret',0),
   ('else','결제 · 검증 실패'),('m','ss','pa','실패 안내 · 이전 상태 유지','ret',0),('end',)]
print('10',seq(P,S,O+'SQ10.png'))
