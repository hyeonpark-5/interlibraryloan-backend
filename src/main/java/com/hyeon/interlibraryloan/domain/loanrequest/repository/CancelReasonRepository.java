package com.hyeon.interlibraryloan.domain.loanrequest.repository;

import com.hyeon.interlibraryloan.domain.loanrequest.entity.CancelReason;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CancelReasonRepository extends JpaRepository<CancelReason, String> {
}
