package com.hyeon.interlibraryloan.domain.loanrequest.vo;

import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import java.time.LocalDate;
import java.util.Objects;

/**
 * 이용자의 진행 중인 요청 하나에서, 무엇이 급한지 판단하는 데 필요한 사실만 뽑은 것.
 * 판단은 {@link com.hyeon.interlibraryloan.domain.loanrequest.policy.RequestUrgency}가 한다.
 *
 * @param pickupDueDate 수령 기한. 도착하기 전에는 null
 * @param dueDate       반납예정일. 대출하기 전에는 null
 */
public record ActiveRequest(Long loanRequestId, String title, String lendingLibraryName, LoanRequestStatus status,
		LocalDate pickupDueDate, LocalDate dueDate) {

	public ActiveRequest {
		Objects.requireNonNull(loanRequestId, "loanRequestId");
		Objects.requireNonNull(status, "status");
		if (status == LoanRequestStatus.ARRIVED) {
			Objects.requireNonNull(pickupDueDate, "수령 대기인 요청은 수령 기한이 필요합니다");
		}
		if (status == LoanRequestStatus.ON_LOAN) {
			Objects.requireNonNull(dueDate, "대출 중인 요청은 반납예정일이 필요합니다");
		}
	}

	/**
	 * 그날 연체 중인가. 반납예정일은 빌릴 수 있는 마지막 날이므로 그다음 날부터 연체다.
	 * 신청을 막을 때 쓰는 기준과 같다.
	 */
	public boolean isOverdueOn(LocalDate today) {
		return status == LoanRequestStatus.ON_LOAN && dueDate.isBefore(today);
	}
}
