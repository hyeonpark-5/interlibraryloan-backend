package com.hyeon.interlibraryloan.domain.loanrequest.entity;

import com.hyeon.interlibraryloan.domain.loanrequest.event.LoanRequestEvent;
import com.hyeon.interlibraryloan.domain.loanrequest.event.LoanRequestEventType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 발행할 요청 이벤트를 먼저 저장해 둔 아웃박스 행 하나.
 * <p>
 * 일을 한 트랜잭션이 함께 저장한다. 따로 도는 스케줄러가 아직 발행하지 않은 행을 읽어 발행하고 발행 시각을 채운다.
 * 만든 뒤에 바뀌는 것은 발행 시각뿐이다.
 */
@Getter
@Entity
@Table(name = "loan_request_event_outbox")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LoanRequestEventOutbox {

	@Id
	@GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "loan_request_event_outbox_seq")
	@SequenceGenerator(name = "loan_request_event_outbox_seq", sequenceName = "loan_request_event_outbox_seq",
			allocationSize = 50)
	private Long id;

	/** 이벤트의 식별자. 컨슈머가 같은 이벤트를 한 번만 처리하도록 구분하는 값이다 */
	@Column(name = "event_id", nullable = false, updatable = false)
	private UUID eventId;

	@Enumerated(EnumType.STRING)
	@Column(name = "type", nullable = false, length = 30, updatable = false)
	private LoanRequestEventType type;

	@Column(name = "loan_request_id", nullable = false, updatable = false)
	private Long loanRequestId;

	/** 일이 일어난 시각 */
	@Column(name = "occurred_at", nullable = false, updatable = false)
	private Instant occurredAt;

	/** 이 행을 저장한 시각 */
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	/** 발행 시각. 아직 발행하지 않았으면 null */
	@Column(name = "published_at")
	private Instant publishedAt;

	private LoanRequestEventOutbox(LoanRequestEvent event, Instant now) {
		Objects.requireNonNull(event, "event");
		this.eventId = event.eventId();
		this.type = event.type();
		this.loanRequestId = event.loanRequestId();
		this.occurredAt = event.occurredAt();
		this.createdAt = Objects.requireNonNull(now, "now");
	}

	/** 이벤트를 아웃박스 행으로 옮긴다. */
	public static LoanRequestEventOutbox of(LoanRequestEvent event, Instant now) {
		return new LoanRequestEventOutbox(event, now);
	}

	/** 저장된 그대로의 이벤트. 식별자도 처음 것과 같다. */
	public LoanRequestEvent toEvent() {
		return new LoanRequestEvent(eventId, type, loanRequestId, occurredAt);
	}

	public boolean isPublished() {
		return publishedAt != null;
	}

	/** 발행한 것으로 표시한다. 이미 표시했으면 처음 시각을 그대로 둔다. */
	public void markPublished(Instant now) {
		Objects.requireNonNull(now, "now");
		if (publishedAt == null) {
			publishedAt = now;
		}
	}
}
