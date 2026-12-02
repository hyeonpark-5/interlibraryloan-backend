package com.hyeon.interlibraryloan.domain.restriction.service;

import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import java.time.LocalDate;

/**
 * 이용 제한 만들기. 다른 기능이 일을 처리하다가 부르므로 행위자를 받지 않는다.
 */
public interface PatronRestrictionService {

	/**
	 * 반납된 책이 연체였으면 연체 제한을 만든다. 연체가 아니면 아무것도 하지 않는다.
	 * <p>
	 * 연체 날수는 반납한 날에서 반납예정일을 뺀 달력 날수다.
	 * 제한은 반납한 날부터 연체 날수만큼이고, 연체한 책의 도서관에만 걸린다.
	 * 반납예정일이 10일이고 13일에 반납했으면 13일, 14일, 15일에 제한된다.
	 * 부르는 쪽의 트랜잭션 안에서 쓴다.
	 *
	 * @param patron         대출 책임이 있는 신청자
	 * @param lendingLibrary 연체한 책을 가진 도서관
	 * @param loanRequestId  반납된 요청
	 * @param dueDate        반납예정일
	 * @param returnedOn     반납한 날
	 * @return 제한된 날수. 연체가 아니면 0
	 */
	int restrictForOverdueReturn(Patron patron, Library lendingLibrary, Long loanRequestId, LocalDate dueDate,
			LocalDate returnedOn);
}
