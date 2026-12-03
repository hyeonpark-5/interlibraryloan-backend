-- 알림. 이용자의 알림함에 쌓이는 한 건이다.
-- 종류는 지금 만드는 것만 둔다. 새 종류는 새 마이그레이션으로 더한다.
create sequence notification_seq increment by 50;

create table notification (
    id              bigint       not null,
    patron_id       bigint       not null,
    loan_request_id bigint,
    type            varchar(30)  not null,
    message         varchar(500) not null,
    read_at         timestamptz,
    created_at      timestamptz  not null,
    constraint pk_notification primary key (id),
    constraint fk_notification_patron_id foreign key (patron_id) references patron (id),
    constraint fk_notification_loan_request_id foreign key (loan_request_id) references loan_request (id),
    constraint ck_notification_type check (type in ('ARRIVED','UNFULFILLABLE'))
);

-- 알림함: 이용자의 알림을 최신순으로 읽는다
create index ix_notification_patron_id_created_at on notification (patron_id, created_at);
create index ix_notification_loan_request_id on notification (loan_request_id);
