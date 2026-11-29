package com.hyeon.interlibraryloan.library.domain.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.hyeon.interlibraryloan.TestcontainersConfiguration;
import com.hyeon.interlibraryloan.library.domain.entity.Library;
import com.hyeon.interlibraryloan.library.domain.entity.LibraryRegularClosure;
import com.hyeon.interlibraryloan.library.domain.entity.PublicHoliday;
import jakarta.persistence.EntityManager;
import java.time.DayOfWeek;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * 정기 휴관일과 공휴일의 저장, DB 규칙.
 */
@SpringBootTest
@Transactional
@Import(TestcontainersConfiguration.class)
class LibraryCalendarRepositoryTest {

	@Autowired
	LibraryRepository libraryRepository;

	@Autowired
	LibraryRegularClosureRepository regularClosureRepository;

	@Autowired
	PublicHolidayRepository publicHolidayRepository;

	@Autowired
	EntityManager entityManager;

	@Autowired
	JdbcTemplate jdbcTemplate;

	Library gangnam;

	@BeforeEach
	void setUp() {
		gangnam = libraryRepository.findByCode("MA").orElseThrow();
	}

	@Test
	@DisplayName("도서관의 정기 휴관 규칙을 모두 읽는다")
	void findByLibrary() {
		assertThat(regularClosureRepository.findByLibraryId(gangnam.getId()))
				.extracting(LibraryRegularClosure::getWeekOfMonth, LibraryRegularClosure::getDayOfWeek)
				.containsExactlyInAnyOrder(
						tuple(1, DayOfWeek.WEDNESDAY),
						tuple(3, DayOfWeek.WEDNESDAY));
	}

	@Test
	@DisplayName("기준 데이터 다음의 휴관 규칙은 시퀀스에서 이어지는 id를 받는다")
	void sequenceContinuesAfterSeed() {
		LibraryRegularClosure saved = regularClosureRepository.saveAndFlush(
				LibraryRegularClosure.of(gangnam, 5, DayOfWeek.WEDNESDAY));

		assertThat(saved.getId()).isGreaterThan(44L);
	}

	@Test
	@DisplayName("같은 도서관에 같은 주, 같은 요일 규칙을 두 번 넣을 수 없다")
	void duplicateRuleRejected() {
		assertThatThrownBy(() -> regularClosureRepository.saveAndFlush(
				LibraryRegularClosure.of(gangnam, 1, DayOfWeek.WEDNESDAY)))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@ParameterizedTest(name = "{0}째 주")
	@ValueSource(ints = {0, 6})
	@DisplayName("몇째 주는 1부터 5까지다. 엔티티도 DB도 벗어난 값을 받지 않는다")
	void weekOfMonthRange(int weekOfMonth) {
		assertThatThrownBy(() -> LibraryRegularClosure.of(gangnam, weekOfMonth, DayOfWeek.MONDAY))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> jdbcTemplate.update("""
				insert into library_regular_closure (id, library_id, week_of_month, day_of_week, created_at, updated_at)
				values (900001, ?, ?, 'MONDAY', now(), now())
				""", gangnam.getId(), weekOfMonth))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	@DisplayName("요일은 정해진 일곱 값만 받는다")
	void dayOfWeekCheck() {
		assertThatThrownBy(() -> jdbcTemplate.update("""
				insert into library_regular_closure (id, library_id, week_of_month, day_of_week, created_at, updated_at)
				values (900001, ?, 5, 'HOLIDAY', now(), now())
				""", gangnam.getId()))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	@DisplayName("공휴일을 저장하면 등록 시각이 채워지고 날짜로 다시 찾을 수 있다")
	void saveHoliday() {
		// given
		LocalDate day = LocalDate.of(2098, 3, 1);
		publicHolidayRepository.saveAndFlush(PublicHoliday.of(day, " 삼일절 "));
		entityManager.clear();

		// when
		PublicHoliday found = publicHolidayRepository.findById(day).orElseThrow();

		// then
		assertThat(found.getName()).isEqualTo("삼일절");
		assertThat(found.getCreatedAt()).isNotNull();
	}

	@Test
	@DisplayName("같은 날짜의 공휴일은 한 번만 넣을 수 있다")
	void duplicateHolidayRejected() {
		LocalDate day = LocalDate.of(2098, 3, 1);
		publicHolidayRepository.saveAndFlush(PublicHoliday.of(day, "삼일절"));

		assertThatThrownBy(() -> jdbcTemplate.update(
				"insert into public_holiday (holiday_date, name, created_at) values (?, '또 삼일절', now())", day))
				.isInstanceOf(DataIntegrityViolationException.class);
	}
}
