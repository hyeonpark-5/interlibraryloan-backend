package com.hyeon.interlibraryloan.global.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/**
 * API 오류 코드. 오류 응답의 code에 이름이 그대로 실린다.
 * <p>
 * 클라이언트는 문구가 아니라 이 코드를 보고 분기한다. 그래서 한번 내보낸 이름은 바꾸지 않는다.
 */
@Getter
@RequiredArgsConstructor
public enum ErrorCode {

	// 공통
	INVALID_INPUT(HttpStatus.BAD_REQUEST, "입력 값이 올바르지 않습니다"),
	UNAUTHENTICATED(HttpStatus.UNAUTHORIZED, "누가 요청했는지 확인할 수 없습니다"),
	ACCESS_DENIED(HttpStatus.FORBIDDEN, "이 기능을 쓸 수 없는 계정입니다"),
	INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버에서 처리하지 못했습니다"),

	// 찾는 대상이 없음
	LOAN_REQUEST_NOT_FOUND(HttpStatus.NOT_FOUND, "상호대차 요청을 찾을 수 없습니다"),
	BOOK_NOT_FOUND(HttpStatus.NOT_FOUND, "책을 찾을 수 없습니다"),
	ITEM_NOT_FOUND(HttpStatus.NOT_FOUND, "자료를 찾을 수 없습니다"),
	PATRON_NOT_FOUND(HttpStatus.NOT_FOUND, "이용자를 찾을 수 없습니다"),
	FAMILY_NOT_FOUND(HttpStatus.NOT_FOUND, "가족으로 묶여 있지 않은 이용자입니다"),
	NOTIFICATION_NOT_FOUND(HttpStatus.NOT_FOUND, "알림을 찾을 수 없습니다"),

	// 상호대차 요청
	LOAN_REQUEST_BLOCKED(HttpStatus.UNPROCESSABLE_CONTENT, "상호대차를 신청할 수 없습니다"),
	LOAN_REQUEST_INVALID_STATE(HttpStatus.CONFLICT, "지금 상태에서는 할 수 없는 행동입니다"),
	LOAN_REQUEST_NOT_PERMITTED(HttpStatus.FORBIDDEN, "이 요청에 할 수 없는 행동입니다"),
	CANCEL_REASON_NOT_ALLOWED(HttpStatus.FORBIDDEN, "고를 수 없는 취소 사유입니다"),
	INVALID_RECEIVER(HttpStatus.UNPROCESSABLE_CONTENT, "신청자 본인이나 가족에게만 대출할 수 있습니다"),
	RECEIVER_NOT_ELIGIBLE(HttpStatus.UNPROCESSABLE_CONTENT, "지금은 책을 대신 받을 수 없는 가족입니다"),
	REQUESTER_RESTRICTED(HttpStatus.UNPROCESSABLE_CONTENT, "신청자가 이용 제한 중이라 책을 내줄 수 없습니다"),
	PICKUP_DEADLINE_NOT_PASSED(HttpStatus.CONFLICT, "수령 기한이 아직 지나지 않았습니다"),
	ACCESSORY_NOT_CONFIRMED(HttpStatus.UNPROCESSABLE_CONTENT, "부록을 확인해야 반납받을 수 있습니다"),

	// 가족
	FAMILY_NOT_PERMITTED(HttpStatus.FORBIDDEN, "이 가족을 다룰 수 없는 사서입니다"),
	FAMILY_GROUP_CONFLICT(HttpStatus.CONFLICT, "서로 다른 가족에 속한 이용자를 함께 묶을 수 없습니다"),
	FAMILY_MEMBER_NOT_ELIGIBLE(HttpStatus.UNPROCESSABLE_CONTENT, "가족으로 묶을 수 없는 이용자입니다"),
	FAMILY_SIZE_EXCEEDED(HttpStatus.UNPROCESSABLE_CONTENT, "한 가족에 묶을 수 있는 인원을 넘었습니다");

	private final HttpStatus status;

	/** 오류 종류를 한 줄로 설명하는 고정 문구. 건마다 달라지는 내용은 예외 메시지에 담는다 */
	private final String title;
}
