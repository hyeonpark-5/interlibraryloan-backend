package com.hyeon.interlibraryloan.global.exception;

/**
 * 입력이 모자라거나 맞지 않는다. 형식 검증으로는 걸러낼 수 없고 상황을 봐야 알 수 있는 경우에 서비스가 던진다.
 * 예) 메모가 필요한 사유인데 메모가 없다.
 */
public class InvalidInputException extends BusinessException {

	public InvalidInputException(String message) {
		super(ErrorCode.INVALID_INPUT, message);
	}
}
