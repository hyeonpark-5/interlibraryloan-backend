package com.hyeon.interlibraryloan.domain.loanrequest.service.command;

import com.hyeon.interlibraryloan.domain.loanrequest.type.CancelReasonCode;
import java.util.Objects;

/**
 * 취소.
 *
 * @param reason 취소 사유. 발송 전(REQUESTED)에는 꼭 있어야 한다.
 *               발송 불가 확인 뒤에는 그때 기록한 사유로 취소하므로 이 값은 쓰지 않는다
 * @param memo   도서관 간 메모. 사유가 요구하면 꼭 있어야 한다. 발송 불가 확인 뒤에는 쓰지 않는다
 */
public record CancelLoanCommand(Long loanRequestId, CancelReasonCode reason, String memo) {

	public CancelLoanCommand {
		Objects.requireNonNull(loanRequestId, "loanRequestId");
	}

	/** 사유를 따로 고르지 않는 취소. 발송 불가 확인 뒤의 취소에 쓴다 */
	public static CancelLoanCommand withRecordedReason(Long loanRequestId) {
		return new CancelLoanCommand(loanRequestId, null, null);
	}
}
