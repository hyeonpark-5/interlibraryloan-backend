-- 배송. 요청 하나에 발송(OUTBOUND) 한 건, 회송(RETURN) 한 건까지 생긴다.
create sequence shipment_seq increment by 50;

create table shipment (
    id               bigint       not null,
    loan_request_id  bigint       not null,
    direction        varchar(10)  not null,
    tracking_no      varchar(50),
    shipped_at       timestamptz  not null,
    received_at      timestamptz,
    created_at       timestamptz  not null,
    updated_at       timestamptz  not null,
    constraint pk_shipment primary key (id),
    constraint fk_shipment_loan_request_id foreign key (loan_request_id) references loan_request (id),
    -- 같은 방향의 배송은 한 번뿐이다. 첫 컬럼이 외래키라 외래키 인덱스를 겸한다
    constraint uk_shipment_loan_request_id_direction unique (loan_request_id, direction),
    constraint ck_shipment_direction check (direction in ('OUTBOUND', 'RETURN')),
    constraint ck_shipment_received_at check (received_at >= shipped_at)
);
