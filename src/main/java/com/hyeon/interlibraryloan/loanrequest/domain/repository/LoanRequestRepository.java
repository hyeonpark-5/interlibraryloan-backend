package com.hyeon.interlibraryloan.loanrequest.domain.repository;

import com.hyeon.interlibraryloan.loanrequest.domain.entity.LoanRequest;
import com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LoanRequestRepository extends JpaRepository<LoanRequest, Long> {

	Optional<LoanRequest> findByRequestNo(String requestNo);

	/** 이 상태들 중 하나인 이용자의 요청 수. 진행 중 한도에 쓴다 */
	long countByPatronIdAndStatusIn(Long patronId, Collection<LoanRequestStatus> statuses);

	/** 이용자가 이 서지를 이 상태들 중 하나로 신청해 두었는가. 같은 서지 중복 신청(BR-20)에 쓴다 */
	boolean existsByPatronIdAndBibRecordIdAndStatusIn(Long patronId, Long bibRecordId,
			Collection<LoanRequestStatus> statuses);
}
