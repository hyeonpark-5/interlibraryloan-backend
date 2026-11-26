-- 취소 사유. 요청 id를 그대로 PK로 쓴다.
-- 발송 불가 확인 때(제공관 사유) 또는 바로 취소할 때 한 행이 생기고, 이후 취소는 이 사유를 그대로 쓴다.
-- 누가 언제 했는지는 상태 이력의 MARK_UNFULFILLABLE, CANCEL 행에 있으므로 여기에는 두지 않는다.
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
