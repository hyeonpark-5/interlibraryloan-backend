package com.hyeon.interlibraryloan.domain.notification.service;

import com.hyeon.interlibraryloan.domain.loanrequest.event.LoanRequestEvent;

/**
 * 요청에 일어난 일을 신청자에게 알린다.
 * <p>
 * 이벤트에는 무슨 일이 어느 요청에 일어났는지만 들어 있다. 문장에 넣을 책 제목과 도서관과 기한은 요청을 읽어서 얻는다.
 * 그래서 문장은 이벤트를 받은 때의 요청을 보고 만들어진다.
 */
public interface LoanRequestNotificationService {

	/**
	 * 이벤트 하나에 대한 알림을 남긴다.
	 * 같은 이벤트를 두 번 받아도 알림은 한 건만 남는다. 요청이 없으면 아무 일도 하지 않는다.
	 */
	void notifyOf(LoanRequestEvent event);
}
