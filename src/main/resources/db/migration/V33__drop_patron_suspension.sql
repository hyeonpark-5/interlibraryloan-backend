-- 이용자의 전체 대출 정지를 없앤다.
-- 제한은 이제 이용자와 도서관별로 patron_restriction에 남긴다.
-- 지금까지의 정지는 시험 데이터가 넣어 둔 값이라 근거가 된 요청이 없다. 제한 행으로 옮기지 않고 정상으로 되돌린다.
update patron
   set status = 'ACTIVE',
       updated_at = now()
 where status = 'SUSPENDED';

alter table patron drop constraint ck_patron_status;
alter table patron drop column suspended_until;
alter table patron add constraint ck_patron_status check (status in ('ACTIVE', 'WITHDRAWN'));
