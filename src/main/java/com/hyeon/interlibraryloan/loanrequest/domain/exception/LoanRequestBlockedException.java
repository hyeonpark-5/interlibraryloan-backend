package com.hyeon.interlibraryloan.loanrequest.domain.exception;

import com.hyeon.interlibraryloan.loanrequest.domain.type.RequestBlockReason;
import java.util.Set;
import lombok.Getter;

/**
 * 사전 차단에 걸려 신청을 받지 않았다 (BR-01, BR-02, BR-20). 걸린 이유를 모두 담는다.
 */
@Getter
public class LoanRequestBlockedException extends RuntimeException {

	private final Set<RequestBlockReason> reasons;

	public LoanRequestBlockedException(Set<RequestBlockReason> reasons) {
		super("상호대차를 신청할 수 없습니다: " + reasons);
		if (reasons.isEmpty()) {
			throw new IllegalArgumentException("차단 이유가 없으면 이 예외를 쓸 수 없습니다");
		}
		this.reasons = Set.copyOf(reasons);
	}
}
