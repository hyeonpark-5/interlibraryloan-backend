-- 교육청 소속 도서관 22곳의 정기 휴관일. 도서관마다 한 달에 두 번, 같은 요일에 쉰다.
-- 출처: 서울시 공공도서관 현황정보의 정기 휴관일 항목. 법정공휴일 휴관은 public_holiday로 따로 다룬다.
insert into library_regular_closure (id, library_id, week_of_month, day_of_week, created_at, updated_at)
select v.id, l.id, v.week_of_month, v.day_of_week, now(), now()
from (values
    (1, 'MA', 1, 'WEDNESDAY'),
    (2, 'MA', 3, 'WEDNESDAY'),
    (3, 'MB', 1, 'THURSDAY'),
    (4, 'MB', 3, 'THURSDAY'),
    (5, 'MC', 1, 'FRIDAY'),
    (6, 'MC', 3, 'FRIDAY'),
    (7, 'MD', 2, 'THURSDAY'),
    (8, 'MD', 4, 'THURSDAY'),
    (9, 'ME', 2, 'MONDAY'),
    (10, 'ME', 4, 'MONDAY'),
    (11, 'MF', 2, 'WEDNESDAY'),
    (12, 'MF', 4, 'WEDNESDAY'),
    (13, 'MG', 1, 'WEDNESDAY'),
    (14, 'MG', 3, 'WEDNESDAY'),
    (15, 'MH', 1, 'MONDAY'),
    (16, 'MH', 3, 'MONDAY'),
    (17, 'MJ', 2, 'WEDNESDAY'),
    (18, 'MJ', 4, 'WEDNESDAY'),
    (19, 'MK', 2, 'WEDNESDAY'),
    (20, 'MK', 4, 'WEDNESDAY'),
    (21, 'ML', 2, 'FRIDAY'),
    (22, 'ML', 4, 'FRIDAY'),
    (23, 'MM', 2, 'MONDAY'),
    (24, 'MM', 4, 'MONDAY'),
    (25, 'MN', 1, 'THURSDAY'),
    (26, 'MN', 3, 'THURSDAY'),
    (27, 'MP', 1, 'TUESDAY'),
    (28, 'MP', 3, 'TUESDAY'),
    (29, 'MQ', 1, 'MONDAY'),
    (30, 'MQ', 3, 'MONDAY'),
    (31, 'MR', 2, 'MONDAY'),
    (32, 'MR', 4, 'MONDAY'),
    (33, 'MS', 2, 'TUESDAY'),
    (34, 'MS', 4, 'TUESDAY'),
    (35, 'MT', 1, 'WEDNESDAY'),
    (36, 'MT', 3, 'WEDNESDAY'),
    (37, 'MU', 2, 'MONDAY'),
    (38, 'MU', 4, 'MONDAY'),
    (39, 'MV', 2, 'MONDAY'),
    (40, 'MV', 4, 'MONDAY'),
    (41, 'MW', 2, 'TUESDAY'),
    (42, 'MW', 4, 'TUESDAY'),
    (43, 'MX', 2, 'MONDAY'),
    (44, 'MX', 4, 'MONDAY')
) as v (id, code, week_of_month, day_of_week)
join library l on l.code = v.code;

select setval('library_regular_closure_seq', 44);
