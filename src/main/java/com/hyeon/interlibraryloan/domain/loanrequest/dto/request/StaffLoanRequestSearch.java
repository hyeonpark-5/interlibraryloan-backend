package com.hyeon.interlibraryloan.domain.loanrequest.dto.request;

import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.type.StaffRequestSide;

/**
 * 사서의 요청 목록 조건. 주소의 쿼리 파라미터로 받는다.
 * <p>
 * 요청 번호가 있으면 그 번호로만 찾고 나머지 조건은 보지 않는다. 없으면 어느 쪽 목록인지가 꼭 있어야 한다.
 *
 * @param side      어느 쪽 목록인지
 * @param status    상태. 없으면 모든 상태
 * @param requestNo 요청 번호. 책에 끼운 띠지의 번호로 요청을 찾을 때 쓴다
 */
public record StaffLoanRequestSearch(StaffRequestSide side, LoanRequestStatus status, String requestNo) {

	public boolean hasRequestNo() {
		return requestNo != null && !requestNo.isBlank();
	}
}
