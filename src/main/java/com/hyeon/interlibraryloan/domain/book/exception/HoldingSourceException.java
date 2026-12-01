package com.hyeon.interlibraryloan.domain.book.exception;

import java.util.Objects;
import lombok.Getter;

/**
 * 소장 자료를 주는 바깥 시스템에서 받아오지 못했다.
 * <p>
 * 바깥 시스템의 오류(연결 실패, HTTP 오류, 예상과 다른 응답)는 모두 이 예외로 바꿔서 올린다.
 * 책 쪽은 바깥이 무엇으로 만들어졌는지 모르고 이유만 보고 판단한다.
 * 사용자의 요청을 거절하는 예외가 아니라 적재 작업이 다루는 예외다.
 */
@Getter
public class HoldingSourceException extends RuntimeException {

	public enum Reason {
		/** 연결 실패, 시간 초과, 바깥 서버 오류. 잠시 뒤 다시 하면 될 수 있다 */
		TEMPORARY(true),
		/** 응답은 왔지만 약속한 모양이 아니다 */
		INVALID_RESPONSE(false),
		/** 요청이 거절됐다. 키가 틀렸거나 파라미터가 잘못됐다. 다시 해도 같다 */
		REJECTED(false),
		/** 하루 호출 한도를 다 썼다. 오늘은 더 부를 수 없다 */
		QUOTA_EXCEEDED(false),
		/** 실패가 이어져 한동안 부르지 않기로 했다 (서킷 브레이커가 열림) */
		UNAVAILABLE(false);

		private final boolean retryable;

		Reason(boolean retryable) {
			this.retryable = retryable;
		}

		/** 곧바로 다시 시도해 볼 만한가 */
		public boolean isRetryable() {
			return retryable;
		}
	}

	private final Reason reason;

	public HoldingSourceException(Reason reason, String message) {
		this(reason, message, null);
	}

	public HoldingSourceException(Reason reason, String message, Throwable cause) {
		super(message, cause);
		this.reason = Objects.requireNonNull(reason, "reason");
	}
}
