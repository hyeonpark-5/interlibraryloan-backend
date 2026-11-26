package com.hyeon.interlibraryloan.loanrequest.domain.repository;

import com.hyeon.interlibraryloan.loanrequest.domain.entity.LoanRequestHistory;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LoanRequestHistoryRepository extends JpaRepository<LoanRequestHistory, Long> {

	/** 요청 상세의 타임라인. 일어난 순서대로 */
	List<LoanRequestHistory> findByLoanRequestIdOrderByOccurredAtAscIdAsc(Long loanRequestId);
}
