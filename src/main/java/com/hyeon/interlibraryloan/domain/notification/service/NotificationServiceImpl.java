package com.hyeon.interlibraryloan.domain.notification.service;

import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.notification.entity.Notification;
import com.hyeon.interlibraryloan.domain.notification.repository.NotificationRepository;
import com.hyeon.interlibraryloan.domain.notification.type.NotificationType;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.ActorType;
import com.hyeon.interlibraryloan.global.exception.ErrorCode;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link NotificationService} 구현.
 */
@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

	/** 문장에 넣는 책 제목의 가장 긴 길이. 넘으면 뒤를 자르고 말줄임표를 붙인다 */
	static final int MAX_TITLE_LENGTH = 100;

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("M월 d일");

	private final NotificationRepository notificationRepository;
	private final Clock clock;

	@Override
	@Transactional
	public void notifyArrived(Patron patron, Long loanRequestId, String bookTitle, String pickupLibraryName,
			LocalDate pickupDueDate, UUID sourceEventId) {
		Objects.requireNonNull(pickupLibraryName, "pickupLibraryName");
		Objects.requireNonNull(pickupDueDate, "pickupDueDate");
		String message = "신청하신 「%s」 도서가 %s에 도착했습니다. %s까지 찾아가 주세요."
				.formatted(shortTitle(bookTitle), pickupLibraryName, pickupDueDate.format(DATE));
		save(patron, NotificationType.ARRIVED, loanRequestId, message, sourceEventId);
	}

	@Override
	@Transactional
	public void notifyUnfulfillable(Patron patron, Long loanRequestId, String bookTitle, UUID sourceEventId) {
		String message = ("신청하신 「%s」 도서는 보내 드릴 수 없는 것으로 확인됐습니다."
				+ " 신청을 취소하시거나 도서관의 연락을 기다려 주세요.").formatted(shortTitle(bookTitle));
		save(patron, NotificationType.UNFULFILLABLE, loanRequestId, message, sourceEventId);
	}

	@Override
	@Transactional
	public void markRead(Long notificationId, Actor actor) {
		Objects.requireNonNull(notificationId, "notificationId");
		Long patronId = patronIdOf(actor);
		Notification notification = notificationRepository.findByIdAndPatronId(notificationId, patronId)
				.orElseThrow(() -> new NotFoundException(ErrorCode.NOTIFICATION_NOT_FOUND,
						"알림이 없습니다: " + notificationId));
		notification.markRead(clock.instant());
	}

	@Override
	@Transactional
	public void markAllRead(Actor actor) {
		notificationRepository.markAllRead(patronIdOf(actor), clock.instant());
	}

	private static Long patronIdOf(Actor actor) {
		Objects.requireNonNull(actor, "actor");
		if (actor.type() != ActorType.PATRON) {
			throw new ForbiddenException("이용자만 알림을 읽음으로 표시할 수 있습니다");
		}
		return actor.patronId();
	}

	/** 그 이벤트로 그 이용자에게 만든 알림이 이미 있으면 다시 만들지 않는다. 같은 이벤트가 두 번 전해질 수 있기 때문이다 */
	private void save(Patron patron, NotificationType type, Long loanRequestId, String message,
			UUID sourceEventId) {
		Objects.requireNonNull(sourceEventId, "sourceEventId");
		if (notificationRepository.existsBySourceEventIdAndPatronId(sourceEventId, patron.getId())) {
			return;
		}
		notificationRepository.save(Notification.fromLoanRequestEvent(
				patron, type, loanRequestId, message, sourceEventId, clock.instant()));
	}

	private static String shortTitle(String bookTitle) {
		Objects.requireNonNull(bookTitle, "bookTitle");
		String trimmed = bookTitle.strip();
		return trimmed.length() <= MAX_TITLE_LENGTH ? trimmed : trimmed.substring(0, MAX_TITLE_LENGTH) + "…";
	}
}
