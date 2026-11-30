package com.hyeon.interlibraryloan.domain.loanrequest.dto.response;

import java.time.Instant;
import java.time.LocalDate;

/**
 * 이용자가 보는 신청 한 건. 내부 상태 대신 이용자 표시 단계를 담는다.
 *
 * @param pickupLibraryName 책을 찾아갈 도서관. 이용자의 소속 도서관이다
 * @param pickupDueDate     수령 기한. 수령 대기일 때만 있다
 * @param dueDate           반납예정일. 대출 중일 때만 있다
 * @param notice            이용자 안내 문구. 취소됐거나 취소가 필요할 때만 있다. 도서관 간 메모는 담지 않는다 (BR-06)
 * @param cancellable       지금 이용자가 취소할 수 있는가
 */
public record PatronLoanRequestDetail(Long loanRequestId, String requestNo, StageView stage, Book book,
		String lendingLibraryName, String pickupLibraryName, Instant requestedAt, LocalDate pickupDueDate,
		LocalDate dueDate, String notice, boolean cancellable) {

	/** 신청한 책 */
	public record Book(String title, String volume, String author, String publisher, Short publishedYear) {
	}
}
