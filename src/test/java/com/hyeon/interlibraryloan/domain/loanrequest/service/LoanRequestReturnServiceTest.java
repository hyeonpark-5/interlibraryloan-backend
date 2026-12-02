package com.hyeon.interlibraryloan.domain.loanrequest.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.domain.book.entity.BibRecord;
import com.hyeon.interlibraryloan.domain.book.entity.Item;
import com.hyeon.interlibraryloan.domain.book.entity.MaterialType;
import com.hyeon.interlibraryloan.domain.book.fixture.BookFixtures;
import com.hyeon.interlibraryloan.domain.book.type.ItemStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.Loan;
import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestBlockedException;
import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestTransitionException.Rejection;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CheckInLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CheckOutLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.RequestLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.ShipLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.type.ActorRelation;
import com.hyeon.interlibraryloan.domain.loanrequest.type.InspectionResult;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.type.RequestBlockReason;
import com.hyeon.interlibraryloan.domain.restriction.entity.PatronRestriction;
import com.hyeon.interlibraryloan.domain.restriction.repository.PatronRestrictionRepository;
import com.hyeon.interlibraryloan.domain.restriction.type.RestrictionReason;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.InvalidInputException;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 반납과 분실. 강남도서관(MA) 이용자가 정독도서관(MT) 책을 2098년 6월 1일에 대출했고 반납예정일은 6월 16일이다.
 */
class LoanRequestReturnServiceTest extends LoanRequestFlowTestSupport {

	static final LocalDate DUE = LocalDate.of(2098, 6, 16);

	@Autowired
	LoanRequestReturnService service;

	@Autowired
	LoanRequestShipmentService shipmentService;

	@Autowired
	LoanRequestPickupService pickupService;

	@Autowired
	ActorRelationService actorRelationService;

	@Autowired
	LoanRepository loanRepository;

	@Autowired
	PatronRestrictionRepository restrictionRepository;

	@Autowired
	JdbcTemplate jdbcTemplate;

	@BeforeEach
	void checkOut() {
		putOnLoan(requestId);
	}

	/** 발송, 도착, 대출을 거쳐 대출 중으로 만든다 */
	private void putOnLoan(Long loanRequestId) {
		shipmentService.ship(new ShipLoanCommand(loanRequestId, null, null), lendingLibrarian);
		shipmentService.arrive(loanRequestId, borrowingLibrarian);
		pickupService.checkOut(new CheckOutLoanCommand(loanRequestId, patron.getId()), borrowingLibrarian);
	}

	private void checkIn(Actor actor) {
		service.checkIn(new CheckInLoanCommand(requestId, false, null), actor);
	}

	private Item anotherJeongdokBook(String isbn, String barcode, String accessoryNote) {
		MaterialType general = materialTypeRepository.findById("GENERAL").orElseThrow();
		BibRecord bib = bibRecordRepository.save(BookFixtures.bibRecord(isbn));
		return itemRepository.save(BookFixtures.availableItem(jeongdok, bib, general, barcode, accessoryNote));
	}

	private void assertBlocked(Item target, RequestBlockReason reason) {
		assertThatThrownBy(() -> requestService.request(new RequestLoanCommand(target.getId()), requester))
				.isInstanceOfSatisfying(LoanRequestBlockedException.class,
						e -> assertThat(e.getReasons()).containsExactly(reason));
	}

	private Loan loan() {
		return loanRepository.findById(requestId).orElseThrow();
	}

	private void assertStillOnLoan(int expectedHistoryRows) {
		flushAndClear();
		assertThat(reloadedRequest().getStatus()).isEqualTo(LoanRequestStatus.ON_LOAN);
		assertThat(loan().isReturned()).isFalse();
		assertThat(reloadedItem().getStatus()).isEqualTo(ItemStatus.LENT_OUT);
		assertThat(history()).hasSize(expectedHistoryRows);
	}

	@Nested
	@DisplayName("반납")
	class CheckIn {

		@Test
		@DisplayName("요청관에서 반납받으면 반납됨이 되고, 대출 기록에 반납 시각과 반납받은 도서관이 남는다")
		void atBorrowingLibrary() {
			// given
			clock.moveTo(LocalDate.of(2098, 6, 10));

			// when
			checkIn(borrowingLibrarian);
			flushAndClear();

			// then: 책은 아직 제공관에 돌아가지 않았으므로 자료는 나가 있는 상태 그대로다
			assertThat(reloadedRequest().getStatus()).isEqualTo(LoanRequestStatus.RETURNED);
			assertThat(loan().getReturnedAt()).isEqualTo(clock.instant());
			assertThat(loan().getReturnedLibrary().getCode()).isEqualTo("MA");
			assertThat(reloadedItem().getStatus()).isEqualTo(ItemStatus.LENT_OUT);
			assertThat(history()).hasSize(5).last().satisfies(row -> {
				assertThat(row.getFromStatus()).isEqualTo(LoanRequestStatus.ON_LOAN);
				assertThat(row.getToStatus()).isEqualTo(LoanRequestStatus.RETURNED);
				assertThat(row.getAction()).isEqualTo(LoanRequestAction.CHECK_IN);
				assertThat(row.getActorUser().getId()).isEqualTo(borrowingLibrarian.userId());
				assertThat(row.getNote()).isNull();
			});
		}

		@Test
		@DisplayName("요청관도 제공관도 아닌 참여 도서관에서도 반납받는다. 이후 회송은 그 도서관 사서의 몫이 된다")
		void atThirdLibrary() {
			// when
			checkIn(otherLibrarian);
			flushAndClear();

			// then
			assertThat(reloadedRequest().getStatus()).isEqualTo(LoanRequestStatus.RETURNED);
			assertThat(loan().getReturnedLibrary().getCode()).isEqualTo("MB");
			assertThat(actorRelationService.relationOf(otherLibrarian, reloadedRequest()))
					.isEqualTo(ActorRelation.RETURN_LIBRARIAN);
			assertThat(actorRelationService.relationOf(borrowingLibrarian, reloadedRequest()))
					.isEqualTo(ActorRelation.BORROWING_LIBRARIAN);
		}

		@ParameterizedTest(name = "검수 {0}이면 자료는 {1}")
		@CsvSource({
				"NORMAL, AVAILABLE",
				"DAMAGED, DAMAGED",
		})
		@DisplayName("제공관에서 반납받으면 그 자리에서 검수하고 회송 없이 바로 완료한다")
		void atLendingLibrary(InspectionResult inspection, ItemStatus itemStatus) {
			// when
			service.checkIn(new CheckInLoanCommand(requestId, false, inspection), lendingLibrarian);
			flushAndClear();

			// then
			assertThat(reloadedRequest().getStatus()).isEqualTo(LoanRequestStatus.COMPLETED);
			assertThat(loan().getReturnedLibrary().getCode()).isEqualTo("MT");
			assertThat(loan().isReturnedAtLendingLibrary()).isTrue();
			assertThat(reloadedItem().getStatus()).isEqualTo(itemStatus);
			assertThat(history()).last().satisfies(row -> {
				assertThat(row.getToStatus()).isEqualTo(LoanRequestStatus.COMPLETED);
				assertThat(row.getNote()).isEqualTo(inspection.name());
			});
		}

		@Test
		@DisplayName("제공관에서 반납받을 때는 검수 결과가 있어야 한다")
		void lenderNeedsInspection() {
			assertThatThrownBy(() -> checkIn(lendingLibrarian)).isInstanceOf(InvalidInputException.class);
			assertStillOnLoan(4);
		}

		@Test
		@DisplayName("다른 도서관에서 받을 때는 검수하지 않는다. 검수 결과를 보내도 자료는 그대로다")
		void inspectionIgnoredElsewhere() {
			service.checkIn(new CheckInLoanCommand(requestId, false, InspectionResult.DAMAGED), borrowingLibrarian);
			flushAndClear();

			assertThat(reloadedRequest().getStatus()).isEqualTo(LoanRequestStatus.RETURNED);
			assertThat(reloadedItem().getStatus()).isEqualTo(ItemStatus.LENT_OUT);
			assertThat(history()).last().satisfies(row -> assertThat(row.getNote()).isNull());
		}

		@Test
		@DisplayName("반납예정일이 지난 책도 반납받는다")
		void lateReturn() {
			clock.moveTo(DUE.plusDays(5));

			checkIn(borrowingLibrarian);
			flushAndClear();

			assertThat(reloadedRequest().getStatus()).isEqualTo(LoanRequestStatus.RETURNED);
		}

		@Test
		@DisplayName("BR-02 연체 중에는 그 도서관 자료를 신청할 수 없고, 반납한 뒤에는 연체한 날수만큼 이용 제한으로 막힌다")
		void overdueBlockTurnsIntoRestriction() {
			// given: 반납예정일 사흘 뒤, 아직 반납하지 않았다
			LocalDate returnDay = DUE.plusDays(3);
			clock.moveTo(returnDay);
			Item another = anotherJeongdokBook("9791190000024", "EMT-FLOW-2", null);
			assertBlocked(another, RequestBlockReason.OVERDUE_AT_LENDING_LIBRARY);

			// when
			checkIn(borrowingLibrarian);

			// then: 반납한 날이 첫날이고 사흘째가 마지막 날이다
			PatronRestriction restriction = restrictionRepository.findAll().getFirst();
			assertThat(restriction.getReason()).isEqualTo(RestrictionReason.OVERDUE);
			assertThat(restriction.getPatron().getId()).isEqualTo(patron.getId());
			assertThat(restriction.getLibrary().getCode()).isEqualTo("MT");
			assertThat(restriction.getLoanRequestId()).isEqualTo(requestId);
			assertThat(restriction.getStartsOn()).isEqualTo(returnDay);
			assertThat(restriction.getEndsOn()).isEqualTo(returnDay.plusDays(2));
			assertBlocked(another, RequestBlockReason.RESTRICTED_AT_LENDING_LIBRARY);
			clock.moveTo(returnDay.plusDays(2));
			assertBlocked(another, RequestBlockReason.RESTRICTED_AT_LENDING_LIBRARY);
			clock.moveTo(returnDay.plusDays(3));
			assertThat(requestService.request(new RequestLoanCommand(another.getId()), requester)).isNotNull();
		}

		@Test
		@DisplayName("연체 제한은 연체한 책의 도서관에만 걸린다. 다른 도서관에서 반납받아도 같고, 다른 도서관 자료는 신청할 수 있다")
		void restrictionOnlyAtLendingLibrary() {
			// given
			clock.moveTo(DUE.plusDays(2));
			MaterialType general = materialTypeRepository.findById("GENERAL").orElseThrow();
			BibRecord bib = bibRecordRepository.save(BookFixtures.bibRecord("9791190000031"));
			Item gangdongBook = itemRepository.save(BookFixtures.availableItem(gangdong, bib, general, "EMB-FLOW-1"));

			// when: 강동도서관에서 반납받았다
			checkIn(otherLibrarian);

			// then
			assertThat(restrictionRepository.findAll()).singleElement()
					.satisfies(restriction -> assertThat(restriction.getLibrary().getCode()).isEqualTo("MT"));
			assertThat(requestService.request(new RequestLoanCommand(gangdongBook.getId()), requester)).isNotNull();
		}

		@Test
		@DisplayName("반납예정일까지 반납하면 이용 제한이 생기지 않는다")
		void noRestrictionWhenReturnedInTime() {
			// given
			clock.moveTo(DUE);
			Item another = anotherJeongdokBook("9791190000024", "EMT-FLOW-2", null);

			// when
			checkIn(borrowingLibrarian);

			// then
			assertThat(restrictionRepository.findAll()).isEmpty();
			assertThat(requestService.request(new RequestLoanCommand(another.getId()), requester)).isNotNull();
		}

		@Test
		@DisplayName("참여 도서관 사서만 반납받을 수 있다. 이용자와 미참여 도서관 사서는 처리할 수 없다")
		void whoCanCheckIn() {
			// given: 강동도서관이 상호대차 참여를 멈췄다
			// 준비 과정의 변경을 먼저 DB에 쓴 뒤 비운다. 쓰지 않고 비우면 대출 처리로 바뀐 상태가 사라진다
			flushAndClear();
			jdbcTemplate.update("update library set interlibrary_enabled = false where id = ?", gangdong.getId());

			// when, then
			assertRejected(() -> checkIn(requester), Rejection.NOT_PERMITTED);
			assertRejected(() -> checkIn(otherLibrarian), Rejection.NOT_PERMITTED);
			assertStillOnLoan(4);
		}

		@Test
		@DisplayName("이미 반납된 책은 다시 반납받을 수 없다")
		void cannotCheckInTwice() {
			checkIn(borrowingLibrarian);

			assertRejected(() -> checkIn(borrowingLibrarian), Rejection.INVALID_STATE);
		}

		@Test
		@DisplayName("없는 요청은 반납받을 수 없다")
		void unknownRequest() {
			assertThatThrownBy(() -> service.checkIn(new CheckInLoanCommand(-1L, false, null), borrowingLibrarian))
					.isInstanceOf(NotFoundException.class);
		}
	}

	@Nested
	@DisplayName("부록이 딸린 책의 반납")
	class Accessory {

		Long accessoryRequestId;

		@BeforeEach
		void lendBookWithAccessory() {
			Item withCd = anotherJeongdokBook("9791190000031", "EMT-FLOW-3", "CD 1장");
			accessoryRequestId = requestService.request(new RequestLoanCommand(withCd.getId()), requester)
					.loanRequestId();
			putOnLoan(accessoryRequestId);
		}

		private LoanRequestStatus status() {
			return loanRequestRepository.findById(accessoryRequestId).orElseThrow().getStatus();
		}

		@Test
		@DisplayName("부록이 함께 돌아온 것을 확인하지 않으면 반납받지 않는다")
		void notConfirmed() {
			assertRejected(() -> service.checkIn(new CheckInLoanCommand(accessoryRequestId, false, null),
					borrowingLibrarian), Rejection.ACCESSORY_NOT_CONFIRMED);

			flushAndClear();
			assertThat(status()).isEqualTo(LoanRequestStatus.ON_LOAN);
			assertThat(loanRepository.findById(accessoryRequestId).orElseThrow().isReturned()).isFalse();
		}

		@Test
		@DisplayName("부록을 확인하면 반납받는다")
		void confirmed() {
			service.checkIn(new CheckInLoanCommand(accessoryRequestId, true, null), borrowingLibrarian);
			flushAndClear();

			assertThat(status()).isEqualTo(LoanRequestStatus.RETURNED);
		}

		@Test
		@DisplayName("제공관에서 받을 때도 부록을 확인해야 한다")
		void lenderAlsoConfirms() {
			assertRejected(() -> service.checkIn(
					new CheckInLoanCommand(accessoryRequestId, false, InspectionResult.NORMAL), lendingLibrarian),
					Rejection.ACCESSORY_NOT_CONFIRMED);

			service.checkIn(new CheckInLoanCommand(accessoryRequestId, true, InspectionResult.NORMAL),
					lendingLibrarian);
			flushAndClear();

			assertThat(status()).isEqualTo(LoanRequestStatus.COMPLETED);
		}
	}

	@Nested
	@DisplayName("분실")
	class ReportLost {

		@Test
		@DisplayName("요청관 사서가 분실로 처리하면 요청과 자료가 모두 분실로 끝나고, 경위가 이력에 남는다")
		void borrowingLibrarianReports() {
			// when
			service.reportLost(requestId, " 이사 중 분실했다고 이용자가 알림 ", borrowingLibrarian);
			flushAndClear();

			// then
			assertThat(reloadedRequest().getStatus()).isEqualTo(LoanRequestStatus.LOST);
			assertThat(reloadedItem().getStatus()).isEqualTo(ItemStatus.LOST);
			assertThat(loan().isReturned()).isFalse();
			assertThat(history()).hasSize(5).last().satisfies(row -> {
				assertThat(row.getFromStatus()).isEqualTo(LoanRequestStatus.ON_LOAN);
				assertThat(row.getToStatus()).isEqualTo(LoanRequestStatus.LOST);
				assertThat(row.getAction()).isEqualTo(LoanRequestAction.REPORT_LOST);
				assertThat(row.getNote()).isEqualTo("이사 중 분실했다고 이용자가 알림");
			});
		}

		@Test
		@DisplayName("요청관 사서만 분실로 처리할 수 있다")
		void onlyBorrowingLibrarian() {
			assertRejected(() -> service.reportLost(requestId, null, lendingLibrarian), Rejection.NOT_PERMITTED);
			assertRejected(() -> service.reportLost(requestId, null, otherLibrarian), Rejection.NOT_PERMITTED);
			assertRejected(() -> service.reportLost(requestId, null, requester), Rejection.NOT_PERMITTED);
			assertStillOnLoan(4);
		}

		@Test
		@DisplayName("분실로 끝난 요청은 반납받을 수 없다")
		void cannotCheckInAfterLost() {
			service.reportLost(requestId, null, borrowingLibrarian);

			assertRejected(() -> checkIn(borrowingLibrarian), Rejection.INVALID_STATE);
		}

		@Test
		@DisplayName("분실로 끝난 요청은 반납 기록이 없어도 연체로 보지 않는다")
		void lostIsNotOverdue() {
			// given: 분실 처리한 뒤 반납예정일이 지났다
			service.reportLost(requestId, null, borrowingLibrarian);
			clock.moveTo(DUE.plusDays(10));
			Item another = anotherJeongdokBook("9791190000024", "EMT-FLOW-2", null);

			// when, then: 연체 차단에 걸리지 않는다
			assertThat(requestService.request(new RequestLoanCommand(another.getId()), requester)).isNotNull();
		}

		@Test
		@DisplayName("없는 요청은 분실로 처리할 수 없다")
		void unknownRequest() {
			assertThatThrownBy(() -> service.reportLost(-1L, null, borrowingLibrarian))
					.isInstanceOf(NotFoundException.class);
		}
	}
}
