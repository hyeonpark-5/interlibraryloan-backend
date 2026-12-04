-- 알림이 어느 이벤트에서 만들어졌는지 남긴다.
-- 같은 이벤트가 두 번 전해져도 같은 사람에게는 알림이 한 건만 남도록 DB가 막는다.
-- 이벤트 하나로 여러 사람에게 알릴 수 있으므로 이벤트와 받는 사람을 함께 본다.
-- 이벤트 없이 만든 알림은 비워 두므로, 값이 있는 행끼리만 겹치지 않게 한다.
alter table notification add column source_event_id uuid;

create unique index ux_notification_source_event_id_patron_id
    on notification (source_event_id, patron_id)
    where source_event_id is not null;
