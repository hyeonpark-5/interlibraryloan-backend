package com.hyeon.interlibraryloan.domain.loanrequest.repository;

import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequestEventOutbox;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LoanRequestEventOutboxRepository extends JpaRepository<LoanRequestEventOutbox, Long> {

	Optional<LoanRequestEventOutbox> findByEventId(UUID eventId);

	/**
	 * 아직 발행하지 않은 행을 저장된 순서대로 읽으면서 잠근다.
	 * <p>
	 * 다른 서버의 스케줄러가 이미 잠근 행은 기다리지 않고 건너뛴다. 그래서 서버가 여럿이어도 같은 행을 함께 잡지 않는다.
	 * 잠금은 트랜잭션이 끝날 때 풀리므로 트랜잭션 안에서 불러야 한다.
	 */
	@Query(value = """
			select * from loan_request_event_outbox
			where published_at is null
			order by id
			limit :limit
			for update skip locked
			""", nativeQuery = true)
	List<LoanRequestEventOutbox> findUnpublishedForUpdate(@Param("limit") int limit);
}
