package com.hyeon.interlibraryloan;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ReferenceDataMigrationTest {

	@Autowired
	JdbcTemplate jdbcTemplate;

	@Test
	@DisplayName("Flyway 마이그레이션이 실패 없이 모두 적용된다")
	void allMigrationsApplied() {
		Integer failed = jdbcTemplate.queryForObject(
				"select count(*) from flyway_schema_history where not success", Integer.class);
		Integer applied = jdbcTemplate.queryForObject(
				"select count(*) from flyway_schema_history where success and version is not null", Integer.class);

		assertThat(failed).isZero();
		assertThat(applied).isGreaterThanOrEqualTo(10);
	}

	@Test
	@DisplayName("서울 자치구 25개가 들어간다")
	void districtsSeeded() {
		assertThat(count("district")).isEqualTo(25);
	}

	@Test
	@DisplayName("BR-01 자료 유형 5개 중 참고자료, 귀중본, 연속간행물은 상호대차 불가다")
	void materialTypesSeeded() {
		assertThat(count("material_type")).isEqualTo(5);
		assertThat(jdbcTemplate.queryForList(
				"select code from material_type where not interlibrary_allowed order by code", String.class))
				.containsExactly("PERIODICAL", "RARE", "REFERENCE");
	}

	@Test
	@DisplayName("발송 기한 초과를 뺀 취소 사유 5개가 남고, 메모 필수는 OTHER뿐이다")
	void cancelReasonsSeeded() {
		assertThat(count("cancel_reason")).isEqualTo(5);
		assertThat(jdbcTemplate.queryForList(
				"select code from cancel_reason where memo_required", String.class))
				.containsExactly("OTHER");
	}

	@Test
	@DisplayName("교육청 소속 도서관 22곳과 각 도서관의 정책이 들어간다")
	void librariesAndPoliciesSeeded() {
		assertThat(count("library")).isEqualTo(22);
		assertThat(count("library_policy")).isEqualTo(22);
	}

	@Test
	@DisplayName("22곳 모두 기본 정책이 대출 15일, 동시 5건, 수령 7일, 신간 제한 없음이다")
	void policyDefaultsForAllLibraries() {
		assertThat(jdbcTemplate.queryForObject("""
				select count(*) from library_policy
				where loan_days = 15 and max_active_requests = 5
				  and pickup_deadline_days = 7 and new_book_block_days = 0
				""", Integer.class)).isEqualTo(22);
	}

	@Test
	@DisplayName("22곳 모두 정기 휴관일이 한 달에 두 번, 같은 요일이고, 첫째·셋째 주이거나 둘째·넷째 주다")
	void regularClosuresForAllLibraries() {
		assertThat(count("library_regular_closure")).isEqualTo(44);
		assertThat(jdbcTemplate.queryForObject("""
				select count(*) from (
				    select library_id
				    from library_regular_closure
				    group by library_id
				    having count(*) = 2
				       and count(distinct day_of_week) = 1
				       and string_agg(week_of_month::text, ',' order by week_of_month) in ('1,3', '2,4')
				) t
				""", Integer.class)).isEqualTo(22);
	}

	@Test
	@DisplayName("강남도서관은 첫째·셋째 수요일, 종로도서관은 둘째·넷째 월요일에 쉰다")
	void regularClosureSamples() {
		assertThat(regularClosureOf("MA")).isEqualTo("1,3 WEDNESDAY");
		assertThat(regularClosureOf("MU")).isEqualTo("2,4 MONDAY");
	}

	@Test
	@DisplayName("2026년 공휴일 22일과 2027년 공휴일 24일이 들어 있다")
	void seededHolidays() {
		assertThat(holidaysIn(2026)).isEqualTo(22);
		assertThat(holidaysIn(2027)).isEqualTo(24);
		assertThat(count("public_holiday")).isEqualTo(46);
	}

	@Test
	@DisplayName("일요일과 겹친 공휴일은 본 날짜와 대체공휴일이 모두 들어 있다")
	void substituteHolidays() {
		assertThat(holidayNameOn("2026-03-01")).isEqualTo("삼일절");
		assertThat(holidayNameOn("2026-03-02")).isEqualTo("대체공휴일(삼일절)");
		assertThat(holidayNameOn("2027-02-09")).isEqualTo("대체공휴일(설날)");
		assertThat(holidayNameOn("2026-12-25")).isEqualTo("성탄절");
	}

	private Integer holidaysIn(int year) {
		return jdbcTemplate.queryForObject(
				"select count(*) from public_holiday where extract(year from holiday_date) = ?", Integer.class, year);
	}

	private String holidayNameOn(String date) {
		return jdbcTemplate.queryForObject("select name from public_holiday where holiday_date = ?::date",
				String.class, date);
	}

	private String regularClosureOf(String libraryCode) {
		return jdbcTemplate.queryForObject("""
				select string_agg(c.week_of_month::text, ',' order by c.week_of_month) || ' ' || min(c.day_of_week)
				from library_regular_closure c join library l on l.id = c.library_id
				where l.code = ?
				""", String.class, libraryCode);
	}

	private int count(String table) {
		return jdbcTemplate.queryForObject("select count(*) from " + table, Integer.class);
	}
}
