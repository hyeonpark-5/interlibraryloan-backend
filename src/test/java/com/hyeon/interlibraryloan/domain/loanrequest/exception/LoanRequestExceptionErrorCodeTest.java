package com.hyeon.interlibraryloan.domain.loanrequest.exception;

import static org.assertj.core.api.Assertions.assertThat;

import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestTransitionException.Rejection;
import com.hyeon.interlibraryloan.domain.loanrequest.type.RequestBlockReason;
import com.hyeon.interlibraryloan.global.exception.ErrorCode;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * 상호대차 예외가 어떤 API 오류로 나가는지 본다. 기대하는 코드와 상태 코드는 손으로 적었다.
 */
class LoanRequestExceptionErrorCodeTest {

	@ParameterizedTest(name = "{0} → {1} ({2})")
	@CsvSource({
			"INVALID_STATE, LOAN_REQUEST_INVALID_STATE, 409",
			"NOT_PERMITTED, LOAN_REQUEST_NOT_PERMITTED, 403",
			"CANCEL_REASON_NOT_ALLOWED, CANCEL_REASON_NOT_ALLOWED, 403",
			"INVALID_RECEIVER, INVALID_RECEIVER, 422",
			"RECEIVER_NOT_ELIGIBLE, RECEIVER_NOT_ELIGIBLE, 422",
			"REQUESTER_RESTRICTED, REQUESTER_RESTRICTED, 422",
			"PICKUP_DEADLINE_NOT_PASSED, PICKUP_DEADLINE_NOT_PASSED, 409",
			"ACCESSORY_NOT_CONFIRMED, ACCESSORY_NOT_CONFIRMED, 422"
	})
	@DisplayName("상태머신의 거부 이유마다 오류 코드와 상태 코드가 정해져 있다")
	void rejectionErrorCode(Rejection rejection, ErrorCode expectedCode, int expectedStatus) {
		// when
		LoanRequestTransitionException exception = new LoanRequestTransitionException(rejection, "거부");

		// then
		assertThat(exception.getErrorCode()).isEqualTo(expectedCode);
		assertThat(exception.getErrorCode().getStatus().value()).isEqualTo(expectedStatus);
	}

	@Test
	@DisplayName("거부 이유 표에 빠진 이유가 없다")
	void everyRejectionIsCovered() {
		assertThat(Rejection.values()).hasSize(8);
	}

	@Test
	@DisplayName("사전 차단은 422로 나가고, 걸린 이유를 모두 코드와 안내 문구로 싣는다")
	void blockedDetails() {
		// given: 일부러 정의된 순서와 다르게 넣는다
		LoanRequestBlockedException exception = new LoanRequestBlockedException(
				Set.of(RequestBlockReason.SAME_LIBRARY, RequestBlockReason.PATRON_WITHDRAWN));

		// then
		assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.LOAN_REQUEST_BLOCKED);
		assertThat(exception.getErrorCode().getStatus().value()).isEqualTo(422);
		assertThat(exception.getDetails()).isEqualTo(Map.of("reasons", List.of(
				Map.of("code", "PATRON_WITHDRAWN", "message", "탈퇴한 이용자는 신청할 수 없습니다"),
				Map.of("code", "SAME_LIBRARY", "message", "소속 도서관의 자료는 상호대차로 신청할 수 없습니다"))));
	}
}
