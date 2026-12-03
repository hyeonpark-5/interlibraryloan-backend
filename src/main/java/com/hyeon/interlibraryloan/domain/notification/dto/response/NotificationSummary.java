package com.hyeon.interlibraryloan.domain.notification.dto.response;

import com.hyeon.interlibraryloan.domain.notification.entity.Notification;
import com.hyeon.interlibraryloan.domain.notification.type.NotificationType;
import java.time.Instant;

/**
 * 알림함의 한 건.
 *
 * @param loanRequestId 알림이 가리키는 신청. 화면에서 그 신청의 상세로 넘어갈 때 쓴다. 신청과 상관없는 알림이면 null
 * @param read          읽었는가
 */
public record NotificationSummary(Long notificationId, NotificationType type, String message, Long loanRequestId,
		boolean read, Instant createdAt) {

	public static NotificationSummary from(Notification notification) {
		return new NotificationSummary(notification.getId(), notification.getType(), notification.getMessage(),
				notification.getLoanRequestId(), notification.isRead(), notification.getCreatedAt());
	}
}
