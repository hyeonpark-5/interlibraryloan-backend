package com.hyeon.interlibraryloan.domain.loanrequest.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.domain.book.entity.BibRecord;
import com.hyeon.interlibraryloan.domain.book.entity.Item;
import com.hyeon.interlibraryloan.domain.book.entity.MaterialType;
import com.hyeon.interlibraryloan.domain.book.fixture.BookFixtures;
import com.hyeon.interlibraryloan.domain.book.type.ItemStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.request.StaffItemSearch;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.StaffItemSummary;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CancelLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.ShipLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.type.CancelReasonCode;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import com.hyeon.interlibraryloan.global.exception.InvalidInputException;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;

/**
 * 사서의 자료 찾기. 실제 DB에서 찾아, 그 책에 걸린 진행 중인 요청이 함께 나오는지 본다.
 * <p>
 * 강남도서관(MA) 이용자가 정독도서관(MT) 책 EMT-FLOW-1을 신청해 둔 상태에서 시작한다.
 * 강동도서관(MB)은 이 요청과 상관없는 참여 도서관이다.
 */
class StaffItemQueryServiceTest extends LoanRequestFlowTestSupport {

	static final String BARCODE = "EMT-FLOW-1";

	@Autowired
	StaffItemQueryService service;

	@Autowired
	LoanRequestCancelService cancelService;

	@Autowired
	LoanRequestShipmentService shipmentService;

	private static StaffItemSearch barcode(String barcode) {
		return new StaffItemSearch(barcode, null);
	}

	private static StaffItemSearch keyword(String keyword) {
		return new StaffItemSearch(null, keyword);
	}

	/** DB에 쓴 뒤 그 사서가 새로 찾은 결과 */
	private List<StaffItemSummary> rowsFor(Actor librarian, StaffItemSearch search) {
		flushAndClear();
		return service.search(search, 0, 20, librarian).getContent();
	}

	private Item anotherItem(BibRecord bib, com.hyeon.interlibraryloan.domain.library.entity.Library library,
			String barcode) {
		MaterialType general = materialTypeRepository.findById("GENERAL").orElseThrow();
		return itemRepository.save(BookFixtures.availableItem(library, bib, general, barcode));
	}

	@Nested
	@DisplayName("등록번호로 찾기")
	class ByBarcode {

		@Test
		@DisplayName("다른 도서관 사서도 등록번호로 책을 찾고, 그 책에 걸린 진행 중인 요청을 본다")
		void findsItemWithActiveRequest() {
			List<StaffItemSummary> rows = rowsFor(otherLibrarian, barcode(BARCODE));

			assertThat(rows).singleElement().satisfies(row -> {
				assertThat(row.itemId()).isEqualTo(item.getId());
				assertThat(row.barcode()).isEqualTo(BARCODE);
				assertThat(row.libraryName()).isEqualTo(jeongdok.getName());
				assertThat(row.title()).isEqualTo("테스트 도서 9791190000079");
				assertThat(row.author()).isEqualTo("테스트 저자");
				assertThat(row.callNumber()).isEqualTo("813.7-테54ㅌ");
				assertThat(row.shelfLocation()).isEqualTo("종합자료실");
				assertThat(row.status()).isEqualTo(ItemStatus.RESERVED);
				assertThat(row.activeRequest().loanRequestId()).isEqualTo(requestId);
				assertThat(row.activeRequest().requestNo()).isEqualTo("LR-20980601-000001");
				assertThat(row.activeRequest().status()).isEqualTo(LoanRequestStatus.REQUESTED);
			});
		}

		@Test
		@DisplayName("요청이 진행되면 자료 상태와 요청 상태가 따라 바뀐다")
		void followsProgress() {
			shipmentService.ship(new ShipLoanCommand(requestId, null, null), lendingLibrarian);

			assertThat(rowsFor(borrowingLibrarian, barcode(BARCODE))).singleElement().satisfies(row -> {
				assertThat(row.status()).isEqualTo(ItemStatus.LENT_OUT);
				assertThat(row.activeRequest().status()).isEqualTo(LoanRequestStatus.SHIPPED);
			});
		}

		@Test
		@DisplayName("BR-04 요청이 끝나면 책은 나오지만 진행 중인 요청은 없다")
		void noActiveRequestAfterEnd() {
			cancelService.cancel(new CancelLoanCommand(requestId, CancelReasonCode.PATRON_CANCEL, null), requester);

			assertThat(rowsFor(lendingLibrarian, barcode(BARCODE))).singleElement().satisfies(row -> {
				assertThat(row.status()).isEqualTo(ItemStatus.AVAILABLE);
				assertThat(row.activeRequest()).isNull();
			});
		}

		@Test
		@DisplayName("등록번호가 같은 자료가 여러 도서관에 있으면 도서관 이름 순서로 모두 나온다")
		void sameBarcodeInTwoLibraries() {
			BibRecord other = bibRecordRepository.save(BookFixtures.bibRecord("9791190000048"));
			Item gangdongItem = anotherItem(other, gangdong, BARCODE);

			List<StaffItemSummary> rows = rowsFor(otherLibrarian, barcode(BARCODE));

			assertThat(rows).extracting(StaffItemSummary::itemId)
					.containsExactlyInAnyOrder(item.getId(), gangdongItem.getId());
			assertThat(rows).extracting(StaffItemSummary::libraryName).isSorted();
			assertThat(rows).filteredOn(row -> row.itemId().equals(gangdongItem.getId()))
					.singleElement().satisfies(row -> assertThat(row.activeRequest()).isNull());
		}

		@Test
		@DisplayName("앞뒤 공백은 무시하고, 없는 등록번호는 빈 결과다")
		void trimAndNotFound() {
			assertThat(rowsFor(otherLibrarian, barcode(" " + BARCODE + " "))).hasSize(1);
			assertThat(rowsFor(otherLibrarian, barcode("EMT-NONE-9"))).isEmpty();
			// 일부만 같아서는 찾지 않는다
			assertThat(rowsFor(otherLibrarian, barcode("EMT-FLOW"))).isEmpty();
		}

		@Test
		@DisplayName("등록번호가 있으면 검색어는 보지 않는다")
		void barcodeWins() {
			assertThat(rowsFor(otherLibrarian, new StaffItemSearch(BARCODE, "없는 말"))).hasSize(1);
		}
	}

	@Nested
	@DisplayName("검색어로 찾기")
	class ByKeyword {

		@Test
		@DisplayName("우리 도서관의 자료를 제목이나 저자로 찾는다")
		void findsOwnItems() {
			assertThat(rowsFor(lendingLibrarian, keyword("테스트 도서")))
					.extracting(StaffItemSummary::itemId).containsExactly(item.getId());
			assertThat(rowsFor(lendingLibrarian, keyword("저자")))
					.extracting(StaffItemSummary::itemId).containsExactly(item.getId());
		}

		@Test
		@DisplayName("다른 도서관의 자료는 검색어로 찾지 않는다")
		void notOtherLibraries() {
			assertThat(rowsFor(borrowingLibrarian, keyword("테스트 도서"))).isEmpty();
			assertThat(rowsFor(otherLibrarian, keyword("테스트 도서"))).isEmpty();
		}

		@Test
		@DisplayName("같은 책이 여러 권이면 권마다 한 줄씩 나오고, 쪽 크기대로 나눠진다")
		void copiesAndPaging() {
			// given
			BibRecord bib = bibRecordRepository.findByIsbn13("9791190000079").orElseThrow();
			Item second = anotherItem(bib, jeongdok, "EMT-FLOW-2");
			flushAndClear();

			// when
			Page<StaffItemSummary> all = service.search(keyword("테스트 도서"), 0, 20, lendingLibrarian);
			Page<StaffItemSummary> firstPage = service.search(keyword("테스트 도서"), 0, 1, lendingLibrarian);

			// then
			assertThat(all.getContent()).extracting(StaffItemSummary::itemId)
					.containsExactly(item.getId(), second.getId());
			assertThat(all.getContent().get(0).activeRequest()).isNotNull();
			assertThat(all.getContent().get(1).activeRequest()).isNull();
			assertThat(firstPage.getTotalElements()).isEqualTo(2);
			assertThat(firstPage.getTotalPages()).isEqualTo(2);
			assertThat(firstPage.getContent()).hasSize(1);
		}

		@Test
		@DisplayName("검색어가 두 글자보다 짧으면 받지 않는다")
		void tooShort() {
			assertThatThrownBy(() -> service.search(keyword("테"), 0, 20, lendingLibrarian))
					.isInstanceOf(InvalidInputException.class);
		}
	}

	@Nested
	@DisplayName("조건과 권한")
	class Conditions {

		@Test
		@DisplayName("등록번호도 검색어도 없으면 받지 않는다")
		void conditionRequired() {
			assertThatThrownBy(() -> service.search(new StaffItemSearch(" ", null), 0, 20, lendingLibrarian))
					.isInstanceOf(InvalidInputException.class);
			assertThatThrownBy(() -> service.search(new StaffItemSearch(null, "  "), 0, 20, lendingLibrarian))
					.isInstanceOf(InvalidInputException.class);
		}

		@Test
		@DisplayName("이용자는 사서용 자료 찾기를 쓸 수 없다")
		void patronForbidden() {
			assertThatThrownBy(() -> service.search(barcode(BARCODE), 0, 20, requester))
					.isInstanceOf(ForbiddenException.class);
		}
	}
}
