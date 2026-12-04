package com.hyeon.interlibraryloan.domain.notification.entity;

import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.notification.type.NotificationType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 알림. 이용자의 알림함에 쌓이는 한 건이다.
 * <p>
 * 만든 뒤에 바뀌는 것은 읽은 시각뿐이다. 문장은 만들 때의 것을 그대로 둔다.
 * 요청은 id로만 가진다. 요청 쪽이 알림을 부르므로 알림이 요청 엔티티를 알면 서로 의존하게 된다.
 */
@Getter
@Entity
@Table(name = "notification")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification {

	/** 문장의 가장 긴 길이. notification.message 컬럼의 길이와 같다 */
	public static final int MAX_MESSAGE_LENGTH = 500;

	@Id
	@GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "notification_seq")
	@SequenceGenerator(name = "notification_seq", sequenceName = "notification_seq", allocationSize = 50)
	private Long id;

	/** 알림을 받는 이용자 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "patron_id", nullable = false, updatable = false)
	private Patron patron;

	/** 어느 요청에 대한 알림인지. 요청과 상관없는 알림이면 null */
	@Column(name = "loan_request_id", updatable = false)
	private Long loanRequestId;

	@Enumerated(EnumType.STRING)
	@Column(name = "type", nullable = false, length = 30, updatable = false)
	private NotificationType type;

	@Column(name = "message", nullable = false, length = MAX_MESSAGE_LENGTH, updatable = false)
	private String message;

	/** 이 알림을 만들게 한 이벤트의 식별자. 이벤트 없이 만든 알림이면 null. 같은 이벤트로 같은 사람에게는 한 건만 남는다 */
	@Column(name = "source_event_id", updatable = false)
	private UUID sourceEventId;

	/** 읽은 시각. 아직 읽지 않았으면 null */
	@Column(name = "read_at")
	private Instant readAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	private Notification(Patron patron, NotificationType type, Long loanRequestId, String message, Instant now) {
		this.patron = Objects.requireNonNull(patron, "patron");
		this.type = Objects.requireNonNull(type, "type");
		this.loanRequestId = loanRequestId;
		this.message = Objects.requireNonNull(message, "message");
		this.createdAt = Objects.requireNonNull(now, "now");
		if (message.isBlank()) {
			throw new IllegalArgumentException("알림 문장이 비어 있습니다");
		}
		if (message.length() > MAX_MESSAGE_LENGTH) {
			throw new IllegalArgumentException("알림 문장이 " + MAX_MESSAGE_LENGTH + "자를 넘습니다");
		}
	}

	/**
	 * 요청에 대한 알림.
	 *
	 * @param patron        알림을 받는 이용자
	 * @param loanRequestId 알림이 가리키는 요청의 id
	 */
	public static Notification aboutLoanRequest(Patron patron, NotificationType type, Long loanRequestId,
			String message, Instant now) {
		Objects.requireNonNull(loanRequestId, "loanRequestId");
		return new Notification(patron, type, loanRequestId, message, now);
	}

	/**
	 * 요청 이벤트를 받아 만드는 알림.
	 *
	 * @param sourceEventId 알림을 만들게 한 이벤트의 식별자
	 */
	public static Notification fromLoanRequestEvent(Patron patron, NotificationType type, Long loanRequestId,
			String message, UUID sourceEventId, Instant now) {
		Notification notification = aboutLoanRequest(patron, type, loanRequestId, message, now);
		notification.sourceEventId = Objects.requireNonNull(sourceEventId, "sourceEventId");
		return notification;
	}

	public boolean isRead() {
		return readAt != null;
	}

	/** 읽은 것으로 표시한다. 이미 읽은 알림이면 처음 읽은 시각을 그대로 둔다. */
	public void markRead(Instant now) {
		Objects.requireNonNull(now, "now");
		if (readAt == null) {
			readAt = now;
		}
	}
}
