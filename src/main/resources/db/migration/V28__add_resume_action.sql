-- 발송 재개(RESUME) 행동 추가. 발송 불가로 확인했던 책을 다시 찾았을 때 제공관 사서가 발송 대기로 되돌린다.
-- CHECK 제약은 고칠 수 없으므로 같은 이름으로 지우고 다시 만든다.
alter table loan_request_history drop constraint ck_loan_request_history_action;

alter table loan_request_history add constraint ck_loan_request_history_action check (action in (
    'REQUEST', 'SHIP', 'MARK_UNFULFILLABLE', 'RESUME', 'CANCEL', 'ARRIVE', 'CHECK_OUT', 'EXPIRE_PICKUP',
    'CHECK_IN', 'REPORT_LOST', 'RETURN_SHIP', 'COMPLETE'));
