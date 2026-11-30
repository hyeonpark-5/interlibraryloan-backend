package com.hyeon.interlibraryloan.loanrequest.application.query;

import static com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus.ARRIVED;
import static com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus.CANCELLED;
import static com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus.COMPLETED;
import static com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus.LOST;
import static com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus.ON_LOAN;
import static com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus.REQUESTED;
import static com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus.RETURNED;
import static com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus.RETURN_SHIPPED;
import static com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus.SHIPPED;
import static com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus.UNCLAIMED;
import static com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus.UNFULFILLABLE;
import static org.assertj.core.api.Assertions.assertThat;

import com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 내 신청 목록의 범위가 어떤 상태를 담는지. 기대하는 상태는 손으로 적었다.
 */
class PatronRequestScopeTest {

	@Test
	@DisplayName("진행 중은 발송 준비 중부터 대출 중까지다. 발송 불가로 확인된 것도 취소 전까지는 진행 중이다")
	void active() {
		assertThat(PatronRequestScope.ACTIVE.statuses())
				.containsExactlyInAnyOrder(REQUESTED, UNFULFILLABLE, SHIPPED, ARRIVED, ON_LOAN);
	}

	@Test
	@DisplayName("지난 것은 반납했거나, 취소됐거나, 찾아가지 않았거나, 분실된 것이다")
	void past() {
		assertThat(PatronRequestScope.PAST.statuses())
				.containsExactlyInAnyOrder(UNCLAIMED, RETURNED, RETURN_SHIPPED, COMPLETED, CANCELLED, LOST);
	}

	@Test
	@DisplayName("전체는 모든 상태다")
	void all() {
		assertThat(PatronRequestScope.ALL.statuses()).containsExactlyInAnyOrder(LoanRequestStatus.values());
	}
}
