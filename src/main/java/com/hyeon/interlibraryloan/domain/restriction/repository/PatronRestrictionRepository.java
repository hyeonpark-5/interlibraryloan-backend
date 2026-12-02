package com.hyeon.interlibraryloan.domain.restriction.repository;

import com.hyeon.interlibraryloan.domain.restriction.entity.PatronRestriction;
import com.hyeon.interlibraryloan.domain.restriction.type.RestrictionReason;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PatronRestrictionRepository extends JpaRepository<PatronRestriction, Long> {

	/**
	 * 그날 이용자가 그 도서관에 걸린 제한을 받고 있는가. 첫날과 마지막 날을 포함한다.
	 * 모든 도서관에 걸린 제한은 보지 않는다.
	 */
	@Query("""
			select count(r) > 0 from PatronRestriction r
			where r.patron.id = :patronId
			  and r.library.id = :libraryId
			  and r.startsOn <= :today
			  and r.endsOn >= :today
			""")
	boolean existsActiveAtLibrary(Long patronId, Long libraryId, LocalDate today);

	/** 그날 이용자가 그 사유의 제한을 받고 있는가. 첫날과 마지막 날을 포함한다. */
	@Query("""
			select count(r) > 0 from PatronRestriction r
			where r.patron.id = :patronId
			  and r.reason = :reason
			  and r.startsOn <= :today
			  and r.endsOn >= :today
			""")
	boolean existsActiveByReason(Long patronId, RestrictionReason reason, LocalDate today);

	/** 이용자가 그 사유로 마지막에 제한받은 시각. 받은 적이 없으면 비어 있다. */
	@Query("select max(r.createdAt) from PatronRestriction r where r.patron.id = :patronId and r.reason = :reason")
	Optional<Instant> findLastCreatedAt(Long patronId, RestrictionReason reason);
}
