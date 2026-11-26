-- 발송 기한을 없앤다. 실제 운영에는 제공 도서관의 발송 기한이 없고, 도착까지 보통 3일 정도 걸린다.
-- 기한이 없으니 기한 초과 자동 취소 사유와, 시스템이 고르는 취소 사유 범위도 함께 뺀다.
alter table library_policy drop column ship_deadline_days;

delete from cancel_reason where code = 'SHIP_DEADLINE_EXCEEDED';

alter table cancel_reason drop constraint ck_cancel_reason_actor_scope;
alter table cancel_reason add constraint ck_cancel_reason_actor_scope
    check (actor_scope in ('BORROWER_SIDE', 'LENDER'));
