package com.hyeon.interlibraryloan.loanrequest.application;

import com.hyeon.interlibraryloan.loanrequest.domain.type.InspectionResult;
import java.util.Objects;

/**
 * 완료.
 *
 * @param inspection 돌아온 책의 검수 결과. 꼭 있어야 한다
 */
public record CompleteLoanCommand(Long loanRequestId, InspectionResult inspection) {

	public CompleteLoanCommand {
		Objects.requireNonNull(loanRequestId, "loanRequestId");
		Objects.requireNonNull(inspection, "inspection");
	}
}
