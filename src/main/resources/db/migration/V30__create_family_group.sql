-- 가족 그룹. 가족 구성원을 묶는 번호다.
-- 가족은 사서가 서류(가족관계증명서와 전원의 신분증)를 확인한 뒤 연결한다.
-- 그룹 자체에는 바뀌는 값이 없어서 수정 시각을 두지 않는다.
create sequence family_group_seq increment by 50;

create table family_group (
    id          bigint       not null,
    created_at  timestamptz  not null,
    constraint pk_family_group primary key (id)
);
