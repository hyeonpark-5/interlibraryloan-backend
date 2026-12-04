package com.hyeon.interlibraryloan.domain.loanrequest.event;

/**
 * 상호대차 요청에 일어난 일 가운데 밖으로 알리는 것.
 */
public enum LoanRequestEventType {

	/** 책이 요청관에 도착했다 */
	ARRIVED,

	/** 제공관이 보낼 수 없다고 확인했다 */
	MARKED_UNFULFILLABLE
}
