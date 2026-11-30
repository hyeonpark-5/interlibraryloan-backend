package com.hyeon.interlibraryloan.loanrequest.domain.repository;

import com.hyeon.interlibraryloan.loanrequest.domain.entity.LoanRequest;
import com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface LoanRequestRepository extends JpaRepository<LoanRequest, Long> {

	Optional<LoanRequest> findByRequestNo(String requestNo);

	/**
	 * 요청 행을 잠그고 읽는다. 한 요청에 대한 행동을 한 줄로 세워,
	 * 이용자의 취소와 사서의 발송이 동시에 들어와도 뒤에 온 쪽이 바뀐 상태를 보고 거부되게 한다.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select r from LoanRequest r where r.id = :id")
	Optional<LoanRequest> findByIdForUpdate(Long id);

	/** 이 상태들 중 하나인 이용자의 요청 수. 진행 중 한도에 쓴다 */
	long countByPatronIdAndStatusIn(Long patronId, Collection<LoanRequestStatus> statuses);

	/** 이용자가 이 서지를 이 상태들 중 하나로 신청해 두었는가. 같은 서지 중복 신청(BR-20)에 쓴다 */
	boolean existsByPatronIdAndBibRecordIdAndStatusIn(Long patronId, Long bibRecordId,
			Collection<LoanRequestStatus> statuses);
}
