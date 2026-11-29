-- 도서관 정기 휴관일. "매월 첫째, 셋째 수요일"처럼 몇째 주 무슨 요일인지를 한 행에 하나씩 둔다.
-- 첫째 수요일은 그 달에 처음 오는 수요일이다. 수령 기한을 업무일로 세는 데 쓴다.
create sequence library_regular_closure_seq increment by 50;

create table library_regular_closure (
    id             bigint       not null,
    library_id     bigint       not null,
    week_of_month  int          not null,
    day_of_week    varchar(10)  not null,
    created_at     timestamptz  not null,
    updated_at     timestamptz  not null,
    constraint pk_library_regular_closure primary key (id),
    constraint fk_library_regular_closure_library_id foreign key (library_id) references library (id),
    constraint uk_library_regular_closure_library_id_week_day unique (library_id, week_of_month, day_of_week),
    constraint ck_library_regular_closure_week_of_month check (week_of_month between 1 and 5),
    constraint ck_library_regular_closure_day_of_week check (day_of_week in (
        'MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'))
);
