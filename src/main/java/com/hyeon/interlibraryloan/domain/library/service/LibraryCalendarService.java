package com.hyeon.interlibraryloan.domain.library.service;

import com.hyeon.interlibraryloan.domain.library.vo.LibraryDayInfo;
import java.time.LocalDate;

/**
 * 도서관의 기한 계산과 휴관 안내. 그 도서관의 정책(일수)과 달력(정기 휴관일, 공휴일)을 읽어 돌려준다.
 * <p>
 * 어느 도서관의 정책과 달력을 쓸지는 부르는 쪽이 도서관 id로 정한다.
 */
public interface LibraryCalendarService {

	/**
	 * 수령 기한. 도착한 다음 날부터 업무일만 세어 정책의 수령 기한 일수째 되는 날이다.
	 *
	 * @param libraryId 이용자가 책을 찾아갈 도서관
	 */
	LocalDate pickupDueDate(Long libraryId, LocalDate arrivedOn);

	/**
	 * 반납예정일. 대출한 날에 정책의 대출 일수를 달력 날짜로 더하고, 그날이 휴관일이면 다음 개관일로 민다.
	 *
	 * @param libraryId 대출 일수와 휴관일의 기준이 되는 도서관. 상호대차에서는 책을 가진 도서관(제공관)이다
	 */
	LocalDate loanDueDate(Long libraryId, LocalDate checkedOutOn);

	/**
	 * 그날 그 도서관의 사정. 여는지, 쉰다면 정기 휴관인지 공휴일인지, 그날 뒤 처음 쉬는 날이 언제인지다.
	 * 다음 쉬는 날은 한 해 뒤까지만 찾는다.
	 */
	LibraryDayInfo dayInfo(Long libraryId, LocalDate date);
}
