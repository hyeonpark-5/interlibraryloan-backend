package com.hyeon.interlibraryloan.domain.library.policy;

import com.hyeon.interlibraryloan.domain.library.type.ClosureReason;
import com.hyeon.interlibraryloan.domain.library.vo.RegularClosureRule;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * 한 도서관의 업무일 달력. 정기 휴관일이거나 공휴일이면 쉬는 날이고, 그 밖에는 주말에도 연다.
 * <p>
 * 기한을 세는 방식은 두 가지다.
 * <ul>
 *   <li>수령 기한: 휴관일을 빼고 업무일만 센다. {@link #plusBusinessDays}</li>
 *   <li>반납예정일: 휴관일을 넣어 달력 날짜로 세고, 그날이 휴관일이면 다음 개관일로 민다. {@link #plusDaysRollingToOpenDay}</li>
 * </ul>
 * 두 방식 모두 시작일은 세지 않고 다음 날부터 1일로 센다.
 * Spring과 DB에 의존하지 않는다. 휴관 규칙과 공휴일은 만들 때 받는다.
 */
public final class LibraryCalendar {

	/** 이만큼 넘겨도 여는 날이 없으면 휴관 규칙이 잘못된 것으로 본다. 다음 휴관일도 이만큼까지만 찾는다 */
	private static final int MAX_CLOSED_RUN_DAYS = 366;

	private final Set<RegularClosureRule> regularClosures;
	private final Set<LocalDate> holidays;

	/**
	 * @param holidays 공휴일. 계산이 닿는 기간의 공휴일이 모두 들어 있어야 한다
	 */
	public LibraryCalendar(Collection<RegularClosureRule> regularClosures, Collection<LocalDate> holidays) {
		this.regularClosures = Set.copyOf(Objects.requireNonNull(regularClosures, "regularClosures"));
		this.holidays = Set.copyOf(Objects.requireNonNull(holidays, "holidays"));
	}

	/** 그날 도서관이 여는가 */
	public boolean isOpen(LocalDate date) {
		return closureReasonOn(date).isEmpty();
	}

	/**
	 * 그날 쉬는 이유. 여는 날이면 비어 있다.
	 * 공휴일이 정기 휴관일과 겹치면 공휴일로 본다. 모든 도서관이 쉬는 날이라 이용자에게 더 알기 쉽다.
	 */
	public Optional<ClosureReason> closureReasonOn(LocalDate date) {
		Objects.requireNonNull(date, "date");
		if (holidays.contains(date)) {
			return Optional.of(ClosureReason.PUBLIC_HOLIDAY);
		}
		if (regularClosures.stream().anyMatch(rule -> rule.matches(date))) {
			return Optional.of(ClosureReason.REGULAR_CLOSURE);
		}
		return Optional.empty();
	}

	/**
	 * 그날 뒤 처음 쉬는 날. 그날은 보지 않고 다음 날부터 찾는다.
	 * 한 해를 넘겨도 쉬는 날이 없으면 비어 있다. 정기 휴관 규칙이 없고 그 사이 공휴일도 없는 경우다.
	 */
	public Optional<LocalDate> firstClosedDayAfter(LocalDate date) {
		Objects.requireNonNull(date, "date");
		LocalDate candidate = date.plusDays(1);
		for (int looked = 0; looked < MAX_CLOSED_RUN_DAYS; looked++) {
			if (!isOpen(candidate)) {
				return Optional.of(candidate);
			}
			candidate = candidate.plusDays(1);
		}
		return Optional.empty();
	}

	/**
	 * 시작일 다음 날부터 업무일만 세어 days번째 업무일. 수령 기한에 쓴다.
	 * 시작일이 휴관일이어도 결과는 같다. 시작일은 어차피 세지 않는다.
	 */
	public LocalDate plusBusinessDays(LocalDate start, int days) {
		Objects.requireNonNull(start, "start");
		requirePositive(days);
		LocalDate date = start;
		for (int counted = 0; counted < days; counted++) {
			date = firstOpenDayOnOrAfter(date.plusDays(1));
		}
		return date;
	}

	/**
	 * 시작일에 달력 날짜로 days일을 더하고, 그날이 휴관일이면 다음 개관일로 민다. 반납예정일에 쓴다.
	 */
	public LocalDate plusDaysRollingToOpenDay(LocalDate start, int days) {
		Objects.requireNonNull(start, "start");
		requirePositive(days);
		return firstOpenDayOnOrAfter(start.plusDays(days));
	}

	/** 그날이 여는 날이면 그날, 아니면 그 뒤 처음 여는 날 */
	public LocalDate firstOpenDayOnOrAfter(LocalDate date) {
		Objects.requireNonNull(date, "date");
		LocalDate candidate = date;
		for (int skipped = 0; skipped <= MAX_CLOSED_RUN_DAYS; skipped++) {
			if (isOpen(candidate)) {
				return candidate;
			}
			candidate = candidate.plusDays(1);
		}
		throw new IllegalStateException(date + "부터 " + MAX_CLOSED_RUN_DAYS + "일 동안 여는 날이 없습니다");
	}

	private static void requirePositive(int days) {
		if (days <= 0) {
			throw new IllegalArgumentException("days는 1 이상이어야 합니다: " + days);
		}
	}
}
