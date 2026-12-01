-- 소장 자료 받아오기 진행 기록. 도서관과 검색어 조합마다 어디까지 받아 넣었는지 적는다.
-- 바깥 API는 하루 호출 수가 정해져 있어서, 이미 받은 쪽을 다시 부르지 않고 이어서 받기 위한 것이다.
create sequence holding_import_progress_seq increment by 50;

create table holding_import_progress (
    id           bigint       not null,
    library_id   bigint       not null,
    keyword      varchar(100) not null,
    -- 한 쪽에 받은 건수. 이 값이 바뀌면 쪽 번호가 가리키는 자료가 달라지므로 처음부터 다시 받는다
    page_size    int          not null,
    -- 마지막으로 받아서 넣은 쪽. 아직 받지 않았으면 0
    last_page    int          not null,
    -- 바깥이 알려준, 조건에 맞는 전체 건수
    total_count  int          not null,
    -- 끝까지 다 받았는가
    completed    boolean      not null,
    created_at   timestamptz  not null,
    updated_at   timestamptz  not null,
    constraint pk_holding_import_progress primary key (id),
    constraint fk_holding_import_progress_library_id foreign key (library_id) references library (id),
    -- 첫 컬럼이 library_id라 library 외래키 인덱스를 겸한다
    constraint uk_holding_import_progress_library_id_keyword unique (library_id, keyword),
    constraint ck_holding_import_progress_page_size check (page_size between 1 and 1000),
    constraint ck_holding_import_progress_last_page check (last_page >= 0),
    constraint ck_holding_import_progress_total_count check (total_count >= 0)
);
