package com.hyeon.interlibraryloan.domain.loanrequest.repository;

import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequestHistory;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface LoanRequestHistoryRepository extends JpaRepository<LoanRequestHistory, Long> {

	/** 요청 상세의 타임라인. 일어난 순서대로 */
	List<LoanRequestHistory> findByLoanRequestIdOrderByOccurredAtAscIdAsc(Long loanRequestId);

	/** 이용자의 요청이 그 시각보다 뒤에 미수령으로 처리된 횟수 */
	@Query("""
			select count(h) from LoanRequestHistory h
			where h.loanRequest.patron.id = :patronId
			  and h.action = com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction.EXPIRE_PICKUP
			  and h.occurredAt > :since
			""")
	long countUnclaimedSince(Long patronId, Instant since);
}
