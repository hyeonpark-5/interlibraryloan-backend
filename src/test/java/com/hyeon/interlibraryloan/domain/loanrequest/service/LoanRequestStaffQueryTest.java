package com.hyeon.interlibraryloan.domain.loanrequest.service;

import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction.ARRIVE;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction.CANCEL;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction.CHECK_IN;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction.CHECK_OUT;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction.COMPLETE;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction.EXPIRE_PICKUP;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction.MARK_UNFULFILLABLE;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction.REPORT_LOST;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction.REQUEST;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction.RESUME;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction.RETURN_SHIP;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction.SHIP;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.hyeon.interlibraryloan.domain.book.type.ItemStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.StaffLoanRequestDetail;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.StaffLoanRequestDetail.HistoryRow;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CancelLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CheckInLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CheckOutLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CompleteLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.MarkUnfulfillableCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.ReturnShipLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.ShipLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.type.ActorRelation;
import com.hyeon.interlibraryloan.domain.loanrequest.type.CancelReasonCode;
import com.hyeon.interlibraryloan.domain.loanrequest.type.InspectionResult;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.type.ShipmentDirection;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.type.PatronStatus;
import com.hyeon.interlibraryloan.global.common.ActorType;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 사서가 요청 한 건을 조회한다. 실제 DB에서 읽어, 보는 사서에 따라 할 수 있는 행동과 이용자 이름이 달라지는지 본다.
 * <p>
 * 강남도서관(MA) 이용자가 정독도서관(MT) 책을 신청해 둔 상태에서 시작한다. 강남이 요청관, 정독이 제공관이고,
 * 강동도서관(MB)은 이 요청과 상관없는 참여 도서관이다. 오늘은 2098-06-01이다.
 */
class LoanRequestStaffQueryTest extends LoanRequestFlowTestSupport {

	@Autowired
	LoanRequestQueryService queryService;

	@Autowired
	LoanRequestShipmentService shipmentService;

	@Autowired
	LoanRequestPickupService pickupService;

	@Autowired
	LoanRequestReturnService returnService;

	@Autowired
	LoanRequestCancelService cancelService;

	@Autowired
	JdbcTemplate jdbcTemplate;

	/** DB에 쓴 뒤 그 사서가 새로 읽은 상세 */
	private StaffLoanRequestDetail detailFor(Actor librarian) {
		flushAndClear();
		return queryService.staffDetail(requestId, librarian);
	}

	private void ship() {
		shipmentService.ship(new ShipLoanCommand(requestId, "T-1", "표지 모서리 닳음"), lendingLibrarian);
	}

	private void arrive() {
		shipmentService.arrive(requestId, borrowingLibrarian);
	}

	private void checkOut() {
		pickupService.checkOut(new CheckOutLoanCommand(requestId, patron.getId()), borrowingLibrarian);
	}

	private void checkInAt(Actor librarian) {
		returnService.checkIn(new CheckInLoanCommand(requestId, false, null), librarian);
	}

	@Nested
	@DisplayName("할 수 있는 행동")
	class AvailableActions {

		@Test
		@DisplayName("신청 직후 제공관 사서는 발송, 발송 불가 확인, 취소를 할 수 있고 요청관 사서는 취소만 할 수 있다")
		void requested() {
			StaffLoanRequestDetail lender = detailFor(lendingLibrarian);
			StaffLoanRequestDetail borrower = detailFor(borrowingLibrarian);
			StaffLoanRequestDetail other = detailFor(otherLibrarian);

			assertThat(lender.status()).isEqualTo(LoanRequestStatus.REQUESTED);
			assertThat(lender.relation()).isEqualTo(ActorRelation.LENDING_LIBRARIAN);
			assertThat(lender.availableActions()).containsExactlyInAnyOrder(SHIP, MARK_UNFULFILLABLE, CANCEL);
			assertThat(borrower.relation()).isEqualTo(ActorRelation.BORROWING_LIBRARIAN);
			assertThat(borrower.availableActions()).containsExactly(CANCEL);
			assertThat(other.relation()).isEqualTo(ActorRelation.OTHER_LIBRARIAN);
			assertThat(other.availableActions()).isEmpty();
		}

		@Test
		@DisplayName("발송 불가 확인 뒤 제공관 사서는 발송 재개와 취소를 할 수 있다")
		void unfulfillable() {
			cancelService.markUnfulfillable(
					new MarkUnfulfillableCommand(requestId, CancelReasonCode.NOT_ON_SHELF, null), lendingLibrarian);

			assertThat(detailFor(lendingLibrarian).availableActions()).containsExactlyInAnyOrder(RESUME, CANCEL);
			assertThat(detailFor(borrowingLibrarian).availableActions()).containsExactly(CANCEL);
		}

		@Test
		@DisplayName("BR-10 미수령 처리는 수령 기한이 지난 뒤에만 목록에 나온다")
		void expirePickupOnlyAfterDeadline() {
			ship();
			arrive();

			// 수령 기한(6월 9일) 당일까지는 대출 처리만 나온다
			clock.moveTo(LocalDate.of(2098, 6, 9));
			assertThat(detailFor(borrowingLibrarian).availableActions()).containsExactly(CHECK_OUT);

			// 다음 날부터 미수령 처리가 함께 나온다
			clock.moveTo(LocalDate.of(2098, 6, 10));
			assertThat(detailFor(borrowingLibrarian).availableActions())
					.containsExactlyInAnyOrder(CHECK_OUT, EXPIRE_PICKUP);
			assertThat(detailFor(lendingLibrarian).availableActions()).isEmpty();
		}

		@Test
		@DisplayName("대출 중인 책은 참여 도서관 어디서나 반납받을 수 있고, 분실 처리는 요청관 사서만 한다")
		void onLoan() {
			ship();
			arrive();
			checkOut();

			assertThat(detailFor(borrowingLibrarian).availableActions())
					.containsExactlyInAnyOrder(CHECK_IN, REPORT_LOST);
			assertThat(detailFor(lendingLibrarian).availableActions()).containsExactly(CHECK_IN);
			assertThat(detailFor(otherLibrarian).availableActions()).containsExactly(CHECK_IN);
		}

		@Test
		@DisplayName("다른 도서관에서 반납받으면 그 도서관 사서가 회송할 수 있고, 요청관 사서는 할 일이 없다")
		void returnedAtOtherLibrary() {
			ship();
			arrive();
			checkOut();
			checkInAt(otherLibrarian);

			StaffLoanRequestDetail returner = detailFor(otherLibrarian);
			assertThat(returner.relation()).isEqualTo(ActorRelation.RETURN_LIBRARIAN);
			assertThat(returner.availableActions()).containsExactly(RETURN_SHIP);
			assertThat(detailFor(borrowingLibrarian).availableActions()).isEmpty();
			assertThat(detailFor(lendingLibrarian).availableActions()).isEmpty();
		}

		@Test
		@DisplayName("회송된 책은 제공관 사서가 완료할 수 있고, 끝난 요청에는 할 수 있는 행동이 없다")
		void returnShippedAndCompleted() {
			ship();
			arrive();
			checkOut();
			checkInAt(borrowingLibrarian);
			returnService.returnShip(new ReturnShipLoanCommand(requestId, null, null), borrowingLibrarian);
			assertThat(detailFor(lendingLibrarian).availableActions()).containsExactly(COMPLETE);

			returnService.complete(new CompleteLoanCommand(requestId, InspectionResult.NORMAL), lendingLibrarian);
			assertThat(detailFor(lendingLibrarian).availableActions()).isEmpty();
			assertThat(detailFor(borrowingLibrarian).availableActions()).isEmpty();
		}
	}

	@Nested
	@DisplayName("대신 받을 수 있는 가족")
	class FamilyReceivers {

		/** 신청자와 가족으로 묶인 이용자를 만든다 */
		private Patron familyMember(String cardNumber, String name, PatronStatus status) {
			Patron family = patronRepository.save(Patron.builder()
					.library(jeongdok).cardNumber(cardNumber).name(name)
					.status(status).build());
			entityManager.flush();
			jdbcTemplate.update("insert into family_member (patron_id, family_group_id, verified_by_user_id,"
					+ " joined_at) values (?, -902, -902, now())", family.getId());
			return family;
		}

		@BeforeEach
		void linkFamily() {
			jdbcTemplate.update("insert into app_user (id, login_id, role, enabled, created_at, updated_at)"
					+ " values (-902, 'staff-query-verifier', 'LIBRARIAN', true, now(), now())");
			jdbcTemplate.update("insert into staff (user_id, role, name, library_id, created_at, updated_at)"
					+ " values (-902, 'LIBRARIAN', '김사서', ?, now(), now())", gangnam.getId());
			jdbcTemplate.update("insert into family_group (id, created_at) values (-902, now())");
			jdbcTemplate.update("insert into family_member (patron_id, family_group_id, verified_by_user_id,"
					+ " joined_at) values (?, -902, -902, now())", patron.getId());
		}

		@Test
		@DisplayName("요청관 사서에게는 신청자의 가족을 이름 그대로 보여주고, 지금 받을 수 있는지 알려준다")
		void borrowingLibrarianSeesFamily() {
			Patron active = familyMember("MT-FAM-1", "가족하나", PatronStatus.ACTIVE);
			Patron restricted = familyMember("MT-FAM-2", "가족둘", PatronStatus.ACTIVE);
			Patron withdrawn = familyMember("MT-FAM-3", "가족셋", PatronStatus.WITHDRAWN);
			// 가족둘은 오늘 이 책의 도서관(정독도서관)에서 연체 제한 중이다
			jdbcTemplate.update("insert into patron_restriction"
					+ " (id, patron_id, library_id, reason, starts_on, ends_on, loan_request_id, created_at)"
					+ " values (nextval('patron_restriction_seq'), ?, ?, 'OVERDUE', ?, ?, ?, now())",
					restricted.getId(), jeongdok.getId(), FixedClockTestConfiguration.TODAY,
					FixedClockTestConfiguration.TODAY, requestId);

			StaffLoanRequestDetail detail = detailFor(borrowingLibrarian);

			assertThat(detail.familyReceivers())
					.extracting(StaffLoanRequestDetail.FamilyReceiver::patronId,
							StaffLoanRequestDetail.FamilyReceiver::name,
							StaffLoanRequestDetail.FamilyReceiver::eligible)
					.containsExactlyInAnyOrder(
							tuple(active.getId(), "가족하나", true),
							tuple(restricted.getId(), "가족둘", false),
							tuple(withdrawn.getId(), "가족셋", false));
			assertThat(detail.familyReceivers().getFirst().libraryName()).isEqualTo(jeongdok.getName());
			assertThat(detail.requesterEligible()).isTrue();
		}

		@Test
		@DisplayName("신청자가 이용 제한 중이면 신청자도 가족도 받을 수 없다고 알려준다")
		void restrictedRequester() {
			Patron active = familyMember("MT-FAM-1", "가족하나", PatronStatus.ACTIVE);
			// 신청자는 오늘 이 책의 도서관(정독도서관)에서 연체 제한 중이다
			jdbcTemplate.update("insert into patron_restriction"
					+ " (id, patron_id, library_id, reason, starts_on, ends_on, loan_request_id, created_at)"
					+ " values (nextval('patron_restriction_seq'), ?, ?, 'OVERDUE', ?, ?, ?, now())",
					patron.getId(), jeongdok.getId(), FixedClockTestConfiguration.TODAY,
					FixedClockTestConfiguration.TODAY, requestId);

			StaffLoanRequestDetail detail = detailFor(borrowingLibrarian);

			assertThat(detail.requesterEligible()).isFalse();
			assertThat(detail.familyReceivers())
					.extracting(StaffLoanRequestDetail.FamilyReceiver::patronId,
							StaffLoanRequestDetail.FamilyReceiver::eligible)
					.containsExactly(tuple(active.getId(), false));
		}

		@Test
		@DisplayName("BR-16 가족이 대신 받으면 대출 기록에 그 가족이 받은 사람으로 나온다")
		void familyReceived() {
			Patron family = familyMember("MT-FAM-1", "가족하나", PatronStatus.ACTIVE);
			ship();
			arrive();
			pickupService.checkOut(new CheckOutLoanCommand(requestId, family.getId()), borrowingLibrarian);

			StaffLoanRequestDetail.ReceiverInfo seenByBorrowing = detailFor(borrowingLibrarian).loan().receivedBy();
			assertThat(seenByBorrowing.name()).isEqualTo("가족하나");
			assertThat(seenByBorrowing.requester()).isFalse();
			assertThat(seenByBorrowing.masked()).isFalse();

			StaffLoanRequestDetail.ReceiverInfo seenByLending = detailFor(lendingLibrarian).loan().receivedBy();
			assertThat(seenByLending.name()).isEqualTo("가**나");
			assertThat(seenByLending.requester()).isFalse();
			assertThat(seenByLending.masked()).isTrue();
		}

		@Test
		@DisplayName("제공관과 그 밖의 도서관 사서에게는 가족을 보여주지 않는다")
		void othersDoNotSeeFamily() {
			familyMember("MT-FAM-1", "가족하나", PatronStatus.ACTIVE);

			for (Actor librarian : new Actor[] {lendingLibrarian, otherLibrarian}) {
				assertThat(detailFor(librarian).familyReceivers()).isEmpty();
				assertThat(detailFor(librarian).requesterEligible()).isNull();
			}
		}
	}

	@Nested
	@DisplayName("이용자 이름")
	class PatronName {

		@Test
		@DisplayName("요청관 사서에게는 이용자 id와 이름, 회원번호를 그대로 보여준다. 이 id로 대출 처리를 한다")
		void borrowingLibrarianSeesFullName() {
			StaffLoanRequestDetail detail = detailFor(borrowingLibrarian);

			assertThat(detail.patron().patronId()).isEqualTo(patron.getId());
			assertThat(detail.patron().name()).isEqualTo("테스트이용자");
			assertThat(detail.patron().cardNumber()).isEqualTo("MA-FLOW-1");
			assertThat(detail.patron().masked()).isFalse();
		}

		@Test
		@DisplayName("제공관과 그 밖의 도서관 사서에게는 이름을 가리고 이용자 id와 회원번호를 주지 않는다")
		void othersSeeMaskedName() {
			for (Actor librarian : new Actor[] {lendingLibrarian, otherLibrarian}) {
				StaffLoanRequestDetail detail = detailFor(librarian);

				assertThat(detail.patron().patronId()).isNull();
				assertThat(detail.patron().name()).isEqualTo("테****자");
				assertThat(detail.patron().cardNumber()).isNull();
				assertThat(detail.patron().masked()).isTrue();
				assertThat(detail.toString()).doesNotContain("테스트이용자", "MA-FLOW-1");
			}
		}

		@Test
		@DisplayName("요청관에서 반납받아 관계가 반납 도서관 사서로 바뀌어도 요청관 사서는 이름을 그대로 본다")
		void borrowingLibrarianAfterReturn() {
			ship();
			arrive();
			checkOut();
			checkInAt(borrowingLibrarian);

			StaffLoanRequestDetail detail = detailFor(borrowingLibrarian);

			assertThat(detail.relation()).isEqualTo(ActorRelation.RETURN_LIBRARIAN);
			assertThat(detail.availableActions()).containsExactly(RETURN_SHIP);
			assertThat(detail.patron().patronId()).isEqualTo(patron.getId());
			assertThat(detail.patron().name()).isEqualTo("테스트이용자");
			assertThat(detail.patron().masked()).isFalse();
		}
	}

	@Nested
	@DisplayName("내용")
	class Content {

		@Test
		@DisplayName("요청 번호, 책, 배정 자료, 두 도서관이 나온다")
		void basics() {
			StaffLoanRequestDetail detail = detailFor(lendingLibrarian);

			assertThat(detail.loanRequestId()).isEqualTo(requestId);
			assertThat(detail.requestNo()).isEqualTo("LR-20980601-000001");
			assertThat(detail.book().title()).isEqualTo("테스트 도서 9791190000079");
			assertThat(detail.book().isbn13()).isEqualTo("9791190000079");
			assertThat(detail.item().itemId()).isEqualTo(item.getId());
			assertThat(detail.item().barcode()).isEqualTo("EMT-FLOW-1");
			assertThat(detail.item().callNumber()).isEqualTo("813.7-테54ㅌ");
			assertThat(detail.item().shelfLocation()).isEqualTo("종합자료실");
			assertThat(detail.item().accessoryNote()).isNull();
			assertThat(detail.item().status()).isEqualTo(ItemStatus.RESERVED);
			assertThat(detail.lendingLibrary().code()).isEqualTo("MT");
			assertThat(detail.lendingLibrary().name()).isEqualTo(jeongdok.getName());
			assertThat(detail.borrowingLibrary().code()).isEqualTo("MA");
			assertThat(detail.requestedAt()).isNotNull();
			assertThat(detail.pickupDueDate()).isNull();
			assertThat(detail.loan()).isNull();
			assertThat(detail.shipments()).isEmpty();
			assertThat(detail.cancellation()).isNull();
		}

		@Test
		@DisplayName("발송하면 배송 기록이 생기고, 도착하면 받은 시각과 수령 기한이 채워진다")
		void shipment() {
			ship();
			assertThat(detailFor(borrowingLibrarian).shipments()).singleElement().satisfies(shipment -> {
				assertThat(shipment.direction()).isEqualTo(ShipmentDirection.OUTBOUND);
				assertThat(shipment.fromLibraryName()).isEqualTo(jeongdok.getName());
				assertThat(shipment.toLibraryName()).isEqualTo(gangnam.getName());
				assertThat(shipment.trackingNo()).isEqualTo("T-1");
				assertThat(shipment.conditionNote()).isEqualTo("표지 모서리 닳음");
				assertThat(shipment.shippedAt()).isEqualTo(FixedClockTestConfiguration.NOW);
				assertThat(shipment.receivedAt()).isNull();
			});

			arrive();
			StaffLoanRequestDetail arrived = detailFor(borrowingLibrarian);
			assertThat(arrived.shipments()).singleElement()
					.satisfies(shipment -> assertThat(shipment.receivedAt()).isEqualTo(FixedClockTestConfiguration.NOW));
			assertThat(arrived.pickupDueDate()).isEqualTo(LocalDate.of(2098, 6, 9));
		}

		@Test
		@DisplayName("대출하면 반납예정일이, 반납하면 반납받은 도서관이 나오고, 회송하면 배송 기록이 둘이 된다")
		void loanAndReturn() {
			ship();
			arrive();
			checkOut();
			StaffLoanRequestDetail onLoan = detailFor(lendingLibrarian);
			assertThat(onLoan.loan().dueDate()).isEqualTo(LocalDate.of(2098, 6, 16));
			assertThat(onLoan.loan().receivedBy())
					.isEqualTo(new StaffLoanRequestDetail.ReceiverInfo("테****자", true, true));
			assertThat(detailFor(borrowingLibrarian).loan().receivedBy())
					.isEqualTo(new StaffLoanRequestDetail.ReceiverInfo("테스트이용자", true, false));
			assertThat(onLoan.loan().returnedAt()).isNull();
			assertThat(onLoan.loan().returnedLibraryName()).isNull();

			checkInAt(otherLibrarian);
			returnService.returnShip(new ReturnShipLoanCommand(requestId, "R-1", null), otherLibrarian);
			StaffLoanRequestDetail returned = detailFor(lendingLibrarian);
			assertThat(returned.loan().returnedAt()).isEqualTo(FixedClockTestConfiguration.NOW);
			assertThat(returned.loan().returnedLibraryName()).isEqualTo(gangdong.getName());
			assertThat(returned.shipments()).extracting(StaffLoanRequestDetail.ShipmentInfo::direction)
					.containsExactly(ShipmentDirection.OUTBOUND, ShipmentDirection.RETURN);
			assertThat(returned.shipments().get(1).fromLibraryName()).isEqualTo(gangdong.getName());
			assertThat(returned.shipments().get(1).toLibraryName()).isEqualTo(jeongdok.getName());
		}

		@Test
		@DisplayName("BR-06 취소 사유와 도서관 간 메모는 양쪽 사서 모두 볼 수 있다")
		void cancellation() {
			cancelService.cancel(
					new CancelLoanCommand(requestId, CancelReasonCode.OTHER, "행사 전시 중"), lendingLibrarian);

			for (Actor librarian : new Actor[] {lendingLibrarian, borrowingLibrarian}) {
				StaffLoanRequestDetail detail = detailFor(librarian);

				assertThat(detail.status()).isEqualTo(LoanRequestStatus.CANCELLED);
				assertThat(detail.cancellation().reasonCode()).isEqualTo("OTHER");
				assertThat(detail.cancellation().reasonName()).isEqualTo("기타");
				assertThat(detail.cancellation().memo()).isEqualTo("행사 전시 중");
				assertThat(detail.cancellation().recordedAt()).isNotNull();
			}
		}

		@Test
		@DisplayName("BR-18 상태 이력이 일어난 순서대로 나온다")
		void history() {
			ship();
			arrive();

			assertThat(detailFor(lendingLibrarian).history())
					.extracting(HistoryRow::action, HistoryRow::fromStatus, HistoryRow::toStatus, HistoryRow::actorType)
					.containsExactly(
							tuple(REQUEST, null, LoanRequestStatus.REQUESTED, ActorType.PATRON),
							tuple(SHIP, LoanRequestStatus.REQUESTED, LoanRequestStatus.SHIPPED, ActorType.LIBRARIAN),
							tuple(ARRIVE, LoanRequestStatus.SHIPPED, LoanRequestStatus.ARRIVED, ActorType.LIBRARIAN));
		}
	}

	@Nested
	@DisplayName("볼 수 있는 사람")
	class Access {

		@Test
		@DisplayName("이용자는 신청자 본인이라도 사서용 조회로는 볼 수 없다")
		void patronCannotSee() {
			flushAndClear();
			assertThatThrownBy(() -> queryService.staffDetail(requestId, requester))
					.isInstanceOf(NotFoundException.class);
		}

		@Test
		@DisplayName("상호대차에 참여하지 않는 도서관의 사서는 볼 수 없다")
		void nonParticipatingLibrary() {
			entityManager.flush();
			jdbcTemplate.update("update library set interlibrary_enabled = false where id = ?", gangdong.getId());
			entityManager.clear();

			assertThatThrownBy(() -> queryService.staffDetail(requestId, otherLibrarian))
					.isInstanceOf(NotFoundException.class);
		}

		@Test
		@DisplayName("없는 요청은 조회할 수 없다")
		void notFound() {
			assertThatThrownBy(() -> queryService.staffDetail(requestId + 100_000, lendingLibrarian))
					.isInstanceOf(NotFoundException.class);
		}
	}
}
