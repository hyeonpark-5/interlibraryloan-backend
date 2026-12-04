# 상호대차 상태 전환표 (2026-11-27 기준)

원본은 사용자의 노션 요구사항 정의서다. 노션이 바뀌면 이 파일도 같이 고친다.

## 0. 코드 위치

| 내용 | 코드 |
|---|---|
| 요청 전환표 (2절) | `domain.loanrequest.policy.LoanRequestStateMachine` |
| 관계 (1절) | `domain.loanrequest.type.ActorRelation` (값), `domain.loanrequest.policy.ActorRelationResolver` (가르는 규칙), `domain.loanrequest.service.ActorRelationService` (DB에서 사실을 읽어 넘김) |
| 자료 전환표 (3절) | `domain.book.policy.ItemStatusTransitions`, 사건 이름은 `domain.book.type.ItemEvent` |
| 취소 사유 (4절) | `domain.loanrequest.type.CancelReasonCode` (동작), cancel_reason 테이블 (표시 문구) |
| 진행 중 기준 (5절) | `domain.loanrequest.type.LoanRequestStatus`의 `isPatronActive()`, `isItemActive()` |
| 이용자 표시 단계 (6절) | `domain.loanrequest.type.PatronStage` |

신청은 `request()`, 발송 불가 확인은 `markUnfulfillable()`, 취소는 `cancel()`, 대출은 `checkOut()`, 반납은 `checkIn()` 전용 메서드를 쓰고, 나머지 행동은 `transit()`을 쓴다.

## 1. 관계 (행위자가 이 요청에서 어느 쪽인가)

| 관계 | 판단 기준 |
|---|---|
| REQUESTER | 행위자 이용자 = 요청의 신청자 |
| FAMILY | 행위자 이용자가 신청자와 같은 가족 그룹의 활성 구성원 |
| BORROWING_LIBRARIAN | 행위자가 사서 또는 도서관 관리자이고 소속 도서관 = 요청관 |
| LENDING_LIBRARIAN | 행위자가 사서 또는 도서관 관리자이고 소속 도서관 = 제공관 |
| RETURN_LIBRARIAN | RETURNED 상태에서 행위자 소속 도서관 = 책을 반납받은 도서관. 이 상태에서는 요청관 사서보다 먼저 판단한다 |
| OTHER_LIBRARIAN | 행위자가 상호대차 참여 도서관의 사서 또는 도서관 관리자이지만, 요청관도 제공관도 아님 |
| SYSTEM | 스케줄러, 배치, 컨슈머 |
| NONE | 위 어디에도 해당하지 않음. 미참여 도서관 직원, 시스템 관리자, 관계없는 이용자 |

시스템 관리자는 어떤 전환도 할 수 없다 (BR-19). 관계는 한 요청에서 한 사람당 하나다.

요청관과 제공관 사서는 소속 도서관이 상호대차 참여를 멈춘 뒤에도 그 관계를 유지한다. 진행 중인 요청을 마무리해야 하기 때문이다. 참여 여부는 OTHER_LIBRARIAN과 NONE을 가를 때만 본다. FAMILY는 사서가 서류를 확인하고 묶어 준 가족 그룹(family_member)으로 판단한다.

## 2. 요청 상태 전환

| 현재 상태 | 행위 | 다음 상태 | 허용 관계 |
|---|---|---|---|
| 시작 | REQUEST (사전 차단 통과, 이용자가 고른 자료 배정) | REQUESTED | REQUESTER |
| REQUESTED | SHIP | SHIPPED | LENDING_LIBRARIAN |
| REQUESTED | CANCEL (PATRON_CANCEL) | CANCELLED | REQUESTER, BORROWING_LIBRARIAN |
| REQUESTED | MARK_UNFULFILLABLE (NOT_ON_SHELF, DAMAGED, NON_CIRCULATING, OTHER) | UNFULFILLABLE | LENDING_LIBRARIAN |
| REQUESTED | CANCEL (NOT_ON_SHELF, DAMAGED, NON_CIRCULATING, OTHER) | CANCELLED | LENDING_LIBRARIAN |
| UNFULFILLABLE | RESUME (책을 다시 찾아 이용자와 협의한 뒤) | REQUESTED | LENDING_LIBRARIAN |
| UNFULFILLABLE | CANCEL (발송 불가 확인 때 기록한 사유) | CANCELLED | REQUESTER, BORROWING_LIBRARIAN, LENDING_LIBRARIAN |
| SHIPPED | ARRIVE | ARRIVED | BORROWING_LIBRARIAN |
| ARRIVED | CHECK_OUT (수령자는 본인 또는 가족) | ON_LOAN | BORROWING_LIBRARIAN |
| ARRIVED | EXPIRE_PICKUP | UNCLAIMED | SYSTEM, BORROWING_LIBRARIAN |
| ON_LOAN | CHECK_IN (요청관이나 다른 참여 도서관에서 반납) | RETURNED | BORROWING_LIBRARIAN, OTHER_LIBRARIAN |
| ON_LOAN | CHECK_IN (제공관에서 반납, 그 자리에서 검수) | COMPLETED | LENDING_LIBRARIAN |
| ON_LOAN | REPORT_LOST | LOST | BORROWING_LIBRARIAN |
| RETURNED | RETURN_SHIP (반납받은 도서관에서 제공관으로) | RETURN_SHIPPED | RETURN_LIBRARIAN |
| UNCLAIMED | RETURN_SHIP (요청관에서 제공관으로) | RETURN_SHIPPED | BORROWING_LIBRARIAN |
| RETURN_SHIPPED | COMPLETE (검수 결과 정상/훼손) | COMPLETED | LENDING_LIBRARIAN |

- 종료 상태: CANCELLED, COMPLETED, LOST
- 발송 기한은 없다. 시스템이 발송 전 요청을 취소하는 일은 없다
- 발송 불가 흐름: 제공관 사서가 서가에 없거나 훼손된 것을 확인하면 사유를 기록하고(MARK_UNFULFILLABLE) 이용자에게 알린다. 민원을 줄이려고 취소는 이용자가 직접 하도록 안내한다. 이용자가 취소하든 사서가 취소하든 기록된 사유로 취소되므로 자료는 그 사유대로 처리된다. 제공관 사서가 REQUESTED에서 사유와 함께 바로 취소하는 길도 남겨 둔다
- 발송 불가 확인만 한 동안에는 자료가 배정된(RESERVED) 채로 남는다. 자료는 취소될 때 사유에 따라 처리한다
- 발송 불가 확인 뒤의 취소는 요청에 담긴 사유를 쓰지 않고 확인 때 기록한 사유를 쓴다. 이용자는 사유를 고르지 않는다
- MARK_UNFULFILLABLE과 CANCEL의 상태 이력에는 사유 코드를 note에 남긴다. 도서관 간 메모는 취소 사유 행에만 둔다 (BR-06)
- 발송 재개: 발송 불가 확인 후 이용자가 취소하기 전에 책을 다시 찾으면, 제공관 사서가 이용자와 협의한 뒤 발송 대기로 되돌린다(RESUME). 기록해 둔 발송 불가 사유 행은 지우고, 확인했다가 되돌린 사실은 상태 이력에 남는다. 자료는 계속 배정된 상태라 손대지 않는다. 발송 불가 확인 상태에서 바로 발송할 수는 없고, 되돌린 뒤 보통의 발송을 한다
- 수령 기한: 도착 확인(ARRIVE) 때 요청관의 정책과 달력으로 계산해 요청에 저장한다. 도착한 다음 날부터 업무일만 센다. 이후 정책이 바뀌어도 저장된 기한은 그대로다
- 알림: 도착 확인(ARRIVE)과 발송 불가 확인(MARK_UNFULFILLABLE)은 트랜잭션이 커밋된 뒤 요청 이벤트(LoanRequestEvent)를 Kafka로 내보낸다. notification 기능이 그 이벤트를 받아 신청자의 알림함에 알림을 한 건 남긴다. 요청 쪽은 알림 기능을 부르지 않는다. 알림은 조금 뒤에 나타나고, 알림을 남기지 못해도 전환은 그대로 남는다. 전환이 거부되거나 되돌려지면 이벤트도 나가지 않는다. 가족에게는 알리지 않는다
- 반납예정일: 대출 처리(CHECK_OUT) 때 제공관(책을 가진 도서관)의 정책과 달력으로 계산해 대출 기록에 저장한다. 실제로 찾아간 날에 달력 날짜로 대출 일수를 더하고, 그날이 휴관일이면 다음 개관일로 민다
- 미수령 처리(EXPIRE_PICKUP)는 수령 기한이 지난 다음 날부터 할 수 있다. 기한 당일까지는 시스템도 사서도 거부된다 (거부 사유 PICKUP_DEADLINE_NOT_PASSED)
- 수령 기한이 지났어도 아직 미수령으로 처리되지 않았다면 대출할 수 있다
- 받는 사람은 신청자 본인이나 가족이다. 대신 받아도 대출 책임은 신청자에게 있다
- 이용 제한 중인 이용자는 책을 받을 수 없다. 이용 제한 중이란 미수령 제한 중이거나, 그 책의 도서관에서 이용 제한 중이거나, 그 책의 도서관 책을 연체하고 아직 반납하지 않은 것이다. 신청을 막는 조건과 같다
- 신청자가 이용 제한 중이면 본인도 가족도 받을 수 없다. REQUESTER_RESTRICTED(422)로 거절한다. 책은 도착 상태로 남고 수령 기한이 지나면 미수령으로 처리된다
- 가족이 대신 받을 때는 그 가족도 탈퇴하지 않았고 이용 제한 중이 아니어야 한다. 걸리면 RECEIVER_NOT_ELIGIBLE(422)로 거절한다
- 이용 제한이 걸린 도서관에서는 다른 도서관 책을 받는 것도 막힌다. 다만 이 시스템에서 책을 받는 곳은 항상 이용자의 소속 도서관이고, 소속 도서관의 책은 상호대차로 빌릴 수 없어 소속 도서관에 제한이 걸리는 일이 없다. 일반 대출을 다루게 되면 이 경우를 막아야 한다
- 표에 없는 전환은 모두 거부한다
- 승인, 수락, 거절 단계는 없다 (BR-03). 연장도 없다 (BR-10)
- 책이 이용자 쪽에 있는 구간은 요청관 사서, 서가와 배송 출발점 쪽은 제공관 사서가 처리한다
- 반납은 상호대차 참여 도서관 어디서나 받는다. 가족이나 다른 사람이 대신 반납해도 된다. 반납받은 도서관은 대출 기록에 남고, 회송은 그 도서관이 제공관으로 바로 보낸다
- 제공관에서 반납받으면 회송할 필요가 없으므로 반납과 검수를 한 번에 하고 바로 완료한다. 이때는 검수 결과(정상, 훼손)가 꼭 있어야 하고, 자료는 그 결과대로 처리한다. 다른 도서관에서 받을 때는 검수하지 않는다
- 부록이 딸린 책은 사서가 부록이 함께 돌아온 것을 확인해야 반납받는다. 확인하지 않으면 거부한다 (거부 사유 ACCESSORY_NOT_CONFIRMED)
- 회송 배송의 출발지는 회송하는 사서의 소속 도서관이다. 반납된 책은 반납받은 도서관, 찾아가지 않은 책은 요청관이 된다
- 완료(COMPLETE)는 검수 결과가 꼭 있어야 하고, 회송 배송을 받은 것으로 기록한다. 검수 결과는 상태 이력의 note에 남긴다
- 분실(LOST)로 끝난 요청은 대출 기록에 반납 시각이 없지만 연체로 보지 않는다. 연체는 대출 중(ON_LOAN)인 요청에서만 따진다. 분실에 따른 변상과 제재는 제재 단계에서 다룬다

## 3. 소장 자료 상태 전환

| 현재 상태 | 행위 | 다음 상태 |
|---|---|---|
| 시작 | 자료 등록 | AVAILABLE |
| AVAILABLE | 자관 대출 (합성 데이터 전용, 기능 없음) | ON_LOAN |
| ON_LOAN | 자관 반납 (합성 데이터 전용) | AVAILABLE |
| AVAILABLE | 상호대차 신청으로 배정 | RESERVED |
| RESERVED | 발송 | LENT_OUT |
| RESERVED | 취소: PATRON_CANCEL | AVAILABLE |
| RESERVED | 취소: NOT_ON_SHELF | MISSING |
| RESERVED | 취소: DAMAGED | DAMAGED |
| RESERVED | 취소: NON_CIRCULATING | AVAILABLE + interlibrary_lendable = false |
| RESERVED | 취소: OTHER | AVAILABLE |
| LENT_OUT | 완료 검수 정상 | AVAILABLE |
| LENT_OUT | 완료 검수 훼손 | DAMAGED |
| LENT_OUT | 요청 분실 | LOST |
| MISSING | 발견 | AVAILABLE |
| DAMAGED | 수리 보냄 | IN_REPAIR |
| IN_REPAIR | 수리 완료 | AVAILABLE |
| DAMAGED, MISSING, LOST | 제적 | WITHDRAWN |

배정 조건: 자료가 AVAILABLE이고, interlibrary_lendable = true이고, 자료 유형이 상호대차 허용이며, 입수일이 신간 제한 기간을 지났다.

## 4. 취소 사유

| 코드 | 고를 수 있는 쪽 | 메모 | 이용자 안내 문구 |
|---|---|---|---|
| PATRON_CANCEL | BORROWER_SIDE (신청자, 요청관 사서) | 선택 | 신청이 취소되었습니다 |
| NOT_ON_SHELF | LENDER | 선택 | 제공 도서관에서 자료를 찾을 수 없어 신청이 취소되었습니다 |
| DAMAGED | LENDER | 선택 | 자료 상태 문제로 제공이 어려워 신청이 취소되었습니다 |
| NON_CIRCULATING | LENDER | 선택 | 상호대차가 제한된 자료로 확인되어 신청이 취소되었습니다 |
| OTHER | LENDER | 필수 | 제공 도서관 사정으로 신청이 취소되었습니다 |

도서관 간 메모는 이용자에게 보내지 않는다 (BR-06). 발송 불가로 끝난 요청은 다른 도서관으로 넘기지 않고, 이용자에게 다른 소장 도서관을 안내한다 (BR-07).

## 5. 진행 중 기준

| 기준 | 상태 | 쓰는 곳 | DB |
|---|---|---|---|
| 이용자 기준 | REQUESTED, UNFULFILLABLE, SHIPPED, ARRIVED, ON_LOAN | 같은 서지 중복 신청 금지 (BR-20), 동시 진행 한도 | ux_loan_request_patron_bib_active |
| 자료 기준 | 종료 상태(CANCELLED, COMPLETED, LOST)가 아닌 전부 | 자료 하나에 진행 중 요청 하나 (BR-04) | ux_loan_request_item_active |

UNFULFILLABLE이 이용자 기준에 들어가는 이유: 같은 도서관의 다른 권으로 다시 신청하려면 먼저 기존 건을 취소해야 한다.

## 6. 이용자 표시 단계

| 이용자 표시 | 내부 상태 |
|---|---|
| 발송 준비 중 | REQUESTED |
| 취소 필요 | UNFULFILLABLE |
| 배송 중 | SHIPPED |
| 수령 대기 | ARRIVED |
| 대출 중 | ON_LOAN |
| 반납 완료 | RETURNED, RETURN_SHIPPED, COMPLETED |
| 취소됨 | CANCELLED (사유 PATRON_CANCEL) |
| 제공 불가 | CANCELLED (그 외 사유) |
| 수령 기한 만료 | UNCLAIMED |
| 분실 | LOST |

## 7. 사전 차단 (신청 시점 검증, BR-01, BR-02, BR-20)

하나라도 걸리면 요청을 만들지 않는다. 요청관에 대출 가능한 같은 서지가 있어도 막지 않는다 (담당자가 재량으로 연락).

- 자료: 이용자가 고른 자료가 배정 가능한 상태가 아님
- 자료 유형: 상호대차 불허 유형, 신간 제한 기간
- 도서관: 요청관 또는 제공관이 상호대차 미참여, 중단 기간
- 이용자: 탈퇴, 동시 진행 한도 초과, 같은 서지 진행 중. 전체 대출 정지(SUSPENDED)는 없앴고 아래의 이용 제한으로 바꿨다
- 연체: 고른 자료의 도서관(제공관)에서 빌린 책이 연체 중. 연체 제한은 연체 도서가 속한 도서관에만 걸리고 다른 도서관 자료는 신청할 수 있다. 반납 전에는 OVERDUE_AT_LENDING_LIBRARY로 막힌다
- 이용 제한: 연체한 책을 반납하면 연체한 날수(반납한 날 빼기 반납예정일, 달력 날수)만큼 그 책의 도서관에서 제한된다. 반납한 날이 첫날이다. 어느 도서관에서 반납받았는지는 상관없다. 제한 기간에는 RESTRICTED_AT_LENDING_LIBRARY로 막힌다. 제한은 patron_restriction에 남고 restriction 기능의 서비스로 만들고 읽는다
- 미수령 제한: 미수령 처리(EXPIRE_PICKUP)에서 신청자의 최근 12개월 미수령을 세어 3번째면 그날부터 30일 동안 모든 도서관 자료의 신청을 막는다 (RESTRICTED_FOR_UNCLAIMED). 숫자는 app.restriction.unclaimed 설정이다. 횟수는 상태 이력의 EXPIRE_PICKUP 행에서 세고, 제한을 받은 적이 있으면 마지막 제한이 끝난 뒤의 것만 센다. 제한 기간에 생긴 미수령은 세지 않는다. 미수령 처리는 요청 행 다음에 신청자 행을 잠근다
- 요청관과 제공관이 같음
