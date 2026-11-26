-- 대출. 이용자가 책을 받았을 때만 생긴다. 요청 id를 그대로 PK로 쓴다.
-- 연장이 없으므로 반납예정일은 한 번 정해지면 바뀌지 않는다 (BR-10).
create table loan (
    loan_request_id        bigint       not null,
    received_by_patron_id  bigint       not null,
    checked_out_at         timestamptz  not null,
    due_date               date         not null,
    returned_at            timestamptz,
    -- 반납받은 도서관. 상호대차 참여 도서관이면 어디서나 반납할 수 있다
    returned_library_id    bigint,
    created_at             timestamptz  not null,
    updated_at             timestamptz  not null,
    constraint pk_loan primary key (loan_request_id),
    constraint fk_loan_loan_request_id foreign key (loan_request_id) references loan_request (id),
    -- 실제로 받아간 사람. 신청자 본인이거나 가족이다 (BR-16)
    constraint fk_loan_received_by_patron_id foreign key (received_by_patron_id) references patron (id),
    constraint fk_loan_returned_library_id foreign key (returned_library_id) references library (id),
    constraint ck_loan_returned_at check (returned_at >= checked_out_at),
    -- 반납 시각과 반납받은 도서관은 함께 생긴다
    constraint ck_loan_returned_together check ((returned_at is null) = (returned_library_id is null))
);

create index ix_loan_received_by_patron_id on loan (received_by_patron_id);
create index ix_loan_returned_library_id on loan (returned_library_id);

-- 반납 예정 알림, 연체 배치. 아직 반납하지 않은 대출만 담는다
create index ix_loan_due_date_not_returned on loan (due_date) where returned_at is null;
