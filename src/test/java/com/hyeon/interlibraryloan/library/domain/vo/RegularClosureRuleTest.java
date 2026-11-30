package com.hyeon.interlibraryloan.library.domain.vo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 기대값은 2026년 달력을 보고 직접 적었다.
 * 2026년 9월 1일은 화요일, 12월 1일도 화요일이다. 12월의 수요일은 2, 9, 16, 23, 30일이다.
 */
class RegularClosureRuleTest {

	private static LocalDate date(String text) {
		return LocalDate.parse(text);
	}

	@ParameterizedTest(name = "{0}은 {1}째 수요일")
	@CsvSource({
			"2026-12-02, 1",
			"2026-12-09, 2",
			"2026-12-16, 3",
			"2026-12-23, 4",
			"2026-12-30, 5",
	})
	@DisplayName("그 달에 몇 번째로 오는 요일인지로 휴관일을 가린다")
	void nthWeekday(String day, int weekOfMonth) {
		for (int week = 1; week <= 5; week++) {
			RegularClosureRule rule = new RegularClosureRule(week, DayOfWeek.WEDNESDAY);

			assertThat(rule.matches(date(day))).as("%d째 수요일 규칙", week).isEqualTo(week == weekOfMonth);
		}
	}

	@Test
	@DisplayName("요일이 다르면 같은 주여도 휴관일이 아니다")
	void differentDayOfWeek() {
		RegularClosureRule firstWednesday = new RegularClosureRule(1, DayOfWeek.WEDNESDAY);

		assertThat(firstWednesday.matches(date("2026-12-01"))).isFalse();
		assertThat(firstWednesday.matches(date("2026-12-03"))).isFalse();
	}

	@Test
	@DisplayName("1일이 그 요일이면 1일이 첫째다. 달력의 첫 줄이 아니라 그 달에 처음 오는 요일로 센다")
	void firstDayOfMonth() {
		// 2026년 9월 1일은 화요일이고, 달력 첫 줄에는 월요일이 없다
		assertThat(new RegularClosureRule(1, DayOfWeek.TUESDAY).matches(date("2026-09-01"))).isTrue();
		assertThat(new RegularClosureRule(1, DayOfWeek.MONDAY).matches(date("2026-09-07"))).isTrue();
		assertThat(new RegularClosureRule(2, DayOfWeek.MONDAY).matches(date("2026-09-07"))).isFalse();
	}

	@Test
	@DisplayName("7일까지가 첫째, 8일부터가 둘째다")
	void seventhAndEighth() {
		// 2026년 9월 7일은 월요일, 8일은 화요일
		assertThat(new RegularClosureRule(1, DayOfWeek.MONDAY).matches(date("2026-09-07"))).isTrue();
		assertThat(new RegularClosureRule(1, DayOfWeek.TUESDAY).matches(date("2026-09-08"))).isFalse();
		assertThat(new RegularClosureRule(2, DayOfWeek.TUESDAY).matches(date("2026-09-08"))).isTrue();
	}

	@Test
	@DisplayName("다섯째 수요일이 없는 달에는 다섯째 수요일 규칙에 걸리는 날이 없다")
	void noFifthOccurrence() {
		// 2026년 11월의 수요일은 4, 11, 18, 25일 네 번뿐이다
		RegularClosureRule fifthWednesday = new RegularClosureRule(5, DayOfWeek.WEDNESDAY);

		assertThat(matchingDays(fifthWednesday, YearMonth.of(2026, 11))).isEmpty();
		assertThat(matchingDays(fifthWednesday, YearMonth.of(2026, 12))).containsExactly(date("2026-12-30"));
	}

	@Test
	@DisplayName("첫째와 셋째 수요일에 쉬는 도서관은 어느 달이든 정확히 두 번 쉰다")
	void twiceEveryMonth() {
		List<RegularClosureRule> rules = List.of(
				new RegularClosureRule(1, DayOfWeek.WEDNESDAY), new RegularClosureRule(3, DayOfWeek.WEDNESDAY));

		for (int month = 1; month <= 12; month++) {
			YearMonth yearMonth = YearMonth.of(2026, month);
			long closedDays = rules.stream().mapToLong(rule -> matchingDays(rule, yearMonth).size()).sum();

			assertThat(closedDays).as("%s", yearMonth).isEqualTo(2);
		}
	}

	@ParameterizedTest(name = "{0}째 주")
	@ValueSource(ints = {0, 6, -1})
	@DisplayName("몇째 주는 1부터 5까지다")
	void weekOfMonthRange(int weekOfMonth) {
		assertThatThrownBy(() -> new RegularClosureRule(weekOfMonth, DayOfWeek.MONDAY))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	@DisplayName("요일은 반드시 있어야 한다")
	void dayOfWeekRequired() {
		assertThatThrownBy(() -> new RegularClosureRule(1, null)).isInstanceOf(NullPointerException.class);
	}

	private static List<LocalDate> matchingDays(RegularClosureRule rule, YearMonth yearMonth) {
		return IntStream.rangeClosed(1, yearMonth.lengthOfMonth())
				.mapToObj(yearMonth::atDay)
				.filter(rule::matches)
				.toList();
	}
}
