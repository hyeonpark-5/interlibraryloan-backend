-- 이용 제한. 이용자가 어느 도서관에서 언제부터 언제까지 신청할 수 없는지다.
-- 도서관이 비어 있으면 모든 도서관에 걸린다.
-- 한번 만든 행은 고치지 않는 기록이라 수정 시각을 두지 않는다.
create sequence patron_restriction_seq increment by 50;

create table patron_restriction (
    id               bigint       not null,
    patron_id        bigint       not null,
    -- 제한이 걸리는 도서관. 비어 있으면 모든 도서관
    library_id       bigint,
    reason           varchar(30)  not null,
    starts_on        date         not null,
    -- 제한 마지막 날. 이날까지 막힌다
    ends_on          date         not null,
    -- 근거가 된 요청
    loan_request_id  bigint       not null,
    created_at       timestamptz  not null,
    constraint pk_patron_restriction primary key (id),
    constraint fk_patron_restriction_patron_id foreign key (patron_id) references patron (id),
    constraint fk_patron_restriction_library_id foreign key (library_id) references library (id),
    constraint fk_patron_restriction_loan_request_id foreign key (loan_request_id) references loan_request (id),
    -- 같은 요청에서 같은 사유의 제한은 한 번만 만든다. 첫 컬럼이 loan_request_id라 외래키 인덱스를 겸한다
    constraint uk_patron_restriction_loan_request_id_reason unique (loan_request_id, reason),
    constraint ck_patron_restriction_reason check (reason in ('OVERDUE', 'UNCLAIMED')),
    constraint ck_patron_restriction_period check (ends_on >= starts_on),
    -- 연체 제한은 연체한 책의 도서관에만, 미수령 제한은 모든 도서관에 걸린다
    constraint ck_patron_restriction_scope check (
        (reason = 'OVERDUE' and library_id is not null)
        or (reason = 'UNCLAIMED' and library_id is null))
);

-- 이용자가 오늘 제한 중인지 찾기
create index ix_patron_restriction_patron_id_ends_on on patron_restriction (patron_id, ends_on);
create index ix_patron_restriction_library_id on patron_restriction (library_id);
