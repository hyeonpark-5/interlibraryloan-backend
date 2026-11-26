package com.hyeon.interlibraryloan.loanrequest.domain.repository;

import com.hyeon.interlibraryloan.loanrequest.domain.entity.CancelReason;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CancelReasonRepository extends JpaRepository<CancelReason, String> {
}
