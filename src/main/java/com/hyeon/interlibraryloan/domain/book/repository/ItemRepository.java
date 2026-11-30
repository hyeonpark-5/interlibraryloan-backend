package com.hyeon.interlibraryloan.domain.book.repository;

import com.hyeon.interlibraryloan.domain.book.entity.Item;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ItemRepository extends JpaRepository<Item, Long> {

	Optional<Item> findByLibraryIdAndBarcode(Long libraryId, String barcode);

	/** 조회용. 여러 서지의 자료를 소장 도서관, 자료 유형과 함께 한 쿼리로 읽는다 */
	@Query("""
			select i from Item i
			join fetch i.library
			join fetch i.materialType
			where i.bibRecord.id in :bibRecordIds
			""")
	List<Item> findWithLibraryByBibRecordIdIn(Collection<Long> bibRecordIds);

	/**
	 * 자료 행을 잠그고 읽는다. 같은 자료를 두 사람이 동시에 신청하면 뒤 사람은 앞 신청이 끝날 때까지 기다린 뒤
	 * 이미 배정된 상태를 보게 된다.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select i from Item i where i.id = :id")
	Optional<Item> findByIdForUpdate(Long id);
}
