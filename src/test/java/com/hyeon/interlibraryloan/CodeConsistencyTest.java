package com.hyeon.interlibraryloan;

import static org.assertj.core.api.Assertions.assertThat;

import com.hyeon.interlibraryloan.domain.book.policy.HoldingImportRule;
import com.hyeon.interlibraryloan.domain.book.type.ItemStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.type.CancelReasonCode;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.type.ShipmentDirection;
import com.hyeon.interlibraryloan.domain.member.type.PatronStatus;
import com.hyeon.interlibraryloan.domain.member.type.UserRole;
import com.hyeon.interlibraryloan.global.common.ActorType;
import java.time.DayOfWeek;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Java enum과 DB에 같은 값 목록이 두 곳에 있는 경우, 둘이 어긋나지 않았는지 확인한다.
 * 한쪽만 바꾸면 앱은 뜨는데 규칙이 조용히 어긋나기 때문이다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class CodeConsistencyTest {

	@Autowired
	JdbcTemplate jdbcTemplate;

	@Test
	@DisplayName("취소 사유 테이블과 CancelReasonCode enum의 코드와 고를 수 있는 쪽이 같다")
	void cancelReasons() {
		Map<String, String> db = new HashMap<>();
		jdbcTemplate.query("select code, actor_scope from cancel_reason",
				rs -> {
					db.put(rs.getString("code"), rs.getString("actor_scope"));
				});

		Map<String, String> code = Arrays.stream(CancelReasonCode.values())
				.collect(Collectors.toMap(Enum::name, c -> c.getScope().name()));

		assertThat(db).isEqualTo(code);
	}

	@Test
	@DisplayName("item 테이블의 상태 CHECK 제약과 ItemStatus enum의 값 목록이 같다")
	void itemStatusCheck() {
		assertThat(checkConstraintValues("ck_item_status"))
				.isEqualTo(Arrays.stream(ItemStatus.values()).map(Enum::name).collect(Collectors.toSet()));
	}

	@Test
	@DisplayName("app_user 테이블의 역할 CHECK 제약과 UserRole enum의 값 목록이 같다")
	void userRoleCheck() {
		assertThat(checkConstraintValues("ck_app_user_role"))
				.isEqualTo(Arrays.stream(UserRole.values()).map(Enum::name).collect(Collectors.toSet()));
	}

	@Test
	@DisplayName("staff 테이블의 역할 CHECK 제약은 UserRole 중 직원 역할과 같다")
	void staffRoleCheck() {
		assertThat(checkConstraintValues("ck_staff_role"))
				.isEqualTo(Arrays.stream(UserRole.values()).filter(UserRole::isStaff).map(Enum::name)
						.collect(Collectors.toSet()));
	}

	@Test
	@DisplayName("patron 테이블의 상태 CHECK 제약과 PatronStatus enum의 값 목록이 같다")
	void patronStatusCheck() {
		assertThat(checkConstraintValues("ck_patron_status"))
				.isEqualTo(Arrays.stream(PatronStatus.values()).map(Enum::name).collect(Collectors.toSet()));
	}

	@Test
	@DisplayName("요청 상태 CHECK 제약 세 곳과 LoanRequestStatus enum의 값 목록이 같다")
	void loanRequestStatusCheck() {
		Set<String> expected = names(LoanRequestStatus.values());

		assertThat(checkConstraintValues("ck_loan_request_status")).isEqualTo(expected);
		assertThat(checkConstraintValues("ck_loan_request_history_from_status")).isEqualTo(expected);
		assertThat(checkConstraintValues("ck_loan_request_history_to_status")).isEqualTo(expected);
	}

	@Test
	@DisplayName("상태 이력의 행동 CHECK 제약과 LoanRequestAction enum의 값 목록이 같다")
	void loanRequestActionCheck() {
		assertThat(checkConstraintValues("ck_loan_request_history_action"))
				.isEqualTo(names(LoanRequestAction.values()));
	}

	@Test
	@DisplayName("상태 이력의 행위자 유형 CHECK 제약과 ActorType enum의 값 목록이 같다")
	void actorTypeCheck() {
		assertThat(checkConstraintValues("ck_loan_request_history_actor_type"))
				.isEqualTo(names(ActorType.values()));
	}

	@Test
	@DisplayName("정기 휴관일의 요일 CHECK 제약과 DayOfWeek의 값 목록이 같다")
	void regularClosureDayOfWeekCheck() {
		assertThat(checkConstraintValues("ck_library_regular_closure_day_of_week"))
				.isEqualTo(names(DayOfWeek.values()));
	}

	@Test
	@DisplayName("BR-20 중복 신청 금지 인덱스의 상태 목록은 이용자 기준 진행 중과 같다")
	void patronActiveIndex() {
		Set<String> expected = Arrays.stream(LoanRequestStatus.values())
				.filter(LoanRequestStatus::isPatronActive).map(Enum::name).collect(Collectors.toSet());

		assertThat(indexValues("ux_loan_request_patron_bib_active")).isEqualTo(expected);
	}

	@Test
	@DisplayName("BR-04 자료 배정 인덱스가 빼는 상태 목록은 종료 상태와 같다")
	void itemActiveIndex() {
		Set<String> terminal = Arrays.stream(LoanRequestStatus.values())
				.filter(LoanRequestStatus::isTerminal).map(Enum::name).collect(Collectors.toSet());

		assertThat(indexValues("ux_loan_request_item_active")).isEqualTo(terminal);
	}

	@Test
	@DisplayName("배송 방향 CHECK 제약과 ShipmentDirection enum의 값 목록이 같다")
	void shipmentDirectionCheck() {
		assertThat(checkConstraintValues("ck_shipment_direction"))
				.isEqualTo(names(ShipmentDirection.values()));
	}

	@Test
	@DisplayName("받아온 소장 자료에 붙이는 자료 유형 코드는 모두 material_type 테이블에 있다")
	void importedMaterialTypeCodesExist() {
		Set<String> codes = new HashSet<>(jdbcTemplate.queryForList("select code from material_type", String.class));

		assertThat(codes).containsAll(HoldingImportRule.materialTypeCodes());
	}

	private static Set<String> names(Enum<?>[] values) {
		return Arrays.stream(values).map(Enum::name).collect(Collectors.toSet());
	}

	/** 부분 인덱스 정의의 WHERE 절에 들어 있는 상태 값을 뽑는다. */
	private Set<String> indexValues(String indexName) {
		String definition = jdbcTemplate.queryForObject(
				"select indexdef from pg_indexes where indexname = ?", String.class, indexName);
		return quotedUpperValues(definition);
	}

	/** pg_get_constraintdef 결과에서 'VALUE'::character varying 형태의 값을 뽑는다. */
	private Set<String> checkConstraintValues(String constraintName) {
		String definition = jdbcTemplate.queryForObject(
				"select pg_get_constraintdef(oid) from pg_constraint where conname = ?", String.class, constraintName);
		return quotedUpperValues(definition);
	}

	private static Set<String> quotedUpperValues(String definition) {
		Matcher matcher = Pattern.compile("'([A-Z_]+)'").matcher(definition);
		Set<String> values = new java.util.HashSet<>();
		while (matcher.find()) {
			values.add(matcher.group(1));
		}
		return values;
	}
}
