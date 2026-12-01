package com.hyeon.interlibraryloan.domain.book.repository;

import com.hyeon.interlibraryloan.domain.book.entity.Item;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ItemRepository extends JpaRepository<Item, Long> {

	Optional<Item> findByLibraryIdAndBarcode(Long libraryId, String barcode);

	/** 이 도서관에 이미 들어 있는 책 고유키. 받아온 자료 가운데 넣지 않을 것을 가려내는 데 쓴다 */
	@Query("select i.sourceBookKey from Item i where i.library.id = :libraryId and i.sourceBookKey in :sourceBookKeys")
	Set<Long> findExistingSourceBookKeys(Long libraryId, Collection<Long> sourceBookKeys);

	/** 이 도서관에 이미 들어 있는 등록번호. 등록번호는 도서관 안에서 유일해야 한다 */
	@Query("select i.barcode from Item i where i.library.id = :libraryId and i.barcode in :barcodes")
	Set<String> findExistingBarcodes(Long libraryId, Collection<String> barcodes);

	/** 조회용. 여러 서지의 자료를 소장 도서관, 자료 유형과 함께 한 쿼리로 읽는다 */
	@Query("""
			select i from Item i
			join fetch i.library
			join fetch i.materialType
			where i.bibRecord.id in :bibRecordIds
			""")
	List<Item> findWithLibraryByBibRecordIdIn(Collection<Long> bibRecordIds);

	/**
	 * 사서의 자료 찾기. 등록번호가 같은 자료를 서지, 도서관과 함께 읽는다.
	 * 등록번호는 도서관 안에서만 유일해서 도서관마다 하나씩 나올 수 있다.
	 */
	@Query("""
			select i from Item i
			join fetch i.bibRecord
			join fetch i.library l
			where i.barcode = :barcode
			order by l.name, i.id
			""")
	List<Item> findWithBookAndLibraryByBarcode(String barcode);

	/**
	 * 사서의 자료 찾기. 한 도서관의 자료 가운데 제목이나 저자에 검색어가 들어 있는 것을 제목 순서로 한 쪽 읽는다.
	 *
	 * @param keyword LIKE의 특수 문자(%, _, \)를 \로 막아 둔 검색어
	 */
	@Query(value = """
			select i from Item i
			join fetch i.bibRecord b
			join fetch i.library
			where i.library.id = :libraryId
			  and (lower(b.title) like lower(concat('%', :keyword, '%')) escape '\\'
			    or lower(b.author) like lower(concat('%', :keyword, '%')) escape '\\')
			order by b.title, i.id
			""",
			countQuery = """
			select count(i) from Item i
			join i.bibRecord b
			where i.library.id = :libraryId
			  and (lower(b.title) like lower(concat('%', :keyword, '%')) escape '\\'
			    or lower(b.author) like lower(concat('%', :keyword, '%')) escape '\\')
			""")
	Page<Item> searchInLibrary(Long libraryId, String keyword, Pageable pageable);

	/**
	 * 자료 행을 잠그고 읽는다. 같은 자료를 두 사람이 동시에 신청하면 뒤 사람은 앞 신청이 끝날 때까지 기다린 뒤
	 * 이미 배정된 상태를 보게 된다.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select i from Item i where i.id = :id")
	Optional<Item> findByIdForUpdate(Long id);
}
