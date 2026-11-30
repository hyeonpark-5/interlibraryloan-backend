package com.hyeon.interlibraryloan.loanrequest.application.query;

import com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 이용자의 내 신청 목록에서 보려는 범위.
 * 진행 중의 기준은 중복 신청과 동시 진행 한도에 쓰는 이용자 기준과 같다.
 */
public enum PatronRequestScope {

	/** 전체 */
	ALL,
	/** 진행 중. 발송 준비 중부터 대출 중까지 */
	ACTIVE,
	/** 지난 것. 반납했거나, 취소됐거나, 찾아가지 않았거나, 분실된 것 */
	PAST;

	public Set<LoanRequestStatus> statuses() {
		return Arrays.stream(LoanRequestStatus.values())
				.filter(status -> switch (this) {
					case ALL -> true;
					case ACTIVE -> status.isPatronActive();
					case PAST -> !status.isPatronActive();
				})
				.collect(Collectors.toUnmodifiableSet());
	}
}
