package com.hyeon.interlibraryloan.domain.loanrequest.service;

import static com.hyeon.interlibraryloan.domain.loanrequest.service.FixedClockTestConfiguration.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.domain.book.type.ItemStatus;
import com.hyeon.interlibraryloan.domain.library.entity.PublicHoliday;
import com.hyeon.interlibraryloan.domain.library.repository.PublicHolidayRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequestHistory;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.Shipment;
import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestTransitionException.Rejection;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.ShipmentRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CancelLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.MarkUnfulfillableCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.ShipLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.type.CancelReasonCode;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.type.ShipmentDirection;
import com.hyeon.interlibraryloan.domain.notification.type.NotificationType;
import com.hyeon.interlibraryloan.global.common.ActorType;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 발송과 도착. 오늘은 2098년 6월 1일 일요일이다.
 * 요청관인 강남도서관은 첫째, 셋째 수요일(6월 4일, 18일)에 쉰다.
 */
class LoanRequestShipmentServiceTest extends LoanRequestFlowTestSupport {

	@Autowired
	LoanRequestShipmentService service;

	@Autowired
	LoanRequestCancelService cancelService;

	@Autowired
	ShipmentRepository shipmentRepository;

	@Autowired
	PublicHolidayRepository publicHolidayRepository;

	private void ship() {
		service.ship(new ShipLoanCommand(requestId, "TRK-0001", "표지 모서리 닳음"), lendingLibrarian);
	}

	private Optional<Shipment> outboundShipment() {
		return shipmentRepository.findByLoanRequestIdAndDirection(requestId, ShipmentDirection.OUTBOUND);
	}

	@Nested
	@DisplayName("발송")
	class Ship {

		@Test
		@DisplayName("제공관 사서가 발송하면 배송 기록이 남고, 자료는 상호대차로 나간 상태가 된다")
		void lendingLibrarianShips() {
			// when
			ship();
			flushAndClear();

			// then: 요청과 자료
			LoanRequest shipped = reloadedRequest();
			assertThat(shipped.getStatus()).isEqualTo(LoanRequestStatus.SHIPPED);
			assertThat(shipped.getPickupDueDate()).isNull();
			assertThat(reloadedItem().getStatus()).isEqualTo(ItemStatus.LENT_OUT);

			// then: 배송 기록. 제공관에서 요청관으로
			Shipment shipment = outboundShipment().orElseThrow();
			assertThat(shipment.getFromLibrary().getCode()).isEqualTo("MT");
			assertThat(shipment.getToLibrary().getCode()).isEqualTo("MA");
			assertThat(shipment.getTrackingNo()).isEqualTo("TRK-0001");
			assertThat(shipment.getConditionNote()).isEqualTo("표지 모서리 닳음");
			assertThat(shipment.getShippedAt()).isEqualTo(NOW);
			assertThat(shipment.getReceivedAt()).isNull();

			// then: 이력
			assertThat(history()).hasSize(2).last().satisfies(row -> {
				assertThat(row.getFromStatus()).isEqualTo(LoanRequestStatus.REQUESTED);
				assertThat(row.getToStatus()).isEqualTo(LoanRequestStatus.SHIPPED);
				assertThat(row.getAction()).isEqualTo(LoanRequestAction.SHIP);
				assertThat(row.getActorType()).isEqualTo(ActorType.LIBRARIAN);
				assertThat(row.getActorUser().getId()).isEqualTo(lendingLibrarian.userId());
			});
		}

		@Test
		@DisplayName("운송장 번호와 상태 메모 없이도 발송할 수 있다")
		void shipWithoutDetails() {
			service.ship(new ShipLoanCommand(requestId, null, " "), lendingLibrarian);
			flushAndClear();

			Shipment shipment = outboundShipment().orElseThrow();
			assertThat(shipment.getTrackingNo()).isNull();
			assertThat(shipment.getConditionNote()).isNull();
		}

		@Test
		@DisplayName("제공관 사서만 발송할 수 있다. 같은 사서 역할이어도 요청관이나 다른 도서관 소속이면 거부된다")
		void onlyLendingLibrarian() {
			assertRejected(() -> service.ship(new ShipLoanCommand(requestId, null, null), borrowingLibrarian),
					Rejection.NOT_PERMITTED);
			assertRejected(() -> service.ship(new ShipLoanCommand(requestId, null, null), otherLibrarian),
					Rejection.NOT_PERMITTED);
			assertRejected(() -> service.ship(new ShipLoanCommand(requestId, null, null), requester),
					Rejection.NOT_PERMITTED);

			flushAndClear();
			assertThat(reloadedRequest().getStatus()).isEqualTo(LoanRequestStatus.REQUESTED);
			assertThat(reloadedItem().getStatus()).isEqualTo(ItemStatus.RESERVED);
			assertThat(outboundShipment()).isEmpty();
			assertThat(history()).hasSize(1);
		}

		@Test
		@DisplayName("이미 발송한 요청은 다시 발송할 수 없다")
		void cannotShipTwice() {
			ship();

			assertRejected(LoanRequestShipmentServiceTest.this::ship, Rejection.INVALID_STATE);
		}

		@Test
		@DisplayName("BR-08 발송된 뒤에는 이용자가 취소할 수 없다")
		void cannotCancelAfterShip() {
			ship();

			assertRejected(() -> cancelService.cancel(
					new CancelLoanCommand(requestId, CancelReasonCode.PATRON_CANCEL, null), requester),
					Rejection.INVALID_STATE);
		}

		@Test
		@DisplayName("발송 불가로 확인한 요청은 바로 발송할 수 없고, 발송을 재개한 뒤에는 발송할 수 있다")
		void shipAfterResume() {
			// given
			cancelService.markUnfulfillable(
					new MarkUnfulfillableCommand(requestId, CancelReasonCode.NOT_ON_SHELF, null), lendingLibrarian);
			assertRejected(LoanRequestShipmentServiceTest.this::ship, Rejection.INVALID_STATE);

			// when
			cancelService.resume(requestId, lendingLibrarian);
			ship();
			flushAndClear();

			// then
			assertThat(reloadedRequest().getStatus()).isEqualTo(LoanRequestStatus.SHIPPED);
			assertThat(history()).extracting(LoanRequestHistory::getAction).containsExactly(
					LoanRequestAction.REQUEST, LoanRequestAction.MARK_UNFULFILLABLE, LoanRequestAction.RESUME,
					LoanRequestAction.SHIP);
		}

		@Test
		@DisplayName("없는 요청은 발송할 수 없다")
		void unknownRequest() {
			assertThatThrownBy(() -> service.ship(new ShipLoanCommand(-1L, null, null), lendingLibrarian))
					.isInstanceOf(NotFoundException.class);
		}
	}

	@Nested
	@DisplayName("도착 확인")
	class Arrive {

		@BeforeEach
		void shipFirst() {
			ship();
		}

		@Test
		@DisplayName("BR-10 요청관 사서가 도착을 확인하면 수령 기한이 요청관 업무일로 7일 뒤로 정해진다")
		void borrowingLibrarianConfirmsArrival() {
			// when
			service.arrive(requestId, borrowingLibrarian);
			flushAndClear();

			// then: 6월 1일 도착. 2일(1), 3일(2), 4일 휴관, 5일(3), 6일(4), 7일(5), 8일(6), 9일(7)
			LoanRequest arrived = reloadedRequest();
			assertThat(arrived.getStatus()).isEqualTo(LoanRequestStatus.ARRIVED);
			assertThat(arrived.getPickupDueDate()).isEqualTo(LocalDate.of(2098, 6, 9));

			// then: 배송은 받은 것으로 기록되고, 자료는 여전히 상호대차로 나가 있다
			assertThat(outboundShipment().orElseThrow().getReceivedAt()).isEqualTo(NOW);
			assertThat(reloadedItem().getStatus()).isEqualTo(ItemStatus.LENT_OUT);

			// then: 이력
			assertThat(history()).hasSize(3).last().satisfies(row -> {
				assertThat(row.getFromStatus()).isEqualTo(LoanRequestStatus.SHIPPED);
				assertThat(row.getToStatus()).isEqualTo(LoanRequestStatus.ARRIVED);
				assertThat(row.getAction()).isEqualTo(LoanRequestAction.ARRIVE);
				assertThat(row.getActorUser().getId()).isEqualTo(borrowingLibrarian.userId());
			});

			// then: 신청자에게 도착 알림이 한 건 남는다. 찾아갈 곳은 요청관이고 기한은 수령 기한이다
			assertThat(notifications()).singleElement().satisfies(notification -> {
				assertThat(notification.getPatron().getId()).isEqualTo(patron.getId());
				assertThat(notification.getType()).isEqualTo(NotificationType.ARRIVED);
				assertThat(notification.getMessage()).contains(item.getBibRecord().getTitle(), gangnam.getName(),
						"6월 9일까지");
			});
		}

		@Test
		@DisplayName("도착 확인이 거부되면 알림도 남지 않는다")
		void noNotificationWhenRejected() {
			assertRejected(() -> service.arrive(requestId, lendingLibrarian), Rejection.NOT_PERMITTED);

			assertThat(notifications()).isEmpty();
		}

		@Test
		@DisplayName("BR-10 수령 기한은 공휴일도 빼고 센다")
		void pickupDueDateSkipsHoliday() {
			// given: 6월 6일이 공휴일이다
			publicHolidayRepository.saveAndFlush(PublicHoliday.of(LocalDate.of(2098, 6, 6), "현충일"));

			// when
			service.arrive(requestId, borrowingLibrarian);
			flushAndClear();

			// then: 2일(1), 3일(2), 4일 휴관, 5일(3), 6일 공휴일, 7일(4), 8일(5), 9일(6), 10일(7)
			assertThat(reloadedRequest().getPickupDueDate()).isEqualTo(LocalDate.of(2098, 6, 10));
		}

		@Test
		@DisplayName("요청관 사서만 도착을 확인할 수 있다. 보낸 제공관 사서는 할 수 없다")
		void onlyBorrowingLibrarian() {
			assertRejected(() -> service.arrive(requestId, lendingLibrarian), Rejection.NOT_PERMITTED);
			assertRejected(() -> service.arrive(requestId, otherLibrarian), Rejection.NOT_PERMITTED);
			assertRejected(() -> service.arrive(requestId, requester), Rejection.NOT_PERMITTED);

			flushAndClear();
			LoanRequest unchanged = reloadedRequest();
			assertThat(unchanged.getStatus()).isEqualTo(LoanRequestStatus.SHIPPED);
			assertThat(unchanged.getPickupDueDate()).isNull();
			assertThat(outboundShipment().orElseThrow().getReceivedAt()).isNull();
			assertThat(history()).hasSize(2);
		}

		@Test
		@DisplayName("도착은 한 번만 확인할 수 있다")
		void cannotArriveTwice() {
			service.arrive(requestId, borrowingLibrarian);

			assertRejected(() -> service.arrive(requestId, borrowingLibrarian), Rejection.INVALID_STATE);
		}

		@Test
		@DisplayName("없는 요청은 도착을 확인할 수 없다")
		void unknownRequest() {
			assertThatThrownBy(() -> service.arrive(-1L, borrowingLibrarian))
					.isInstanceOf(NotFoundException.class);
		}
	}

	@Test
	@DisplayName("발송하지 않은 요청은 도착을 확인할 수 없다")
	void cannotArriveBeforeShip() {
		assertRejected(() -> service.arrive(requestId, borrowingLibrarian), Rejection.INVALID_STATE);
	}
}
