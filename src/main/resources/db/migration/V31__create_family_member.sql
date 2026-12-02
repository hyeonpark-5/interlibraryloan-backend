-- 가족 구성원. 이용자 한 명이 어느 가족 그룹에 속하는지다.
-- 이용자 id가 PK라서 한 사람은 그룹 하나에만 속한다.
-- 가족에서 빼면 행을 지운다. 그래서 수정 시각을 두지 않는다.
create table family_member (
    patron_id            bigint       not null,
    family_group_id      bigint       not null,
    -- 서류를 확인하고 연결한 직원
    verified_by_user_id  bigint       not null,
    joined_at            timestamptz  not null,
    constraint pk_family_member primary key (patron_id),
    constraint fk_family_member_patron_id foreign key (patron_id) references patron (id),
    constraint fk_family_member_family_group_id foreign key (family_group_id) references family_group (id),
    constraint fk_family_member_verified_by_user_id foreign key (verified_by_user_id) references staff (user_id)
);

-- 같은 그룹의 구성원 찾기
create index ix_family_member_family_group_id on family_member (family_group_id);
create index ix_family_member_verified_by_user_id on family_member (verified_by_user_id);
