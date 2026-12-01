package com.hyeon.interlibraryloan.domain.book.repository;

import com.hyeon.interlibraryloan.domain.book.entity.BibRecord;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface BibRecordRepository extends JpaRepository<BibRecord, Long> {

	Optional<BibRecord> findByIsbn13(String isbn13);

	/** 이 ISBN들 가운데 이미 있는 서지. 받아온 자료를 넣을 때 한 번에 읽는다 */
	List<BibRecord> findByIsbn13In(Collection<String> isbn13s);

	/**
	 * 제목이나 저자에 검색어가 들어 있는 서지 한 쪽. 영문은 대소문자를 가리지 않는다.
	 *
	 * @param keyword LIKE의 특수 문자(%, _, \)를 \로 막아 둔 검색어
	 */
	@Query(value = """
			select b from BibRecord b
			where lower(b.title) like lower(concat('%', :keyword, '%')) escape '\\'
			   or lower(b.author) like lower(concat('%', :keyword, '%')) escape '\\'
			""",
			countQuery = """
			select count(b) from BibRecord b
			where lower(b.title) like lower(concat('%', :keyword, '%')) escape '\\'
			   or lower(b.author) like lower(concat('%', :keyword, '%')) escape '\\'
			""")
	Page<BibRecord> searchByTitleOrAuthor(String keyword, Pageable pageable);
}
