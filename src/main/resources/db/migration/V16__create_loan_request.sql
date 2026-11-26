-- 상호대차 요청. 신청부터 완료 또는 종료까지 이어지는 한 건이다.
create sequence loan_request_seq increment by 50;

create table loan_request (
    id                    bigint       not null,
    request_no            varchar(20)  not null,
    patron_id             bigint       not null,
    borrowing_library_id  bigint       not null,
    lending_library_id    bigint       not null,
    bib_record_id         bigint       not null,
    item_id               bigint       not null,
    status                varchar(20)  not null,
    ship_due_date         date         not null,
    pickup_due_date       date,
    version               bigint       not null default 0,
    created_at            timestamptz  not null,
    updated_at            timestamptz  not null,
    constraint pk_loan_request primary key (id),
    constraint uk_loan_request_request_no unique (request_no),
    constraint fk_loan_request_patron_id foreign key (patron_id) references patron (id),
    -- 요청관은 신청 시점의 이용자 소속 도서관이다. 이용자가 소속을 옮겨도 바뀌지 않는다
    constraint fk_loan_request_borrowing_library_id foreign key (borrowing_library_id) references library (id),
    -- 제공관과 서지는 배정 자료에서 나온 값이다. 셋을 한 번에 참조해서 서로 어긋날 수 없게 한다
    constraint fk_loan_request_item foreign key (item_id, lending_library_id, bib_record_id)
        references item (id, library_id, bib_record_id),
    constraint ck_loan_request_status check (status in (
        'REQUESTED', 'SHIPPED', 'ARRIVED', 'ON_LOAN', 'UNCLAIMED',
        'RETURNED', 'RETURN_SHIPPED', 'COMPLETED', 'CANCELLED', 'LOST')),
    -- 자기 도서관 책은 상호대차로 빌리지 않는다
    constraint ck_loan_request_libraries_differ check (borrowing_library_id <> lending_library_id),
    -- 수령 기한은 도착할 때 정해진다. 도착 전 상태에는 없고, 도착 이후 상태에는 반드시 있다
    constraint ck_loan_request_pickup_due_date check (
        (status in ('REQUESTED', 'SHIPPED', 'CANCELLED') and pickup_due_date is null)
        or (status not in ('REQUESTED', 'SHIPPED', 'CANCELLED') and pickup_due_date is not null))
);

-- 자료 기준 진행 중: 자료 하나에는 진행 중인 요청이 하나뿐이다 (BR-04)
create unique index ux_loan_request_item_active
    on loan_request (item_id)
    where status not in ('CANCELLED', 'COMPLETED', 'LOST');

-- 이용자 기준 진행 중: 같은 이용자가 같은 서지를 두 번 신청할 수 없다 (BR-20)
create unique index ux_loan_request_patron_bib_active
    on loan_request (patron_id, bib_record_id)
    where status in ('REQUESTED', 'SHIPPED', 'ARRIVED', 'ON_LOAN');

-- 사서 대시보드와 이용자 목록. 첫 컬럼이 각 외래키라 외래키 인덱스를 겸한다
create index ix_loan_request_lending_library_id_status on loan_request (lending_library_id, status);
create index ix_loan_request_borrowing_library_id_status on loan_request (borrowing_library_id, status);
create index ix_loan_request_patron_id_status on loan_request (patron_id, status);

-- 기한 초과 배치
create index ix_loan_request_status_ship_due_date on loan_request (status, ship_due_date);
create index ix_loan_request_status_pickup_due_date on loan_request (status, pickup_due_date);

-- 배정 자료 외래키. 위 부분 유니크 인덱스는 진행 중인 행만 담아서 따로 둔다
create index ix_loan_request_item_id on loan_request (item_id);
