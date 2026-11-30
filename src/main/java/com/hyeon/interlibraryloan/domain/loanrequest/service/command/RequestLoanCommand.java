package com.hyeon.interlibraryloan.domain.loanrequest.service.command;

import java.util.Objects;

/**
 * 상호대차 신청. 이용자가 고른 자료 한 권을 받는다 (이용자가 도서관과 자료를 직접 고른다).
 * 신청자는 행위자에서 정해지므로 여기에는 없다.
 */
public record RequestLoanCommand(Long itemId) {

	public RequestLoanCommand {
		Objects.requireNonNull(itemId, "itemId");
	}
}
