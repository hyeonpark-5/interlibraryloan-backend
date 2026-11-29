-- 법정공휴일. 모든 도서관이 쉬는 날이며 날짜 하나가 한 행이다.
-- 대체공휴일과 임시공휴일은 해마다 달라지므로 기준 데이터로 넣지 않고 따로 등록한다.
create table public_holiday (
    holiday_date  date         not null,
    name          varchar(50)  not null,
    created_at    timestamptz  not null,
    constraint pk_public_holiday primary key (holiday_date)
);
