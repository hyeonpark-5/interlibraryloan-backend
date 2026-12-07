package com.hyeon.interlibraryloan.domain.library.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.domain.library.type.ClosureReason;
import com.hyeon.interlibraryloan.domain.library.vo.RegularClosureRule;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 강남도서관(첫째, 셋째 수요일 휴관)의 2026년 12월을 기본 상황으로 쓴다. 기대값은 달력을 보고 직접 적었다.
 *
 * <pre>
 *    2026년 12월              쉬는 날
 * 월 화 수 목 금 토 일        2일, 16일: 정기 휴관 (첫째, 셋째 수요일)
 *     1  2  3  4  5  6        25일: 공휴일
 *  7  8  9 10 11 12 13
 * 14 15 16 17 18 19 20
 * 21 22 23 24 25 26 27
 * 28 29 30 31
 * </pre>
 */
class LibraryCalendarTest {

	static final List<RegularClosureRule> FIRST_AND_THIRD_WEDNESDAY = List.of(
			new RegularClosureRule(1, DayOfWeek.WEDNESDAY), new RegularClosureRule(3, DayOfWeek.WEDNESDAY));

	static final LocalDate CHRISTMAS = date("2026-12-25");
	static final LocalDate NEW_YEAR = date("2027-01-01");

	final LibraryCalendar gangnam = new LibraryCalendar(FIRST_AND_THIRD_WEDNESDAY, List.of(CHRISTMAS, NEW_YEAR));
	final LibraryCalendar alwaysOpen = new LibraryCalendar(List.of(), List.of());

	static LocalDate date(String text) {
		return LocalDate.parse(text);
	}

	@Nested
	@DisplayName("여는 날인가")
	class IsOpen {

		@ParameterizedTest(name = "{0} 여는 날 {1}")
		@CsvSource({
				"2026-12-01, true",
				"2026-12-02, false",
				"2026-12-09, true",
				"2026-12-16, false",
				"2026-12-23, true",
				"2026-12-30, true",
		})
		@DisplayName("정기 휴관일에만 쉬고, 같은 요일이어도 다른 주에는 연다")
		void regularClosure(String day, boolean open) {
			assertThat(gangnam.isOpen(date(day))).isEqualTo(open);
		}

		@Test
		@DisplayName("공휴일에는 쉰다")
		void holiday() {
			assertThat(gangnam.isOpen(CHRISTMAS)).isFalse();
			assertThat(gangnam.isOpen(date("2026-12-24"))).isTrue();
		}

		@Test
		@DisplayName("토요일과 일요일에도 연다")
		void weekend() {
			assertThat(gangnam.isOpen(date("2026-12-05"))).isTrue();
			assertThat(gangnam.isOpen(date("2026-12-06"))).isTrue();
		}
	}

	@Nested
	@DisplayName("업무일 더하기 (수령 기한)")
	class PlusBusinessDays {

		@Test
		@DisplayName("쉬는 날이 없으면 달력 날짜로 센 것과 같다")
		void noClosures() {
			assertThat(alwaysOpen.plusBusinessDays(date("2026-11-30"), 7)).isEqualTo(date("2026-12-07"));
		}

		@Test
		@DisplayName("BR-10 사이에 정기 휴관일이 끼면 그만큼 기한이 뒤로 간다")
		void skipsRegularClosure() {
			// 11월 30일 도착: 1일(1), 2일 휴관, 3일(2), 4일(3), 5일(4), 6일(5), 7일(6), 8일(7)
			assertThat(gangnam.plusBusinessDays(date("2026-11-30"), 7)).isEqualTo(date("2026-12-08"));
		}

		@Test
		@DisplayName("BR-10 사이에 공휴일이 끼면 그만큼 기한이 뒤로 간다")
		void skipsHoliday() {
			// 12월 20일 도착: 21(1), 22(2), 23(3), 24(4), 25일 공휴일, 26(5), 27(6), 28(7)
			assertThat(gangnam.plusBusinessDays(date("2026-12-20"), 7)).isEqualTo(date("2026-12-28"));
		}

		@Test
		@DisplayName("시작일은 세지 않는다. 시작일이 휴관일이든 아니든 다음 업무일이 1일째다")
		void startDayIsNotCounted() {
			assertThat(gangnam.plusBusinessDays(date("2026-12-03"), 1)).isEqualTo(date("2026-12-04"));
			// 1일 다음 날이 휴관일이라 3일이 1일째
			assertThat(gangnam.plusBusinessDays(date("2026-12-01"), 1)).isEqualTo(date("2026-12-03"));
			// 휴관일인 2일에서 시작해도 3일이 1일째
			assertThat(gangnam.plusBusinessDays(date("2026-12-02"), 1)).isEqualTo(date("2026-12-03"));
		}

		@Test
		@DisplayName("쉬는 날이 이어지면 모두 건너뛴다")
		void consecutiveClosedDays() {
			LibraryCalendar calendar = new LibraryCalendar(FIRST_AND_THIRD_WEDNESDAY,
					List.of(date("2026-12-24"), CHRISTMAS));

			assertThat(calendar.plusBusinessDays(date("2026-12-23"), 1)).isEqualTo(date("2026-12-26"));
		}

		@ParameterizedTest(name = "업무일 {0}일 뒤는 {1}")
		@CsvSource({
				"7, 2027-01-05",
				"8, 2027-01-07",
		})
		@DisplayName("달과 해가 바뀌어도 이어서 센다")
		void acrossYear(int days, String expected) {
			// 12월 28일 도착: 29(1), 30(2), 31(3), 1월 1일 공휴일, 2(4), 3(5), 4(6), 5(7), 6일 첫째 수요일 휴관, 7(8)
			assertThat(gangnam.plusBusinessDays(date("2026-12-28"), days)).isEqualTo(date(expected));
		}

		@ParameterizedTest(name = "{0}일")
		@ValueSource(ints = {0, -1})
		@DisplayName("더할 일수는 1 이상이어야 한다")
		void daysMustBePositive(int days) {
			assertThatThrownBy(() -> gangnam.plusBusinessDays(date("2026-12-01"), days))
					.isInstanceOf(IllegalArgumentException.class);
		}
	}

	@Nested
	@DisplayName("달력 날짜로 더하고 개관일로 밀기 (반납예정일)")
	class PlusDaysRollingToOpenDay {

		@Test
		@DisplayName("BR-11 더한 날이 여는 날이면 그날이다")
		void landsOnOpenDay() {
			assertThat(gangnam.plusDaysRollingToOpenDay(date("2026-12-03"), 15)).isEqualTo(date("2026-12-18"));
		}

		@Test
		@DisplayName("BR-11 더한 날이 정기 휴관일이면 다음 개관일로 민다")
		void rollsOverRegularClosure() {
			// 12월 1일 + 15일 = 16일, 셋째 수요일 휴관
			assertThat(gangnam.plusDaysRollingToOpenDay(date("2026-12-01"), 15)).isEqualTo(date("2026-12-17"));
		}

		@Test
		@DisplayName("BR-11 더한 날이 공휴일이면 다음 개관일로 민다")
		void rollsOverHoliday() {
			// 12월 10일 + 15일 = 25일, 공휴일
			assertThat(gangnam.plusDaysRollingToOpenDay(date("2026-12-10"), 15)).isEqualTo(date("2026-12-26"));
		}

		@Test
		@DisplayName("쉬는 날이 이어지면 처음 여는 날까지 민다")
		void rollsOverConsecutiveClosedDays() {
			LibraryCalendar calendar = new LibraryCalendar(FIRST_AND_THIRD_WEDNESDAY,
					List.of(CHRISTMAS, date("2026-12-26")));

			assertThat(calendar.plusDaysRollingToOpenDay(date("2026-12-10"), 15)).isEqualTo(date("2026-12-27"));
		}

		@Test
		@DisplayName("사이에 낀 휴관일은 기한을 늘리지 않는다. 업무일로 세는 수령 기한과 다른 점이다")
		void closedDaysInBetweenDoNotExtend() {
			LocalDate start = date("2026-11-30");

			// 달력으로 15일: 12월 15일. 사이의 2일 휴관은 상관없다
			assertThat(gangnam.plusDaysRollingToOpenDay(start, 15)).isEqualTo(date("2026-12-15"));
			// 업무일로 15일: 2일과 16일을 건너뛰어 12월 17일
			assertThat(gangnam.plusBusinessDays(start, 15)).isEqualTo(date("2026-12-17"));
		}

		@ParameterizedTest(name = "{0}일")
		@ValueSource(ints = {0, -1})
		@DisplayName("더할 일수는 1 이상이어야 한다")
		void daysMustBePositive(int days) {
			assertThatThrownBy(() -> gangnam.plusDaysRollingToOpenDay(date("2026-12-01"), days))
					.isInstanceOf(IllegalArgumentException.class);
		}
	}

	@Nested
	@DisplayName("처음 여는 날")
	class FirstOpenDay {

		@Test
		@DisplayName("여는 날이면 그날, 쉬는 날이면 그 뒤 처음 여는 날이다")
		void firstOpenDayOnOrAfter() {
			assertThat(gangnam.firstOpenDayOnOrAfter(date("2026-12-01"))).isEqualTo(date("2026-12-01"));
			assertThat(gangnam.firstOpenDayOnOrAfter(date("2026-12-02"))).isEqualTo(date("2026-12-03"));
		}

		@Test
		@DisplayName("휴관 규칙이 모든 날을 막으면 끝없이 찾지 않고 오류로 알린다")
		void everyDayClosed() {
			List<RegularClosureRule> everyDay = new ArrayList<>();
			for (int week = 1; week <= 5; week++) {
				for (DayOfWeek day : DayOfWeek.values()) {
					everyDay.add(new RegularClosureRule(week, day));
				}
			}
			LibraryCalendar neverOpen = new LibraryCalendar(everyDay, List.of());

			assertThatThrownBy(() -> neverOpen.firstOpenDayOnOrAfter(date("2026-12-01")))
					.isInstanceOf(IllegalStateException.class);
		}
	}

	@Nested
	@DisplayName("쉬는 이유")
	class ClosureReasonOn {

		@Test
		@DisplayName("여는 날에는 이유가 없다")
		void openDay() {
			assertThat(gangnam.closureReasonOn(date("2026-12-01"))).isEmpty();
		}

		@Test
		@DisplayName("정기 휴관일과 공휴일을 구분해 알려준다")
		void regularOrHoliday() {
			assertThat(gangnam.closureReasonOn(date("2026-12-02"))).contains(ClosureReason.REGULAR_CLOSURE);
			assertThat(gangnam.closureReasonOn(CHRISTMAS)).contains(ClosureReason.PUBLIC_HOLIDAY);
		}

		@Test
		@DisplayName("공휴일이 정기 휴관일과 겹치면 공휴일로 본다")
		void holidayWins() {
			// 12월 16일은 셋째 수요일이다
			LibraryCalendar calendar = new LibraryCalendar(FIRST_AND_THIRD_WEDNESDAY, List.of(date("2026-12-16")));

			assertThat(calendar.closureReasonOn(date("2026-12-16"))).contains(ClosureReason.PUBLIC_HOLIDAY);
		}
	}

	@Nested
	@DisplayName("다음 쉬는 날")
	class FirstClosedDayAfter {

		@Test
		@DisplayName("그날 뒤 처음 오는 정기 휴관일이나 공휴일이다")
		void nextClosedDay() {
			assertThat(gangnam.firstClosedDayAfter(date("2026-12-03"))).contains(date("2026-12-16"));
			// 16일 뒤로는 정기 휴관일(1월 6일)보다 공휴일(25일)이 먼저 온다
			assertThat(gangnam.firstClosedDayAfter(date("2026-12-17"))).contains(CHRISTMAS);
		}

		@Test
		@DisplayName("그날이 쉬는 날이어도 그날은 세지 않고 그다음 쉬는 날을 알려준다")
		void todayIsNotCounted() {
			assertThat(gangnam.firstClosedDayAfter(date("2026-12-02"))).contains(date("2026-12-16"));
		}

		@Test
		@DisplayName("달이 바뀌어도 찾는다")
		void acrossMonths() {
			// 12월 25일 뒤: 1월 1일 공휴일
			assertThat(gangnam.firstClosedDayAfter(CHRISTMAS)).contains(NEW_YEAR);
			// 1월 1일 뒤: 1월의 첫째 수요일인 6일
			assertThat(gangnam.firstClosedDayAfter(NEW_YEAR)).contains(date("2027-01-06"));
		}

		@Test
		@DisplayName("휴관 규칙도 공휴일도 없으면 비어 있다")
		void never() {
			assertThat(alwaysOpen.firstClosedDayAfter(date("2026-12-01"))).isEmpty();
		}
	}
}
