package com.hyeon.interlibraryloan.domain.loanrequest.dto.request;

import jakarta.validation.constraints.Size;

/**
 * 발송 입력. 둘 다 없어도 된다.
 *
 * @param trackingNo    운송장 번호. 여러 권을 한 번에 보내면 같은 번호를 쓴다
 * @param conditionNote 보낼 때의 책 상태
 */
public record ShipLoanRequest(
		@Size(max = 50, message = "운송장 번호는 50자까지입니다") String trackingNo,
		@Size(max = 500, message = "책 상태 메모는 500자까지입니다") String conditionNote) {

	/** 본문 없이 보낸 발송 */
	public static ShipLoanRequest empty() {
		return new ShipLoanRequest(null, null);
	}
}
