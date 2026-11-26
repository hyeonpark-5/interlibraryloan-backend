package com.hyeon.interlibraryloan.loanrequest.domain.repository;

import com.hyeon.interlibraryloan.loanrequest.domain.entity.Loan;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LoanRepository extends JpaRepository<Loan, Long> {
}
