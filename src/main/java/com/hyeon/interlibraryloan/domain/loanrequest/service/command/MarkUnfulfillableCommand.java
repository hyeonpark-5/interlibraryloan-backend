package com.hyeon.interlibraryloan.domain.loanrequest.service.command;

import com.hyeon.interlibraryloan.domain.loanrequest.type.CancelReasonCode;
import java.util.Objects;

/**
 * 발송 불가 확인.
 *
 * @param reason 제공관 사유 (서가에 없음, 훼손 등)
 * @param memo   도서관 간 메모. 사유가 요구하면 꼭 있어야 한다
 */
public record MarkUnfulfillableCommand(Long loanRequestId, CancelReasonCode reason, String memo) {

	public MarkUnfulfillableCommand {
		Objects.requireNonNull(loanRequestId, "loanRequestId");
		Objects.requireNonNull(reason, "reason");
	}
}
