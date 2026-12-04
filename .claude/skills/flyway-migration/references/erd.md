# 상호대차 ERD 요약 (2026-10-20 기준)

원본은 사용자의 노션 ERD 페이지다. 노션이 바뀌면 이 파일도 같이 고친다.
표기: PK, FK, UK, NN(not null), CK(check). 도메인 테이블에는 created_at, updated_at이 공통으로 있다(아래에서 생략).

## 목차
1. 테이블 목록과 도입 단계
2. 테이블 정의
3. DB 제약과 인덱스
4. 의도된 중복
5. 소장도서정보 API 매핑

## 1. 테이블 목록과 도입 단계

| 테이블 | 데이터 출처 | 단계 |
|---|---|---|
| district, material_type, library, library_policy | Flyway 기준 데이터 | 1 |
| cancel_reason | Flyway 기준 데이터 | 2 |
| library_closure | 운영 중 입력 | 1 |
| library_regular_closure | Flyway 기준 데이터 (서울시 공공도서관 현황정보의 정기 휴관일) | 2 |
| public_holiday | 운영 중 입력 또는 공공 API 적재. 기준 데이터로 넣지 않는다 | 2 |
| app_user, staff, patron | 합성 | 1 |
| bib_record | 소장도서정보 API | 1 |
| item | API + 합성(상태, 입수일) | 1 |
| holding_import_progress | 소장도서정보 API를 받아올 때 생성 | 7단계 적재 |
| loan_request, loan_request_cancellation, loan_request_history, shipment, loan | 운영 중 생성 | 2 |
| notification_setting, family_group, family_member | 합성, 운영 중 생성 | 2.5 |
| patron_restriction | 운영 중 생성 | 2.5 |
| notification | 운영 중 생성 | 3 |
| outbox_event, processed_event | 운영 중 생성 | 4 |
| loan_request_monthly_stats | Batch 집계 | 7 |

Spring Batch 메타 테이블은 7단계에서 Flyway로 추가한다.

## 2. 테이블 정의

### 코드

**district**: code varchar(10) PK(행정구역 코드) · name varchar(20) UK NN

**material_type**: code varchar(20) PK (GENERAL, REFERENCE, RARE, PERIODICAL, CHILDREN) · name varchar(50) NN · interlibrary_allowed boolean NN

**cancel_reason**: code varchar(30) PK (PATRON_CANCEL, NOT_ON_SHELF, DAMAGED, NON_CIRCULATING, OTHER) · name varchar(50) NN · patron_message varchar(300) NN · actor_scope varchar(20) NN CK(BORROWER_SIDE, LENDER) · memo_required boolean NN (OTHER만 true)

### 도서관

**library**: id bigint PK · code varchar(10) UK NN (API 관리코드 MA~MX) · name varchar(100) NN · district_code varchar(10) FK NN · road_address varchar(255) NN · latitude numeric(9,6) NN · longitude numeric(9,6) NN · phone varchar(20) · homepage_url varchar(300) · interlibrary_enabled boolean NN

**library_policy**: library_id bigint PK FK · loan_days int NN CK>0 · max_active_requests int NN CK>0 · pickup_deadline_days int NN CK>0 · new_book_block_days int NN CK>=0

**library_closure**: id bigint PK · library_id FK NN · start_date date NN · end_date date NN CK>=start_date · reason varchar(200) NN

**library_regular_closure**: id bigint PK · library_id FK NN · week_of_month int NN CK 1~5 (그 달에 몇 번째로 오는 요일인가) · day_of_week varchar(10) NN CK(MONDAY~SUNDAY) · UK(library_id, week_of_month, day_of_week). 한 달에 두 번 쉬면 두 행

**public_holiday**: holiday_date date PK · name varchar(50) NN · created_at만 있음. 모든 도서관이 쉬는 날

### 사람과 계정

**app_user**: id bigint PK · login_id varchar(50) UK NN · password_hash varchar(100) (8단계 전 null 허용) · role varchar(20) NN CK(PATRON, LIBRARIAN, LIBRARY_MANAGER, SYSTEM_ADMIN) · enabled boolean NN · UK(id, role)

**staff**: user_id bigint PK · role varchar(20) NN CK(<> PATRON) · name varchar(50) NN · library_id FK
- 복합 FK (user_id, role) → app_user(id, role) on update cascade. 계정 역할이 바뀌면 직원 역할도 따라 바뀌고, 이용자 역할로는 바뀌지 못한다(ck_staff_role)
- CK: 시스템 관리자는 library_id가 반드시 null, 그 외 역할은 반드시 not null (노션 ERD보다 엄격)

**patron**: id bigint PK · library_id FK NN · card_number varchar(30) NN · name varchar(50) NN · email varchar(100) · phone varchar(20) · birth_date date · status varchar(20) NN CK(ACTIVE, WITHDRAWN) · app_user_id FK UK · UK(library_id, card_number)

**notification_setting**: patron_id bigint PK FK · family_alert boolean NN · email_enabled boolean NN · sms_enabled boolean NN

### 책

**bib_record**: id bigint PK · isbn13 varchar(13) UK NN CK(`^97[89][0-9]{10}$`) · title varchar(500) NN · volume varchar(20) · volume_title varchar(200) · author varchar(500) · publisher varchar(200) · published_year smallint (Java `Short`) · kdc varchar(20)
- search_text text: 제목과 저자를 소문자로 이어 붙인 생성 컬럼(generated always ... stored, 사이에 줄바꿈 글자). 검색 조건으로만 쓴다. GIN 트라이그램 인덱스 ix_bib_record_search_text_trgm (pg_trgm 확장). 세 글자 이상 검색어에서 쓰이고 두 글자는 전체를 읽는다
- isbn13은 노션 ERD의 char(13) 대신 varchar(13) + 형식 CHECK를 쓴다. Hibernate 스키마 검증이 char를 String 매핑과 다른 타입으로 보기 때문이다. 정규화와 검증 숫자 확인은 `Isbn` 값 객체가 한다

**item**: id bigint PK · library_id FK NN · bib_record_id FK NN · source_book_key bigint · barcode varchar(30) NN · call_number varchar(100) · shelf_location varchar(100) · material_type_code FK NN · status varchar(20) NN CK(AVAILABLE, ON_LOAN, RESERVED, LENT_OUT, MISSING, DAMAGED, IN_REPAIR, LOST, WITHDRAWN) · interlibrary_lendable boolean NN · acquired_at date · accessory_note varchar(200) (부록, 비면 없음) · version bigint NN
- UK(library_id, barcode), UK(library_id, source_book_key), UK(id, library_id, bib_record_id)

**holding_import_progress**: id bigint PK · library_id FK NN · keyword varchar(100) NN · page_size int NN CK(1..1000) · last_page int NN CK(>= 0) · total_count int NN CK(>= 0) · completed boolean NN
- UK(library_id, keyword). 도서관과 검색어 조합마다 어디까지 받아 넣었는지 적는다. 바깥 API의 하루 호출 한도 때문에, 받은 쪽을 다시 부르지 않고 이어 받기 위한 것이다
- page_size가 바뀌면 쪽 번호가 가리키는 자료가 달라지므로 1쪽부터 다시 받는다. 이미 넣은 자료는 UK(library_id, source_book_key)로 걸러 다시 넣지 않는다

### 상호대차

**loan_request**: id bigint PK · request_no varchar(20) UK NN · patron_id FK NN · borrowing_library_id FK NN · lending_library_id bigint NN · bib_record_id bigint NN · item_id bigint NN · status varchar(20) NN CK(REQUESTED, UNFULFILLABLE, SHIPPED, ARRIVED, ON_LOAN, UNCLAIMED, RETURNED, RETURN_SHIPPED, COMPLETED, CANCELLED, LOST) · pickup_due_date date · version bigint NN
- 복합 FK (item_id, lending_library_id, bib_record_id) → item(id, library_id, bib_record_id)
- CK borrowing_library_id <> lending_library_id
- 신청 시각은 created_at, 종료 시각은 이력에서 구한다

**loan_request_cancellation**: loan_request_id bigint PK FK · cancel_reason_code FK NN · memo varchar(500) (발송 불가 확인 때 또는 바로 취소할 때 생성)
- 취소한 사람과 시각은 이력의 CANCEL 행에 있다. 메모 필수 여부는 서비스가 cancel_reason.memo_required로 검증

**loan_request_history** (추가 전용, updated_at 없음): id bigint PK · loan_request_id FK NN · from_status varchar(20) · to_status varchar(20) NN · action varchar(30) NN CK(REQUEST, SHIP, MARK_UNFULFILLABLE, CANCEL, ARRIVE, CHECK_OUT, EXPIRE_PICKUP, CHECK_IN, REPORT_LOST, RETURN_SHIP, COMPLETE) · actor_type varchar(20) NN CK(PATRON, LIBRARIAN, SYSTEM) · actor_user_id FK · note varchar(500) · occurred_at timestamptz NN
- CK: actor_type = SYSTEM 이면 actor_user_id null, 아니면 not null

**shipment**: id bigint PK · loan_request_id FK NN · direction varchar(10) NN CK(OUTBOUND, RETURN) · from_library_id FK NN · to_library_id FK NN · tracking_no varchar(50) · shipped_at timestamptz NN · received_at timestamptz CK>=shipped_at · condition_note varchar(500) (보낼 때 자료 상태) · UK(loan_request_id, direction)
- CK from_library_id <> to_library_id. 발송은 제공관에서 요청관으로, 회송은 반납받은 도서관(미수령이면 요청관)에서 제공관으로

**loan**: loan_request_id bigint PK FK · received_by_patron_id FK NN · checked_out_at timestamptz NN · due_date date NN (불변) · returned_at timestamptz · returned_library_id FK (반납받은 도서관, 참여 도서관 어디든)
- CK (returned_at is null) = (returned_library_id is null)

### 가족

가족은 이용자끼리 초대해서 맺지 않는다. 사서가 가족관계증명서와 전원의 신분증을 확인한 뒤 연결한다. 그래서 초대 테이블이 없다.

**family_group**: id bigint PK · created_at timestamptz NN
- 구성원을 묶는 번호일 뿐이라 바뀌는 값이 없다. updated_at 없음

**family_member**: patron_id bigint PK FK · family_group_id FK NN · verified_by_user_id FK(staff) NN (서류를 확인하고 연결한 직원) · joined_at timestamptz NN
- 한 사람은 그룹 하나에만 속한다 (PK가 patron_id)
- 가족에서 빼면 행을 지운다. updated_at 없음
- 그룹은 두 명 이상이어야 한다는 규칙은 서비스가 지킨다

### 이용 제한

**patron_restriction**: id bigint PK · patron_id FK NN · library_id FK (비어 있으면 모든 도서관) · reason varchar(30) NN CK(OVERDUE, UNCLAIMED) · starts_on date NN · ends_on date NN (이날까지 막힌다) · loan_request_id FK NN (근거 요청) · created_at timestamptz NN
- UK (loan_request_id, reason). 같은 요청에서 같은 사유의 제한은 한 번만 만든다
- CK ends_on >= starts_on
- CK OVERDUE는 library_id가 있어야 하고 UNCLAIMED는 library_id가 비어 있어야 한다
- 한번 만든 행은 고치지 않는다. updated_at 없음
- 겹치는 제한은 행을 그대로 두고, 늦게 끝나는 날까지 막힌다
- 엔티티는 근거 요청을 id로만 가진다 (요청 쪽이 제한을 부르므로 서로 의존하지 않게)

### 알림, 이벤트, 통계

**notification**: id bigint PK · patron_id FK NN · loan_request_id FK · type varchar(30) NN CK(ARRIVED, UNFULFILLABLE) · message varchar(500) NN · source_event_id uuid · read_at timestamptz · created_at timestamptz NN
- 만든 뒤에 바뀌는 것은 read_at뿐이다. 엔티티는 요청을 id로만 가진다
- 종류는 지금 만드는 것만 둔다. 반납 예정(DUE_SOON, DUE_TODAY)과 연체(OVERDUE) 알림은 만들 때 새 마이그레이션으로 더한다
- source_event_id는 알림을 만들게 한 요청 이벤트의 식별자다. 부분 UK (source_event_id, patron_id) where source_event_id is not null 로, 같은 이벤트를 두 번 받아도 같은 사람에게는 알림을 한 번만 만든다. 이벤트 없이 만든 알림은 비워 둔다

**outbox_event**: id uuid PK · aggregate_type varchar(50) NN · aggregate_id bigint NN · event_type varchar(50) NN · payload jsonb NN · created_at timestamptz NN · published_at timestamptz

**processed_event**: PK(consumer_group varchar(100), event_id uuid) · processed_at timestamptz NN

**loan_request_monthly_stats**: PK(library_id FK, year_month date) · supplied_count int NN · borrowed_count int NN · not_supplied_count int NN · avg_lead_days numeric(5,2)

## 3. DB 제약과 인덱스

DB가 직접 지키는 규칙 (모두 Flyway SQL로만 표현 가능):

| 대상 | 종류 | 내용 |
|---|---|---|
| loan_request | 부분 UK | item_id where status not in (CANCELLED, COMPLETED, LOST) |
| loan_request | 부분 UK | (patron_id, bib_record_id) where status in (REQUESTED, UNFULFILLABLE, SHIPPED, ARRIVED, ON_LOAN) |
| loan_request | 복합 FK | (item_id, lending_library_id, bib_record_id) → item |
| loan_request | CK | 요청관 <> 제공관 |
| staff | 복합 FK + CK | 역할이 계정과 같고, 관리자 외에는 도서관 필수 |
| loan_request_history | CK | 시스템이면 행위자 없음 |
| notification | 부분 UK | 같은 이벤트로 같은 사람에게 한 번 |
| item | UK | (library_id, source_book_key) 재적재 중복 방지 |

조회 인덱스:

| 테이블 | 인덱스 | 용도 |
|---|---|---|
| item | (library_id, bib_record_id, status) | 배정 가능 자료 찾기 |
| loan_request | (lending_library_id, status) | 제공관 대시보드 |
| loan_request | (borrowing_library_id, status) | 요청관 대시보드 |
| loan_request | (patron_id, status) | 내 목록, 동시 진행 한도 |
| loan_request | (status, pickup_due_date) | 미수령 배치 |
| loan | (due_date) where returned_at is null | 반납 알림, 연체 |
| loan_request_history | (loan_request_id, occurred_at) | 타임라인 |
| library_closure | (library_id, start_date, end_date) | 중단 기간 확인 |
| notification | (patron_id, created_at) | 알림함 |
| outbox_event | (created_at) where published_at is null | 미발행 폴링 |

## 4. 의도된 중복

| 컬럼 | 이유 | 보장 |
|---|---|---|
| loan_request.lending_library_id, bib_record_id | 대시보드 조회, 중복 신청 부분 UK | 복합 FK |
| staff.role | 역할별 도서관 CK | 복합 FK |
| loan_request.borrowing_library_id | 신청 시점 소속 기록 | 시점 기록 |
| pickup_due_date | 정책이 바뀌어도 기한 유지 | 시점 기록 |
| loan_request_monthly_stats | 조회 성능 | 배치 재계산 |

## 5. 소장도서정보 API 매핑

API: `https://apis.data.go.kr/7010000/lib/getList` (title, manageCd 필수, type=json). 인증키는 환경변수 `LIBRARY_API_SERVICE_KEY` (디코딩 키). `.env` 파일은 읽지 않는다.

2026-12-01에 직접 불러 확인한 것: 응답 맨 위에 `header`(resultCode, resultMsg)와 `body`(items.item 배열, numOfRows, pageNo, totalCount)가 있다. 자료가 없으면 resultCode 03에 body가 null이다. 키가 틀리면 HTTP 403에 `OpenAPI_ServiceResponse.cmmMsgHeader.returnReasonCode`로 온다. 제목 검색어는 한 글자도 되고, numOfRows는 1000까지 된다. 개발계정의 하루 호출 한도는 1000번이다.

변환 규칙의 구현은 `domain.book.policy.HoldingImportRule`이고, 아래 표와 다르면 표를 고친다.

| API 필드 | 컬럼 | 변환 |
|---|---|---|
| manageCode | library.code → item.library_id | 이름(libName)은 표기가 제각각이라 쓰지 않음 |
| bookKey | item.source_book_key | 문자열, 숫자 모두 허용 |
| regNo | item.barcode | 그대로 |
| callNo | item.call_number, bib_record.kdc | 처음 나오는 딱 세 자리 숫자와 소수 부분. "아813.8-ㄱ12"는 813.8 |
| shelfLocName | item.shelf_location, material_type_code | "[강동]서고-2 (사서에게 문의)"에서 약칭, 괄호 제거. 자료실 이름으로 유형 결정. 참고, 귀중·고서, 간행물·잡지·신문, 어린이·유아·아동 순서로 보고 없으면 일반 |
| isbn | bib_record.isbn13 | 10자리는 13자리로. 비었거나 자릿수, 검증 숫자가 틀리면 행 건너뜀 |
| title, vol, volTitle | title, volume, volume_title | 그대로 |
| author, publisher | author, publisher | 그대로 |
| pubYear | published_year | 처음 나오는 네 자리 숫자. "2000(2002년 복간)"은 2000. 없으면 null |
| appendixYn | item.accessory_note | Y면 "부록 있음"으로 적고 넣는다. 무엇이 딸렸는지는 바깥이 알려주지 않는다. 반납할 때 부록 확인 규칙이 적용된다 |
| speciesKey, controlNo, rnum | 없음 | 저장 안 함 |
