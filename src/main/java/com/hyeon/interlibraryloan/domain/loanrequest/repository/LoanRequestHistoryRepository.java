package com.hyeon.interlibraryloan.domain.loanrequest.repository;

import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequestHistory;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LoanRequestHistoryRepository extends JpaRepository<LoanRequestHistory, Long> {

	/** 요청 상세의 타임라인. 일어난 순서대로 */
	List<LoanRequestHistory> findByLoanRequestIdOrderByOccurredAtAscIdAsc(Long loanRequestId);
}
