-- 요청 번호 발급용 날짜별 카운터. 요청 번호는 LR-날짜-여섯자리 일련번호이고, 일련번호는 날마다 1부터 다시 센다.
-- 엔티티 없이 insert ... on conflict do update ... returning 한 문장으로만 쓴다.
-- 같은 날짜 행을 DB가 차례로 잠그고 고치므로 동시에 신청해도 번호가 겹치지 않는다.
create table loan_request_no_counter (
    request_date  date  not null,
    last_no       int   not null,
    constraint pk_loan_request_no_counter primary key (request_date),
    -- 일련번호는 여섯 자리라 하루 999999건까지 발급한다
    constraint ck_loan_request_no_counter_last_no check (last_no between 1 and 999999)
);
