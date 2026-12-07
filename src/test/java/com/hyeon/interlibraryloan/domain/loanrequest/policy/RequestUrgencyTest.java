package com.hyeon.interlibraryloan.domain.loanrequest.policy;

import static org.assertj.core.api.Assertions.assertThat;

import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.type.UrgencyKind;
import com.hyeon.interlibraryloan.domain.loanrequest.vo.ActiveRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.vo.UrgentRequest;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 오늘은 2026년 12월 10일이다.
 */
class RequestUrgencyTest {

	static final LocalDate TODAY = LocalDate.of(2026, 12, 10);

	static ActiveRequest preparing(long id) {
		return new ActiveRequest(id, "책" + id, "정독도서관", LoanRequestStatus.REQUESTED, null, null);
	}

	static ActiveRequest inTransit(long id) {
		return new ActiveRequest(id, "책" + id, "정독도서관", LoanRequestStatus.SHIPPED, null, null);
	}

	static ActiveRequest cancelRequired(long id) {
		return new ActiveRequest(id, "책" + id, "정독도서관", LoanRequestStatus.UNFULFILLABLE, null, null);
	}

	static ActiveRequest readyForPickup(long id, String pickupDueDate) {
		return new ActiveRequest(id, "책" + id, "정독도서관", LoanRequestStatus.ARRIVED,
				LocalDate.parse(pickupDueDate), null);
	}

	static ActiveRequest onLoan(long id, String dueDate) {
		return new ActiveRequest(id, "책" + id, "정독도서관", LoanRequestStatus.ON_LOAN,
				LocalDate.of(2026, 11, 20), LocalDate.parse(dueDate));
	}

	@Nested
	@DisplayName("가장 급한 한 건")
	class MostUrgent {

		@Test
		@DisplayName("진행 중인 요청이 없으면 급한 것도 없다")
		void nothing() {
			assertThat(RequestUrgency.mostUrgent(List.of(), TODAY)).isEmpty();
		}

		@Test
		@DisplayName("발송 준비 중이거나 배송 중인 요청만 있으면 이용자가 할 일이 없어 급한 것이 없다")
		void nothingToDo() {
			assertThat(RequestUrgency.mostUrgent(List.of(preparing(1), inTransit(2)), TODAY)).isEmpty();
		}

		@Test
		@DisplayName("연체, 수령 대기, 취소 필요, 반납 순서로 급하다")
		void order() {
			ActiveRequest overdue = onLoan(1, "2026-12-09");
			ActiveRequest pickup = readyForPickup(2, "2026-12-12");
			ActiveRequest cancel = cancelRequired(3);
			ActiveRequest loan = onLoan(4, "2026-12-11");

			assertThat(RequestUrgency.mostUrgent(List.of(loan, cancel, pickup, overdue), TODAY))
					.contains(new UrgentRequest(overdue, UrgencyKind.OVERDUE, LocalDate.of(2026, 12, 9)));
			assertThat(RequestUrgency.mostUrgent(List.of(loan, cancel, pickup), TODAY))
					.contains(new UrgentRequest(pickup, UrgencyKind.PICKUP_DUE, LocalDate.of(2026, 12, 12)));
			assertThat(RequestUrgency.mostUrgent(List.of(loan, cancel), TODAY))
					.contains(new UrgentRequest(cancel, UrgencyKind.CANCEL_REQUIRED, null));
			assertThat(RequestUrgency.mostUrgent(List.of(loan), TODAY))
					.contains(new UrgentRequest(loan, UrgencyKind.RETURN_DUE, LocalDate.of(2026, 12, 11)));
		}

		@Test
		@DisplayName("반납예정일 당일은 연체가 아니라 반납으로 본다")
		void dueTodayIsNotOverdue() {
			ActiveRequest dueToday = onLoan(1, "2026-12-10");

			assertThat(RequestUrgency.mostUrgent(List.of(dueToday), TODAY))
					.map(UrgentRequest::kind).contains(UrgencyKind.RETURN_DUE);
		}

		@Test
		@DisplayName("같은 종류가 여럿이면 기한이 이른 것을 고른다")
		void earliestDate() {
			assertThat(RequestUrgency.mostUrgent(
					List.of(onLoan(1, "2026-12-08"), onLoan(2, "2026-12-03")), TODAY))
					.map(urgent -> urgent.request().loanRequestId()).contains(2L);
			assertThat(RequestUrgency.mostUrgent(
					List.of(readyForPickup(1, "2026-12-15"), readyForPickup(2, "2026-12-11")), TODAY))
					.map(urgent -> urgent.request().loanRequestId()).contains(2L);
			assertThat(RequestUrgency.mostUrgent(
					List.of(onLoan(1, "2026-12-20"), onLoan(2, "2026-12-14")), TODAY))
					.map(urgent -> urgent.request().loanRequestId()).contains(2L);
		}

		@Test
		@DisplayName("기한이 같거나 없으면 먼저 신청한 것을 고른다")
		void firstRequested() {
			assertThat(RequestUrgency.mostUrgent(
					List.of(readyForPickup(7, "2026-12-11"), readyForPickup(5, "2026-12-11")), TODAY))
					.map(urgent -> urgent.request().loanRequestId()).contains(5L);
			assertThat(RequestUrgency.mostUrgent(List.of(cancelRequired(9), cancelRequired(4)), TODAY))
					.map(urgent -> urgent.request().loanRequestId()).contains(4L);
		}

		@Test
		@DisplayName("수령 기한이 지났어도 아직 수령 대기면 수령으로 알린다")
		void pickupDeadlinePassed() {
			assertThat(RequestUrgency.mostUrgent(List.of(readyForPickup(1, "2026-12-08")), TODAY))
					.contains(new UrgentRequest(readyForPickup(1, "2026-12-08"), UrgencyKind.PICKUP_DUE,
							LocalDate.of(2026, 12, 8)));
		}
	}

	@Nested
	@DisplayName("연체 중인 요청")
	class Overdue {

		@Test
		@DisplayName("반납예정일이 지난 대출만 고르고, 오래 밀린 것부터 준다")
		void overdueOnly() {
			List<ActiveRequest> requests = List.of(preparing(1), onLoan(2, "2026-12-09"),
					readyForPickup(3, "2026-12-01"), onLoan(4, "2026-12-10"), onLoan(5, "2026-12-01"));

			assertThat(RequestUrgency.overdue(requests, TODAY))
					.extracting(ActiveRequest::loanRequestId).containsExactly(5L, 2L);
		}
	}
}
