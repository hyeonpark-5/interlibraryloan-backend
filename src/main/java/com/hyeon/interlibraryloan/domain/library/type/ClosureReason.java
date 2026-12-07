package com.hyeon.interlibraryloan.domain.library.type;

/**
 * 도서관이 그날 쉬는 이유.
 */
public enum ClosureReason {

	/** 법정공휴일. 모든 도서관이 쉰다 */
	PUBLIC_HOLIDAY,

	/** 그 도서관의 정기 휴관일 */
	REGULAR_CLOSURE
}
