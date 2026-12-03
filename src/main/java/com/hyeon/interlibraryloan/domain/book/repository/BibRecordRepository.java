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
	 * 제목이나 저자에 검색어가 들어 있는 서지 한 쪽. 트라이그램 인덱스를 쓴다.
	 * <p>
	 * 제목과 저자를 미리 소문자로 합쳐 둔 search_text 컬럼에서 찾는다.
	 * 검색어에 세 글자 이상 이어진 말이 있을 때만 쓴다. 그보다 짧으면 인덱스가 아무것도 걸러내지 못해
	 * 전체를 읽는 것보다 느려지므로 {@link #searchByFullScan}을 쓴다.
	 * 건수는 Spring Data가 같은 조건으로 한 번 더 센다.
	 *
	 * @param pattern 소문자로 바꾸고 LIKE의 특수 문자(%, _, \)를 \로 막은 뒤 앞뒤에 %를 붙인 검색어
	 */
	@Query("""
			select b from BibRecord b
			where b.searchText like :pattern escape '\\'
			""")
	Page<BibRecord> searchByTrigram(String pattern, Pageable pageable);

	/**
	 * {@link #searchByTrigram}과 같은 결과를 인덱스 없이 전체를 읽어 찾는다. 짧은 검색어에 쓴다.
	 * <p>
	 * 컬럼에 빈 문자열을 이어 붙여 인덱스 조건과 모양이 달라지게 했다.
	 * 이렇게 하지 않으면 DB가 검색어를 모르는 채로 세운 계획을 다시 쓰면서 짧은 검색어에도 인덱스를 고른다.
	 */
	@Query("""
			select b from BibRecord b
			where concat(b.searchText, '') like :pattern escape '\\'
			""")
	Page<BibRecord> searchByFullScan(String pattern, Pageable pageable);
}
