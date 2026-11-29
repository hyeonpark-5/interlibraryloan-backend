package com.hyeon.interlibraryloan.loanrequest.domain.repository;

import com.hyeon.interlibraryloan.loanrequest.domain.entity.Loan;
import java.time.LocalDate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface LoanRepository extends JpaRepository<Loan, Long> {

	/**
	 * 이용자가 이 도서관에서 빌린 책을 반납하지 않은 채 반납예정일이 지났는가.
	 * 반납예정일은 빌릴 수 있는 마지막 날이므로 그다음 날부터 연체다.
	 */
	@Query("""
			select case when count(l) > 0 then true else false end
			from Loan l
			where l.loanRequest.patron.id = :patronId
			  and l.loanRequest.lendingLibrary.id = :lendingLibraryId
			  and l.returnedAt is null
			  and l.dueDate < :today
			""")
	boolean existsOverdueAtLendingLibrary(Long patronId, Long lendingLibraryId, LocalDate today);
}
