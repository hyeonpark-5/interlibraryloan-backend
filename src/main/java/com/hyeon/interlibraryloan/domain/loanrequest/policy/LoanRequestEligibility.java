package com.hyeon.interlibraryloan.domain.loanrequest.policy;

import com.hyeon.interlibraryloan.domain.loanrequest.type.RequestBlockReason;
import com.hyeon.interlibraryloan.domain.loanrequest.vo.RequestConditions;
import com.hyeon.interlibraryloan.domain.member.type.PatronStatus;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * 신청 사전 차단 (BR-01, BR-02, BR-20). 걸린 이유를 하나만 알려주지 않고 모두 모아 돌려준다.
 * 이용자가 한 번에 무엇을 해결해야 하는지 알 수 있게 하려는 것이다.
 * <p>
 * Spring과 DB에 의존하지 않는다. 필요한 사실은 {@link RequestConditions}로 받는다.
 * 요청관에 대출 가능한 같은 책이 있어도 막지 않는다. 담당자가 재량으로 연락한다.
 */
public final class LoanRequestEligibility {

	private LoanRequestEligibility() {
	}

	/** 신청을 막는 이유. 비어 있으면 신청할 수 있다. */
	public static Set<RequestBlockReason> evaluate(RequestConditions conditions) {
		Objects.requireNonNull(conditions, "conditions");
		Set<RequestBlockReason> reasons = EnumSet.noneOf(RequestBlockReason.class);

		if (conditions.patronStatus() == PatronStatus.WITHDRAWN) {
			reasons.add(RequestBlockReason.PATRON_WITHDRAWN);
		}
		if (conditions.overdueAtLendingLibrary()) {
			reasons.add(RequestBlockReason.OVERDUE_AT_LENDING_LIBRARY);
		}
		if (conditions.restrictedAtLendingLibrary()) {
			reasons.add(RequestBlockReason.RESTRICTED_AT_LENDING_LIBRARY);
		}
		if (conditions.restrictedForUnclaimed()) {
			reasons.add(RequestBlockReason.RESTRICTED_FOR_UNCLAIMED);
		}
		if (conditions.activeRequestCount() >= conditions.maxActiveRequests()) {
			reasons.add(RequestBlockReason.ACTIVE_LIMIT_REACHED);
		}
		if (conditions.sameBibInProgress()) {
			reasons.add(RequestBlockReason.SAME_BIB_IN_PROGRESS);
		}
		if (conditions.sameLibrary()) {
			reasons.add(RequestBlockReason.SAME_LIBRARY);
		}
		if (!conditions.borrowingLibraryEnabled()) {
			reasons.add(RequestBlockReason.BORROWING_LIBRARY_NOT_PARTICIPATING);
		}
		if (!conditions.lendingLibraryEnabled()) {
			reasons.add(RequestBlockReason.LENDING_LIBRARY_NOT_PARTICIPATING);
		}
		conditions.itemIneligibleReasons().forEach(itemReason -> reasons.add(RequestBlockReason.of(itemReason)));

		return Collections.unmodifiableSet(reasons);
	}
}
