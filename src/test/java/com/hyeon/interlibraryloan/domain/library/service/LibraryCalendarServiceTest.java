package com.hyeon.interlibraryloan.domain.library.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.TestcontainersConfiguration;
import com.hyeon.interlibraryloan.domain.library.entity.PublicHoliday;
import com.hyeon.interlibraryloan.domain.library.repository.LibraryRepository;
import com.hyeon.interlibraryloan.domain.library.repository.PublicHolidayRepository;
import java.time.LocalDate;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * 도서관 정책과 달력을 DB에서 읽어 기한을 계산한다. 세는 규칙 자체는 LibraryCalendarTest가 확인한다.
 * 여기서는 그 도서관의 휴관 규칙, 공휴일, 정책 일수를 제대로 읽어 쓰는지를 본다.
 * <p>
 * 강남도서관(MA)은 첫째, 셋째 수요일에, 종로도서관(MU)은 둘째, 넷째 월요일에 쉰다.
 * 2026년 12월의 수요일은 2, 9, 16, 23, 30일이고 월요일은 7, 14, 21, 28일이다.
 */
@SpringBootTest
@Transactional
@Import(TestcontainersConfiguration.class)
class LibraryCalendarServiceTest {

	@Autowired
	LibraryCalendarService service;

	@Autowired
	LibraryRepository libraryRepository;

	@Autowired
	PublicHolidayRepository publicHolidayRepository;

	@Autowired
	JdbcTemplate jdbcTemplate;

	Long gangnamId;
	Long jongnoId;

	@BeforeEach
	void setUp() {
		gangnamId = libraryRepository.findByCode("MA").orElseThrow().getId();
		jongnoId = libraryRepository.findByCode("MU").orElseThrow().getId();
	}

	private static LocalDate date(String text) {
		return LocalDate.parse(text);
	}

	@Test
	@DisplayName("BR-10 수령 기한은 그 도서관의 정기 휴관일을 빼고 업무일 7일이다")
	void pickupDueDateSkipsRegularClosure() {
		// 강남: 11월 30일 도착, 12월 2일 휴관을 건너뛰어 8일
		assertThat(service.pickupDueDate(gangnamId, date("2026-11-30"))).isEqualTo(date("2026-12-08"));
		// 종로: 그 사이에 휴관일이 없어 7일
		assertThat(service.pickupDueDate(jongnoId, date("2026-11-30"))).isEqualTo(date("2026-12-07"));
	}

	@Test
	@DisplayName("BR-10 수령 기한은 공휴일도 뺀다")
	void pickupDueDateSkipsHoliday() {
		// given
		publicHolidayRepository.saveAndFlush(PublicHoliday.of(date("2026-12-25"), "성탄절"));

		// when, then: 12월 20일 도착, 25일을 건너뛰어 28일
		assertThat(service.pickupDueDate(gangnamId, date("2026-12-20"))).isEqualTo(date("2026-12-28"));
	}

	@Test
	@DisplayName("BR-10 수령 기한 일수는 그 도서관 정책에서 읽는다")
	void pickupDueDateUsesPolicyDays() {
		// given: 강남도서관의 수령 기한을 3일로 바꾼다
		jdbcTemplate.update("update library_policy set pickup_deadline_days = 3 where library_id = ?", gangnamId);

		// when, then: 12월 1일(1), 2일 휴관, 3일(2), 4일(3)
		assertThat(service.pickupDueDate(gangnamId, date("2026-11-30"))).isEqualTo(date("2026-12-04"));
	}

	@Test
	@DisplayName("BR-11 반납예정일은 달력으로 15일 뒤이고, 사이에 낀 휴관일은 기한을 늘리지 않는다")
	void loanDueDateCountsCalendarDays() {
		// 강남: 11월 30일 대출, 사이에 12월 2일 휴관이 있어도 15일
		assertThat(service.loanDueDate(gangnamId, date("2026-11-30"))).isEqualTo(date("2026-12-15"));
	}

	@Test
	@DisplayName("BR-11 반납예정일이 그 도서관의 정기 휴관일이면 다음 개관일로 민다")
	void loanDueDateRollsOverRegularClosure() {
		// 12월 1일 + 15일 = 16일. 강남은 셋째 수요일 휴관이라 17일, 종로는 여는 날이라 16일
		assertThat(service.loanDueDate(gangnamId, date("2026-12-01"))).isEqualTo(date("2026-12-17"));
		assertThat(service.loanDueDate(jongnoId, date("2026-12-01"))).isEqualTo(date("2026-12-16"));
	}

	@Test
	@DisplayName("BR-11 반납예정일이 공휴일이면 다음 개관일로 민다")
	void loanDueDateRollsOverHoliday() {
		// given
		publicHolidayRepository.saveAndFlush(PublicHoliday.of(date("2026-12-25"), "성탄절"));

		// when, then: 12월 10일 + 15일 = 25일 공휴일
		assertThat(service.loanDueDate(gangnamId, date("2026-12-10"))).isEqualTo(date("2026-12-26"));
	}

	@Test
	@DisplayName("BR-11 대출 일수는 그 도서관 정책에서 읽는다")
	void loanDueDateUsesPolicyDays() {
		// given
		jdbcTemplate.update("update library_policy set loan_days = 10 where library_id = ?", gangnamId);

		// when, then
		assertThat(service.loanDueDate(gangnamId, date("2026-12-03"))).isEqualTo(date("2026-12-13"));
	}

	@Test
	@DisplayName("없는 도서관의 기한은 계산할 수 없다")
	void unknownLibrary() {
		assertThatThrownBy(() -> service.pickupDueDate(-1L, date("2026-12-01")))
				.isInstanceOf(NoSuchElementException.class);
		assertThatThrownBy(() -> service.loanDueDate(-1L, date("2026-12-01")))
				.isInstanceOf(NoSuchElementException.class);
	}
}
