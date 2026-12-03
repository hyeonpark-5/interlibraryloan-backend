package com.hyeon.interlibraryloan.domain.book.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.TestcontainersConfiguration;
import com.hyeon.interlibraryloan.domain.book.dto.response.BookDetail;
import com.hyeon.interlibraryloan.domain.book.dto.response.BookSummary;
import com.hyeon.interlibraryloan.domain.book.entity.BibRecord;
import com.hyeon.interlibraryloan.domain.book.entity.Item;
import com.hyeon.interlibraryloan.domain.book.entity.MaterialType;
import com.hyeon.interlibraryloan.domain.book.repository.BibRecordRepository;
import com.hyeon.interlibraryloan.domain.book.repository.ItemRepository;
import com.hyeon.interlibraryloan.domain.book.repository.MaterialTypeRepository;
import com.hyeon.interlibraryloan.domain.book.type.ItemStatus;
import com.hyeon.interlibraryloan.domain.book.vo.Isbn;
import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.library.repository.LibraryRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestBlockedException;
import com.hyeon.interlibraryloan.domain.loanrequest.service.FixedClockTestConfiguration;
import com.hyeon.interlibraryloan.domain.loanrequest.service.LoanRequestService;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.RequestLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.type.RequestBlockReason;
import com.hyeon.interlibraryloan.domain.member.entity.AppUser;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.fixture.MemberFixtures;
import com.hyeon.interlibraryloan.domain.member.repository.AppUserRepository;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.domain.member.type.UserRole;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import com.hyeon.interlibraryloan.global.exception.InvalidInputException;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.transaction.annotation.Transactional;

/**
 * 이용자의 책 찾기. 실제 DB에서 검색하고, 소장 자료마다 신청할 수 있는지를 본다.
 * <p>
 * 강남도서관(MA) 이용자가 찾는다. 책 세 권을 넣어 둔다.
 * <ul>
 *   <li>"달빛 정원의 고양이" (한여름): 정독(MT) 두 권, 강동(MB) 한 권, 강남(MA) 한 권</li>
 *   <li>"Spring 100% 활용" (김자바): 정독 참고자료 한 권</li>
 *   <li>"달팽이 식당" (이가을): 소장 자료 없음</li>
 * </ul>
 */
@SpringBootTest
@Transactional
@Import({TestcontainersConfiguration.class, FixedClockTestConfiguration.class})
class BookQueryServiceTest {

	@Autowired
	BookQueryService service;

	@Autowired
	LoanRequestService loanRequestService;

	@Autowired
	LibraryRepository libraryRepository;

	@Autowired
	BibRecordRepository bibRecordRepository;

	@Autowired
	ItemRepository itemRepository;

	@Autowired
	MaterialTypeRepository materialTypeRepository;

	@Autowired
	AppUserRepository appUserRepository;

	@Autowired
	PatronRepository patronRepository;

	@Autowired
	EntityManager entityManager;

	Library gangnam;
	Library jeongdok;
	Library gangdong;
	MaterialType general;

	BibRecord catBook;
	BibRecord springBook;
	BibRecord snailBook;

	Item jeongdokCopy1;
	Item jeongdokCopy2;
	Item gangdongCopy;
	Item gangnamCopy;
	Item referenceCopy;

	Actor patronActor;

	@BeforeEach
	void setUp() {
		gangnam = libraryRepository.findByCode("MA").orElseThrow();
		jeongdok = libraryRepository.findByCode("MT").orElseThrow();
		gangdong = libraryRepository.findByCode("MB").orElseThrow();
		general = materialTypeRepository.findById("GENERAL").orElseThrow();
		MaterialType reference = materialTypeRepository.findById("REFERENCE").orElseThrow();

		catBook = book("9791190000079", "달빛 정원의 고양이", "한여름");
		springBook = book("9791190000048", "Spring 100% 활용", "김자바");
		snailBook = book("9791190000208", "달팽이 식당", "이가을");

		jeongdokCopy1 = item(jeongdok, catBook, general, "EMT-BOOK-1", ItemStatus.AVAILABLE);
		jeongdokCopy2 = item(jeongdok, catBook, general, "EMT-BOOK-2", ItemStatus.AVAILABLE);
		gangdongCopy = item(gangdong, catBook, general, "EMB-BOOK-1", ItemStatus.AVAILABLE);
		gangnamCopy = item(gangnam, catBook, general, "EMA-BOOK-1", ItemStatus.AVAILABLE);
		referenceCopy = item(jeongdok, springBook, reference, "EMT-BOOK-3", ItemStatus.AVAILABLE);

		AppUser account = appUserRepository.save(AppUser.create("book-test-patron", UserRole.PATRON));
		Patron patron = patronRepository.save(MemberFixtures.patronWithAccount(gangnam, "MA-BOOK-1", account));
		patronActor = Actor.patron(account.getId(), patron.getId(), gangnam.getId());
		flushAndClear();
	}

	private BibRecord book(String isbn, String title, String author) {
		return bibRecordRepository.save(BibRecord.builder()
				.isbn(Isbn.parse(isbn))
				.title(title)
				.author(author)
				.publisher("테스트 출판사")
				.publishedYear((short) 2021)
				.kdc("813.7")
				.build());
	}

	private Item item(Library library, BibRecord bib, MaterialType type, String barcode, ItemStatus status) {
		return itemRepository.save(Item.builder()
				.library(library)
				.bibRecord(bib)
				.barcode(barcode)
				.callNumber("813.7-테54ㅌ")
				.shelfLocation("종합자료실")
				.materialType(type)
				.status(status)
				.interlibraryLendable(true)
				.build());
	}

	private void flushAndClear() {
		entityManager.flush();
		entityManager.clear();
	}

	private List<String> titles(String keyword) {
		return service.search(keyword, 0, 20).getContent().stream().map(BookSummary::title).toList();
	}

	private BookDetail.Holding holding(BookDetail detail, Item item) {
		return detail.holdings().stream()
				.filter(holding -> holding.itemId().equals(item.getId()))
				.findFirst().orElseThrow();
	}

	private static List<String> codes(BookDetail.Holding holding) {
		return holding.blockReasons().stream().map(BookDetail.BlockReason::code).toList();
	}

	@Nested
	@DisplayName("검색")
	class Search {

		@Test
		@DisplayName("제목에 검색어가 들어 있는 책을 제목 순서로 찾는다")
		void byTitle() {
			assertThat(titles("고양이")).containsExactly("달빛 정원의 고양이");
			assertThat(titles("달빛")).containsExactly("달빛 정원의 고양이");
			assertThat(titles("식당")).containsExactly("달팽이 식당");
			assertThat(titles("없는 책")).isEmpty();
		}

		@Test
		@DisplayName("저자에 검색어가 들어 있어도 찾는다")
		void byAuthor() {
			assertThat(titles("한여름")).containsExactly("달빛 정원의 고양이");
			assertThat(titles("가을")).containsExactly("달팽이 식당");
		}

		@Test
		@DisplayName("제목 끝과 저자 앞에 걸친 말로는 찾아지지 않는다")
		void doesNotMatchAcrossTitleAndAuthor() {
			// 달빛 정원의 고양이 / 한여름: 제목 끝 글자와 저자 첫 글자를 이은 말
			assertThat(titles("이한")).isEmpty();
			assertThat(titles("고양이한여름")).isEmpty();
		}

		@Test
		@DisplayName("저자가 없는 책도 제목으로 찾는다")
		void bookWithoutAuthor() {
			book("9791190000024", "지은이 모를 옛이야기", null);
			flushAndClear();

			assertThat(titles("옛이야기")).containsExactly("지은이 모를 옛이야기");
		}

		@Test
		@DisplayName("띄어쓰기가 든 검색어는 이어진 글자 수와 상관없이 같은 결과를 낸다")
		void keywordWithSpace() {
			// 이어진 글자가 세 자 미만: 전체를 읽는 쪽
			assertThat(titles("이 식당")).containsExactly("달팽이 식당");
			assertThat(titles("의 고")).containsExactly("달빛 정원의 고양이");
			// 이어진 글자가 세 자 이상: 인덱스를 쓰는 쪽
			assertThat(titles("달팽이 식")).containsExactly("달팽이 식당");
			assertThat(titles("달팽이식당")).isEmpty();
		}

		@Test
		@DisplayName("영문은 대소문자를 가리지 않고, 앞뒤 공백은 무시한다")
		void caseInsensitive() {
			assertThat(titles("spring")).containsExactly("Spring 100% 활용");
			assertThat(titles("  SPRING  ")).containsExactly("Spring 100% 활용");
		}

		@Test
		@DisplayName("검색어의 %와 _는 글자 그대로 찾는다. 모든 책이 나오지 않는다")
		void wildcardsAreLiteral() {
			assertThat(titles("0%")).containsExactly("Spring 100% 활용");
			assertThat(titles("%%")).isEmpty();
			assertThat(titles("__")).isEmpty();
		}

		@ParameterizedTest
		@ValueSource(strings = {"", " ", "달", " 달 "})
		@DisplayName("검색어가 두 글자보다 짧으면 받지 않는다")
		void tooShort(String keyword) {
			assertThatThrownBy(() -> service.search(keyword, 0, 20)).isInstanceOf(InvalidInputException.class);
		}

		@Test
		@DisplayName("한 줄에 책 정보와 소장 도서관 수, 내줄 수 있는 자료 수가 나온다")
		void summaryCounts() {
			BookSummary cat = service.search("고양이", 0, 20).getContent().get(0);
			BookSummary spring = service.search("spring", 0, 20).getContent().get(0);
			BookSummary snail = service.search("식당", 0, 20).getContent().get(0);

			assertThat(cat.bibRecordId()).isEqualTo(catBook.getId());
			assertThat(cat.author()).isEqualTo("한여름");
			assertThat(cat.publisher()).isEqualTo("테스트 출판사");
			assertThat(cat.publishedYear()).isEqualTo((short) 2021);
			// 정독, 강동, 강남 세 곳에 네 권
			assertThat(cat.holdingLibraryCount()).isEqualTo(3);
			assertThat(cat.requestableItemCount()).isEqualTo(4);
			// 참고자료는 가지고는 있지만 내줄 수 없다
			assertThat(spring.holdingLibraryCount()).isEqualTo(1);
			assertThat(spring.requestableItemCount()).isZero();
			assertThat(snail.holdingLibraryCount()).isZero();
			assertThat(snail.requestableItemCount()).isZero();
		}

		@Test
		@DisplayName("제목 순서로 나오고, 쪽 크기대로 나눠진다")
		void orderAndPaging() {
			// given: "달빛"이 들어간 책을 한 권 더 넣어 두 권이 걸리게 한다
			book("9791190000215", "달빛 아래 산책", "박겨울");
			flushAndClear();

			Page<BookSummary> first = service.search("달빛", 0, 1);
			Page<BookSummary> second = service.search("달빛", 1, 1);

			assertThat(first.getTotalElements()).isEqualTo(2);
			assertThat(first.getTotalPages()).isEqualTo(2);
			assertThat(first.getContent()).extracting(BookSummary::title).containsExactly("달빛 아래 산책");
			assertThat(second.getContent()).extracting(BookSummary::title).containsExactly("달빛 정원의 고양이");
		}
	}

	@Nested
	@DisplayName("상세")
	class Detail {

		@Test
		@DisplayName("책 정보와 소장 자료가 나오고, 다른 도서관의 자료는 신청할 수 있다")
		void requestableHoldings() {
			BookDetail detail = service.detail(catBook.getId(), patronActor);

			assertThat(detail.title()).isEqualTo("달빛 정원의 고양이");
			assertThat(detail.isbn13()).isEqualTo("9791190000079");
			assertThat(detail.holdings()).hasSize(4);
			BookDetail.Holding copy = holding(detail, jeongdokCopy1);
			assertThat(copy.libraryName()).isEqualTo(jeongdok.getName());
			assertThat(copy.callNumber()).isEqualTo("813.7-테54ㅌ");
			assertThat(copy.shelfLocation()).isEqualTo("종합자료실");
			assertThat(copy.requestable()).isTrue();
			assertThat(copy.blockReasons()).isEmpty();
			assertThat(holding(detail, gangdongCopy).requestable()).isTrue();
		}

		@Test
		@DisplayName("내 소속 도서관의 자료는 신청할 수 없고, 이유와 안내 문구가 나온다")
		void ownLibrary() {
			BookDetail.Holding own = holding(service.detail(catBook.getId(), patronActor), gangnamCopy);

			assertThat(own.requestable()).isFalse();
			assertThat(codes(own)).containsExactly("SAME_LIBRARY");
			assertThat(own.blockReasons().get(0).message()).isEqualTo("소속 도서관의 자료는 상호대차로 신청할 수 없습니다");
		}

		@Test
		@DisplayName("신청할 수 있는 자료가 먼저 나온다")
		void requestableFirst() {
			BookDetail detail = service.detail(catBook.getId(), patronActor);

			assertThat(detail.holdings()).extracting(BookDetail.Holding::requestable)
					.containsExactly(true, true, true, false);
			assertThat(detail.holdings().get(3).itemId()).isEqualTo(gangnamCopy.getId());
		}

		@Test
		@DisplayName("BR-01 참고자료는 신청할 수 없다")
		void referenceMaterial() {
			BookDetail.Holding reference = holding(service.detail(springBook.getId(), patronActor), referenceCopy);

			assertThat(reference.requestable()).isFalse();
			assertThat(codes(reference)).containsExactly("ITEM_MATERIAL_TYPE_NOT_ALLOWED");
		}

		@Test
		@DisplayName("BR-20 한 권을 신청하면 그 자료는 배정됨으로, 같은 책의 다른 자료는 같은 책 진행 중으로 막힌다")
		void afterRequesting() {
			loanRequestService.request(new RequestLoanCommand(jeongdokCopy1.getId()), patronActor);
			flushAndClear();

			BookDetail detail = service.detail(catBook.getId(), patronActor);

			assertThat(codes(holding(detail, jeongdokCopy1)))
					.containsExactlyInAnyOrder("SAME_BIB_IN_PROGRESS", "ITEM_NOT_AVAILABLE");
			assertThat(codes(holding(detail, jeongdokCopy2))).containsExactly("SAME_BIB_IN_PROGRESS");
			assertThat(codes(holding(detail, gangdongCopy))).containsExactly("SAME_BIB_IN_PROGRESS");
			assertThat(detail.holdings()).noneMatch(BookDetail.Holding::requestable);
		}

		@Test
		@DisplayName("화면에서 신청할 수 있다고 나온 자료는 실제로 신청되고, 막힌 자료는 같은 이유로 거절된다")
		void sameRuleAsRequest() {
			BookDetail detail = service.detail(catBook.getId(), patronActor);
			BookDetail.Holding blocked = holding(detail, gangnamCopy);
			BookDetail.Holding open = holding(detail, gangdongCopy);

			// 막힌 자료: 화면에 나온 이유와 신청이 거절된 이유가 같다
			assertThatThrownBy(() -> loanRequestService.request(new RequestLoanCommand(blocked.itemId()), patronActor))
					.isInstanceOfSatisfying(LoanRequestBlockedException.class, e -> assertThat(e.getReasons())
							.extracting(RequestBlockReason::name)
							.containsExactlyInAnyOrderElementsOf(codes(blocked)));

			// 열린 자료: 신청된다
			assertThat(loanRequestService.request(new RequestLoanCommand(open.itemId()), patronActor).loanRequestId())
					.isNotNull();
		}

		@Test
		@DisplayName("제적됐거나 분실된 자료는 보여주지 않는다")
		void goneItemsHidden() {
			item(jeongdok, snailBook, general, "EMT-BOOK-8", ItemStatus.WITHDRAWN);
			item(gangdong, snailBook, general, "EMB-BOOK-9", ItemStatus.LOST);
			Item damaged = item(gangdong, snailBook, general, "EMB-BOOK-7", ItemStatus.DAMAGED);
			flushAndClear();

			BookDetail detail = service.detail(snailBook.getId(), patronActor);

			assertThat(detail.holdings()).extracting(BookDetail.Holding::itemId).containsExactly(damaged.getId());
			assertThat(codes(detail.holdings().get(0))).containsExactly("ITEM_NOT_AVAILABLE");
			assertThat(service.search("식당", 0, 20).getContent().get(0).holdingLibraryCount()).isEqualTo(1);
		}

		@Test
		@DisplayName("소장 자료가 없는 책은 자료 목록이 비어 있다")
		void noHoldings() {
			assertThat(service.detail(snailBook.getId(), patronActor).holdings()).isEmpty();
		}

		@Test
		@DisplayName("없는 책은 볼 수 없다")
		void notFound() {
			assertThatThrownBy(() -> service.detail(catBook.getId() + 100_000, patronActor))
					.isInstanceOf(NotFoundException.class);
		}

		@Test
		@DisplayName("사서는 이용자용 상세를 볼 수 없다")
		void librarianForbidden() {
			AppUser account = appUserRepository.save(AppUser.create("book-test-librarian", UserRole.LIBRARIAN));
			Actor librarian = Actor.librarian(account.getId(), jeongdok.getId());

			assertThatThrownBy(() -> service.detail(catBook.getId(), librarian))
					.isInstanceOf(ForbiddenException.class);
		}
	}
}
