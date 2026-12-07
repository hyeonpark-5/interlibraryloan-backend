package com.hyeon.interlibraryloan.domain.loanrequest.repository;

import com.hyeon.interlibraryloan.domain.loanrequest.entity.Loan;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface LoanRepository extends JpaRepository<Loan, Long> {

	/**
	 * 이용자가 이 도서관에서 빌린 책을 반납하지 않은 채 반납예정일이 지났는가.
	 * 반납예정일은 빌릴 수 있는 마지막 날이므로 그다음 날부터 연체다.
	 * 대출 중인 요청만 본다. 분실로 끝난 요청은 반납 기록이 없지만 연체가 아니다.
	 */
	@Query("""
			select case when count(l) > 0 then true else false end
			from Loan l
			where l.loanRequest.patron.id = :patronId
			  and l.loanRequest.lendingLibrary.id = :lendingLibraryId
			  and l.loanRequest.status = com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus.ON_LOAN
			  and l.returnedAt is null
			  and l.dueDate < :today
			""")
	boolean existsOverdueAtLendingLibrary(Long patronId, Long lendingLibraryId, LocalDate today);

	/** 조회용. 대출 기록을 받아간 사람, 반납받은 도서관과 함께 읽는다. 아직 반납하지 않았으면 도서관은 없다 */
	@Query("""
			select l from Loan l
			join fetch l.receivedBy
			left join fetch l.returnedLibrary
			where l.loanRequestId = :loanRequestId
			""")
	Optional<Loan> findWithReceiverAndReturnedLibraryById(Long loanRequestId);
}
