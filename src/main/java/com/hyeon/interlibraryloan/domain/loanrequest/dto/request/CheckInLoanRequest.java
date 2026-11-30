package com.hyeon.interlibraryloan.domain.loanrequest.dto.request;

import com.hyeon.interlibraryloan.domain.loanrequest.type.InspectionResult;

/**
 * 반납 입력. 둘 다 없어도 된다.
 *
 * @param accessoryConfirmed 부록이 함께 돌아온 것을 확인했는가. 부록이 딸린 책이면 true여야 받을 수 있다. 없으면 false로 본다
 * @param inspection         검수 결과. 제공관에서 받을 때만 쓰고, 그때는 꼭 있어야 한다
 */
public record CheckInLoanRequest(Boolean accessoryConfirmed, InspectionResult inspection) {

	/** 본문 없이 보낸 반납 */
	public static CheckInLoanRequest empty() {
		return new CheckInLoanRequest(null, null);
	}

	public boolean isAccessoryConfirmed() {
		return Boolean.TRUE.equals(accessoryConfirmed);
	}
}
