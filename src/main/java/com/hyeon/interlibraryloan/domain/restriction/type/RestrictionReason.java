package com.hyeon.interlibraryloan.domain.restriction.type;

/**
 * 이용 제한 사유. 값 목록은 patron_restriction 테이블의 ck_patron_restriction_reason과 같아야 한다.
 */
public enum RestrictionReason {
	/** 연체한 책을 반납했다. 연체한 책의 도서관에만 걸린다 */
	OVERDUE,
	/** 도착한 책을 여러 번 찾아가지 않았다. 모든 도서관에 걸린다 */
	UNCLAIMED
}
