-- 취소 정보. 취소된 요청에만 한 행이 생긴다. 요청 id를 그대로 PK로 쓴다.
-- 취소한 사람과 시각은 상태 이력의 CANCEL 행에 있으므로 여기에는 두지 않는다.
create table loan_request_cancellation (
    loan_request_id     bigint       not null,
    cancel_reason_code  varchar(30)  not null,
    memo                varchar(500),
    created_at          timestamptz  not null,
    constraint pk_loan_request_cancellation primary key (loan_request_id),
    constraint fk_loan_request_cancellation_loan_request_id
        foreign key (loan_request_id) references loan_request (id),
    constraint fk_loan_request_cancellation_cancel_reason_code
        foreign key (cancel_reason_code) references cancel_reason (code)
);

create index ix_loan_request_cancellation_cancel_reason_code on loan_request_cancellation (cancel_reason_code);
