package com.hyeon.interlibraryloan.global.exception;

/**
 * 누구인지는 알지만 이 기능을 쓸 수 없는 계정이다.
 */
public class ForbiddenException extends BusinessException {

	public ForbiddenException(String message) {
		super(ErrorCode.ACCESS_DENIED, message);
	}
}
