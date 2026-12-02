package com.hyeon.interlibraryloan.domain.member.type;

/**
 * 이용자 상태. 값 목록은 patron 테이블의 ck_patron_status와 같아야 한다.
 * 이용 제한은 상태가 아니라 이용자와 도서관별 제한 기록(patron_restriction)으로 따로 둔다.
 */
public enum PatronStatus {
	/** 정상 */
	ACTIVE,
	/** 탈퇴 */
	WITHDRAWN
}
