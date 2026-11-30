package com.hyeon.interlibraryloan.domain.loanrequest.service.command;

import java.util.Objects;

/**
 * 회송.
 *
 * @param trackingNo    운송장 번호. 없어도 된다. 여러 권을 모아 보내면 같은 번호를 쓴다
 * @param conditionNote 보낼 때의 책 상태
 */
public record ReturnShipLoanCommand(Long loanRequestId, String trackingNo, String conditionNote) {

	public ReturnShipLoanCommand {
		Objects.requireNonNull(loanRequestId, "loanRequestId");
	}
}
