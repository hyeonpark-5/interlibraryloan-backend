package com.hyeon.interlibraryloan.domain.loanrequest.service;

import static com.hyeon.interlibraryloan.domain.loanrequest.service.FixedClockTestConfiguration.NOW;
import static com.hyeon.interlibraryloan.domain.loanrequest.service.FixedClockTestConfiguration.TODAY;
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
import com.hyeon.interlibraryloan.domain.loanrequest.entity.Loan;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequestHistory;
import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestBlockedException;
import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestTransitionException;
import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestTransitionException.Rejection;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestHistoryRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.RequestLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.type.RequestBlockReason;
import com.hyeon.interlibraryloan.domain.loanrequest.vo.RequestNo;
import com.hyeon.interlibraryloan.domain.member.entity.AppUser;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.fixture.MemberFixtures;
import com.hyeon.interlibraryloan.domain.member.repository.AppUserRepository;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.domain.member.type.UserRole;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.ActorType;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * 상호대차 신청 흐름. 강남도서관(MA) 이용자가 정독도서관(MT) 책을 신청하는 상황을 기본으로 쓴다.
 * 오늘은 {@link FixedClockTestConfiguration}으로 고정한다.
 */
@SpringBootTest
@Transactional
@Import({TestcontainersConfiguration.class, FixedClockTestConfiguration.class})
class LoanRequestServiceTest {

	@Autowired
	LoanRequestService service;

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
	LoanRequestHistoryRepository historyRepository;

	@Autowired
	LoanRepository loanRepository;

	@Autowired
	EntityManager entityManager;

	@Autowired
	JdbcTemplate jdbcTemplate;

	Library gangnam;
	Library jeongdok;
	MaterialType general;
	AppUser account;
	Patron patron;
	Actor actor;
	BibRecord bib;
	Item copy1;
	Item copy2;

	@BeforeEach
	void setUp() {
		gangnam = libraryRepository.findByCode("MA").orElseThrow();
		jeongdok = libraryRepository.findByCode("MT").orElseThrow();
		general = materialTypeRepository.findById("GENERAL").orElseThrow();

		account = appUserRepository.save(AppUser.create("svc-test-patron", UserRole.PATRON));
		patron = patronRepository.save(MemberFixtures.patronWithAccount(gangnam, "MA-SVC-1", account));
		actor = Actor.patron(account.getId(), patron.getId(), gangnam.getId());

		bib = bibRecordRepository.save(BookFixtures.bibRecord("9791190000017"));
		copy1 = itemRepository.save(BookFixtures.availableItem(jeongdok, bib, general, "EMT-SVC-1"));
		copy2 = itemRepository.save(BookFixtures.availableItem(jeongdok, bib, general, "EMT-SVC-2"));
	}

	private RequestedLoan request(Item item) {
		return service.request(new RequestLoanCommand(item.getId()), actor);
	}

	private Item itemAt(Library library, String isbn, String barcode) {
		BibRecord other = bibRecordRepository.save(BookFixtures.bibRecord(isbn));
		return itemRepository.save(BookFixtures.availableItem(library, other, general, barcode));
	}

	/**
	 * 정독도서관의 copy1을 대출 중인 상태로 만든다. 연체는 대출 중인 요청에서만 따지므로 상태까지 맞춘다.
	 * 발송, 도착, 대출 행동을 거치지 않고 필요한 값만 직접 넣는다.
	 */
	private void onLoanAtJeongdok(Instant checkedOutAt, LocalDate dueDate) {
		LoanRequest earlier = loanRequestRepository.save(LoanRequest.create("LR-TEST-SVC-1", patron, copy1));
		loanRepository.saveAndFlush(Loan.checkOut(earlier, patron, checkedOutAt, dueDate));
		jdbcTemplate.update("update loan_request set status = 'ON_LOAN', pickup_due_date = ? where id = ?",
				dueDate.minusDays(15), earlier.getId());
		entityManager.clear();
	}

	private Set<RequestBlockReason> blockedReasons(Item item) {
		try {
			request(item);
		} catch (LoanRequestBlockedException e) {
			return e.getReasons();
		}
		throw new AssertionError("차단되어야 하는데 신청되었습니다");
	}

	@Test
	@DisplayName("FR-01 신청하면 그날 번호로 요청이 만들어지고, 고른 자료가 배정되고, 신청 이력이 남는다")
	void request() {
		// when
		RequestedLoan result = request(copy1);
		entityManager.flush();
		entityManager.clear();

		// then: 요청
		assertThat(result.requestNo()).isEqualTo(new RequestNo("LR-20980601-000001"));
		LoanRequest saved = loanRequestRepository.findById(result.loanRequestId()).orElseThrow();
		assertThat(saved.getRequestNo()).isEqualTo("LR-20980601-000001");
		assertThat(saved.getStatus()).isEqualTo(LoanRequestStatus.REQUESTED);
		assertThat(saved.getBorrowingLibrary().getCode()).isEqualTo("MA");
		assertThat(saved.getLendingLibrary().getCode()).isEqualTo("MT");
		assertThat(saved.getItem().getId()).isEqualTo(copy1.getId());

		// then: 자료 배정
		assertThat(itemRepository.findById(copy1.getId()).orElseThrow().getStatus()).isEqualTo(ItemStatus.RESERVED);
		assertThat(itemRepository.findById(copy2.getId()).orElseThrow().getStatus()).isEqualTo(ItemStatus.AVAILABLE);

		// then: 신청 이력 한 행
		List<LoanRequestHistory> history = historyRepository.findByLoanRequestIdOrderByOccurredAtAscIdAsc(saved.getId());
		assertThat(history).singleElement().satisfies(row -> {
			assertThat(row.getFromStatus()).isNull();
			assertThat(row.getToStatus()).isEqualTo(LoanRequestStatus.REQUESTED);
			assertThat(row.getAction()).isEqualTo(LoanRequestAction.REQUEST);
			assertThat(row.getActorType()).isEqualTo(ActorType.PATRON);
			assertThat(row.getActorUser().getId()).isEqualTo(account.getId());
			assertThat(row.getOccurredAt()).isEqualTo(NOW);
		});
	}

	@Test
	@DisplayName("BR-20 차단된 신청은 요청도 자료 배정도 남기지 않고, 요청 번호도 쓰지 않는다")
	void blockedLeavesNothing() {
		// given: 같은 책을 이미 신청해 두었다
		request(copy1);

		// when: 같은 책의 다른 권을 신청한다
		Set<RequestBlockReason> reasons = blockedReasons(copy2);

		// then
		assertThat(reasons).containsExactly(RequestBlockReason.SAME_BIB_IN_PROGRESS);
		assertThat(loanRequestRepository.countByPatronIdAndStatusIn(patron.getId(),
				LoanRequestStatus.patronActiveStatuses())).isEqualTo(1);
		assertThat(itemRepository.findById(copy2.getId()).orElseThrow().getStatus()).isEqualTo(ItemStatus.AVAILABLE);

		// then: 차단된 신청이 번호를 쓰지 않았으므로 다음 신청은 2번이다
		Item otherBook = itemAt(jeongdok, "9791190000024", "EMT-SVC-3");
		assertThat(request(otherBook).requestNo().sequence()).isEqualTo(2);
	}

	@Test
	@DisplayName("BR-01 이미 다른 신청에 배정된 자료는 신청할 수 없다")
	void itemAlreadyReserved() {
		// given: 다른 이용자가 먼저 copy1을 신청했다
		AppUser otherAccount = appUserRepository.save(AppUser.create("svc-test-other", UserRole.PATRON));
		Patron other = patronRepository.save(MemberFixtures.patronWithAccount(gangnam, "MA-SVC-2", otherAccount));
		service.request(new RequestLoanCommand(copy1.getId()),
				Actor.patron(otherAccount.getId(), other.getId(), gangnam.getId()));

		// when, then
		assertThat(blockedReasons(copy1)).containsExactly(RequestBlockReason.ITEM_NOT_AVAILABLE);
	}

	@Test
	@DisplayName("BR-02 진행 중 한도는 이용자 소속 도서관(요청관) 정책을 따른다")
	void activeLimitFromBorrowingPolicy() {
		// given: 강남도서관의 한도를 1건으로 낮추고 한 건을 신청해 두었다. 제공관 한도는 그대로 5건이다
		jdbcTemplate.update("update library_policy set max_active_requests = 1 where library_id = ?", gangnam.getId());
		request(copy1);
		Item otherBook = itemAt(jeongdok, "9791190000024", "EMT-SVC-3");

		// when, then
		assertThat(blockedReasons(otherBook)).containsExactly(RequestBlockReason.ACTIVE_LIMIT_REACHED);
	}

	@Test
	@DisplayName("BR-02 연체 제한은 연체 도서가 속한 도서관에만 걸리고, 다른 도서관 자료는 신청할 수 있다")
	void overdueOnlyAtThatLibrary() {
		// given: 정독도서관에서 빌린 책의 반납예정일이 어제였고 아직 반납하지 않았다
		onLoanAtJeongdok(NOW.minusSeconds(86_400L * 16), TODAY.minusDays(1));
		Item jeongdokBook = itemAt(jeongdok, "9791190000024", "EMT-SVC-3");
		Library gangdong = libraryRepository.findByCode("MB").orElseThrow();
		Item gangdongBook = itemAt(gangdong, "9791190000031", "EMB-SVC-1");

		// when, then: 정독도서관 자료는 막히고
		assertThat(blockedReasons(jeongdokBook)).containsExactly(RequestBlockReason.OVERDUE_AT_LENDING_LIBRARY);

		// when, then: 다른 도서관 자료는 신청된다
		assertThat(request(gangdongBook).requestNo().sequence()).isEqualTo(1);
	}

	@Test
	@DisplayName("BR-02 반납예정일 당일은 아직 연체가 아니다")
	void dueTodayIsNotOverdue() {
		// given: 반납예정일이 오늘이다
		onLoanAtJeongdok(NOW.minusSeconds(86_400L * 15), TODAY);
		Item jeongdokBook = itemAt(jeongdok, "9791190000024", "EMT-SVC-3");

		// when, then
		assertThat(request(jeongdokBook).requestNo().sequence()).isEqualTo(1);
	}

	@Test
	@DisplayName("소속 도서관 자료는 요청을 만들기 전에 사전 차단으로 막는다")
	void sameLibraryIsBlocked() {
		Item gangnamCopy = itemRepository.save(BookFixtures.availableItem(gangnam, bib, general, "EMA-SVC-1"));

		assertThat(blockedReasons(gangnamCopy)).containsExactly(RequestBlockReason.SAME_LIBRARY);
	}

	@Test
	@DisplayName("사서는 이용자 대신 신청할 수 없다")
	void librarianCannotRequest() {
		Actor librarian = Actor.librarian(account.getId(), gangnam.getId());

		assertThatThrownBy(() -> service.request(new RequestLoanCommand(copy1.getId()), librarian))
				.isInstanceOfSatisfying(LoanRequestTransitionException.class,
						e -> assertThat(e.getRejection()).isEqualTo(Rejection.NOT_PERMITTED));
	}

	@Test
	@DisplayName("다른 사람의 계정으로는 그 이용자의 신청을 할 수 없다")
	void otherAccountCannotRequest() {
		AppUser stranger = appUserRepository.save(AppUser.create("svc-test-stranger", UserRole.PATRON));
		Actor impostor = Actor.patron(stranger.getId(), patron.getId(), gangnam.getId());

		assertThatThrownBy(() -> service.request(new RequestLoanCommand(copy1.getId()), impostor))
				.isInstanceOfSatisfying(LoanRequestTransitionException.class,
						e -> assertThat(e.getRejection()).isEqualTo(Rejection.NOT_PERMITTED));
	}

	@Test
	@DisplayName("없는 자료는 신청할 수 없다")
	void unknownItem() {
		assertThatThrownBy(() -> service.request(new RequestLoanCommand(-1L), actor))
				.isInstanceOf(NotFoundException.class);
	}
}
