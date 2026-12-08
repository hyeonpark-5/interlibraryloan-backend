package com.hyeon.interlibraryloan.domain.loanrequest.repository;

import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequestEventOutbox;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LoanRequestEventOutboxRepository extends JpaRepository<LoanRequestEventOutbox, Long> {

	Optional<LoanRequestEventOutbox> findByEventId(UUID eventId);
}
