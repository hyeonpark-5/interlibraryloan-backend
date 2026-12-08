-- 밖으로 알릴 요청 이벤트를 먼저 적어 두는 곳.
-- 일을 한 트랜잭션이 이벤트도 함께 적으므로, 일이 저장됐으면 이벤트도 반드시 남는다.
-- 따로 도는 스케줄러가 아직 내보내지 않은 행을 id 순서로 읽어 내보내고 published_at을 채운다.
-- 종류는 지금 알리는 것만 둔다. 새 종류는 새 마이그레이션으로 더한다.
-- 요청은 id로만 적고 외래키를 걸지 않는다. 내보낼 메시지를 옮겨 적은 것이고, 요청과 같은 트랜잭션에서만 적기 때문이다.
create sequence loan_request_event_outbox_seq increment by 50;

create table loan_request_event_outbox (
    id              bigint       not null,
    event_id        uuid         not null,
    type            varchar(30)  not null,
    loan_request_id bigint       not null,
    occurred_at     timestamptz  not null,
    created_at      timestamptz  not null,
    published_at    timestamptz,
    constraint pk_loan_request_event_outbox primary key (id),
    constraint uk_loan_request_event_outbox_event_id unique (event_id),
    constraint ck_loan_request_event_outbox_type check (type in ('ARRIVED','MARKED_UNFULFILLABLE'))
);

-- 스케줄러가 읽는 길: 아직 내보내지 않은 행만 id 순서로. 내보낸 행은 이 인덱스에서 빠지므로 쌓여도 느려지지 않는다
create index ix_loan_request_event_outbox_unpublished
    on loan_request_event_outbox (id)
    where published_at is null;
