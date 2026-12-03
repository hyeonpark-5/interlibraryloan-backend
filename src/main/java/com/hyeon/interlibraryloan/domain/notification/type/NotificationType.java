package com.hyeon.interlibraryloan.domain.notification.type;

/**
 * 알림의 종류. 값 목록은 notification 테이블의 ck_notification_type과 같아야 한다.
 */
public enum NotificationType {
	/** 신청한 책이 받을 도서관에 도착했다 */
	ARRIVED,
	/** 신청한 책을 보낼 수 없는 것으로 확인됐다 */
	UNFULFILLABLE
}
