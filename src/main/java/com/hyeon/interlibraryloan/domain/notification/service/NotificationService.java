package com.hyeon.interlibraryloan.domain.notification.service;

import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import java.time.LocalDate;

/**
 * 알림 만들기와 읽음 처리.
 * <p>
 * 알림 만들기는 다른 기능이 일을 마친 뒤에 부른다. 부르는 쪽의 트랜잭션 안에서 저장하므로,
 * 알림을 남기지 못하면 부르는 쪽의 일도 함께 되돌려진다.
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
	 */
	void notifyArrived(Patron patron, Long loanRequestId, String bookTitle, String pickupLibraryName,
			LocalDate pickupDueDate);

	/**
	 * 신청한 책을 보낼 수 없는 것으로 확인됐다고 알린다.
	 *
	 * @param patron        알림을 받는 이용자
	 * @param loanRequestId 발송 불가로 확인된 요청의 id
	 * @param bookTitle     책 제목
	 */
	void notifyUnfulfillable(Patron patron, Long loanRequestId, String bookTitle);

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
