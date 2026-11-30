package com.hyeon.interlibraryloan.domain.loanrequest.service.command;

import java.util.Objects;

/**
 * 발송.
 *
 * @param trackingNo    운송장 번호. 없어도 된다. 여러 권을 한 번에 보내면 같은 번호를 쓴다
 * @param conditionNote 보낼 때의 책 상태. 돌아온 책이 이 기록보다 더 훼손됐는지 가리는 기준이 된다
 */
public record ShipLoanCommand(Long loanRequestId, String trackingNo, String conditionNote) {

	public ShipLoanCommand {
		Objects.requireNonNull(loanRequestId, "loanRequestId");
	}
}
