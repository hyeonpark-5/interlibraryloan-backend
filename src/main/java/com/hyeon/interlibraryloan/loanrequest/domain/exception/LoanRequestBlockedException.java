package com.hyeon.interlibraryloan.loanrequest.domain.exception;

import com.hyeon.interlibraryloan.common.exception.BusinessException;
import com.hyeon.interlibraryloan.common.exception.ErrorCode;
import com.hyeon.interlibraryloan.loanrequest.domain.type.RequestBlockReason;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.Getter;

/**
 * 사전 차단에 걸려 신청을 받지 않았다 (BR-01, BR-02, BR-20). 걸린 이유를 모두 담는다.
 */
@Getter
public class LoanRequestBlockedException extends BusinessException {

	private final Set<RequestBlockReason> reasons;

	public LoanRequestBlockedException(Set<RequestBlockReason> reasons) {
		super(ErrorCode.LOAN_REQUEST_BLOCKED, "상호대차를 신청할 수 없습니다: " + reasons);
		if (reasons.isEmpty()) {
			throw new IllegalArgumentException("차단 이유가 없으면 이 예외를 쓸 수 없습니다");
		}
		this.reasons = Set.copyOf(reasons);
	}

	/**
	 * 오류 응답의 reasons에 걸린 이유를 모두 싣는다. 이유마다 코드와 이용자에게 보여줄 안내 문구가 있다.
	 * 순서는 {@link RequestBlockReason}에 적힌 순서다.
	 */
	@Override
	public Map<String, Object> getDetails() {
		List<Map<String, String>> items = reasons.stream()
				.sorted()
				.map(reason -> Map.of("code", reason.name(), "message", reason.getDescription()))
				.toList();
		return Map.of("reasons", items);
	}
}
