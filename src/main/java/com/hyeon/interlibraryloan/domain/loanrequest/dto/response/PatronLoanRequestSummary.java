package com.hyeon.interlibraryloan.domain.loanrequest.dto.response;

import java.time.Instant;
import java.time.LocalDate;

/**
 * 이용자의 내 신청 목록 한 줄.
 *
 * @param pickupDueDate 수령 기한. 수령 대기일 때만 있다
 * @param dueDate       반납예정일. 대출 중일 때만 있다
 */
public record PatronLoanRequestSummary(Long loanRequestId, String requestNo, StageView stage, String title,
		String author, String lendingLibraryName, Instant requestedAt, LocalDate pickupDueDate, LocalDate dueDate) {
}
