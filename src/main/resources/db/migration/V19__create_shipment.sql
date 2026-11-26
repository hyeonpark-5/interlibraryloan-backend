-- 배송. 요청 하나에 발송(OUTBOUND) 한 건, 회송(RETURN) 한 건까지 생긴다.
-- 발송은 제공관에서 요청관으로, 회송은 책을 가진 도서관(반납받은 도서관 또는 미수령이면 요청관)에서 제공관으로 간다.
create sequence shipment_seq increment by 50;

create table shipment (
    id               bigint       not null,
    loan_request_id  bigint       not null,
    direction        varchar(10)  not null,
    from_library_id  bigint       not null,
    to_library_id    bigint       not null,
    tracking_no      varchar(50),
    shipped_at       timestamptz  not null,
    received_at      timestamptz,
    -- 보낼 때의 자료 상태. 돌아온 책이 이 기록보다 더 훼손됐으면 변상 대상이다
    condition_note   varchar(500),
    created_at       timestamptz  not null,
    updated_at       timestamptz  not null,
    constraint pk_shipment primary key (id),
    constraint fk_shipment_loan_request_id foreign key (loan_request_id) references loan_request (id),
    constraint fk_shipment_from_library_id foreign key (from_library_id) references library (id),
    constraint fk_shipment_to_library_id foreign key (to_library_id) references library (id),
    -- 같은 방향의 배송은 한 번뿐이다. 첫 컬럼이 외래키라 외래키 인덱스를 겸한다
    constraint uk_shipment_loan_request_id_direction unique (loan_request_id, direction),
    constraint ck_shipment_direction check (direction in ('OUTBOUND', 'RETURN')),
    constraint ck_shipment_received_at check (received_at >= shipped_at),
    constraint ck_shipment_libraries_differ check (from_library_id <> to_library_id)
);

create index ix_shipment_from_library_id on shipment (from_library_id);
create index ix_shipment_to_library_id on shipment (to_library_id);
