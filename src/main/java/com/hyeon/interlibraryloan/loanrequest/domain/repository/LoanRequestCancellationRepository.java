package com.hyeon.interlibraryloan.loanrequest.domain.repository;

import com.hyeon.interlibraryloan.loanrequest.domain.entity.LoanRequestCancellation;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LoanRequestCancellationRepository extends JpaRepository<LoanRequestCancellation, Long> {
}
