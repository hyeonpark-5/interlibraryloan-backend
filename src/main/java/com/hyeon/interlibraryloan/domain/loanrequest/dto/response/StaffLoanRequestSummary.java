package com.hyeon.interlibraryloan.domain.loanrequest.dto.response;

import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import java.time.Instant;
import java.time.LocalDate;

/**
 * 사서의 요청 목록 한 줄.
 *
 * @param patronName    신청한 이용자. 요청관 사서가 아니면 가운데를 가린 이름
 * @param barcode       배정 자료의 등록번호
 * @param callNumber    청구기호. 제공관 사서가 서가에서 책을 찾는 데 쓴다
 * @param pickupDueDate 수령 기한. 도착한 뒤에 있다
 */
public record StaffLoanRequestSummary(Long loanRequestId, String requestNo, LoanRequestStatus status, String title,
		String barcode, String callNumber, String patronName, String lendingLibraryName, String borrowingLibraryName,
		Instant requestedAt, LocalDate pickupDueDate) {
}
