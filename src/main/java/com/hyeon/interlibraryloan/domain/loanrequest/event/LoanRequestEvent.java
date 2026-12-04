package com.hyeon.interlibraryloan.domain.loanrequest.event;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * 상호대차 요청에 일어난 일 하나. Kafka에 그대로 실린다.
 * <p>
 * 무슨 일이 어느 요청에 언제 일어났는지만 담는다. 책 제목이나 기한처럼 문구에 필요한 값은 받는 쪽이 요청을 읽어서 얻는다.
 *
 * @param eventId       이 일의 식별자. 같은 메시지가 두 번 와도 받는 쪽이 한 번만 처리하도록 구분하는 데 쓴다
 * @param type          무슨 일인가
 * @param loanRequestId 어느 요청인가
 * @param occurredAt    언제 일어났는가
 */
public record LoanRequestEvent(UUID eventId, LoanRequestEventType type, Long loanRequestId, Instant occurredAt) {

	public LoanRequestEvent {
		Objects.requireNonNull(eventId, "eventId");
		Objects.requireNonNull(type, "type");
		Objects.requireNonNull(loanRequestId, "loanRequestId");
		Objects.requireNonNull(occurredAt, "occurredAt");
	}

	public static LoanRequestEvent of(LoanRequestEventType type, Long loanRequestId, Instant occurredAt) {
		return new LoanRequestEvent(UUID.randomUUID(), type, loanRequestId, occurredAt);
	}
}
