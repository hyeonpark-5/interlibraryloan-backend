package com.hyeon.interlibraryloan.domain.loanrequest.type;

/**
 * 상호대차 요청에 가할 수 있는 행동. 상태 이력의 action 값과 같다.
 */
public enum LoanRequestAction {
	/** 신청 */
	REQUEST,
	/** 발송 */
	SHIP,
	/** 발송 불가 확인. 제공관이 사유를 기록하고 이용자의 취소를 기다린다 */
	MARK_UNFULFILLABLE,
	/** 발송 재개. 발송 불가로 확인했던 책을 다시 찾아, 이용자와 협의해 발송 대기로 되돌린다 */
	RESUME,
	/** 취소 (이용자 취소, 발송 불가) */
	CANCEL,
	/** 도착 확인 */
	ARRIVE,
	/** 수령, 대출 처리 */
	CHECK_OUT,
	/** 수령 기한 초과 처리 */
	EXPIRE_PICKUP,
	/** 반납 */
	CHECK_IN,
	/** 분실 처리 */
	REPORT_LOST,
	/** 회송 */
	RETURN_SHIP,
	/** 회송 도착, 검수, 완료 */
	COMPLETE
}
