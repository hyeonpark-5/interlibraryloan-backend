-- 부록 설명. CD처럼 책에 딸린 부록이 있으면 적는다. 부록은 책과 함께 발송하고, 반납할 때 함께 와야 반납된다.
-- 비어 있으면 부록이 없는 자료다.
alter table item add column accessory_note varchar(200);
