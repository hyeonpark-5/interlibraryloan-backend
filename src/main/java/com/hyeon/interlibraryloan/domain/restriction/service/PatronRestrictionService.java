package com.hyeon.interlibraryloan.domain.restriction.service;

import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import java.time.Instant;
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

	/**
	 * 이 시각보다 뒤에 일어난 미수령만 센다.
	 * <p>
	 * 최근 몇 달만 세고(app.restriction.unclaimed.window-months), 미수령 제한을 받은 적이 있으면
	 * 마지막 제한이 끝난 뒤의 것만 센다. 제한이 끝나면 0번부터 다시 세는 셈이다.
	 * 제한 기간에 생긴 미수령은 세지 않는다. 제한 중에는 도착한 책을 받을 수 없어 미수령이 생기기 쉽기 때문이다.
	 * 제한 중이면 앞날의 시각을 돌려주므로 센 값이 0이 된다.
	 */
	Instant unclaimedCountingSince(Long patronId);

	/**
	 * 미수령이 정해진 횟수(app.restriction.unclaimed.threshold)에 이르렀으면 미수령 제한을 만든다.
	 * 이르지 않았으면 아무것도 하지 않는다.
	 * <p>
	 * 제한은 오늘부터 정해진 날수(app.restriction.unclaimed.block-days)만큼이고 모든 도서관에 걸린다.
	 * 부르는 쪽이 이용자 행을 잠근 채로, 같은 트랜잭션 안에서 부른다.
	 *
	 * @param patron         찾아가지 않은 신청자
	 * @param loanRequestId  방금 미수령으로 처리된 요청
	 * @param unclaimedCount {@link #unclaimedCountingSince}보다 뒤에 일어난 미수령 횟수. 방금 것을 포함한다
	 * @return 제한을 만들었는가
	 */
	boolean restrictIfRepeatedlyUnclaimed(Patron patron, Long loanRequestId, long unclaimedCount);
}
