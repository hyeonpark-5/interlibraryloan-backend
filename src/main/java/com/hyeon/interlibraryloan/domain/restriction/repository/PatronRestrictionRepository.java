package com.hyeon.interlibraryloan.domain.restriction.repository;

import com.hyeon.interlibraryloan.domain.restriction.entity.PatronRestriction;
import java.time.LocalDate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PatronRestrictionRepository extends JpaRepository<PatronRestriction, Long> {

	/**
	 * 그날 이용자가 그 도서관에서 제한 중인가.
	 * 그 도서관에 걸린 제한과 모든 도서관에 걸린 제한을 함께 본다. 첫날과 마지막 날을 포함한다.
	 */
	@Query("""
			select count(r) > 0 from PatronRestriction r
			where r.patron.id = :patronId
			  and (r.library.id = :libraryId or r.library is null)
			  and r.startsOn <= :today
			  and r.endsOn >= :today
			""")
	boolean existsActiveAt(Long patronId, Long libraryId, LocalDate today);
}
