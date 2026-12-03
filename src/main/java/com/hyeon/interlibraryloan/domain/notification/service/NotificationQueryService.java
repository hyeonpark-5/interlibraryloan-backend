package com.hyeon.interlibraryloan.domain.notification.service;

import com.hyeon.interlibraryloan.domain.notification.dto.response.NotificationSummary;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import org.springframework.data.domain.Page;

/**
 * 이용자의 알림함 조회.
 */
public interface NotificationQueryService {

	/**
	 * 내 알림함 한 쪽. 새로 온 것이 먼저다.
	 *
	 * @param page 쪽 번호. 0부터 센다
	 * @param size 한 쪽에 담는 건수
	 * @throws ForbiddenException 이용자가 아닌 경우
	 */
	Page<NotificationSummary> inbox(int page, int size, Actor actor);

	/**
	 * 내가 아직 읽지 않은 알림의 수.
	 *
	 * @throws ForbiddenException 이용자가 아닌 경우
	 */
	long unreadCount(Actor actor);
}
