package com.hyeon.interlibraryloan.domain.loanrequest.service.command;

import com.hyeon.interlibraryloan.domain.loanrequest.type.InspectionResult;
import java.util.Objects;

/**
 * 반납.
 *
 * @param accessoryConfirmed 부록이 함께 돌아온 것을 확인했는가. 부록이 딸린 책이면 true여야 받을 수 있다
 * @param inspection         검수 결과. 제공관에서 받을 때만 쓰고, 그때는 꼭 있어야 한다.
 *                           다른 도서관에서 받을 때는 쓰지 않는다. 검수는 책이 제공관에 돌아간 뒤에 한다
 */
public record CheckInLoanCommand(Long loanRequestId, boolean accessoryConfirmed, InspectionResult inspection) {

	public CheckInLoanCommand {
		Objects.requireNonNull(loanRequestId, "loanRequestId");
	}
}
