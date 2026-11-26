-- 확인한 운영 기준으로 기본 정책 값을 바꾼다. 도서관마다 다를 수 있으며, 아래 값은 평균값이다.
-- 대출기간 15일, 이용자 한 명의 동시 진행 5건. 수령 기한 7일과 신간 제한 없음은 그대로다.
update library_policy
set loan_days = 15,
    max_active_requests = 5,
    updated_at = now();
