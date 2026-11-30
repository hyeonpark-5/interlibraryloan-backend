package com.hyeon.interlibraryloan.domain.loanrequest.repository;

import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequestCancellation;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface LoanRequestCancellationRepository extends JpaRepository<LoanRequestCancellation, Long> {

	/** 조회용. 여러 요청의 취소 기록을 사유(표시명, 이용자 안내 문구)와 함께 한 쿼리로 읽는다 */
	@Query("select c from LoanRequestCancellation c join fetch c.cancelReason where c.loanRequestId in :loanRequestIds")
	List<LoanRequestCancellation> findWithReasonByLoanRequestIdIn(Collection<Long> loanRequestIds);
}
