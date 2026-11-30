package com.hyeon.interlibraryloan.domain.loanrequest.service.command;

import java.util.Objects;

/**
 * 대출 처리.
 *
 * @param receiverPatronId 데스크에서 책을 받는 이용자. 신청자 본인이나 가족이어야 한다
 */
public record CheckOutLoanCommand(Long loanRequestId, Long receiverPatronId) {

	public CheckOutLoanCommand {
		Objects.requireNonNull(loanRequestId, "loanRequestId");
		Objects.requireNonNull(receiverPatronId, "receiverPatronId");
	}
}
