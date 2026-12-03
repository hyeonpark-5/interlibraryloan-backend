package com.hyeon.interlibraryloan.domain.loanrequest.exception;

import com.hyeon.interlibraryloan.global.exception.BusinessException;
import com.hyeon.interlibraryloan.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 상태머신이 행동을 거부했다. 거부 이유를 함께 담고, 이유마다 API 오류 코드가 정해져 있다.
 */
@Getter
public class LoanRequestTransitionException extends BusinessException {

	@Getter
	@RequiredArgsConstructor
	public enum Rejection {
		/** 지금 상태에서는 할 수 없는 행동 */
		INVALID_STATE(ErrorCode.LOAN_REQUEST_INVALID_STATE),
		/** 이 요청과의 관계로는 할 수 없는 행동 */
		NOT_PERMITTED(ErrorCode.LOAN_REQUEST_NOT_PERMITTED),
		/** 이 관계로는 고를 수 없는 취소 사유 */
		CANCEL_REASON_NOT_ALLOWED(ErrorCode.CANCEL_REASON_NOT_ALLOWED),
		/** 본인이나 가족이 아닌 사람에게 대출하려 함 */
		INVALID_RECEIVER(ErrorCode.INVALID_RECEIVER),
		/** 가족이지만 탈퇴했거나 이용 제한 중이라 대신 받을 수 없음 */
		RECEIVER_NOT_ELIGIBLE(ErrorCode.RECEIVER_NOT_ELIGIBLE),
		/** 신청자가 이용 제한 중이라 본인도 가족도 책을 받을 수 없음 */
		REQUESTER_RESTRICTED(ErrorCode.REQUESTER_RESTRICTED),
		/** 수령 기한이 아직 지나지 않았는데 미수령으로 처리하려 함 */
		PICKUP_DEADLINE_NOT_PASSED(ErrorCode.PICKUP_DEADLINE_NOT_PASSED),
		/** 부록이 딸린 책인데 부록이 함께 돌아왔는지 확인하지 않고 반납받으려 함 */
		ACCESSORY_NOT_CONFIRMED(ErrorCode.ACCESSORY_NOT_CONFIRMED);

		private final ErrorCode errorCode;
	}

	private final Rejection rejection;

	public LoanRequestTransitionException(Rejection rejection, String message) {
		super(rejection.getErrorCode(), message);
		this.rejection = rejection;
	}
}
