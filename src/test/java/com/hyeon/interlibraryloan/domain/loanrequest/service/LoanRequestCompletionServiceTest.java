package com.hyeon.interlibraryloan.domain.loanrequest.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.domain.book.type.ItemStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequestHistory;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.Shipment;
import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestTransitionException.Rejection;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.ShipmentRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CheckInLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CheckOutLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CompleteLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.RequestLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.ReturnShipLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.ShipLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.type.InspectionResult;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.type.ShipmentDirection;
import com.hyeon.interlibraryloan.domain.member.entity.AppUser;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.fixture.MemberFixtures;
import com.hyeon.interlibraryloan.domain.member.type.UserRole;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 회송과 완료, 그리고 신청부터 완료까지의 전체 흐름.
 * 강남도서관(MA) 이용자가 정독도서관(MT) 책을 신청했고, 책은 2098년 6월 1일에 강남도서관에 도착했다.
 * 수령 기한은 6월 9일이다. 강동도서관(MB)은 이 요청과 상관없는 참여 도서관이다.
 */
class LoanRequestCompletionServiceTest extends LoanRequestFlowTestSupport {

	static final LocalDate PICKUP_DUE = LocalDate.of(2098, 6, 9);

	@Autowired
	LoanRequestReturnService service;

	@Autowired
	LoanRequestShipmentService shipmentService;

	@Autowired
	LoanRequestPickupService pickupService;

	@Autowired
	ShipmentRepository shipmentRepository;

	@Autowired
	LoanRepository loanRepository;

	@BeforeEach
	void shipAndArrive() {
		shipmentService.ship(new ShipLoanCommand(requestId, "TRK-OUT", "표지 모서리 닳음"), lendingLibrarian);
		shipmentService.arrive(requestId, borrowingLibrarian);
	}

	/** 이용자가 찾아가 대출한 뒤, 그 도서관에 반납한다 */
	private void checkOutAndReturnAt(Actor returnLibrarian) {
		pickupService.checkOut(new CheckOutLoanCommand(requestId, patron.getId()), borrowingLibrarian);
		clock.moveTo(LocalDate.of(2098, 6, 10));
		service.checkIn(new CheckInLoanCommand(requestId, false, null), returnLibrarian);
	}

	/** 수령 기한이 지나 미수령으로 처리된다 */
	private void expirePickup() {
		clock.moveTo(PICKUP_DUE.plusDays(1));
		pickupService.expirePickup(requestId, Actor.system());
	}

	private void returnShip(Actor actor) {
		service.returnShip(new ReturnShipLoanCommand(requestId, "TRK-RET", null), actor);
	}

	private void complete(InspectionResult inspection, Actor actor) {
		service.complete(new CompleteLoanCommand(requestId, inspection), actor);
	}

	private Optional<Shipment> returnShipment() {
		return shipmentRepository.findByLoanRequestIdAndDirection(requestId, ShipmentDirection.RETURN);
	}

	private LoanRequestStatus status() {
		return reloadedRequest().getStatus();
	}

	@Nested
	@DisplayName("회송")
	class ReturnShip {

		@Test
		@DisplayName("요청관에서 반납받은 책은 요청관 사서가 제공관으로 회송하고, 회송 배송 기록이 남는다")
		void returnedAtBorrowingLibrary() {
			// given
			checkOutAndReturnAt(borrowingLibrarian);

			// when
			returnShip(borrowingLibrarian);
			flushAndClear();

			// then: 책은 아직 제공관에 닿지 않았다
			assertThat(status()).isEqualTo(LoanRequestStatus.RETURN_SHIPPED);
			assertThat(reloadedItem().getStatus()).isEqualTo(ItemStatus.LENT_OUT);
			Shipment shipment = returnShipment().orElseThrow();
			assertThat(shipment.getFromLibrary().getCode()).isEqualTo("MA");
			assertThat(shipment.getToLibrary().getCode()).isEqualTo("MT");
			assertThat(shipment.getTrackingNo()).isEqualTo("TRK-RET");
			assertThat(shipment.getShippedAt()).isEqualTo(clock.instant());
			assertThat(shipment.getReceivedAt()).isNull();
			assertThat(history()).last().satisfies(row -> {
				assertThat(row.getFromStatus()).isEqualTo(LoanRequestStatus.RETURNED);
				assertThat(row.getToStatus()).isEqualTo(LoanRequestStatus.RETURN_SHIPPED);
				assertThat(row.getAction()).isEqualTo(LoanRequestAction.RETURN_SHIP);
				assertThat(row.getActorUser().getId()).isEqualTo(borrowingLibrarian.userId());
			});
		}

		@Test
		@DisplayName("다른 도서관에서 반납받은 책은 그 도서관이 제공관으로 바로 보낸다. 요청관 사서는 보낼 수 없다")
		void returnedAtThirdLibrary() {
			// given: 강동도서관에 반납했다
			checkOutAndReturnAt(otherLibrarian);

			// when, then: 책이 없는 요청관은 회송할 수 없다
			assertRejected(() -> returnShip(borrowingLibrarian), Rejection.NOT_PERMITTED);
			assertRejected(() -> returnShip(lendingLibrarian), Rejection.NOT_PERMITTED);
			assertThat(returnShipment()).isEmpty();

			// when
			returnShip(otherLibrarian);
			flushAndClear();

			// then: 출발지는 강동도서관이다
			assertThat(status()).isEqualTo(LoanRequestStatus.RETURN_SHIPPED);
			assertThat(returnShipment().orElseThrow().getFromLibrary().getCode()).isEqualTo("MB");
		}

		@Test
		@DisplayName("찾아가지 않은 책은 요청관 사서가 제공관으로 회송한다")
		void unclaimed() {
			// given
			expirePickup();

			// when, then: 책은 요청관에 있다
			assertRejected(() -> returnShip(otherLibrarian), Rejection.NOT_PERMITTED);
			assertRejected(() -> returnShip(lendingLibrarian), Rejection.NOT_PERMITTED);

			// when
			returnShip(borrowingLibrarian);
			flushAndClear();

			// then
			assertThat(status()).isEqualTo(LoanRequestStatus.RETURN_SHIPPED);
			assertThat(returnShipment().orElseThrow().getFromLibrary().getCode()).isEqualTo("MA");
			assertThat(loanRepository.findById(requestId)).isEmpty();
		}

		@Test
		@DisplayName("도착만 했거나 대출 중인 책은 회송할 수 없다")
		void notWhileArrivedOrOnLoan() {
			assertRejected(() -> returnShip(borrowingLibrarian), Rejection.INVALID_STATE);

			pickupService.checkOut(new CheckOutLoanCommand(requestId, patron.getId()), borrowingLibrarian);

			assertRejected(() -> returnShip(borrowingLibrarian), Rejection.INVALID_STATE);
		}

		@Test
		@DisplayName("회송은 한 번만 할 수 있다")
		void cannotReturnShipTwice() {
			checkOutAndReturnAt(borrowingLibrarian);
			returnShip(borrowingLibrarian);

			assertRejected(() -> returnShip(borrowingLibrarian), Rejection.INVALID_STATE);
		}

		@Test
		@DisplayName("없는 요청은 회송할 수 없다")
		void unknownRequest() {
			assertThatThrownBy(() -> service.returnShip(new ReturnShipLoanCommand(-1L, null, null),
					borrowingLibrarian)).isInstanceOf(NotFoundException.class);
		}
	}

	@Nested
	@DisplayName("완료")
	class Complete {

		@BeforeEach
		void returnShipFirst() {
			checkOutAndReturnAt(borrowingLibrarian);
			clock.moveTo(LocalDate.of(2098, 6, 11));
			returnShip(borrowingLibrarian);
			clock.moveTo(LocalDate.of(2098, 6, 12));
		}

		@ParameterizedTest(name = "검수 {0}이면 자료는 {1}")
		@CsvSource({
				"NORMAL, AVAILABLE",
				"DAMAGED, DAMAGED",
		})
		@DisplayName("제공관 사서가 돌아온 책을 검수하면 요청이 끝나고, 자료는 검수 결과대로 처리된다")
		void lendingLibrarianCompletes(InspectionResult inspection, ItemStatus itemStatus) {
			// when
			complete(inspection, lendingLibrarian);
			flushAndClear();

			// then
			assertThat(status()).isEqualTo(LoanRequestStatus.COMPLETED);
			assertThat(reloadedItem().getStatus()).isEqualTo(itemStatus);
			assertThat(returnShipment().orElseThrow().getReceivedAt()).isEqualTo(clock.instant());
			assertThat(history()).last().satisfies(row -> {
				assertThat(row.getFromStatus()).isEqualTo(LoanRequestStatus.RETURN_SHIPPED);
				assertThat(row.getToStatus()).isEqualTo(LoanRequestStatus.COMPLETED);
				assertThat(row.getAction()).isEqualTo(LoanRequestAction.COMPLETE);
				assertThat(row.getActorUser().getId()).isEqualTo(lendingLibrarian.userId());
				assertThat(row.getNote()).isEqualTo(inspection.name());
			});
		}

		@Test
		@DisplayName("BR-04 정상으로 완료된 자료는 서가로 돌아가 다른 이용자가 다시 신청할 수 있다")
		void itemCanBeRequestedAgain() {
			// given
			complete(InspectionResult.NORMAL, lendingLibrarian);
			AppUser account = appUserRepository.save(AppUser.create("flow-test-next", UserRole.PATRON));
			Patron next = patronRepository.save(MemberFixtures.patronWithAccount(gangnam, "MA-FLOW-9", account));

			// when
			RequestedLoan again = requestService.request(new RequestLoanCommand(item.getId()),
					Actor.patron(account.getId(), next.getId(), gangnam.getId()));

			// then
			assertThat(again.loanRequestId()).isNotEqualTo(requestId);
		}

		@Test
		@DisplayName("제공관 사서만 완료할 수 있다. 회송한 쪽은 완료할 수 없다")
		void onlyLendingLibrarian() {
			assertRejected(() -> complete(InspectionResult.NORMAL, borrowingLibrarian), Rejection.NOT_PERMITTED);
			assertRejected(() -> complete(InspectionResult.NORMAL, otherLibrarian), Rejection.NOT_PERMITTED);
			assertRejected(() -> complete(InspectionResult.NORMAL, requester), Rejection.NOT_PERMITTED);

			flushAndClear();
			assertThat(status()).isEqualTo(LoanRequestStatus.RETURN_SHIPPED);
			assertThat(reloadedItem().getStatus()).isEqualTo(ItemStatus.LENT_OUT);
			assertThat(returnShipment().orElseThrow().getReceivedAt()).isNull();
		}

		@Test
		@DisplayName("완료는 검수 결과가 있어야 한다")
		void inspectionRequired() {
			assertThatThrownBy(() -> new CompleteLoanCommand(requestId, null))
					.isInstanceOf(NullPointerException.class);
		}

		@Test
		@DisplayName("끝난 요청에는 더 이상 아무 행동도 할 수 없다")
		void nothingAfterCompletion() {
			complete(InspectionResult.NORMAL, lendingLibrarian);

			assertRejected(() -> complete(InspectionResult.NORMAL, lendingLibrarian), Rejection.INVALID_STATE);
			assertRejected(() -> returnShip(borrowingLibrarian), Rejection.INVALID_STATE);
		}

		@Test
		@DisplayName("없는 요청은 완료할 수 없다")
		void unknownRequest() {
			assertThatThrownBy(() -> service.complete(new CompleteLoanCommand(-1L, InspectionResult.NORMAL),
					lendingLibrarian)).isInstanceOf(NotFoundException.class);
		}
	}

	@Test
	@DisplayName("회송하지 않은 책은 완료할 수 없다")
	void cannotCompleteBeforeReturnShip() {
		checkOutAndReturnAt(borrowingLibrarian);

		assertRejected(() -> complete(InspectionResult.NORMAL, lendingLibrarian), Rejection.INVALID_STATE);
	}

	@Nested
	@DisplayName("신청부터 완료까지")
	class WholeFlow {

		@Test
		@DisplayName("BR-18 다른 도서관에 반납한 요청의 이력은 신청, 발송, 도착, 대출, 반납, 회송, 완료 순서로 남는다")
		void returnedElsewhere() {
			// when
			checkOutAndReturnAt(otherLibrarian);
			returnShip(otherLibrarian);
			complete(InspectionResult.NORMAL, lendingLibrarian);
			flushAndClear();

			// then
			assertThat(status()).isEqualTo(LoanRequestStatus.COMPLETED);
			assertThat(reloadedItem().getStatus()).isEqualTo(ItemStatus.AVAILABLE);
			assertThat(history()).extracting(LoanRequestHistory::getAction).containsExactly(
					LoanRequestAction.REQUEST, LoanRequestAction.SHIP, LoanRequestAction.ARRIVE,
					LoanRequestAction.CHECK_OUT, LoanRequestAction.CHECK_IN, LoanRequestAction.RETURN_SHIP,
					LoanRequestAction.COMPLETE);
			assertThat(history()).extracting(LoanRequestHistory::getToStatus).containsExactly(
					LoanRequestStatus.REQUESTED, LoanRequestStatus.SHIPPED, LoanRequestStatus.ARRIVED,
					LoanRequestStatus.ON_LOAN, LoanRequestStatus.RETURNED, LoanRequestStatus.RETURN_SHIPPED,
					LoanRequestStatus.COMPLETED);

			// then: 배송은 발송과 회송 한 건씩이고 둘 다 받은 것으로 기록됐다
			assertThat(shipmentRepository.findByLoanRequestIdAndDirection(requestId, ShipmentDirection.OUTBOUND)
					.orElseThrow().getReceivedAt()).isNotNull();
			assertThat(returnShipment().orElseThrow().getReceivedAt()).isNotNull();
		}

		@Test
		@DisplayName("찾아가지 않은 요청도 회송과 검수를 거쳐 완료되고, 대출 기록은 생기지 않는다")
		void unclaimed() {
			// when
			expirePickup();
			returnShip(borrowingLibrarian);
			complete(InspectionResult.NORMAL, lendingLibrarian);
			flushAndClear();

			// then
			assertThat(status()).isEqualTo(LoanRequestStatus.COMPLETED);
			assertThat(reloadedItem().getStatus()).isEqualTo(ItemStatus.AVAILABLE);
			assertThat(loanRepository.findById(requestId)).isEmpty();
			assertThat(history()).extracting(LoanRequestHistory::getAction).containsExactly(
					LoanRequestAction.REQUEST, LoanRequestAction.SHIP, LoanRequestAction.ARRIVE,
					LoanRequestAction.EXPIRE_PICKUP, LoanRequestAction.RETURN_SHIP, LoanRequestAction.COMPLETE);
		}
	}
}
