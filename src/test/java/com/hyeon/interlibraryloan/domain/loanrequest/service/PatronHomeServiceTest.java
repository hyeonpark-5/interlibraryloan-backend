package com.hyeon.interlibraryloan.domain.loanrequest.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.hyeon.interlibraryloan.domain.library.type.ClosureReason;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.PatronHomeResponse;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CheckOutLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.MarkUnfulfillableCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.ShipLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.type.CancelReasonCode;
import com.hyeon.interlibraryloan.domain.loanrequest.type.UrgencyKind;
import com.hyeon.interlibraryloan.domain.restriction.type.RestrictionReason;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 이용자 홈 화면. 실제 DB에서 읽어 한 번에 모아 주는지 본다.
 * 급한 순서의 규칙은 RequestUrgencyTest가, 휴관 계산은 LibraryCalendarTest가 확인한다.
 * <p>
 * 강남도서관(MA) 이용자가 정독도서관(MT) 책을 신청해 둔 상태에서 시작한다. 오늘은 2098-06-01 일요일이다.
 * 강남도서관은 첫째, 셋째 수요일에 쉰다. 2098년 6월의 수요일은 4, 11, 18, 25일이다.
 */
class PatronHomeServiceTest extends LoanRequestFlowTestSupport {

	@Autowired
	PatronHomeService homeService;

	@Autowired
	LoanRequestShipmentService shipmentService;

	@Autowired
	LoanRequestPickupService pickupService;

	@Autowired
	LoanRequestCancelService cancelService;

	@Autowired
	JdbcTemplate jdbcTemplate;

	private PatronHomeResponse home() {
		flushAndClear();
		return homeService.home(requester);
	}

	private void checkOut() {
		shipmentService.ship(new ShipLoanCommand(requestId, "T-1", null), lendingLibrarian);
		shipmentService.arrive(requestId, borrowingLibrarian);
		pickupService.checkOut(new CheckOutLoanCommand(requestId, patron.getId()), borrowingLibrarian);
	}

	private int countOf(PatronHomeResponse home, String stage) {
		return home.stageCounts().stream().filter(row -> row.stage().equals(stage)).findFirst().orElseThrow().count();
	}

	@Test
	@DisplayName("신청 직후에는 진행 중 한 건이 발송 준비 중으로 세어지고, 제한과 연체, 급한 건은 없다")
	void justRequested() {
		PatronHomeResponse home = home();

		assertThat(home.today()).isEqualTo(FixedClockTestConfiguration.TODAY);
		assertThat(home.restrictions()).isEmpty();
		assertThat(home.overdueLoans()).isEmpty();
		assertThat(home.requestLimit()).isEqualTo(new PatronHomeResponse.RequestLimit(1, 5, false));
		assertThat(home.stageCounts())
				.extracting(PatronHomeResponse.StageCount::stage, PatronHomeResponse.StageCount::label,
						PatronHomeResponse.StageCount::count)
				.containsExactly(
						tuple("PREPARING_SHIPMENT", "발송 준비 중", 1),
						tuple("CANCEL_REQUIRED", "취소 필요", 0),
						tuple("IN_TRANSIT", "배송 중", 0),
						tuple("READY_FOR_PICKUP", "수령 대기", 0),
						tuple("ON_LOAN", "대출 중", 0));
		assertThat(home.mostUrgent()).isNull();
	}

	@Test
	@DisplayName("BR-01 진행 중 건수가 소속 도서관의 한도에 닿으면 한도가 찼다고 알린다")
	void limitReached() {
		jdbcTemplate.update("update library_policy set max_active_requests = 1 where library_id = ?",
				gangnam.getId());

		assertThat(home().requestLimit()).isEqualTo(new PatronHomeResponse.RequestLimit(1, 1, true));
	}

	@Test
	@DisplayName("소속 도서관의 연락처와 오늘 여는지, 다음 휴관일, 정기 휴관 규칙이 나온다")
	void libraryToday() {
		PatronHomeResponse.LibraryToday library = home().library();

		assertThat(library.name()).isEqualTo(gangnam.getName());
		assertThat(library.phone()).isEqualTo(gangnam.getPhone());
		assertThat(library.roadAddress()).isEqualTo(gangnam.getRoadAddress());
		assertThat(library.homepageUrl()).isEqualTo(gangnam.getHomepageUrl());
		assertThat(library.openToday()).isTrue();
		assertThat(library.closedReason()).isNull();
		assertThat(library.holidayName()).isNull();
		assertThat(library.nextClosedDate()).isEqualTo(LocalDate.of(2098, 6, 4));
		assertThat(library.regularClosures()).containsExactly(
				new PatronHomeResponse.RegularClosure(1, DayOfWeek.WEDNESDAY),
				new PatronHomeResponse.RegularClosure(3, DayOfWeek.WEDNESDAY));
	}

	@Test
	@DisplayName("오늘이 정기 휴관일이면 쉰다고 알리고, 다음 휴관일은 그 뒤의 것을 준다")
	void closedToday() {
		clock.moveTo(LocalDate.of(2098, 6, 4));

		PatronHomeResponse.LibraryToday library = home().library();

		assertThat(library.openToday()).isFalse();
		assertThat(library.closedReason()).isEqualTo(ClosureReason.REGULAR_CLOSURE);
		assertThat(library.nextClosedDate()).isEqualTo(LocalDate.of(2098, 6, 18));
	}

	@Test
	@DisplayName("오늘이 공휴일이면 공휴일 이름과 함께 쉰다고 알린다")
	void holidayToday() {
		jdbcTemplate.update("insert into public_holiday (holiday_date, name, created_at) values (?, '시험 공휴일', now())",
				FixedClockTestConfiguration.TODAY);

		PatronHomeResponse.LibraryToday library = home().library();

		assertThat(library.openToday()).isFalse();
		assertThat(library.closedReason()).isEqualTo(ClosureReason.PUBLIC_HOLIDAY);
		assertThat(library.holidayName()).isEqualTo("시험 공휴일");
	}

	@Test
	@DisplayName("도착한 책은 수령 대기로 세어지고, 수령 기한과 남은 날수와 함께 가장 급한 건이 된다")
	void readyForPickup() {
		shipmentService.ship(new ShipLoanCommand(requestId, "T-1", null), lendingLibrarian);
		shipmentService.arrive(requestId, borrowingLibrarian);

		PatronHomeResponse home = home();

		assertThat(countOf(home, "READY_FOR_PICKUP")).isEqualTo(1);
		assertThat(home.mostUrgent().loanRequestId()).isEqualTo(requestId);
		assertThat(home.mostUrgent().title()).isEqualTo(item.getBibRecord().getTitle());
		assertThat(home.mostUrgent().kind()).isEqualTo(UrgencyKind.PICKUP_DUE);
		assertThat(home.mostUrgent().date()).isEqualTo(LocalDate.of(2098, 6, 9));
		assertThat(home.mostUrgent().daysLeft()).isEqualTo(8);
	}

	@Test
	@DisplayName("제공관이 보낼 수 없다고 확인한 요청은 기한 없이 취소 필요로 알린다")
	void cancelRequired() {
		cancelService.markUnfulfillable(
				new MarkUnfulfillableCommand(requestId, CancelReasonCode.NOT_ON_SHELF, null), lendingLibrarian);

		PatronHomeResponse home = home();

		assertThat(countOf(home, "CANCEL_REQUIRED")).isEqualTo(1);
		assertThat(home.mostUrgent().kind()).isEqualTo(UrgencyKind.CANCEL_REQUIRED);
		assertThat(home.mostUrgent().date()).isNull();
		assertThat(home.mostUrgent().daysLeft()).isNull();
	}

	@Test
	@DisplayName("대출 중인 책은 반납예정일 당일까지는 연체가 아니고 반납으로 알린다")
	void onLoanUntilDueDate() {
		checkOut();
		clock.moveTo(LocalDate.of(2098, 6, 16));

		PatronHomeResponse home = home();

		assertThat(home.overdueLoans()).isEmpty();
		assertThat(home.mostUrgent().kind()).isEqualTo(UrgencyKind.RETURN_DUE);
		assertThat(home.mostUrgent().date()).isEqualTo(LocalDate.of(2098, 6, 16));
		assertThat(home.mostUrgent().daysLeft()).isZero();
	}

	@Test
	@DisplayName("BR-02 반납예정일이 지나면 연체로 알리고, 며칠 밀렸는지와 어느 도서관 책인지 준다")
	void overdue() {
		checkOut();
		clock.moveTo(LocalDate.of(2098, 6, 19));

		PatronHomeResponse home = home();

		assertThat(home.overdueLoans()).containsExactly(new PatronHomeResponse.OverdueLoan(requestId,
				item.getBibRecord().getTitle(), jeongdok.getName(), LocalDate.of(2098, 6, 16), 3));
		assertThat(home.mostUrgent().kind()).isEqualTo(UrgencyKind.OVERDUE);
		assertThat(home.mostUrgent().daysLeft()).isEqualTo(-3);
		assertThat(countOf(home, "ON_LOAN")).isEqualTo(1);
	}

	@Test
	@DisplayName("오늘 걸려 있는 이용 제한을 먼저 풀리는 것부터 준다. 모든 도서관 제한은 도서관 이름이 없다")
	void restrictions() {
		LocalDate today = FixedClockTestConfiguration.TODAY;
		// 제한이 근거 요청을 가리키므로 요청을 먼저 DB에 쓴다
		entityManager.flush();
		jdbcTemplate.update("insert into patron_restriction"
				+ " (id, patron_id, library_id, reason, starts_on, ends_on, loan_request_id, created_at)"
				+ " values (nextval('patron_restriction_seq'), ?, ?, 'OVERDUE', ?, ?, ?, now())",
				patron.getId(), jeongdok.getId(), today, today.plusDays(9), requestId);
		jdbcTemplate.update("insert into patron_restriction"
				+ " (id, patron_id, library_id, reason, starts_on, ends_on, loan_request_id, created_at)"
				+ " values (nextval('patron_restriction_seq'), ?, null, 'UNCLAIMED', ?, ?, ?, now())",
				patron.getId(), today.minusDays(3), today.plusDays(2), requestId);

		assertThat(home().restrictions()).containsExactly(
				new PatronHomeResponse.Restriction(RestrictionReason.UNCLAIMED, null, today.plusDays(2)),
				new PatronHomeResponse.Restriction(RestrictionReason.OVERDUE, jeongdok.getName(), today.plusDays(9)));
	}

	@Test
	@DisplayName("사서는 이용자 홈 화면을 볼 수 없다")
	void librarianIsForbidden() {
		assertThatThrownBy(() -> homeService.home(borrowingLibrarian)).isInstanceOf(ForbiddenException.class);
	}
}
