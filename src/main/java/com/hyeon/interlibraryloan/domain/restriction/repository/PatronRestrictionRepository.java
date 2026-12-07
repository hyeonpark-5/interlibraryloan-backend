package com.hyeon.interlibraryloan.domain.restriction.repository;

import com.hyeon.interlibraryloan.domain.restriction.entity.PatronRestriction;
import com.hyeon.interlibraryloan.domain.restriction.type.RestrictionReason;
import java.time.LocalDate;
import java.util.List;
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

	/**
	 * 조회용. 그날 이용자에게 걸려 있는 제한 모두를 도서관과 함께 읽는다. 첫날과 마지막 날을 포함한다.
	 * 모든 도서관에 걸린 제한은 도서관이 없다. 먼저 풀리는 것부터 나온다.
	 */
	@Query("""
			select r from PatronRestriction r
			left join fetch r.library
			where r.patron.id = :patronId
			  and r.startsOn <= :today
			  and r.endsOn >= :today
			order by r.endsOn, r.id
			""")
	List<PatronRestriction> findActiveWithLibrary(Long patronId, LocalDate today);

	/** 이용자가 그 사유로 받은 제한 가운데 가장 늦게 끝나는 것의 마지막 날. 받은 적이 없으면 비어 있다. */
	@Query("select max(r.endsOn) from PatronRestriction r where r.patron.id = :patronId and r.reason = :reason")
	Optional<LocalDate> findLastEndsOn(Long patronId, RestrictionReason reason);
}
