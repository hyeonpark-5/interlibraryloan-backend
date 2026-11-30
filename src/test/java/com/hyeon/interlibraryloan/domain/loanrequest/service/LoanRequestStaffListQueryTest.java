package com.hyeon.interlibraryloan.domain.loanrequest.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.domain.book.entity.BibRecord;
import com.hyeon.interlibraryloan.domain.book.entity.Item;
import com.hyeon.interlibraryloan.domain.book.fixture.BookFixtures;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.request.StaffLoanRequestSearch;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.StaffLoanRequestSummary;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CheckInLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CheckOutLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.RequestLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.ReturnShipLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.ShipLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.type.StaffRequestSide;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import com.hyeon.interlibraryloan.global.exception.InvalidInputException;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 사서가 자기 도서관의 요청 목록을 조회한다. 실제 DB에서 읽어 어느 쪽 목록에 무엇이 나오는지 본다.
 * <p>
 * 강남도서관(MA) 이용자가 정독도서관(MT) 책을 신청해 둔 상태에서 시작한다. 강남이 요청관, 정독이 제공관이고,
 * 강동도서관(MB)은 이 요청과 상관없는 참여 도서관이다. 오늘은 2098-06-01이다.
 */
class LoanRequestStaffListQueryTest extends LoanRequestFlowTestSupport {

	@Autowired
	LoanRequestQueryService queryService;

	@Autowired
	LoanRequestShipmentService shipmentService;

	@Autowired
	LoanRequestPickupService pickupService;

	@Autowired
	LoanRequestReturnService returnService;

	@Autowired
	JdbcTemplate jdbcTemplate;

	private static StaffLoanRequestSearch side(StaffRequestSide side) {
		return new StaffLoanRequestSearch(side, null, null);
	}

	private static StaffLoanRequestSearch side(StaffRequestSide side, LoanRequestStatus status) {
		return new StaffLoanRequestSearch(side, status, null);
	}

	private static StaffLoanRequestSearch requestNo(String requestNo) {
		return new StaffLoanRequestSearch(null, null, requestNo);
	}

	/** DB에 쓴 뒤 그 사서가 새로 읽은 목록의 요청 id */
	private List<Long> idsFor(Actor librarian, StaffLoanRequestSearch search) {
		flushAndClear();
		return queryService.staffList(search, 0, 20, librarian).getContent().stream()
				.map(StaffLoanRequestSummary::loanRequestId).toList();
	}

	private StaffLoanRequestSummary onlyRowFor(Actor librarian, StaffLoanRequestSearch search) {
		flushAndClear();
		List<StaffLoanRequestSummary> rows = queryService.staffList(search, 0, 20, librarian).getContent();
		assertThat(rows).hasSize(1);
		return rows.get(0);
	}

	private void ship() {
		shipmentService.ship(new ShipLoanCommand(requestId, null, null), lendingLibrarian);
	}

	/** 책이 이용자 손에 있는 상태까지 진행한다 */
	private void lendOut() {
		ship();
		shipmentService.arrive(requestId, borrowingLibrarian);
		pickupService.checkOut(new CheckOutLoanCommand(requestId, patron.getId()), borrowingLibrarian);
	}

	/** 같은 이용자가 정독도서관의 다른 책을 한 권 더 신청한다 */
	private Long requestAnotherBook() {
		BibRecord bib = bibRecordRepository.save(BookFixtures.bibRecord("9791190000048"));
		Item another = itemRepository.save(BookFixtures.availableItem(
				jeongdok, bib, materialTypeRepository.findById("GENERAL").orElseThrow(), "EMT-LIST-2"));
		return requestService.request(new RequestLoanCommand(another.getId()), requester).loanRequestId();
	}

	@Nested
	@DisplayName("어느 쪽 목록인지")
	class Side {

		@Test
		@DisplayName("제공관 사서는 제공관 목록에서, 요청관 사서는 요청관 목록에서 요청을 본다")
		void eachSideSeesItsOwn() {
			assertThat(idsFor(lendingLibrarian, side(StaffRequestSide.LENDING))).containsExactly(requestId);
			assertThat(idsFor(borrowingLibrarian, side(StaffRequestSide.BORROWING))).containsExactly(requestId);
		}

		@Test
		@DisplayName("반대쪽 목록과 상관없는 도서관의 목록에는 나오지 않는다")
		void notInOtherLists() {
			assertThat(idsFor(lendingLibrarian, side(StaffRequestSide.BORROWING))).isEmpty();
			assertThat(idsFor(borrowingLibrarian, side(StaffRequestSide.LENDING))).isEmpty();
			assertThat(idsFor(otherLibrarian, side(StaffRequestSide.LENDING))).isEmpty();
			assertThat(idsFor(otherLibrarian, side(StaffRequestSide.BORROWING))).isEmpty();
		}

		@Test
		@DisplayName("상태로 거를 수 있다. 발송하면 보낼 것 목록에서 빠지고 받을 것 목록에 나온다")
		void statusFilter() {
			assertThat(idsFor(lendingLibrarian, side(StaffRequestSide.LENDING, LoanRequestStatus.REQUESTED)))
					.containsExactly(requestId);
			assertThat(idsFor(borrowingLibrarian, side(StaffRequestSide.BORROWING, LoanRequestStatus.SHIPPED)))
					.isEmpty();

			ship();

			assertThat(idsFor(lendingLibrarian, side(StaffRequestSide.LENDING, LoanRequestStatus.REQUESTED)))
					.isEmpty();
			assertThat(idsFor(borrowingLibrarian, side(StaffRequestSide.BORROWING, LoanRequestStatus.SHIPPED)))
					.containsExactly(requestId);
		}

		@Test
		@DisplayName("먼저 들어온 요청부터 나오고, 쪽 크기대로 나눠진다")
		void orderAndPaging() {
			// given
			Long second = requestAnotherBook();
			flushAndClear();
			StaffLoanRequestSearch lending = side(StaffRequestSide.LENDING);

			// when
			Page<StaffLoanRequestSummary> firstPage = queryService.staffList(lending, 0, 1, lendingLibrarian);
			Page<StaffLoanRequestSummary> secondPage = queryService.staffList(lending, 1, 1, lendingLibrarian);

			// then
			assertThat(idsFor(lendingLibrarian, lending)).containsExactly(requestId, second);
			assertThat(firstPage.getTotalElements()).isEqualTo(2);
			assertThat(firstPage.getTotalPages()).isEqualTo(2);
			assertThat(firstPage.getContent()).extracting(StaffLoanRequestSummary::loanRequestId)
					.containsExactly(requestId);
			assertThat(secondPage.getContent()).extracting(StaffLoanRequestSummary::loanRequestId)
					.containsExactly(second);
		}
	}

	@Nested
	@DisplayName("한 줄의 내용")
	class Row {

		@Test
		@DisplayName("요청 번호, 상태, 책, 등록번호, 청구기호, 두 도서관이 나온다")
		void content() {
			StaffLoanRequestSummary row = onlyRowFor(lendingLibrarian, side(StaffRequestSide.LENDING));

			assertThat(row.requestNo()).isEqualTo("LR-20980601-000001");
			assertThat(row.status()).isEqualTo(LoanRequestStatus.REQUESTED);
			assertThat(row.title()).isEqualTo("테스트 도서 9791190000079");
			assertThat(row.barcode()).isEqualTo("EMT-FLOW-1");
			assertThat(row.callNumber()).isEqualTo("813.7-테54ㅌ");
			assertThat(row.lendingLibraryName()).isEqualTo(jeongdok.getName());
			assertThat(row.borrowingLibraryName()).isEqualTo(gangnam.getName());
			assertThat(row.requestedAt()).isNotNull();
			assertThat(row.pickupDueDate()).isNull();
		}

		@Test
		@DisplayName("이용자 이름은 요청관 사서에게만 그대로 보이고 제공관 사서에게는 가려진다")
		void patronName() {
			assertThat(onlyRowFor(borrowingLibrarian, side(StaffRequestSide.BORROWING)).patronName())
					.isEqualTo("테스트이용자");
			assertThat(onlyRowFor(lendingLibrarian, side(StaffRequestSide.LENDING)).patronName())
					.isEqualTo("테****자");
		}

		@Test
		@DisplayName("BR-10 도착한 요청에는 수령 기한이 나온다")
		void pickupDueDate() {
			ship();
			shipmentService.arrive(requestId, borrowingLibrarian);

			assertThat(onlyRowFor(borrowingLibrarian, side(StaffRequestSide.BORROWING)).pickupDueDate())
					.isEqualTo(LocalDate.of(2098, 6, 9));
		}
	}

	@Nested
	@DisplayName("다른 도서관에서 반납받은 책")
	class ReturnedHere {

		@Test
		@DisplayName("요청관도 제공관도 아닌 도서관이 반납받으면 그 도서관의 반납받은 책 목록에 나온다")
		void returnedAtThirdLibrary() {
			lendOut();
			assertThat(idsFor(otherLibrarian, side(StaffRequestSide.RETURNED_HERE))).isEmpty();

			returnService.checkIn(new CheckInLoanCommand(requestId, false, null), otherLibrarian);

			assertThat(idsFor(otherLibrarian, side(StaffRequestSide.RETURNED_HERE))).containsExactly(requestId);
			assertThat(onlyRowFor(otherLibrarian, side(StaffRequestSide.RETURNED_HERE)).patronName())
					.isEqualTo("테****자");
			// 반납됨이 아닌 상태로 거르면 나올 것이 없다
			assertThat(idsFor(otherLibrarian, side(StaffRequestSide.RETURNED_HERE, LoanRequestStatus.ON_LOAN)))
					.isEmpty();
		}

		@Test
		@DisplayName("돌려보내면 그 목록에서 빠진다")
		void goneAfterReturnShip() {
			lendOut();
			returnService.checkIn(new CheckInLoanCommand(requestId, false, null), otherLibrarian);
			returnService.returnShip(new ReturnShipLoanCommand(requestId, null, null), otherLibrarian);

			assertThat(idsFor(otherLibrarian, side(StaffRequestSide.RETURNED_HERE))).isEmpty();
		}

		@Test
		@DisplayName("요청관에서 반납받은 책은 요청관 목록에 있고, 반납받은 책 목록에는 나오지 않는다")
		void returnedAtBorrowingLibrary() {
			lendOut();
			returnService.checkIn(new CheckInLoanCommand(requestId, false, null), borrowingLibrarian);

			assertThat(idsFor(borrowingLibrarian, side(StaffRequestSide.RETURNED_HERE))).isEmpty();
			assertThat(idsFor(borrowingLibrarian, side(StaffRequestSide.BORROWING, LoanRequestStatus.RETURNED)))
					.containsExactly(requestId);
		}
	}

	@Nested
	@DisplayName("요청 번호로 찾기")
	class ByRequestNo {

		@Test
		@DisplayName("참여 도서관의 사서는 자기 도서관 요청이 아니어도 요청 번호로 찾을 수 있고, 이름은 가려진다")
		void otherLibrarianFinds() {
			StaffLoanRequestSummary row = onlyRowFor(otherLibrarian, requestNo("LR-20980601-000001"));

			assertThat(row.loanRequestId()).isEqualTo(requestId);
			assertThat(row.patronName()).isEqualTo("테****자");
		}

		@Test
		@DisplayName("요청 번호가 있으면 어느 쪽 목록인지와 상태는 보지 않는다. 앞뒤 공백도 무시한다")
		void ignoresOtherConditions() {
			StaffLoanRequestSearch search = new StaffLoanRequestSearch(
					StaffRequestSide.LENDING, LoanRequestStatus.COMPLETED, " LR-20980601-000001 ");

			assertThat(idsFor(borrowingLibrarian, search)).containsExactly(requestId);
		}

		@Test
		@DisplayName("없는 번호나 형식이 다른 번호는 빈 목록이다")
		void notFound() {
			assertThat(idsFor(otherLibrarian, requestNo("LR-20980601-999999"))).isEmpty();
			assertThat(idsFor(otherLibrarian, requestNo("아무 글자"))).isEmpty();
		}

		@Test
		@DisplayName("상호대차에 참여하지 않는 도서관의 사서에게는 찾아주지 않는다")
		void nonParticipatingLibrary() {
			entityManager.flush();
			jdbcTemplate.update("update library set interlibrary_enabled = false where id = ?", gangdong.getId());
			entityManager.clear();

			assertThat(queryService.staffList(requestNo("LR-20980601-000001"), 0, 20, otherLibrarian).getContent())
					.isEmpty();
		}
	}

	@Nested
	@DisplayName("조건과 권한")
	class Conditions {

		@Test
		@DisplayName("어느 쪽 목록인지도 요청 번호도 없으면 받지 않는다")
		void sideOrRequestNoRequired() {
			assertThatThrownBy(() -> queryService.staffList(
					new StaffLoanRequestSearch(null, LoanRequestStatus.REQUESTED, " "), 0, 20, lendingLibrarian))
					.isInstanceOf(InvalidInputException.class);
		}

		@Test
		@DisplayName("이용자는 사서용 목록을 볼 수 없다")
		void patronForbidden() {
			assertThatThrownBy(() -> queryService.staffList(side(StaffRequestSide.BORROWING), 0, 20, requester))
					.isInstanceOf(ForbiddenException.class);
		}
	}
}
