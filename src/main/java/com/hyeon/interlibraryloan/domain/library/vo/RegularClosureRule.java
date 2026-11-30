package com.hyeon.interlibraryloan.domain.library.vo;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Objects;

/**
 * 정기 휴관 규칙 하나. "매월 첫째 수요일"처럼 몇째 주 무슨 요일인지를 담는다.
 * <p>
 * 첫째 수요일은 그 달에 처음 오는 수요일이다. 1일부터 7일 사이에 든 수요일이 첫째,
 * 8일부터 14일 사이가 둘째다. 다섯째는 29일 이후라서 없는 달도 있다.
 *
 * @param weekOfMonth 그 달에 몇 번째로 오는 요일인가. 1부터 5까지
 */
public record RegularClosureRule(int weekOfMonth, DayOfWeek dayOfWeek) {

	public static final int MIN_WEEK_OF_MONTH = 1;
	public static final int MAX_WEEK_OF_MONTH = 5;

	private static final int DAYS_PER_WEEK = 7;

	public RegularClosureRule {
		Objects.requireNonNull(dayOfWeek, "dayOfWeek");
		if (weekOfMonth < MIN_WEEK_OF_MONTH || weekOfMonth > MAX_WEEK_OF_MONTH) {
			throw new IllegalArgumentException("weekOfMonth는 1부터 5까지입니다: " + weekOfMonth);
		}
	}

	/** 이 날짜가 이 규칙의 휴관일인가 */
	public boolean matches(LocalDate date) {
		Objects.requireNonNull(date, "date");
		return date.getDayOfWeek() == dayOfWeek && occurrenceInMonth(date) == weekOfMonth;
	}

	/** 그 달에서 같은 요일 중 몇 번째인가. 1일~7일이면 1, 8일~14일이면 2 */
	private static int occurrenceInMonth(LocalDate date) {
		return (date.getDayOfMonth() - 1) / DAYS_PER_WEEK + 1;
	}
}
