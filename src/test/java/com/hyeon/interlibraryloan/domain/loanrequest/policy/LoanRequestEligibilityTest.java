package com.hyeon.interlibraryloan.domain.loanrequest.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.domain.book.type.InterlibraryIneligibleReason;
import com.hyeon.interlibraryloan.domain.loanrequest.type.RequestBlockReason;
import com.hyeon.interlibraryloan.domain.loanrequest.vo.RequestConditions;
import com.hyeon.interlibraryloan.domain.member.type.PatronStatus;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class LoanRequestEligibilityTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 11, 27);

	/** 모든 조건을 통과하는 상태에서 시작해, 테스트마다 한 가지만 바꾼다. */
	private static final class Conditions {
		PatronStatus patronStatus = PatronStatus.ACTIVE;
		LocalDate suspendedUntil = null;
		boolean overdueAtLendingLibrary = false;
		boolean restrictedAtLendingLibrary = false;
		boolean restrictedForUnclaimed = false;
		int activeRequestCount = 0;
		int maxActiveRequests = 5;
		boolean sameBibInProgress = false;
		boolean sameLibrary = false;
		boolean borrowingLibraryEnabled = true;
		boolean lendingLibraryEnabled = true;
		Set<InterlibraryIneligibleReason> itemReasons = Set.of();

		RequestConditions build() {
			return new RequestConditions(patronStatus, suspendedUntil, overdueAtLendingLibrary,
					restrictedAtLendingLibrary, restrictedForUnclaimed, activeRequestCount, maxActiveRequests, sameBibInProgress, sameLibrary, borrowingLibraryEnabled, lendingLibraryEnabled,
					itemReasons, TODAY);
		}
	}

	private static Set<RequestBlockReason> evaluate(Conditions conditions) {
		return LoanRequestEligibility.evaluate(conditions.build());
	}

	@Test
	@DisplayName("모든 조건을 통과하면 막는 이유가 없다")
	void allClear() {
		assertThat(evaluate(new Conditions())).isEmpty();
	}

	@Test
	@DisplayName("BR-02 탈퇴한 이용자는 신청할 수 없다")
	void withdrawn() {
		Conditions c = new Conditions();
		c.patronStatus = PatronStatus.WITHDRAWN;

		assertThat(evaluate(c)).containsExactly(RequestBlockReason.PATRON_WITHDRAWN);
	}

	@ParameterizedTest(name = "정지 마지막 날 {0}, 막힘 {1}")
	@CsvSource({
			"2026-12-10, true",
			"2026-11-27, true",
			"2026-11-26, false",
	})
	@DisplayName("BR-02 대출 정지는 마지막 날까지 막고, 마지막 날이 지나면 상태가 남아 있어도 막지 않는다")
	void suspensionBoundary(LocalDate suspendedUntil, boolean blocked) {
		Conditions c = new Conditions();
		c.patronStatus = PatronStatus.SUSPENDED;
		c.suspendedUntil = suspendedUntil;

		assertThat(evaluate(c).contains(RequestBlockReason.PATRON_SUSPENDED)).isEqualTo(blocked);
	}

	@Test
	@DisplayName("BR-02 마지막 날 없이 정지된 이용자는 기한 없는 정지로 보고 막는다")
	void suspendedWithoutEndDate() {
		Conditions c = new Conditions();
		c.patronStatus = PatronStatus.SUSPENDED;

		assertThat(evaluate(c)).containsExactly(RequestBlockReason.PATRON_SUSPENDED);
	}

	@Test
	@DisplayName("정상 이용자에게 지난 정지 기록이 남아 있어도 막지 않는다")
	void activeWithOldSuspensionDate() {
		Conditions c = new Conditions();
		c.suspendedUntil = TODAY.plusDays(3);

		assertThat(evaluate(c)).isEmpty();
	}

	@Test
	@DisplayName("BR-02 고른 자료의 도서관에서 빌린 책이 연체 중이면 신청할 수 없다")
	void overdue() {
		Conditions c = new Conditions();
		c.overdueAtLendingLibrary = true;

		assertThat(evaluate(c)).containsExactly(RequestBlockReason.OVERDUE_AT_LENDING_LIBRARY);
	}

	@Test
	@DisplayName("고른 자료의 도서관에서 이용 제한 기간이면 신청할 수 없다")
	void restricted() {
		Conditions c = new Conditions();
		c.restrictedAtLendingLibrary = true;

		assertThat(evaluate(c)).containsExactly(RequestBlockReason.RESTRICTED_AT_LENDING_LIBRARY);
	}

	@Test
	@DisplayName("도착한 책을 여러 번 찾아가지 않아 제한된 기간이면 신청할 수 없다")
	void restrictedForUnclaimed() {
		Conditions c = new Conditions();
		c.restrictedForUnclaimed = true;

		assertThat(evaluate(c)).containsExactly(RequestBlockReason.RESTRICTED_FOR_UNCLAIMED);
	}

	@ParameterizedTest(name = "진행 중 {0}건, 막힘 {1}")
	@CsvSource({
			"4, false",
			"5, true",
			"6, true",
	})
	@DisplayName("BR-02 진행 중인 건수가 한도 5건에 이르면 더 신청할 수 없다")
	void activeLimit(int activeRequestCount, boolean blocked) {
		Conditions c = new Conditions();
		c.activeRequestCount = activeRequestCount;

		assertThat(evaluate(c).contains(RequestBlockReason.ACTIVE_LIMIT_REACHED)).isEqualTo(blocked);
	}

	@Test
	@DisplayName("BR-20 같은 책을 진행 중으로 신청해 두었으면 다시 신청할 수 없다")
	void sameBibInProgress() {
		Conditions c = new Conditions();
		c.sameBibInProgress = true;

		assertThat(evaluate(c)).containsExactly(RequestBlockReason.SAME_BIB_IN_PROGRESS);
	}

	@Test
	@DisplayName("소속 도서관의 자료는 상호대차로 신청할 수 없다")
	void sameLibrary() {
		Conditions c = new Conditions();
		c.sameLibrary = true;

		assertThat(evaluate(c)).containsExactly(RequestBlockReason.SAME_LIBRARY);
	}

	@Test
	@DisplayName("BR-02 요청관이나 제공관이 상호대차에 참여하지 않으면 신청할 수 없다")
	void libraryNotParticipating() {
		Conditions c = new Conditions();
		c.borrowingLibraryEnabled = false;
		c.lendingLibraryEnabled = false;

		assertThat(evaluate(c)).containsExactlyInAnyOrder(
				RequestBlockReason.BORROWING_LIBRARY_NOT_PARTICIPATING,
				RequestBlockReason.LENDING_LIBRARY_NOT_PARTICIPATING);
	}

	@ParameterizedTest(name = "{0}")
	@EnumSource(InterlibraryIneligibleReason.class)
	@DisplayName("BR-01 고른 자료를 내줄 수 없는 이유는 그대로 신청 차단 이유가 된다")
	void itemReasons(InterlibraryIneligibleReason itemReason) {
		Conditions c = new Conditions();
		c.itemReasons = Set.of(itemReason);

		assertThat(evaluate(c)).containsExactly(RequestBlockReason.of(itemReason));
	}

	@Test
	@DisplayName("자료 불가 사유마다 서로 다른 신청 차단 사유가 대응한다")
	void itemReasonMappingIsOneToOne() {
		Set<RequestBlockReason> mapped = EnumSet.noneOf(RequestBlockReason.class);
		for (InterlibraryIneligibleReason itemReason : InterlibraryIneligibleReason.values()) {
			mapped.add(RequestBlockReason.of(itemReason));
		}

		assertThat(mapped).hasSize(InterlibraryIneligibleReason.values().length);
	}

	@Test
	@DisplayName("걸린 이유가 여럿이면 하나만 알려주지 않고 모두 돌려준다")
	void collectsAllReasons() {
		// given
		Conditions c = new Conditions();
		c.overdueAtLendingLibrary = true;
		c.activeRequestCount = 5;
		c.sameBibInProgress = true;
		c.itemReasons = Set.of(InterlibraryIneligibleReason.NOT_AVAILABLE,
				InterlibraryIneligibleReason.MATERIAL_TYPE_NOT_ALLOWED);

		// when
		Set<RequestBlockReason> reasons = evaluate(c);

		// then
		assertThat(reasons).containsExactlyInAnyOrder(
				RequestBlockReason.OVERDUE_AT_LENDING_LIBRARY,
				RequestBlockReason.ACTIVE_LIMIT_REACHED,
				RequestBlockReason.SAME_BIB_IN_PROGRESS,
				RequestBlockReason.ITEM_NOT_AVAILABLE,
				RequestBlockReason.ITEM_MATERIAL_TYPE_NOT_ALLOWED);
	}

	@Test
	@DisplayName("돌려준 이유 목록은 밖에서 고칠 수 없다")
	void resultIsUnmodifiable() {
		Set<RequestBlockReason> reasons = evaluate(new Conditions());

		assertThatThrownBy(() -> reasons.add(RequestBlockReason.SAME_LIBRARY))
				.isInstanceOf(UnsupportedOperationException.class);
	}

	@Test
	@DisplayName("진행 중 건수가 음수이거나 한도가 0이면 잘못된 입력이다")
	void invalidCounts() {
		Conditions negative = new Conditions();
		negative.activeRequestCount = -1;
		Conditions zeroLimit = new Conditions();
		zeroLimit.maxActiveRequests = 0;

		assertThatThrownBy(negative::build).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(zeroLimit::build).isInstanceOf(IllegalArgumentException.class);
	}
}
