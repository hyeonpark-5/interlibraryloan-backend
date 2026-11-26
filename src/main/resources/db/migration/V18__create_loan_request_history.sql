-- 상태 이력. 상태가 바뀔 때마다 한 행씩 추가만 하고 고치지 않는다 (BR-18).
create sequence loan_request_history_seq increment by 50;

create table loan_request_history (
    id               bigint       not null,
    loan_request_id  bigint       not null,
    from_status      varchar(20),
    to_status        varchar(20)  not null,
    action           varchar(30)  not null,
    actor_type       varchar(20)  not null,
    actor_user_id    bigint,
    note             varchar(500),
    occurred_at      timestamptz  not null,
    constraint pk_loan_request_history primary key (id),
    constraint fk_loan_request_history_loan_request_id foreign key (loan_request_id) references loan_request (id),
    constraint fk_loan_request_history_actor_user_id foreign key (actor_user_id) references app_user (id),
    constraint ck_loan_request_history_from_status check (from_status in (
        'REQUESTED', 'UNFULFILLABLE', 'SHIPPED', 'ARRIVED', 'ON_LOAN', 'UNCLAIMED',
        'RETURNED', 'RETURN_SHIPPED', 'COMPLETED', 'CANCELLED', 'LOST')),
    constraint ck_loan_request_history_to_status check (to_status in (
        'REQUESTED', 'UNFULFILLABLE', 'SHIPPED', 'ARRIVED', 'ON_LOAN', 'UNCLAIMED',
        'RETURNED', 'RETURN_SHIPPED', 'COMPLETED', 'CANCELLED', 'LOST')),
    constraint ck_loan_request_history_action check (action in (
        'REQUEST', 'SHIP', 'MARK_UNFULFILLABLE', 'CANCEL', 'ARRIVE', 'CHECK_OUT', 'EXPIRE_PICKUP',
        'CHECK_IN', 'REPORT_LOST', 'RETURN_SHIP', 'COMPLETE')),
    constraint ck_loan_request_history_actor_type check (actor_type in ('PATRON', 'LIBRARIAN', 'SYSTEM')),
    -- 신청 행만 이전 상태가 없다
    constraint ck_loan_request_history_from_status_by_action check ((action = 'REQUEST') = (from_status is null)),
    -- 시스템이 한 일만 행위자 계정이 없다
    constraint ck_loan_request_history_actor check ((actor_type = 'SYSTEM') = (actor_user_id is null))
);

-- 요청 상세의 타임라인. 첫 컬럼이 외래키라 외래키 인덱스를 겸한다
create index ix_loan_request_history_loan_request_id_occurred_at on loan_request_history (loan_request_id, occurred_at);
create index ix_loan_request_history_actor_user_id on loan_request_history (actor_user_id);
