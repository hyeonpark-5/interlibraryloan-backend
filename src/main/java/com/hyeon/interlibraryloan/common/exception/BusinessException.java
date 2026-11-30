package com.hyeon.interlibraryloan.common.exception;

import java.util.Map;
import java.util.Objects;
import lombok.Getter;

/**
 * 규칙에 따라 요청을 받지 않았을 때 던지는 예외의 부모.
 * <p>
 * 오류 코드를 갖고 있어서 API 오류 응답으로 그대로 바뀐다.
 * 이 예외가 아닌 예외는 프로그램 오류로 보고 500으로 응답한다.
 */
@Getter
public abstract class BusinessException extends RuntimeException {

	private final ErrorCode errorCode;

	protected BusinessException(ErrorCode errorCode, String message) {
		super(message);
		this.errorCode = Objects.requireNonNull(errorCode, "errorCode");
	}

	/**
	 * 오류 응답에 더 실을 값. 이름과 값이 응답 JSON에 그대로 들어간다. 없으면 빈 맵이다.
	 */
	public Map<String, Object> getDetails() {
		return Map.of();
	}
}
