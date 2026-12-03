package com.hyeon.interlibraryloan.domain.loanrequest.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.domain.book.entity.BibRecord;
import com.hyeon.interlibraryloan.domain.book.entity.Item;
import com.hyeon.interlibraryloan.domain.book.entity.MaterialType;
import com.hyeon.interlibraryloan.domain.book.fixture.BookFixtures;
import com.hyeon.interlibraryloan.domain.book.type.ItemStatus;
import com.hyeon.interlibraryloan.domain.family.entity.FamilyGroup;
import com.hyeon.interlibraryloan.domain.family.entity.FamilyMember;
import com.hyeon.interlibraryloan.domain.family.repository.FamilyGroupRepository;
import com.hyeon.interlibraryloan.domain.family.repository.FamilyMemberRepository;
import com.hyeon.interlibraryloan.domain.library.entity.PublicHoliday;
import com.hyeon.interlibraryloan.domain.library.repository.PublicHolidayRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.Loan;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestBlockedException;
import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestTransitionException.Rejection;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CheckOutLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.RequestLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.ShipLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.type.RequestBlockReason;
import com.hyeon.interlibraryloan.domain.member.entity.AppUser;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.entity.Staff;
import com.hyeon.interlibraryloan.domain.member.fixture.MemberFixtures;
import com.hyeon.interlibraryloan.domain.member.repository.StaffRepository;
import com.hyeon.interlibraryloan.domain.member.type.PatronStatus;
import com.hyeon.interlibraryloan.domain.member.type.UserRole;
import com.hyeon.interlibraryloan.domain.restriction.entity.PatronRestriction;
import com.hyeon.interlibraryloan.domain.restriction.repository.PatronRestrictionRepository;
import com.hyeon.interlibraryloan.domain.restriction.type.RestrictionReason;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.ActorType;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 대출 처리와 미수령 처리. 책은 2098년 6월 1일(일)에 강남도서관에 도착했고 수령 기한은 6월 9일(월)이다.
 * 강남도서관은 첫째, 셋째 수요일(6월 4일, 18일)에 쉰다.
 *
 * <pre>
 *     2098년 6월
 * 월 화 수 목 금 토 일
 *                    1
 *  2  3  4  5  6  7  8
 *  9 10 11 12 13 14 15
 * 16 17 18 19 20 21 22
 * </pre>
 */
class LoanRequestPickupServiceTest extends LoanRequestFlowTestSupport {

	static final LocalDate PICKUP_DUE = LocalDate.of(2098, 6, 9);

	@Autowired
	LoanRequestPickupService service;

	@Autowired
	LoanRequestShipmentService shipmentService;

	@Autowired
	LoanRepository loanRepository;

	@Autowired
	PublicHolidayRepository publicHolidayRepository;

	@Autowired
	FamilyGroupRepository familyGroupRepository;

	@Autowired
	FamilyMemberRepository familyMemberRepository;

	@Autowired
	StaffRepository staffRepository;

	@Autowired
	PatronRestrictionRepository restrictionRepository;

	@BeforeEach
	void shipAndArrive() {
		shipmentService.ship(new ShipLoanCommand(requestId, null, null), lendingLibrarian);
		shipmentService.arrive(requestId, borrowingLibrarian);
	}

	private void checkOutToRequester(Actor actor) {
		service.checkOut(new CheckOutLoanCommand(requestId, patron.getId()), actor);
	}

	/** 신청자와 가족으로 묶인 이용자를 만든다. 가족은 다른 도서관 이용자여도 된다 */
	private Patron familyOfRequester(PatronStatus status) {
		Patron family = patronRepository.save(Patron.builder()
				.library(jeongdok)
				.cardNumber("MT-FLOW-FAMILY")
				.name("테스트가족")
				.status(status)
				.build());
		AppUser account = appUserRepository.save(AppUser.create("flow-test-family-verifier", UserRole.LIBRARIAN));
		Staff verifier = staffRepository.save(Staff.create(account, "김사서", gangnam));
		FamilyGroup group = familyGroupRepository.save(FamilyGroup.create(FixedClockTestConfiguration.NOW));
		familyMemberRepository.save(FamilyMember.join(group, patron, verifier, FixedClockTestConfiguration.NOW));
		familyMemberRepository.save(FamilyMember.join(group, family, verifier, FixedClockTestConfiguration.NOW));
		flushAndClear();
		return family;
	}

	/**
	 * 신청자가 정독도서관의 다른 책을 신청해 그날 도착했고, 찾아가지 않아 스무 날 뒤에 미수령으로 처리됐다.
	 *
	 * @param sequence 책을 구별하는 번호. 테스트 안에서 겹치지 않게 준다
	 * @return 미수령으로 처리된 요청의 id
	 */
	private Long leaveUnclaimed(int sequence, LocalDate arrivedOn) {
		Long loanRequestId = arrive(sequence, arrivedOn);
		clock.moveTo(arrivedOn.plusDays(20));
		service.expirePickup(loanRequestId, Actor.system());
		return loanRequestId;
	}

	/**
	 * 신청자가 정독도서관의 다른 책을 빌려 반납예정일을 어제로 넘겼고 아직 반납하지 않았다.
	 * 대출 기록을 직접 넣는다. 시계는 옮기지 않는다.
	 */
	private void leaveRequesterOverdue(int sequence) {
		LoanRequest earlier = loanRequestRepository.save(
				LoanRequest.create("LR-TEST-OVERDUE-" + sequence, patron, anotherJeongdokBook(sequence)));
		loanRepository.saveAndFlush(Loan.checkOut(earlier, patron,
				FixedClockTestConfiguration.NOW.minusSeconds(86_400L * 16),
				FixedClockTestConfiguration.TODAY.minusDays(1)));
		entityManager.createNativeQuery(
						"update loan_request set status = 'ON_LOAN', pickup_due_date = :pickupDue where id = :id")
				.setParameter("pickupDue", FixedClockTestConfiguration.TODAY.minusDays(16))
				.setParameter("id", earlier.getId())
				.executeUpdate();
		entityManager.clear();
	}

	/** 신청자가 정독도서관의 다른 책을 신청해 그날 도착했다 */
	private Long arrive(int sequence, LocalDate arrivedOn) {
		clock.moveTo(arrivedOn);
		Long loanRequestId = requestService.request(
				new RequestLoanCommand(anotherJeongdokBook(sequence).getId()), requester).loanRequestId();
		shipmentService.ship(new ShipLoanCommand(loanRequestId, null, null), lendingLibrarian);
		shipmentService.arrive(loanRequestId, borrowingLibrarian);
		return loanRequestId;
	}

	private Item anotherJeongdokBook(int sequence) {
		MaterialType general = materialTypeRepository.findById("GENERAL").orElseThrow();
		BibRecord bib = bibRecordRepository.save(BookFixtures.bibRecord(isbn(sequence)));
		return itemRepository.save(BookFixtures.availableItem(jeongdok, bib, general, "EMT-UNCLAIMED-" + sequence));
	}

	/** 번호마다 다른, 검증 숫자가 맞는 ISBN */
	private static String isbn(int sequence) {
		String body = "979119000%03d".formatted(100 + sequence);
		int sum = 0;
		for (int i = 0; i < body.length(); i++) {
			sum += (body.charAt(i) - '0') * (i % 2 == 0 ? 1 : 3);
		}
		return body + (10 - sum % 10) % 10;
	}

	private static LocalDate june(int day) {
		return LocalDate.of(2098, 6, day);
	}

	private void assertBlockedForUnclaimed(Item target) {
		assertThatThrownBy(() -> requestService.request(new RequestLoanCommand(target.getId()), requester))
				.isInstanceOfSatisfying(LoanRequestBlockedException.class, e -> assertThat(e.getReasons())
						.containsExactly(RequestBlockReason.RESTRICTED_FOR_UNCLAIMED));
	}

	private void assertStillArrived(int expectedHistoryRows) {
		flushAndClear();
		assertThat(reloadedRequest().getStatus()).isEqualTo(LoanRequestStatus.ARRIVED);
		assertThat(loanRepository.findById(requestId)).isEmpty();
		assertThat(history()).hasSize(expectedHistoryRows);
	}

	@Nested
	@DisplayName("대출 처리")
	class CheckOut {

		@Test
		@DisplayName("BR-11 요청관 사서가 신청자에게 대출하면 대출 기록이 생기고, 반납예정일은 달력으로 15일 뒤다")
		void checkOutToRequesterOnArrivalDay() {
			// when: 도착한 6월 1일에 바로 찾아갔다
			checkOutToRequester(borrowingLibrarian);
			flushAndClear();

			// then: 요청. 수령 기한은 그대로 남는다
			LoanRequest onLoan = reloadedRequest();
			assertThat(onLoan.getStatus()).isEqualTo(LoanRequestStatus.ON_LOAN);
			assertThat(onLoan.getPickupDueDate()).isEqualTo(PICKUP_DUE);
			assertThat(reloadedItem().getStatus()).isEqualTo(ItemStatus.LENT_OUT);

			// then: 대출 기록. 6월 1일 + 15일 = 16일(월), 여는 날
			Loan loan = loanRepository.findById(requestId).orElseThrow();
			assertThat(loan.getReceivedBy().getId()).isEqualTo(patron.getId());
			assertThat(loan.getCheckedOutAt()).isEqualTo(clock.instant());
			assertThat(loan.getDueDate()).isEqualTo(june(16));
			assertThat(loan.isReturned()).isFalse();

			// then: 이력
			assertThat(history()).hasSize(4).last().satisfies(row -> {
				assertThat(row.getFromStatus()).isEqualTo(LoanRequestStatus.ARRIVED);
				assertThat(row.getToStatus()).isEqualTo(LoanRequestStatus.ON_LOAN);
				assertThat(row.getAction()).isEqualTo(LoanRequestAction.CHECK_OUT);
				assertThat(row.getActorUser().getId()).isEqualTo(borrowingLibrarian.userId());
			});
		}

		@Test
		@DisplayName("BR-11 반납예정일은 도착한 날이 아니라 실제로 찾아간 날부터 세고, 휴관일이면 다음 개관일로 민다")
		void dueDateCountsFromPickupDayAndRolls() {
			// given: 6월 3일에 찾아갔다
			clock.moveTo(june(3));

			// when
			checkOutToRequester(borrowingLibrarian);
			flushAndClear();

			// then: 6월 3일 + 15일 = 18일, 셋째 수요일 휴관이라 19일
			assertThat(loanRepository.findById(requestId).orElseThrow().getDueDate()).isEqualTo(june(19));
		}

		@Test
		@DisplayName("BR-11 반납예정일의 휴관일은 책을 받은 도서관이 아니라 책을 가진 도서관의 것을 본다")
		void dueDateFollowsLendingLibraryCalendar() {
			// given: 강동도서관(첫째, 셋째 목요일 휴관)의 책을 강남도서관(첫째, 셋째 수요일 휴관)에서 받는다
			MaterialType general = materialTypeRepository.findById("GENERAL").orElseThrow();
			BibRecord bib = bibRecordRepository.save(BookFixtures.bibRecord(isbn(90)));
			Item gangdongItem = itemRepository.save(
					BookFixtures.availableItem(gangdong, bib, general, "EMB-DUE-1"));
			Actor gangdongLibrarian = librarianAt(gangdong, "flow-test-gangdong");
			Long gangdongRequestId = requestService.request(
					new RequestLoanCommand(gangdongItem.getId()), requester).loanRequestId();
			shipmentService.ship(new ShipLoanCommand(gangdongRequestId, null, null), gangdongLibrarian);
			shipmentService.arrive(gangdongRequestId, borrowingLibrarian);

			// when: 6월 3일에 찾아갔다
			clock.moveTo(june(3));
			service.checkOut(new CheckOutLoanCommand(gangdongRequestId, patron.getId()), borrowingLibrarian);
			flushAndClear();

			// then: 6월 3일 + 15일 = 18일(셋째 수요일). 강남은 쉬지만 강동은 여는 날이라 밀지 않는다
			assertThat(loanRepository.findById(gangdongRequestId).orElseThrow().getDueDate()).isEqualTo(june(18));
		}

		@Test
		@DisplayName("BR-11 반납예정일이 책을 가진 도서관의 휴관일이면 다음 개관일로 민다")
		void dueDateRollsOverLendingLibraryClosure() {
			// given: 강동도서관(첫째, 셋째 목요일 휴관)의 책
			MaterialType general = materialTypeRepository.findById("GENERAL").orElseThrow();
			BibRecord bib = bibRecordRepository.save(BookFixtures.bibRecord(isbn(91)));
			Item gangdongItem = itemRepository.save(
					BookFixtures.availableItem(gangdong, bib, general, "EMB-DUE-2"));
			Actor gangdongLibrarian = librarianAt(gangdong, "flow-test-gangdong");
			Long gangdongRequestId = requestService.request(
					new RequestLoanCommand(gangdongItem.getId()), requester).loanRequestId();
			shipmentService.ship(new ShipLoanCommand(gangdongRequestId, null, null), gangdongLibrarian);
			shipmentService.arrive(gangdongRequestId, borrowingLibrarian);

			// when: 6월 4일에 찾아갔다
			clock.moveTo(june(4));
			service.checkOut(new CheckOutLoanCommand(gangdongRequestId, patron.getId()), borrowingLibrarian);
			flushAndClear();

			// then: 6월 4일 + 15일 = 19일(셋째 목요일). 강남은 열지만 강동이 쉬는 날이라 20일로 민다
			assertThat(loanRepository.findById(gangdongRequestId).orElseThrow().getDueDate()).isEqualTo(june(20));
		}

		@Test
		@DisplayName("BR-11 반납예정일이 공휴일이면 다음 개관일로 민다")
		void dueDateRollsOverHoliday() {
			// given
			publicHolidayRepository.saveAndFlush(PublicHoliday.of(june(16), "임시공휴일"));

			// when
			checkOutToRequester(borrowingLibrarian);
			flushAndClear();

			// then: 6월 1일 + 15일 = 16일 공휴일, 17일
			assertThat(loanRepository.findById(requestId).orElseThrow().getDueDate()).isEqualTo(june(17));
		}

		@Test
		@DisplayName("수령 기한이 지났어도 아직 미수령으로 처리되지 않았다면 대출할 수 있다")
		void lateButNotYetExpired() {
			clock.moveTo(PICKUP_DUE.plusDays(1));

			checkOutToRequester(borrowingLibrarian);
			flushAndClear();

			assertThat(reloadedRequest().getStatus()).isEqualTo(LoanRequestStatus.ON_LOAN);
		}

		@Test
		@DisplayName("BR-16 신청자도 가족도 아닌 사람에게는 대출할 수 없다")
		void strangerCannotReceive() {
			Patron stranger = patronRepository.save(MemberFixtures.activePatron(gangnam, "MA-FLOW-2"));

			assertRejected(() -> service.checkOut(new CheckOutLoanCommand(requestId, stranger.getId()),
					borrowingLibrarian), Rejection.INVALID_RECEIVER);
			assertStillArrived(3);
		}

		@Test
		@DisplayName("BR-16 가족으로 묶인 이용자는 대신 받을 수 있고, 대출 기록에 받은 사람으로 남는다")
		void familyReceives() {
			Patron family = familyOfRequester(PatronStatus.ACTIVE);

			service.checkOut(new CheckOutLoanCommand(requestId, family.getId()), borrowingLibrarian);
			flushAndClear();

			assertThat(reloadedRequest().getStatus()).isEqualTo(LoanRequestStatus.ON_LOAN);
			Loan loan = loanRepository.findById(requestId).orElseThrow();
			assertThat(loan.getReceivedBy().getId()).isEqualTo(family.getId());
			assertThat(reloadedRequest().getPatron().getId()).isEqualTo(patron.getId());
		}

		@Test
		@DisplayName("가족이어도 미수령 제한 중이면 대신 받을 수 없다")
		void unclaimedRestrictedFamilyCannotReceive() {
			Patron family = familyOfRequester(PatronStatus.ACTIVE);
			restrictionRepository.saveAndFlush(PatronRestriction.unclaimed(family, requestId,
					FixedClockTestConfiguration.TODAY, FixedClockTestConfiguration.TODAY,
					FixedClockTestConfiguration.NOW));

			assertRejected(() -> service.checkOut(new CheckOutLoanCommand(requestId, family.getId()),
					borrowingLibrarian), Rejection.RECEIVER_NOT_ELIGIBLE);
		}

		@Test
		@DisplayName("가족이어도 이 책의 도서관에서 연체 제한 중이면 대신 받을 수 없다")
		void familyRestrictedAtLendingLibraryCannotReceive() {
			Patron family = familyOfRequester(PatronStatus.ACTIVE);
			restrictionRepository.saveAndFlush(PatronRestriction.overdue(family, jeongdok, requestId,
					FixedClockTestConfiguration.TODAY, FixedClockTestConfiguration.TODAY,
					FixedClockTestConfiguration.NOW));

			assertRejected(() -> service.checkOut(new CheckOutLoanCommand(requestId, family.getId()),
					borrowingLibrarian), Rejection.RECEIVER_NOT_ELIGIBLE);
		}

		@Test
		@DisplayName("다른 도서관에서만 연체 제한 중인 가족은 대신 받을 수 있다")
		void familyRestrictedAtAnotherLibraryReceives() {
			Patron family = familyOfRequester(PatronStatus.ACTIVE);
			restrictionRepository.saveAndFlush(PatronRestriction.overdue(family, gangdong, requestId,
					FixedClockTestConfiguration.TODAY, FixedClockTestConfiguration.TODAY,
					FixedClockTestConfiguration.NOW));

			service.checkOut(new CheckOutLoanCommand(requestId, family.getId()), borrowingLibrarian);
			flushAndClear();

			assertThat(reloadedRequest().getStatus()).isEqualTo(LoanRequestStatus.ON_LOAN);
		}

		@Test
		@DisplayName("탈퇴한 가족은 대신 받을 수 없다")
		void withdrawnFamilyCannotReceive() {
			Patron family = familyOfRequester(PatronStatus.WITHDRAWN);

			assertRejected(() -> service.checkOut(new CheckOutLoanCommand(requestId, family.getId()),
					borrowingLibrarian), Rejection.RECEIVER_NOT_ELIGIBLE);
		}

		@Test
		@DisplayName("제한 마지막 날이 지난 가족은 대신 받을 수 있다")
		void familyReceivesAfterRestrictionEnds() {
			Patron family = familyOfRequester(PatronStatus.ACTIVE);
			restrictionRepository.saveAndFlush(PatronRestriction.unclaimed(family, requestId,
					FixedClockTestConfiguration.TODAY.minusDays(30), FixedClockTestConfiguration.TODAY.minusDays(1),
					FixedClockTestConfiguration.NOW));

			service.checkOut(new CheckOutLoanCommand(requestId, family.getId()), borrowingLibrarian);
			flushAndClear();

			assertThat(reloadedRequest().getStatus()).isEqualTo(LoanRequestStatus.ON_LOAN);
		}

		@Test
		@DisplayName("신청자가 미수령 제한 중이면 본인도 가족도 받을 수 없고, 책은 도착 상태로 남는다")
		void unclaimedRestrictedRequesterCannotReceive() {
			Patron family = familyOfRequester(PatronStatus.ACTIVE);
			restrictionRepository.saveAndFlush(PatronRestriction.unclaimed(patron, requestId,
					FixedClockTestConfiguration.TODAY, FixedClockTestConfiguration.TODAY,
					FixedClockTestConfiguration.NOW));

			// 거절되면 실제로는 트랜잭션이 되돌려진다. 테스트는 한 트랜잭션이라, 읽어 둔 요청을 버려 그 상황을 만든다
			assertRejected(() -> checkOutToRequester(borrowingLibrarian), Rejection.REQUESTER_RESTRICTED);
			entityManager.clear();
			assertRejected(() -> service.checkOut(new CheckOutLoanCommand(requestId, family.getId()),
					borrowingLibrarian), Rejection.REQUESTER_RESTRICTED);
			entityManager.clear();
			assertStillArrived(3);
		}

		@Test
		@DisplayName("신청자가 이 책의 도서관에서 연체 제한 중이면 받을 수 없다")
		void requesterRestrictedAtLendingLibraryCannotReceive() {
			restrictionRepository.saveAndFlush(PatronRestriction.overdue(patron, jeongdok, requestId,
					FixedClockTestConfiguration.TODAY, FixedClockTestConfiguration.TODAY,
					FixedClockTestConfiguration.NOW));

			assertRejected(() -> checkOutToRequester(borrowingLibrarian), Rejection.REQUESTER_RESTRICTED);
		}

		@Test
		@DisplayName("신청자가 이 책의 도서관 책을 연체하고 아직 반납하지 않았으면 받을 수 없다")
		void requesterWithOverdueLoanCannotReceive() {
			leaveRequesterOverdue(71);

			assertRejected(() -> checkOutToRequester(borrowingLibrarian), Rejection.REQUESTER_RESTRICTED);
		}

		@Test
		@DisplayName("신청자가 다른 도서관에서만 연체 제한 중이면 받을 수 있다")
		void requesterRestrictedAtAnotherLibraryReceives() {
			restrictionRepository.saveAndFlush(PatronRestriction.overdue(patron, gangdong, requestId,
					FixedClockTestConfiguration.TODAY, FixedClockTestConfiguration.TODAY,
					FixedClockTestConfiguration.NOW));

			checkOutToRequester(borrowingLibrarian);
			flushAndClear();

			assertThat(reloadedRequest().getStatus()).isEqualTo(LoanRequestStatus.ON_LOAN);
		}

		@Test
		@DisplayName("제한 마지막 날이 지난 신청자는 받을 수 있다")
		void requesterReceivesAfterRestrictionEnds() {
			restrictionRepository.saveAndFlush(PatronRestriction.unclaimed(patron, requestId,
					FixedClockTestConfiguration.TODAY.minusDays(30), FixedClockTestConfiguration.TODAY.minusDays(1),
					FixedClockTestConfiguration.NOW));

			checkOutToRequester(borrowingLibrarian);
			flushAndClear();

			assertThat(reloadedRequest().getStatus()).isEqualTo(LoanRequestStatus.ON_LOAN);
		}

		@Test
		@DisplayName("요청관 사서만 대출 처리를 할 수 있다. 이용자가 스스로 처리할 수는 없다")
		void onlyBorrowingLibrarian() {
			assertRejected(() -> checkOutToRequester(lendingLibrarian), Rejection.NOT_PERMITTED);
			assertRejected(() -> checkOutToRequester(otherLibrarian), Rejection.NOT_PERMITTED);
			assertRejected(() -> checkOutToRequester(requester), Rejection.NOT_PERMITTED);
			assertStillArrived(3);
		}

		@Test
		@DisplayName("한 번 대출한 요청은 다시 대출할 수 없다")
		void cannotCheckOutTwice() {
			checkOutToRequester(borrowingLibrarian);

			assertRejected(() -> checkOutToRequester(borrowingLibrarian), Rejection.INVALID_STATE);
		}

		@Test
		@DisplayName("없는 이용자에게는 대출할 수 없다")
		void unknownReceiver() {
			assertThatThrownBy(() -> service.checkOut(new CheckOutLoanCommand(requestId, -1L), borrowingLibrarian))
					.isInstanceOf(NotFoundException.class);
		}

		@Test
		@DisplayName("없는 요청은 대출할 수 없다")
		void unknownRequest() {
			assertThatThrownBy(() -> service.checkOut(new CheckOutLoanCommand(-1L, patron.getId()),
					borrowingLibrarian)).isInstanceOf(NotFoundException.class);
		}
	}

	@Nested
	@DisplayName("미수령 처리")
	class ExpirePickup {

		@Test
		@DisplayName("수령 기한이 지난 다음 날, 시스템이 미수령으로 처리한다. 이력에는 시스템이 한 것으로 남는다")
		void systemExpiresAfterDeadline() {
			// given
			clock.moveTo(PICKUP_DUE.plusDays(1));

			// when
			service.expirePickup(requestId, Actor.system());
			flushAndClear();

			// then: 책은 아직 요청관에 있고 대출 기록은 없다
			assertThat(reloadedRequest().getStatus()).isEqualTo(LoanRequestStatus.UNCLAIMED);
			assertThat(reloadedItem().getStatus()).isEqualTo(ItemStatus.LENT_OUT);
			assertThat(loanRepository.findById(requestId)).isEmpty();
			assertThat(history()).hasSize(4).last().satisfies(row -> {
				assertThat(row.getFromStatus()).isEqualTo(LoanRequestStatus.ARRIVED);
				assertThat(row.getToStatus()).isEqualTo(LoanRequestStatus.UNCLAIMED);
				assertThat(row.getAction()).isEqualTo(LoanRequestAction.EXPIRE_PICKUP);
				assertThat(row.getActorType()).isEqualTo(ActorType.SYSTEM);
				assertThat(row.getActorUser()).isNull();
			});
		}

		@Test
		@DisplayName("수령 기한 당일까지는 시스템도 사서도 미수령으로 처리할 수 없다")
		void notBeforeDeadlinePasses() {
			// given: 수령 기한 당일
			clock.moveTo(PICKUP_DUE);

			// when, then
			assertRejected(() -> service.expirePickup(requestId, Actor.system()),
					Rejection.PICKUP_DEADLINE_NOT_PASSED);
			assertRejected(() -> service.expirePickup(requestId, borrowingLibrarian),
					Rejection.PICKUP_DEADLINE_NOT_PASSED);
			assertStillArrived(3);
		}

		@Test
		@DisplayName("수령 기한이 지나면 요청관 사서도 직접 미수령으로 처리할 수 있다")
		void borrowingLibrarianExpires() {
			clock.moveTo(PICKUP_DUE.plusDays(1));

			service.expirePickup(requestId, borrowingLibrarian);
			flushAndClear();

			assertThat(reloadedRequest().getStatus()).isEqualTo(LoanRequestStatus.UNCLAIMED);
			assertThat(history()).last().satisfies(row -> assertThat(row.getActorType()).isEqualTo(ActorType.LIBRARIAN));
		}

		@Test
		@DisplayName("최근 1년에 세 번째로 찾아가지 않으면 그날부터 30일 동안 모든 도서관 자료를 신청할 수 없다")
		void thirdUnclaimedRestricts() {
			// given: 두 번 찾아가지 않았다. 아직 제한은 없다
			clock.moveTo(PICKUP_DUE.plusDays(1));
			service.expirePickup(requestId, Actor.system());
			leaveUnclaimed(1, june(11));
			assertThat(restrictionRepository.findAll()).isEmpty();

			// when: 7월 2일에 도착한 책을 7월 22일에 미수령으로 처리했다
			Long third = leaveUnclaimed(2, LocalDate.of(2098, 7, 2));

			// then: 7월 22일이 첫날이고 8월 20일이 30일째다
			PatronRestriction restriction = restrictionRepository.findAll().getFirst();
			assertThat(restriction.getReason()).isEqualTo(RestrictionReason.UNCLAIMED);
			assertThat(restriction.getPatron().getId()).isEqualTo(patron.getId());
			assertThat(restriction.getLibrary()).isNull();
			assertThat(restriction.getLoanRequestId()).isEqualTo(third);
			assertThat(restriction.getStartsOn()).isEqualTo(LocalDate.of(2098, 7, 22));
			assertThat(restriction.getEndsOn()).isEqualTo(LocalDate.of(2098, 8, 20));
			Item jeongdokBook = anotherJeongdokBook(3);
			Item gangdongBook = itemRepository.save(BookFixtures.availableItem(gangdong,
					bibRecordRepository.save(BookFixtures.bibRecord(isbn(4))),
					materialTypeRepository.findById("GENERAL").orElseThrow(), "EMB-UNCLAIMED-4"));
			assertBlockedForUnclaimed(jeongdokBook);
			assertBlockedForUnclaimed(gangdongBook);
			clock.moveTo(LocalDate.of(2098, 8, 20));
			assertBlockedForUnclaimed(jeongdokBook);
			clock.moveTo(LocalDate.of(2098, 8, 21));
			assertThat(requestService.request(new RequestLoanCommand(jeongdokBook.getId()), requester)).isNotNull();
		}

		@Test
		@DisplayName("제한을 받은 뒤에는 미수령을 0번부터 다시 센다. 제한이 끝나고 한 번 더 찾아가지 않아도 제한되지 않는다")
		void countRestartsAfterRestriction() {
			// given: 세 번 찾아가지 않아 7월 22일부터 8월 20일까지 제한됐다
			clock.moveTo(PICKUP_DUE.plusDays(1));
			service.expirePickup(requestId, Actor.system());
			leaveUnclaimed(1, june(11));
			leaveUnclaimed(2, LocalDate.of(2098, 7, 2));
			assertThat(restrictionRepository.findAll()).hasSize(1);

			// when: 제한이 끝난 뒤 신청한 책을 또 찾아가지 않았다
			leaveUnclaimed(3, LocalDate.of(2098, 8, 21));

			// then: 제한은 처음 것 하나뿐이고, 다시 신청할 수 있다
			assertThat(restrictionRepository.findAll()).hasSize(1);
			assertThat(requestService.request(
					new RequestLoanCommand(anotherJeongdokBook(4).getId()), requester)).isNotNull();
		}

		@Test
		@DisplayName("제한 기간에 생긴 미수령은 세지 않는다. 제한이 끝난 뒤 세 번째에 다시 제한된다")
		void unclaimedDuringRestrictionNotCounted() {
			// given: 두 번 찾아가지 않았고, 7월 2일과 7월 10일에 도착한 책이 하나씩 있다
			clock.moveTo(PICKUP_DUE.plusDays(1));
			service.expirePickup(requestId, Actor.system());
			leaveUnclaimed(1, june(11));
			Long third = arrive(2, LocalDate.of(2098, 7, 2));
			Long duringRestriction = arrive(3, LocalDate.of(2098, 7, 10));

			// given: 7월 22일에 세 번째 미수령으로 8월 20일까지 제한됐고, 제한 중인 8월 1일에 또 미수령이 됐다
			clock.moveTo(LocalDate.of(2098, 7, 22));
			service.expirePickup(third, Actor.system());
			clock.moveTo(LocalDate.of(2098, 8, 1));
			service.expirePickup(duringRestriction, Actor.system());
			assertThat(restrictionRepository.findAll()).hasSize(1);

			// when: 제한이 끝난 뒤 두 번 찾아가지 않았다
			leaveUnclaimed(4, LocalDate.of(2098, 8, 21));
			leaveUnclaimed(5, LocalDate.of(2098, 9, 11));

			// then: 제한 중의 미수령을 세지 않으므로 아직 두 번이다
			assertThat(restrictionRepository.findAll()).hasSize(1);

			// when: 한 번 더 찾아가지 않았다
			leaveUnclaimed(6, LocalDate.of(2098, 10, 2));

			// then: 세 번째라 다시 제한된다
			assertThat(restrictionRepository.findAll()).hasSize(2);
		}

		@Test
		@DisplayName("1년이 넘은 미수령은 세지 않는다")
		void unclaimedOlderThanWindowNotCounted() {
			// given: 2098년 6월 10일에 한 번 찾아가지 않았다
			clock.moveTo(PICKUP_DUE.plusDays(1));
			service.expirePickup(requestId, Actor.system());

			// when: 1년이 더 지난 2099년 7월에 두 번 찾아가지 않았다
			leaveUnclaimed(1, LocalDate.of(2099, 6, 11));
			leaveUnclaimed(2, LocalDate.of(2099, 7, 2));

			// then
			assertThat(restrictionRepository.findAll()).isEmpty();
		}

		@Test
		@DisplayName("제공관 사서와 이용자는 미수령으로 처리할 수 없다")
		void othersCannotExpire() {
			clock.moveTo(PICKUP_DUE.plusDays(1));

			assertRejected(() -> service.expirePickup(requestId, lendingLibrarian), Rejection.NOT_PERMITTED);
			assertRejected(() -> service.expirePickup(requestId, requester), Rejection.NOT_PERMITTED);
			assertStillArrived(3);
		}

		@Test
		@DisplayName("미수령으로 처리된 뒤에는 대출할 수 없다")
		void cannotCheckOutAfterExpiry() {
			clock.moveTo(PICKUP_DUE.plusDays(1));
			service.expirePickup(requestId, Actor.system());

			assertRejected(() -> checkOutToRequester(borrowingLibrarian), Rejection.INVALID_STATE);
		}

		@Test
		@DisplayName("이미 찾아간 요청은 기한이 지나도 미수령으로 처리되지 않는다")
		void cannotExpireAfterCheckOut() {
			checkOutToRequester(borrowingLibrarian);
			clock.moveTo(PICKUP_DUE.plusDays(1));

			assertRejected(() -> service.expirePickup(requestId, Actor.system()), Rejection.INVALID_STATE);
		}

		@Test
		@DisplayName("없는 요청은 미수령으로 처리할 수 없다")
		void unknownRequest() {
			assertThatThrownBy(() -> service.expirePickup(-1L, Actor.system()))
					.isInstanceOf(NotFoundException.class);
		}
	}
}
