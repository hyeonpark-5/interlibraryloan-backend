package com.hyeon.interlibraryloan.domain.member.repository;

import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.type.PatronStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface PatronRepository extends JpaRepository<Patron, Long> {

	Optional<Patron> findByLibraryIdAndCardNumber(Long libraryId, String cardNumber);

	long countByLibraryId(Long libraryId);

	/** 그 도서관의 그 상태 이용자를 회원증 번호 순으로 */
	List<Patron> findByLibraryIdAndStatusOrderByCardNumber(Long libraryId, PatronStatus status);

	/** 온라인 계정으로 이용자를 찾는다. 계정 하나에 이용자는 하나다 */
	Optional<Patron> findByAppUserId(Long appUserId);

	/**
	 * 이용자 행을 잠그고 읽는다. 같은 이용자의 신청을 한 줄로 세워,
	 * 동시에 두 건을 신청해 진행 중 한도를 넘는 일을 막는다.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from Patron p where p.id = :id")
	Optional<Patron> findByIdForUpdate(Long id);
}
