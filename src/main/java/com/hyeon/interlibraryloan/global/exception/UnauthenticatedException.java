package com.hyeon.interlibraryloan.global.exception;

/**
 * 누가 요청했는지 확인할 수 없다. 계정 정보가 없거나, 쓸 수 없는 계정이다.
 */
public class UnauthenticatedException extends BusinessException {

	public UnauthenticatedException(String message) {
		super(ErrorCode.UNAUTHENTICATED, message);
	}
}
