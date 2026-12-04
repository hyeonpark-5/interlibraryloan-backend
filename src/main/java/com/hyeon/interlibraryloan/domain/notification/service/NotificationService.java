package com.hyeon.interlibraryloan.domain.notification.service;

import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import java.time.LocalDate;
import java.util.UUID;

/**
 * 알림 만들기와 읽음 처리.
 * <p>
 * 알림 만들기는 요청 이벤트를 받았을 때 부른다. 같은 이벤트로 같은 이용자에게 두 번 불러도 알림은 한 건만 남는다.
 * 읽음 처리는 이용자가 자기 알림함에서 한다.
 */
public interface NotificationService {

	/**
	 * 신청한 책이 받을 도서관에 도착했다고 알린다.
	 *
	 * @param patron            알림을 받는 이용자
	 * @param loanRequestId     도착한 요청의 id
	 * @param bookTitle         책 제목
	 * @param pickupLibraryName 책을 찾아갈 도서관의 이름
	 * @param pickupDueDate     수령 기한. 이날까지 찾아가야 한다
	 * @param sourceEventId     이 알림을 만들게 한 이벤트의 식별자
	 */
	void notifyArrived(Patron patron, Long loanRequestId, String bookTitle, String pickupLibraryName,
			LocalDate pickupDueDate, UUID sourceEventId);

	/**
	 * 신청한 책을 보낼 수 없는 것으로 확인됐다고 알린다.
	 *
	 * @param patron        알림을 받는 이용자
	 * @param loanRequestId 발송 불가로 확인된 요청의 id
	 * @param bookTitle     책 제목
	 * @param sourceEventId 이 알림을 만들게 한 이벤트의 식별자
	 */
	void notifyUnfulfillable(Patron patron, Long loanRequestId, String bookTitle, UUID sourceEventId);

	/**
	 * 내 알림 하나를 읽은 것으로 표시한다. 이미 읽은 알림이면 처음 읽은 시각을 그대로 둔다.
	 *
	 * @throws ForbiddenException 이용자가 아닌 경우
	 * @throws NotFoundException  알림이 없거나 남의 알림인 경우. 남의 알림이 있는지는 알려주지 않는다
	 */
	void markRead(Long notificationId, Actor actor);

	/**
	 * 내가 읽지 않은 알림을 모두 읽은 것으로 표시한다.
	 *
	 * @throws ForbiddenException 이용자가 아닌 경우
	 */
	void markAllRead(Actor actor);
}
