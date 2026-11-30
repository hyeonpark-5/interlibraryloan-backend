package com.hyeon.interlibraryloan.common.exception;

/**
 * 찾는 대상이 없다. 무엇이 없는지는 오류 코드로 구분한다.
 */
public class NotFoundException extends BusinessException {

	public NotFoundException(ErrorCode errorCode, String message) {
		super(errorCode, message);
	}
}
