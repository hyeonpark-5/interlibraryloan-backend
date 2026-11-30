package com.hyeon.interlibraryloan.loanrequest.domain.vo;

import com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus;
import java.util.Objects;

/**
 * 한 요청에 얽힌 쪽들. 행위자가 이 요청에서 어느 쪽인지 가리는 데 필요한 값만 담는다.
 *
 * @param requesterPatronId  신청한 이용자
 * @param borrowingLibraryId 요청관
 * @param lendingLibraryId   제공관
 * @param status             지금 상태. 반납된 상태에서만 반납받은 도서관을 본다
 * @param returnedLibraryId  책을 반납받은 도서관. 아직 반납 전이면 null
 */
public record RequestParties(
		Long requesterPatronId,
		Long borrowingLibraryId,
		Long lendingLibraryId,
		LoanRequestStatus status,
		Long returnedLibraryId) {

	public RequestParties {
		Objects.requireNonNull(requesterPatronId, "requesterPatronId");
		Objects.requireNonNull(borrowingLibraryId, "borrowingLibraryId");
		Objects.requireNonNull(lendingLibraryId, "lendingLibraryId");
		Objects.requireNonNull(status, "status");
	}
}
