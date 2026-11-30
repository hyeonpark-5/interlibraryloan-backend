package com.hyeon.interlibraryloan.domain.loanrequest.type;

/**
 * 배송 방향. 값 목록은 shipment 테이블의 ck_shipment_direction과 같아야 한다.
 */
public enum ShipmentDirection {
	/** 발송. 제공관에서 요청관으로 */
	OUTBOUND,
	/** 회송. 요청관에서 제공관으로 */
	RETURN
}
