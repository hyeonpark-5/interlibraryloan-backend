package com.hyeon.interlibraryloan.loanrequest.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.TestcontainersConfiguration;
import com.hyeon.interlibraryloan.book.domain.entity.BibRecord;
import com.hyeon.interlibraryloan.book.domain.entity.Item;
import com.hyeon.interlibraryloan.book.domain.entity.MaterialType;
import com.hyeon.interlibraryloan.book.domain.fixture.BookFixtures;
import com.hyeon.interlibraryloan.book.domain.repository.BibRecordRepository;
import com.hyeon.interlibraryloan.book.domain.repository.ItemRepository;
import com.hyeon.interlibraryloan.book.domain.repository.MaterialTypeRepository;
import com.hyeon.interlibraryloan.common.vo.Actor;
import com.hyeon.interlibraryloan.library.domain.entity.Library;
import com.hyeon.interlibraryloan.library.domain.repository.LibraryRepository;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.LoanRequest;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.LoanRequestHistory;
import com.hyeon.interlibraryloan.loanrequest.domain.exception.LoanRequestTransitionException;
import com.hyeon.interlibraryloan.loanrequest.domain.exception.LoanRequestTransitionException.Rejection;
import com.hyeon.interlibraryloan.loanrequest.domain.repository.LoanRequestHistoryRepository;
import com.hyeon.interlibraryloan.loanrequest.domain.repository.LoanRequestRepository;
import com.hyeon.interlibraryloan.member.domain.entity.AppUser;
import com.hyeon.interlibraryloan.member.domain.entity.Patron;
import com.hyeon.interlibraryloan.member.domain.fixture.MemberFixtures;
import com.hyeon.interlibraryloan.member.domain.repository.AppUserRepository;
import com.hyeon.interlibraryloan.member.domain.repository.PatronRepository;
import com.hyeon.interlibraryloan.member.domain.type.UserRole;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

/**
 * 신청 이후 흐름을 다루는 서비스 테스트의 공통 준비.
 * <p>
 * 강남도서관(MA) 이용자가 정독도서관(MT) 책을 신청해 둔 상태에서 시작한다.
 * 강동도서관(MB)은 이 요청과 상관없는 도서관이다. 오늘은 {@link FixedClockTestConfiguration}으로 고정한다.
 */
@SpringBootTest
@Transactional
@Import({TestcontainersConfiguration.class, FixedClockTestConfiguration.class})
abstract class LoanRequestFlowTestSupport {

	@Autowired
	protected LoanRequestService requestService;

	@Autowired
	protected LibraryRepository libraryRepository;

	@Autowired
	protected AppUserRepository appUserRepository;

	@Autowired
	protected PatronRepository patronRepository;

	@Autowired
	protected BibRecordRepository bibRecordRepository;

	@Autowired
	protected ItemRepository itemRepository;

	@Autowired
	protected MaterialTypeRepository materialTypeRepository;

	@Autowired
	protected LoanRequestRepository loanRequestRepository;

	@Autowired
	protected LoanRequestHistoryRepository historyRepository;

	@Autowired
	protected EntityManager entityManager;

	@Autowired
	protected AdjustableClock clock;

	protected Library gangnam;
	protected Library jeongdok;
	protected Library gangdong;
	protected Patron patron;
	protected Item item;
	protected Long requestId;

	protected Actor requester;
	protected Actor borrowingLibrarian;
	protected Actor lendingLibrarian;
	protected Actor otherLibrarian;

	@BeforeEach
	void requestLoan() {
		gangnam = libraryRepository.findByCode("MA").orElseThrow();
		jeongdok = libraryRepository.findByCode("MT").orElseThrow();
		gangdong = libraryRepository.findByCode("MB").orElseThrow();
		MaterialType general = materialTypeRepository.findById("GENERAL").orElseThrow();

		AppUser account = appUserRepository.save(AppUser.create("flow-test-patron", UserRole.PATRON));
		patron = patronRepository.save(MemberFixtures.patronWithAccount(gangnam, "MA-FLOW-1", account));
		requester = Actor.patron(account.getId(), patron.getId(), gangnam.getId());
		borrowingLibrarian = librarianAt(gangnam, "flow-test-borrowing");
		lendingLibrarian = librarianAt(jeongdok, "flow-test-lending");
		otherLibrarian = librarianAt(gangdong, "flow-test-other");

		BibRecord bib = bibRecordRepository.save(BookFixtures.bibRecord("9791190000079"));
		item = itemRepository.save(BookFixtures.availableItem(jeongdok, bib, general, "EMT-FLOW-1"));
		requestId = requestService.request(new RequestLoanCommand(item.getId()), requester).loanRequestId();
	}

	@AfterEach
	void resetClock() {
		clock.reset();
	}

	protected Actor librarianAt(Library library, String loginId) {
		AppUser account = appUserRepository.save(AppUser.create(loginId, UserRole.LIBRARIAN));
		return Actor.librarian(account.getId(), library.getId());
	}

	/** DB에 쓰고, 다시 읽을 때 DB 값을 보도록 비운다 */
	protected void flushAndClear() {
		entityManager.flush();
		entityManager.clear();
	}

	protected LoanRequest reloadedRequest() {
		return loanRequestRepository.findById(requestId).orElseThrow();
	}

	protected Item reloadedItem() {
		return itemRepository.findById(item.getId()).orElseThrow();
	}

	protected List<LoanRequestHistory> history() {
		return historyRepository.findByLoanRequestIdOrderByOccurredAtAscIdAsc(requestId);
	}

	protected void assertRejected(ThrowingCallable action, Rejection rejection) {
		assertThatThrownBy(action).isInstanceOfSatisfying(LoanRequestTransitionException.class,
				e -> assertThat(e.getRejection()).isEqualTo(rejection));
	}
}
