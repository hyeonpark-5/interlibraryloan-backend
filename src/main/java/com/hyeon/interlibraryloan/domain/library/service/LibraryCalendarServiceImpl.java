package com.hyeon.interlibraryloan.domain.library.service;

import com.hyeon.interlibraryloan.domain.library.entity.LibraryPolicy;
import com.hyeon.interlibraryloan.domain.library.entity.LibraryRegularClosure;
import com.hyeon.interlibraryloan.domain.library.entity.PublicHoliday;
import com.hyeon.interlibraryloan.domain.library.policy.LibraryCalendar;
import com.hyeon.interlibraryloan.domain.library.repository.LibraryPolicyRepository;
import com.hyeon.interlibraryloan.domain.library.repository.LibraryRegularClosureRepository;
import com.hyeon.interlibraryloan.domain.library.repository.PublicHolidayRepository;
import com.hyeon.interlibraryloan.domain.library.type.ClosureReason;
import com.hyeon.interlibraryloan.domain.library.vo.LibraryDayInfo;
import com.hyeon.interlibraryloan.domain.library.vo.RegularClosureRule;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link LibraryCalendarService} 구현.
 * <p>
 * 세는 규칙은 {@link LibraryCalendar}에 있고, 여기서는 정책과 휴관 규칙, 공휴일을 읽어서 넘기기만 한다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LibraryCalendarServiceImpl implements LibraryCalendarService {

	/**
	 * 기한 계산에 읽어 둘 공휴일 범위. 계산할 일수에 이만큼을 더한 날까지 읽는다.
	 * 기한은 길어야 몇 주라서 한 해면 충분하다.
	 */
	private static final int HOLIDAY_LOOKAHEAD_YEARS = 1;

	private final LibraryPolicyRepository libraryPolicyRepository;
	private final LibraryRegularClosureRepository regularClosureRepository;
	private final PublicHolidayRepository publicHolidayRepository;

	@Override
	public LocalDate pickupDueDate(Long libraryId, LocalDate arrivedOn) {
		Objects.requireNonNull(arrivedOn, "arrivedOn");
		int days = policyOf(libraryId).getPickupDeadlineDays();
		return calendarOf(libraryId, arrivedOn, days).plusBusinessDays(arrivedOn, days);
	}

	@Override
	public LocalDate loanDueDate(Long libraryId, LocalDate checkedOutOn) {
		Objects.requireNonNull(checkedOutOn, "checkedOutOn");
		int days = policyOf(libraryId).getLoanDays();
		return calendarOf(libraryId, checkedOutOn, days).plusDaysRollingToOpenDay(checkedOutOn, days);
	}

	@Override
	public LibraryDayInfo dayInfo(Long libraryId, LocalDate date) {
		Objects.requireNonNull(libraryId, "libraryId");
		Objects.requireNonNull(date, "date");
		List<RegularClosureRule> rules = regularClosureRepository.findByLibraryId(libraryId).stream()
				.map(LibraryRegularClosure::toRule)
				.sorted(Comparator.comparingInt(RegularClosureRule::weekOfMonth)
						.thenComparing(RegularClosureRule::dayOfWeek))
				.toList();
		Map<LocalDate, String> holidayNames = publicHolidayRepository
				.findByHolidayDateBetween(date, date.plusYears(HOLIDAY_LOOKAHEAD_YEARS)).stream()
				.collect(Collectors.toMap(PublicHoliday::getHolidayDate, PublicHoliday::getName));
		LibraryCalendar calendar = new LibraryCalendar(rules, holidayNames.keySet());

		ClosureReason reason = calendar.closureReasonOn(date).orElse(null);
		return new LibraryDayInfo(
				date,
				reason == null,
				reason,
				reason == ClosureReason.PUBLIC_HOLIDAY ? holidayNames.get(date) : null,
				calendar.firstClosedDayAfter(date).orElse(null),
				rules);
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
