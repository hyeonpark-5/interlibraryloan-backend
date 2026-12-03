package com.hyeon.interlibraryloan.domain.loanrequest.service;

import static com.hyeon.interlibraryloan.domain.loanrequest.service.FixedClockTestConfiguration.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.TestcontainersConfiguration;
import com.hyeon.interlibraryloan.domain.book.entity.BibRecord;
import com.hyeon.interlibraryloan.domain.book.entity.Item;
import com.hyeon.interlibraryloan.domain.book.entity.MaterialType;
import com.hyeon.interlibraryloan.domain.book.fixture.BookFixtures;
import com.hyeon.interlibraryloan.domain.book.repository.BibRecordRepository;
import com.hyeon.interlibraryloan.domain.book.repository.ItemRepository;
import com.hyeon.interlibraryloan.domain.book.repository.MaterialTypeRepository;
import com.hyeon.interlibraryloan.domain.book.type.ItemStatus;
import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.library.repository.LibraryRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequestCancellation;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequestHistory;
import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestBlockedException;
import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestTransitionException;
import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestTransitionException.Rejection;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestCancellationRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestHistoryRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CancelLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.MarkUnfulfillableCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.RequestLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.type.CancelReasonCode;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.member.entity.AppUser;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.fixture.MemberFixtures;
import com.hyeon.interlibraryloan.domain.member.repository.AppUserRepository;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.domain.member.type.UserRole;
import com.hyeon.interlibraryloan.domain.notification.repository.NotificationRepository;
import com.hyeon.interlibraryloan.domain.notification.type.NotificationType;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.ActorType;
import com.hyeon.interlibraryloan.global.exception.InvalidInputException;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

/**
 * 발송 전 흐름(취소, 발송 불가 확인, 발송 재개). 강남도서관(MA) 이용자가 정독도서관(MT) 책을 신청해 둔 상태에서 시작한다.
 * 강동도서관(MB)은 이 요청과 상관없는 도서관이다.
 */
@SpringBootTest
@Transactional
@Import({TestcontainersConfiguration.class, FixedClockTestConfiguration.class})
class LoanRequestCancelServiceTest {

	@Autowired
	LoanRequestCancelService service;

	@Autowired
	LoanRequestService requestService;

	@Autowired
	LibraryRepository libraryRepository;

	@Autowired
	AppUserRepository appUserRepository;

	@Autowired
	PatronRepository patronRepository;

	@Autowired
	BibRecordRepository bibRecordRepository;

	@Autowired
	ItemRepository itemRepository;

	@Autowired
	MaterialTypeRepository materialTypeRepository;

	@Autowired
	LoanRequestRepository loanRequestRepository;

	@Autowired
	LoanRequestCancellationRepository cancellationRepository;

	@Autowired
	LoanRequestHistoryRepository historyRepository;

	@Autowired
	NotificationRepository notificationRepository;

	@Autowired
	EntityManager entityManager;

	Library gangnam;
	Library jeongdok;
	Library gangdong;
	Item item;
	Item anotherCopy;
	Long requestId;

	Actor requester;
	Actor borrowingLibrarian;
	Actor lendingLibrarian;
	Actor otherLibrarian;

	@BeforeEach
	void setUp() {
		gangnam = libraryRepository.findByCode("MA").orElseThrow();
		jeongdok = libraryRepository.findByCode("MT").orElseThrow();
		gangdong = libraryRepository.findByCode("MB").orElseThrow();
		MaterialType general = materialTypeRepository.findById("GENERAL").orElseThrow();

		AppUser account = appUserRepository.save(AppUser.create("cancel-test-patron", UserRole.PATRON));
		Patron patron = patronRepository.save(MemberFixtures.patronWithAccount(gangnam, "MA-CXL-1", account));
		requester = Actor.patron(account.getId(), patron.getId(), gangnam.getId());
		borrowingLibrarian = librarianAt(gangnam, "cancel-test-borrowing");
		lendingLibrarian = librarianAt(jeongdok, "cancel-test-lending");
		otherLibrarian = librarianAt(gangdong, "cancel-test-other");

		BibRecord bib = bibRecordRepository.save(BookFixtures.bibRecord("9791190000062"));
		item = itemRepository.save(BookFixtures.availableItem(jeongdok, bib, general, "EMT-CXL-1"));
		anotherCopy = itemRepository.save(BookFixtures.availableItem(jeongdok, bib, general, "EMT-CXL-2"));
		requestId = requestService.request(new RequestLoanCommand(item.getId()), requester).loanRequestId();
	}

	private Actor librarianAt(Library library, String loginId) {
		AppUser account = appUserRepository.save(AppUser.create(loginId, UserRole.LIBRARIAN));
		return Actor.librarian(account.getId(), library.getId());
	}

	private Actor anotherPatron() {
		AppUser account = appUserRepository.save(AppUser.create("cancel-test-stranger", UserRole.PATRON));
		Patron stranger = patronRepository.save(MemberFixtures.patronWithAccount(gangnam, "MA-CXL-2", account));
		return Actor.patron(account.getId(), stranger.getId(), gangnam.getId());
	}

	private void cancel(CancelReasonCode reason, String memo, Actor actor) {
		service.cancel(new CancelLoanCommand(requestId, reason, memo), actor);
	}

	private void markUnfulfillable(CancelReasonCode reason, String memo, Actor actor) {
		service.markUnfulfillable(new MarkUnfulfillableCommand(requestId, reason, memo), actor);
	}

	/** DB에 쓰고, 다시 읽을 때 DB 값을 보도록 비운다 */
	private void flushAndClear() {
		entityManager.flush();
		entityManager.clear();
	}

	private LoanRequestStatus status() {
		return loanRequestRepository.findById(requestId).orElseThrow().getStatus();
	}

	private Item reloadedItem() {
		return itemRepository.findById(item.getId()).orElseThrow();
	}

	private List<LoanRequestHistory> history() {
		return historyRepository.findByLoanRequestIdOrderByOccurredAtAscIdAsc(requestId);
	}

	private void assertRejected(ThrowingCallable action, Rejection rejection) {
		assertThatThrownBy(action).isInstanceOfSatisfying(LoanRequestTransitionException.class,
				e -> assertThat(e.getRejection()).isEqualTo(rejection));
	}

	/** 거부된 뒤에는 요청도 자료도 그대로이고, 취소 사유와 이력도 남지 않는다 */
	private void assertNothingChanged(LoanRequestStatus expectedStatus, int expectedHistoryRows) {
		flushAndClear();
		assertThat(status()).isEqualTo(expectedStatus);
		assertThat(reloadedItem().getStatus()).isEqualTo(ItemStatus.RESERVED);
		assertThat(history()).hasSize(expectedHistoryRows);
	}

	@Nested
	@DisplayName("발송 전 취소")
	class Cancel {

		@Test
		@DisplayName("BR-05 신청자가 취소하면 요청은 취소되고, 자료는 서가로 돌아가고, 사유와 이력이 남는다")
		void requesterCancels() {
			// when
			cancel(CancelReasonCode.PATRON_CANCEL, null, requester);
			flushAndClear();

			// then
			assertThat(status()).isEqualTo(LoanRequestStatus.CANCELLED);
			assertThat(reloadedItem().getStatus()).isEqualTo(ItemStatus.AVAILABLE);
			LoanRequestCancellation cancellation = cancellationRepository.findById(requestId).orElseThrow();
			assertThat(cancellation.getCancelReason().getCode()).isEqualTo("PATRON_CANCEL");
			assertThat(history()).hasSize(2).last().satisfies(row -> {
				assertThat(row.getFromStatus()).isEqualTo(LoanRequestStatus.REQUESTED);
				assertThat(row.getToStatus()).isEqualTo(LoanRequestStatus.CANCELLED);
				assertThat(row.getAction()).isEqualTo(LoanRequestAction.CANCEL);
				assertThat(row.getActorType()).isEqualTo(ActorType.PATRON);
				assertThat(row.getActorUser().getId()).isEqualTo(requester.userId());
				assertThat(row.getNote()).isEqualTo("PATRON_CANCEL");
				assertThat(row.getOccurredAt()).isEqualTo(NOW);
			});
		}

		@Test
		@DisplayName("BR-20 취소한 뒤에는 같은 책을 다시 신청할 수 있다")
		void canRequestAgainAfterCancel() {
			cancel(CancelReasonCode.PATRON_CANCEL, null, requester);

			RequestedLoan again = requestService.request(new RequestLoanCommand(anotherCopy.getId()), requester);

			assertThat(again.loanRequestId()).isNotEqualTo(requestId);
		}

		@Test
		@DisplayName("요청관 사서가 이용자 대신 취소하면 이력에 사서가 한 것으로 남는다")
		void borrowingLibrarianCancels() {
			cancel(CancelReasonCode.PATRON_CANCEL, null, borrowingLibrarian);
			flushAndClear();

			assertThat(status()).isEqualTo(LoanRequestStatus.CANCELLED);
			assertThat(history()).last().satisfies(row -> {
				assertThat(row.getActorType()).isEqualTo(ActorType.LIBRARIAN);
				assertThat(row.getActorUser().getId()).isEqualTo(borrowingLibrarian.userId());
			});
		}

		@ParameterizedTest(name = "{0} 사유면 자료는 {1}, 상호대차 허용 {2}")
		@CsvSource({
				"NOT_ON_SHELF, MISSING, true",
				"DAMAGED, DAMAGED, true",
				"NON_CIRCULATING, AVAILABLE, false",
		})
		@DisplayName("BR-05 제공관 사서가 사유와 함께 바로 취소하면 자료는 그 사유대로 처리된다")
		void lendingLibrarianCancelsWithReason(CancelReasonCode reason, ItemStatus itemStatus, boolean lendable) {
			cancel(reason, null, lendingLibrarian);
			flushAndClear();

			assertThat(status()).isEqualTo(LoanRequestStatus.CANCELLED);
			assertThat(reloadedItem().getStatus()).isEqualTo(itemStatus);
			assertThat(reloadedItem().isInterlibraryLendable()).isEqualTo(lendable);
		}

		@Test
		@DisplayName("BR-06 기타 사유는 메모가 있어야 하고, 메모는 취소 사유에 남는다")
		void otherReasonNeedsMemo() {
			// when, then: 메모가 없으면 받지 않는다
			assertThatThrownBy(() -> cancel(CancelReasonCode.OTHER, " ", lendingLibrarian))
					.isInstanceOf(InvalidInputException.class);
			assertNothingChanged(LoanRequestStatus.REQUESTED, 1);

			// when: 메모가 있으면 취소된다
			cancel(CancelReasonCode.OTHER, "행사 전시 중", lendingLibrarian);
			flushAndClear();

			// then
			assertThat(status()).isEqualTo(LoanRequestStatus.CANCELLED);
			assertThat(cancellationRepository.findById(requestId).orElseThrow().getMemo()).isEqualTo("행사 전시 중");
			assertThat(reloadedItem().getStatus()).isEqualTo(ItemStatus.AVAILABLE);
		}

		@Test
		@DisplayName("취소 사유는 관계에 맞는 것만 고를 수 있다")
		void reasonMustMatchRelation() {
			assertRejected(() -> cancel(CancelReasonCode.NOT_ON_SHELF, null, requester),
					Rejection.CANCEL_REASON_NOT_ALLOWED);
			assertRejected(() -> cancel(CancelReasonCode.PATRON_CANCEL, null, lendingLibrarian),
					Rejection.CANCEL_REASON_NOT_ALLOWED);
			assertNothingChanged(LoanRequestStatus.REQUESTED, 1);
		}

		@Test
		@DisplayName("이 요청과 관계없는 이용자와 다른 도서관 사서는 취소할 수 없다")
		void unrelatedActors() {
			Actor stranger = anotherPatron();

			assertRejected(() -> cancel(CancelReasonCode.PATRON_CANCEL, null, stranger), Rejection.NOT_PERMITTED);
			assertRejected(() -> cancel(CancelReasonCode.PATRON_CANCEL, null, otherLibrarian), Rejection.NOT_PERMITTED);
			assertNothingChanged(LoanRequestStatus.REQUESTED, 1);
		}

		@Test
		@DisplayName("발송 전 취소는 사유를 골라야 한다")
		void reasonRequired() {
			assertThatThrownBy(() -> service.cancel(CancelLoanCommand.withRecordedReason(requestId), requester))
					.isInstanceOf(InvalidInputException.class);
			assertNothingChanged(LoanRequestStatus.REQUESTED, 1);
		}

		@Test
		@DisplayName("이미 취소된 요청은 다시 취소할 수 없다")
		void alreadyCancelled() {
			cancel(CancelReasonCode.PATRON_CANCEL, null, requester);

			assertRejected(() -> cancel(CancelReasonCode.PATRON_CANCEL, null, requester), Rejection.INVALID_STATE);
		}

		@Test
		@DisplayName("없는 요청은 취소할 수 없다")
		void unknownRequest() {
			assertThatThrownBy(() -> service.cancel(
					new CancelLoanCommand(-1L, CancelReasonCode.PATRON_CANCEL, null), requester))
					.isInstanceOf(NotFoundException.class);
		}
	}

	@Nested
	@DisplayName("발송 불가 확인")
	class MarkUnfulfillable {

		@Test
		@DisplayName("제공관 사서가 발송 불가를 확인하면 사유가 기록되고, 요청은 취소를 기다리며, 자료는 배정된 채로 남는다")
		void lendingLibrarianMarks() {
			// when
			markUnfulfillable(CancelReasonCode.NOT_ON_SHELF, "서가와 반납 서가 모두 확인", lendingLibrarian);
			flushAndClear();

			// then
			assertThat(status()).isEqualTo(LoanRequestStatus.UNFULFILLABLE);
			assertThat(reloadedItem().getStatus()).isEqualTo(ItemStatus.RESERVED);
			LoanRequestCancellation recorded = cancellationRepository.findById(requestId).orElseThrow();
			assertThat(recorded.getCancelReason().getCode()).isEqualTo("NOT_ON_SHELF");
			assertThat(recorded.getMemo()).isEqualTo("서가와 반납 서가 모두 확인");
			assertThat(history()).hasSize(2).last().satisfies(row -> {
				assertThat(row.getFromStatus()).isEqualTo(LoanRequestStatus.REQUESTED);
				assertThat(row.getToStatus()).isEqualTo(LoanRequestStatus.UNFULFILLABLE);
				assertThat(row.getAction()).isEqualTo(LoanRequestAction.MARK_UNFULFILLABLE);
				assertThat(row.getActorType()).isEqualTo(ActorType.LIBRARIAN);
				assertThat(row.getNote()).isEqualTo("NOT_ON_SHELF");
			});

			// then: 신청자에게 발송 불가 알림이 한 건 남는다
			assertThat(notificationRepository.findAll()).singleElement().satisfies(notification -> {
				assertThat(notification.getPatron().getId()).isEqualTo(requester.patronId());
				assertThat(notification.getLoanRequestId()).isEqualTo(requestId);
				assertThat(notification.getType()).isEqualTo(NotificationType.UNFULFILLABLE);
				assertThat(notification.getMessage()).contains(item.getBibRecord().getTitle());
			});
		}

		@Test
		@DisplayName("BR-20 발송 불가 확인만으로는 끝난 것이 아니라서, 취소하기 전에는 같은 책을 다시 신청할 수 없다")
		void stillActiveForPatron() {
			markUnfulfillable(CancelReasonCode.NOT_ON_SHELF, null, lendingLibrarian);

			assertThatThrownBy(() -> requestService.request(new RequestLoanCommand(anotherCopy.getId()), requester))
					.isInstanceOf(LoanRequestBlockedException.class);
		}

		@Test
		@DisplayName("제공관 사서만 발송 불가를 확인할 수 있다")
		void onlyLendingLibrarian() {
			assertRejected(() -> markUnfulfillable(CancelReasonCode.NOT_ON_SHELF, null, borrowingLibrarian),
					Rejection.NOT_PERMITTED);
			assertRejected(() -> markUnfulfillable(CancelReasonCode.NOT_ON_SHELF, null, requester),
					Rejection.NOT_PERMITTED);
			assertRejected(() -> markUnfulfillable(CancelReasonCode.NOT_ON_SHELF, null, otherLibrarian),
					Rejection.NOT_PERMITTED);
			assertNothingChanged(LoanRequestStatus.REQUESTED, 1);
			assertThat(cancellationRepository.findById(requestId)).isEmpty();
		}

		@Test
		@DisplayName("이용자 취소 사유로는 발송 불가를 확인할 수 없다")
		void patronReasonNotAllowed() {
			assertRejected(() -> markUnfulfillable(CancelReasonCode.PATRON_CANCEL, null, lendingLibrarian),
					Rejection.CANCEL_REASON_NOT_ALLOWED);
			assertNothingChanged(LoanRequestStatus.REQUESTED, 1);
			assertThat(cancellationRepository.findById(requestId)).isEmpty();
		}

		@Test
		@DisplayName("발송 불가를 두 번 확인할 수 없다")
		void cannotMarkTwice() {
			markUnfulfillable(CancelReasonCode.NOT_ON_SHELF, null, lendingLibrarian);

			assertRejected(() -> markUnfulfillable(CancelReasonCode.DAMAGED, null, lendingLibrarian),
					Rejection.INVALID_STATE);
		}
	}

	@Nested
	@DisplayName("발송 불가 확인 뒤의 취소")
	class CancelAfterMark {

		@BeforeEach
		void markFirst() {
			markUnfulfillable(CancelReasonCode.NOT_ON_SHELF, "서가에 없음", lendingLibrarian);
		}

		@Test
		@DisplayName("이용자가 직접 취소해도 기록된 사유로 취소되어, 자료는 소재 불명으로 처리된다")
		void requesterCancelsWithRecordedReason() {
			// when: 이용자는 사유를 고르지 않는다
			service.cancel(CancelLoanCommand.withRecordedReason(requestId), requester);
			flushAndClear();

			// then
			assertThat(status()).isEqualTo(LoanRequestStatus.CANCELLED);
			assertThat(reloadedItem().getStatus()).isEqualTo(ItemStatus.MISSING);
			LoanRequestCancellation cancellation = cancellationRepository.findById(requestId).orElseThrow();
			assertThat(cancellation.getCancelReason().getCode()).isEqualTo("NOT_ON_SHELF");
			assertThat(cancellation.getMemo()).isEqualTo("서가에 없음");
			assertThat(history()).hasSize(3).last().satisfies(row -> {
				assertThat(row.getFromStatus()).isEqualTo(LoanRequestStatus.UNFULFILLABLE);
				assertThat(row.getToStatus()).isEqualTo(LoanRequestStatus.CANCELLED);
				assertThat(row.getActorType()).isEqualTo(ActorType.PATRON);
				assertThat(row.getNote()).isEqualTo("NOT_ON_SHELF");
			});
		}

		@Test
		@DisplayName("이용자가 다른 사유를 보내도 기록된 사유가 쓰인다")
		void commandReasonIsIgnored() {
			cancel(CancelReasonCode.PATRON_CANCEL, null, requester);
			flushAndClear();

			assertThat(cancellationRepository.findById(requestId).orElseThrow().getCancelReason().getCode())
					.isEqualTo("NOT_ON_SHELF");
			assertThat(reloadedItem().getStatus()).isEqualTo(ItemStatus.MISSING);
		}

		@Test
		@DisplayName("이용자가 취소하지 않으면 제공관 사서가 직접 취소할 수 있다")
		void lendingLibrarianCanCancel() {
			service.cancel(CancelLoanCommand.withRecordedReason(requestId), lendingLibrarian);
			flushAndClear();

			assertThat(status()).isEqualTo(LoanRequestStatus.CANCELLED);
			assertThat(reloadedItem().getStatus()).isEqualTo(ItemStatus.MISSING);
		}

		@Test
		@DisplayName("요청관 사서도 기록된 사유로 취소할 수 있다")
		void borrowingLibrarianCanCancel() {
			service.cancel(CancelLoanCommand.withRecordedReason(requestId), borrowingLibrarian);
			flushAndClear();

			assertThat(status()).isEqualTo(LoanRequestStatus.CANCELLED);
		}

		@Test
		@DisplayName("관계없는 사람은 발송 불가 확인 뒤에도 취소할 수 없다")
		void unrelatedActorCannotCancel() {
			assertRejected(() -> service.cancel(CancelLoanCommand.withRecordedReason(requestId), otherLibrarian),
					Rejection.NOT_PERMITTED);
			assertNothingChanged(LoanRequestStatus.UNFULFILLABLE, 2);
		}
	}

	@Nested
	@DisplayName("발송 재개")
	class Resume {

		@BeforeEach
		void markFirst() {
			markUnfulfillable(CancelReasonCode.NOT_ON_SHELF, "서가에 없음", lendingLibrarian);
		}

		@Test
		@DisplayName("책을 다시 찾으면 제공관 사서가 발송 대기로 되돌리고, 기록해 둔 발송 불가 사유는 지워진다")
		void lendingLibrarianResumes() {
			// when
			service.resume(requestId, lendingLibrarian);
			flushAndClear();

			// then
			assertThat(status()).isEqualTo(LoanRequestStatus.REQUESTED);
			assertThat(reloadedItem().getStatus()).isEqualTo(ItemStatus.RESERVED);
			assertThat(cancellationRepository.findById(requestId)).isEmpty();
			assertThat(history()).extracting(LoanRequestHistory::getAction).containsExactly(
					LoanRequestAction.REQUEST, LoanRequestAction.MARK_UNFULFILLABLE, LoanRequestAction.RESUME);
			assertThat(history()).last().satisfies(row -> {
				assertThat(row.getFromStatus()).isEqualTo(LoanRequestStatus.UNFULFILLABLE);
				assertThat(row.getToStatus()).isEqualTo(LoanRequestStatus.REQUESTED);
				assertThat(row.getActorType()).isEqualTo(ActorType.LIBRARIAN);
				assertThat(row.getActorUser().getId()).isEqualTo(lendingLibrarian.userId());
				assertThat(row.getNote()).isNull();
			});
		}

		@Test
		@DisplayName("되돌린 뒤 이용자가 취소하면 보통의 이용자 취소로 처리되어 자료는 서가로 돌아간다")
		void cancelAfterResumeIsOrdinaryCancel() {
			// given
			service.resume(requestId, lendingLibrarian);

			// when
			cancel(CancelReasonCode.PATRON_CANCEL, null, requester);
			flushAndClear();

			// then: 지워진 발송 불가 사유가 되살아나지 않는다
			assertThat(status()).isEqualTo(LoanRequestStatus.CANCELLED);
			assertThat(reloadedItem().getStatus()).isEqualTo(ItemStatus.AVAILABLE);
			assertThat(cancellationRepository.findById(requestId).orElseThrow().getCancelReason().getCode())
					.isEqualTo("PATRON_CANCEL");
		}

		@Test
		@DisplayName("되돌린 뒤 다른 문제를 발견하면 새 사유로 다시 발송 불가를 확인할 수 있다")
		void canMarkAgainWithAnotherReason() {
			// given
			service.resume(requestId, lendingLibrarian);
			flushAndClear();

			// when
			markUnfulfillable(CancelReasonCode.DAMAGED, "표지 찢어짐", lendingLibrarian);
			flushAndClear();

			// then
			assertThat(status()).isEqualTo(LoanRequestStatus.UNFULFILLABLE);
			LoanRequestCancellation recorded = cancellationRepository.findById(requestId).orElseThrow();
			assertThat(recorded.getCancelReason().getCode()).isEqualTo("DAMAGED");
			assertThat(recorded.getMemo()).isEqualTo("표지 찢어짐");
		}

		@Test
		@DisplayName("제공관 사서만 발송을 재개할 수 있다")
		void onlyLendingLibrarian() {
			assertRejected(() -> service.resume(requestId, requester), Rejection.NOT_PERMITTED);
			assertRejected(() -> service.resume(requestId, borrowingLibrarian), Rejection.NOT_PERMITTED);
			assertRejected(() -> service.resume(requestId, otherLibrarian), Rejection.NOT_PERMITTED);
			assertNothingChanged(LoanRequestStatus.UNFULFILLABLE, 2);
			assertThat(cancellationRepository.findById(requestId)).isPresent();
		}

		@Test
		@DisplayName("발송 불가를 확인한 요청만 되돌릴 수 있다")
		void onlyFromUnfulfillable() {
			service.resume(requestId, lendingLibrarian);

			assertRejected(() -> service.resume(requestId, lendingLibrarian), Rejection.INVALID_STATE);
		}

		@Test
		@DisplayName("없는 요청은 되돌릴 수 없다")
		void unknownRequest() {
			assertThatThrownBy(() -> service.resume(-1L, lendingLibrarian))
					.isInstanceOf(NotFoundException.class);
		}
	}
}
