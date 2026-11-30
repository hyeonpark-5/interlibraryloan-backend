package com.hyeon.interlibraryloan.library.application;

import com.hyeon.interlibraryloan.library.domain.entity.LibraryPolicy;
import com.hyeon.interlibraryloan.library.domain.entity.LibraryRegularClosure;
import com.hyeon.interlibraryloan.library.domain.entity.PublicHoliday;
import com.hyeon.interlibraryloan.library.domain.policy.LibraryCalendar;
import com.hyeon.interlibraryloan.library.domain.repository.LibraryPolicyRepository;
import com.hyeon.interlibraryloan.library.domain.repository.LibraryRegularClosureRepository;
import com.hyeon.interlibraryloan.library.domain.repository.PublicHolidayRepository;
import com.hyeon.interlibraryloan.library.domain.vo.RegularClosureRule;
import java.time.LocalDate;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 도서관의 기한 계산. 그 도서관의 정책(일수)과 달력(정기 휴관일, 공휴일)을 읽어 날짜를 돌려준다.
 * <p>
 * 세는 규칙은 {@link LibraryCalendar}에 있고, 여기서는 읽어서 넘기기만 한다.
 * 어느 도서관의 정책과 달력을 쓸지는 부르는 쪽이 도서관 id로 정한다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LibraryCalendarService {

	/**
	 * 기한 계산에 읽어 둘 공휴일 범위. 계산할 일수에 이만큼을 더한 날까지 읽는다.
	 * 기한은 길어야 몇 주라서 한 해면 충분하다.
	 */
	private static final int HOLIDAY_LOOKAHEAD_YEARS = 1;

	private final LibraryPolicyRepository libraryPolicyRepository;
	private final LibraryRegularClosureRepository regularClosureRepository;
	private final PublicHolidayRepository publicHolidayRepository;

	/**
	 * 수령 기한. 도착한 다음 날부터 업무일만 세어 정책의 수령 기한 일수째 되는 날이다.
	 *
	 * @param libraryId 이용자가 책을 찾아갈 도서관
	 */
	public LocalDate pickupDueDate(Long libraryId, LocalDate arrivedOn) {
		Objects.requireNonNull(arrivedOn, "arrivedOn");
		int days = policyOf(libraryId).getPickupDeadlineDays();
		return calendarOf(libraryId, arrivedOn, days).plusBusinessDays(arrivedOn, days);
	}

	/**
	 * 반납예정일. 대출한 날에 정책의 대출 일수를 달력 날짜로 더하고, 그날이 휴관일이면 다음 개관일로 민다.
	 *
	 * @param libraryId 대출 일수와 휴관일의 기준이 되는 도서관
	 */
	public LocalDate loanDueDate(Long libraryId, LocalDate checkedOutOn) {
		Objects.requireNonNull(checkedOutOn, "checkedOutOn");
		int days = policyOf(libraryId).getLoanDays();
		return calendarOf(libraryId, checkedOutOn, days).plusDaysRollingToOpenDay(checkedOutOn, days);
	}

	private LibraryCalendar calendarOf(Long libraryId, LocalDate from, int days) {
		List<RegularClosureRule> rules = regularClosureRepository.findByLibraryId(libraryId).stream()
				.map(LibraryRegularClosure::toRule)
				.toList();
		LocalDate to = from.plusDays(days).plusYears(HOLIDAY_LOOKAHEAD_YEARS);
		List<LocalDate> holidays = publicHolidayRepository.findByHolidayDateBetween(from, to).stream()
				.map(PublicHoliday::getHolidayDate)
				.toList();
		return new LibraryCalendar(rules, holidays);
	}

	private LibraryPolicy policyOf(Long libraryId) {
		Objects.requireNonNull(libraryId, "libraryId");
		return libraryPolicyRepository.findById(libraryId)
				.orElseThrow(() -> new NoSuchElementException("도서관 정책이 없습니다: " + libraryId));
	}
}
