package com.hyeon.interlibraryloan.domain.loanrequest.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.domain.book.entity.BibRecord;
import com.hyeon.interlibraryloan.domain.book.entity.Item;
import com.hyeon.interlibraryloan.domain.book.fixture.BookFixtures;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.PatronLoanRequestDetail;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.PatronLoanRequestSummary;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CancelLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CheckInLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CheckOutLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.MarkUnfulfillableCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.RequestLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.ShipLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.type.CancelReasonCode;
import com.hyeon.interlibraryloan.domain.loanrequest.type.PatronRequestScope;
import com.hyeon.interlibraryloan.domain.member.entity.AppUser;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.fixture.MemberFixtures;
import com.hyeon.interlibraryloan.domain.member.type.UserRole;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;

/**
 * 이용자가 자기 신청을 조회한다. 실제 DB에서 읽어 이용자 표시 단계와 날짜, 안내 문구가 제대로 나오는지 본다.
 * <p>
 * 강남도서관(MA) 이용자가 정독도서관(MT) 책 한 권을 신청해 둔 상태에서 시작한다. 오늘은 2098-06-01이다.
 */
class LoanRequestPatronQueryTest extends LoanRequestFlowTestSupport {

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

	/** DB에 쓴 뒤 새로 읽은 상세 */
	private PatronLoanRequestDetail detail() {
		flushAndClear();
		return queryService.patronDetail(requestId, requester);
	}

	private Page<PatronLoanRequestSummary> list(PatronRequestScope scope) {
		flushAndClear();
		return queryService.patronList(scope, 0, 20, requester);
	}

	private Actor anotherPatron() {
		AppUser account = appUserRepository.save(AppUser.create("query-test-stranger", UserRole.PATRON));
		Patron stranger = patronRepository.save(MemberFixtures.patronWithAccount(gangnam, "MA-QRY-2", account));
		return Actor.patron(account.getId(), stranger.getId(), gangnam.getId());
	}

	/** 같은 이용자가 다른 책을 한 권 더 신청한다 */
	private Long requestAnotherBook() {
		BibRecord bib = bibRecordRepository.save(BookFixtures.bibRecord("9791190000048"));
		Item another = itemRepository.save(BookFixtures.availableItem(
				jeongdok, bib, materialTypeRepository.findById("GENERAL").orElseThrow(), "EMT-QRY-2"));
		return requestService.request(new RequestLoanCommand(another.getId()), requester).loanRequestId();
	}

	private void ship() {
		shipmentService.ship(new ShipLoanCommand(requestId, null, null), lendingLibrarian);
	}

	private void arrive() {
		shipmentService.arrive(requestId, borrowingLibrarian);
	}

	private void checkOut() {
		pickupService.checkOut(new CheckOutLoanCommand(requestId, patron.getId()), borrowingLibrarian);
	}

	@Nested
	@DisplayName("상세")
	class Detail {

		@Test
		@DisplayName("신청 직후에는 발송 준비 중이고, 책과 도서관 이름이 나오며, 취소할 수 있다")
		void justRequested() {
			// when
			PatronLoanRequestDetail detail = detail();

			// then
			assertThat(detail.loanRequestId()).isEqualTo(requestId);
			assertThat(detail.requestNo()).isEqualTo("LR-20980601-000001");
			assertThat(detail.stage().code()).isEqualTo("PREPARING_SHIPMENT");
			assertThat(detail.stage().label()).isEqualTo("발송 준비 중");
			assertThat(detail.book().title()).isEqualTo("테스트 도서 9791190000079");
			assertThat(detail.book().author()).isEqualTo("테스트 저자");
			assertThat(detail.lendingLibraryName()).isEqualTo(jeongdok.getName());
			assertThat(detail.pickupLibraryName()).isEqualTo(gangnam.getName());
			assertThat(detail.requestedAt()).isNotNull();
			assertThat(detail.pickupDueDate()).isNull();
			assertThat(detail.dueDate()).isNull();
			assertThat(detail.notice()).isNull();
			assertThat(detail.cancellable()).isTrue();
		}

		@Test
		@DisplayName("발송되면 배송 중이고 더는 취소할 수 없다")
		void shipped() {
			ship();

			PatronLoanRequestDetail detail = detail();

			assertThat(detail.stage().code()).isEqualTo("IN_TRANSIT");
			assertThat(detail.cancellable()).isFalse();
		}

		@Test
		@DisplayName("BR-10 도착하면 수령 대기이고 수령 기한이 나온다")
		void arrived() {
			ship();
			arrive();

			PatronLoanRequestDetail detail = detail();

			assertThat(detail.stage().code()).isEqualTo("READY_FOR_PICKUP");
			assertThat(detail.pickupDueDate()).isEqualTo(LocalDate.of(2098, 6, 9));
			assertThat(detail.dueDate()).isNull();
		}

		@Test
		@DisplayName("대출하면 대출 중이고, 수령 기한 대신 반납예정일이 나온다")
		void onLoan() {
			ship();
			arrive();
			checkOut();

			PatronLoanRequestDetail detail = detail();

			assertThat(detail.stage().code()).isEqualTo("ON_LOAN");
			assertThat(detail.pickupDueDate()).isNull();
			assertThat(detail.dueDate()).isEqualTo(LocalDate.of(2098, 6, 16));
		}

		@Test
		@DisplayName("반납하면 책이 제공관에 돌아가기 전이라도 이용자에게는 반납 완료다")
		void returned() {
			ship();
			arrive();
			checkOut();
			returnService.checkIn(new CheckInLoanCommand(requestId, false, null), borrowingLibrarian);

			PatronLoanRequestDetail detail = detail();

			assertThat(detail.stage().code()).isEqualTo("RETURNED");
			assertThat(detail.stage().label()).isEqualTo("반납 완료");
			assertThat(detail.dueDate()).isNull();
		}

		@Test
		@DisplayName("이용자가 취소하면 취소됨이고 취소 안내 문구가 나온다")
		void cancelledByPatron() {
			cancelService.cancel(new CancelLoanCommand(requestId, CancelReasonCode.PATRON_CANCEL, null), requester);

			PatronLoanRequestDetail detail = detail();

			assertThat(detail.stage().code()).isEqualTo("CANCELLED");
			assertThat(detail.notice()).isEqualTo("신청이 취소되었습니다");
			assertThat(detail.cancellable()).isFalse();
		}

		@Test
		@DisplayName("발송 불가로 확인되면 취소 필요이고, 취소해 달라는 안내와 함께 취소할 수 있다")
		void cancelRequired() {
			cancelService.markUnfulfillable(
					new MarkUnfulfillableCommand(requestId, CancelReasonCode.NOT_ON_SHELF, null), lendingLibrarian);

			PatronLoanRequestDetail detail = detail();

			assertThat(detail.stage().code()).isEqualTo("CANCEL_REQUIRED");
			assertThat(detail.notice()).isEqualTo("제공 도서관에서 자료를 보낼 수 없다고 확인했습니다. 신청을 취소해 주세요");
			assertThat(detail.cancellable()).isTrue();
		}

		@Test
		@DisplayName("BR-06 제공관 사유로 취소되면 제공 불가이고, 사서의 메모가 아니라 이용자 안내 문구가 나온다")
		void notSupplied() {
			cancelService.cancel(
					new CancelLoanCommand(requestId, CancelReasonCode.OTHER, "행사 전시 중"), lendingLibrarian);

			PatronLoanRequestDetail detail = detail();

			assertThat(detail.stage().code()).isEqualTo("NOT_SUPPLIED");
			assertThat(detail.notice()).isEqualTo("제공 도서관 사정으로 신청이 취소되었습니다");
			assertThat(detail.toString()).doesNotContain("행사 전시 중");
		}

		@Test
		@DisplayName("남의 신청은 없는 것으로 응답한다. 사서도 이용자용 조회로는 볼 수 없다")
		void othersCannotSee() {
			Actor stranger = anotherPatron();
			flushAndClear();

			assertThatThrownBy(() -> queryService.patronDetail(requestId, stranger))
					.isInstanceOf(NotFoundException.class);
			assertThatThrownBy(() -> queryService.patronDetail(requestId, borrowingLibrarian))
					.isInstanceOf(NotFoundException.class);
			assertThatThrownBy(() -> queryService.patronDetail(requestId, lendingLibrarian))
					.isInstanceOf(NotFoundException.class);
		}

		@Test
		@DisplayName("없는 신청은 조회할 수 없다")
		void notFound() {
			assertThatThrownBy(() -> queryService.patronDetail(requestId + 100_000, requester))
					.isInstanceOf(NotFoundException.class);
		}
	}

	@Nested
	@DisplayName("목록")
	class ListRequests {

		@Test
		@DisplayName("진행 중인 신청은 진행 중과 전체에 나오고 지난 것에는 나오지 않는다")
		void activeRequest() {
			assertThat(list(PatronRequestScope.ALL).getContent())
					.extracting(PatronLoanRequestSummary::loanRequestId).containsExactly(requestId);
			assertThat(list(PatronRequestScope.ACTIVE).getContent())
					.extracting(PatronLoanRequestSummary::loanRequestId).containsExactly(requestId);
			assertThat(list(PatronRequestScope.PAST).getContent()).isEmpty();
		}

		@Test
		@DisplayName("취소한 신청은 지난 것으로 옮겨 가고, 표시 단계는 취소됨이다")
		void cancelledRequest() {
			cancelService.cancel(new CancelLoanCommand(requestId, CancelReasonCode.PATRON_CANCEL, null), requester);

			assertThat(list(PatronRequestScope.ACTIVE).getContent()).isEmpty();
			assertThat(list(PatronRequestScope.PAST).getContent()).singleElement().satisfies(summary -> {
				assertThat(summary.loanRequestId()).isEqualTo(requestId);
				assertThat(summary.stage().code()).isEqualTo("CANCELLED");
			});
		}

		@Test
		@DisplayName("한 줄에 요청 번호, 표시 단계, 책, 제공 도서관이 나오고, 대출 중이면 반납예정일이 나온다")
		void summaryContent() {
			ship();
			arrive();
			checkOut();

			assertThat(list(PatronRequestScope.ALL).getContent()).singleElement().satisfies(summary -> {
				assertThat(summary.requestNo()).isEqualTo("LR-20980601-000001");
				assertThat(summary.stage().code()).isEqualTo("ON_LOAN");
				assertThat(summary.stage().label()).isEqualTo("대출 중");
				assertThat(summary.title()).isEqualTo("테스트 도서 9791190000079");
				assertThat(summary.author()).isEqualTo("테스트 저자");
				assertThat(summary.lendingLibraryName()).isEqualTo(jeongdok.getName());
				assertThat(summary.requestedAt()).isNotNull();
				assertThat(summary.pickupDueDate()).isNull();
				assertThat(summary.dueDate()).isEqualTo(LocalDate.of(2098, 6, 16));
			});
		}

		@Test
		@DisplayName("최근에 신청한 것부터 나오고, 쪽 크기대로 나눠진다")
		void orderAndPaging() {
			// given
			Long second = requestAnotherBook();
			flushAndClear();

			// when
			Page<PatronLoanRequestSummary> all = queryService.patronList(PatronRequestScope.ALL, 0, 20, requester);
			Page<PatronLoanRequestSummary> firstPage = queryService.patronList(PatronRequestScope.ALL, 0, 1, requester);
			Page<PatronLoanRequestSummary> secondPage = queryService.patronList(PatronRequestScope.ALL, 1, 1, requester);

			// then
			assertThat(all.getContent()).extracting(PatronLoanRequestSummary::loanRequestId)
					.containsExactly(second, requestId);
			assertThat(firstPage.getTotalElements()).isEqualTo(2);
			assertThat(firstPage.getTotalPages()).isEqualTo(2);
			assertThat(firstPage.hasNext()).isTrue();
			assertThat(firstPage.getContent()).extracting(PatronLoanRequestSummary::loanRequestId)
					.containsExactly(second);
			assertThat(secondPage.hasNext()).isFalse();
			assertThat(secondPage.getContent()).extracting(PatronLoanRequestSummary::loanRequestId)
					.containsExactly(requestId);
		}

		@Test
		@DisplayName("다른 이용자의 목록에는 내 신청이 나오지 않는다")
		void othersList() {
			Actor stranger = anotherPatron();
			flushAndClear();

			assertThat(queryService.patronList(PatronRequestScope.ALL, 0, 20, stranger).getContent()).isEmpty();
		}

		@Test
		@DisplayName("사서는 이용자용 목록을 볼 수 없다")
		void librarianForbidden() {
			assertThatThrownBy(() -> queryService.patronList(PatronRequestScope.ALL, 0, 20, borrowingLibrarian))
					.isInstanceOf(ForbiddenException.class);
		}
	}
}
