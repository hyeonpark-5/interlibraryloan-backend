-- 책 검색을 빠르게 한다.
-- 지금까지는 검색할 때마다 모든 서지의 제목과 저자를 소문자로 바꿔 가며 견주었다.
-- 미리 소문자로 합쳐 둔 검색용 컬럼을 두고, 세 글자 조각(트라이그램) 인덱스를 건다.

-- 가운데가 일치하는 검색(like '%말%')에 인덱스를 쓰게 해 주는 확장. PostgreSQL에 함께 들어 있다
create extension if not exists pg_trgm;

-- 제목과 저자를 소문자로 이어 붙인 값. DB가 스스로 채우고 고친다.
-- 사이에 줄바꿈 글자를 넣어, 제목 끝과 저자 앞에 걸친 말이 찾아지지 않게 한다
alter table bib_record
    add column search_text text
    generated always as (lower(title || chr(10) || coalesce(author, ''))) stored;

-- 검색어가 세 글자 이상일 때 쓰인다. 두 글자 검색어는 조각을 만들 수 없어 전체를 읽는다
create index ix_bib_record_search_text_trgm on bib_record using gin (search_text gin_trgm_ops);
