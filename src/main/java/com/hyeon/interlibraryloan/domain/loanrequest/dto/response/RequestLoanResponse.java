package com.hyeon.interlibraryloan.domain.loanrequest.dto.response;

import com.hyeon.interlibraryloan.domain.loanrequest.service.RequestedLoan;

/**
 * 상호대차 신청 결과.
 *
 * @param requestNo 이용자와 사서가 부르는 요청 번호. 예) LR-20261129-000001
 */
public record RequestLoanResponse(Long loanRequestId, String requestNo) {

	public static RequestLoanResponse from(RequestedLoan requested) {
		return new RequestLoanResponse(requested.loanRequestId(), requested.requestNo().value());
	}
}
