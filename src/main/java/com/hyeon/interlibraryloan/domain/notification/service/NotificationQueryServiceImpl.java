package com.hyeon.interlibraryloan.domain.notification.service;

import com.hyeon.interlibraryloan.domain.notification.dto.response.NotificationSummary;
import com.hyeon.interlibraryloan.domain.notification.repository.NotificationRepository;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.ActorType;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link NotificationQueryService} 구현.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NotificationQueryServiceImpl implements NotificationQueryService {

	private final NotificationRepository notificationRepository;

	@Override
	public Page<NotificationSummary> inbox(int page, int size, Actor actor) {
		return notificationRepository
				.findByPatronIdOrderByCreatedAtDescIdDesc(patronIdOf(actor), PageRequest.of(page, size))
				.map(NotificationSummary::from);
	}

	@Override
	public long unreadCount(Actor actor) {
		return notificationRepository.countByPatronIdAndReadAtIsNull(patronIdOf(actor));
	}

	private static Long patronIdOf(Actor actor) {
		Objects.requireNonNull(actor, "actor");
		if (actor.type() != ActorType.PATRON) {
			throw new ForbiddenException("이용자만 알림함을 볼 수 있습니다");
		}
		return actor.patronId();
	}
}
