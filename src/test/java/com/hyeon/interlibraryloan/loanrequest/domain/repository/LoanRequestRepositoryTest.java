package com.hyeon.interlibraryloan.loanrequest.domain.repository;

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
import com.hyeon.interlibraryloan.library.domain.entity.Library;
import com.hyeon.interlibraryloan.library.domain.repository.LibraryRepository;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.LoanRequest;
import com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.member.domain.entity.Patron;
import com.hyeon.interlibraryloan.member.domain.fixture.MemberFixtures;
import com.hyeon.interlibraryloan.member.domain.repository.PatronRepository;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * 상호대차 요청 저장과 DB 규칙. 강남도서관 이용자가 정독도서관 책을 신청하는 상황을 기본으로 쓴다.
 */
@SpringBootTest
@Transactional
@Import(TestcontainersConfiguration.class)
class LoanRequestRepositoryTest {

	private static final LocalDate PICKUP_DUE = LocalDate.of(2026, 12, 4);

	@Autowired
	LoanRequestRepository loanRequestRepository;

	@Autowired
	LibraryRepository libraryRepository;

	@Autowired
	PatronRepository patronRepository;

	@Autowired
	BibRecordRepository bibRecordRepository;

	@Autowired
	ItemRepository itemRepository;

	@Autowired
	MaterialTypeRepository materialTypeRepository;

	@Autowired
	EntityManager entityManager;

	@Autowired
	JdbcTemplate jdbcTemplate;

	Library gangnam;
	Library jeongdok;
	Patron patron;
	BibRecord bib;
	Item jeongdokCopy1;
	Item jeongdokCopy2;

	@BeforeEach
	void setUp() {
		gangnam = libraryRepository.findByCode("MA").orElseThrow();
		jeongdok = libraryRepository.findByCode("MT").orElseThrow();
		MaterialType general = materialTypeRepository.findById("GENERAL").orElseThrow();

		patron = patronRepository.save(MemberFixtures.activePatron(gangnam, "MA-TEST-1"));
		bib = bibRecordRepository.save(BookFixtures.bibRecord("9788985130691"));
		jeongdokCopy1 = itemRepository.save(BookFixtures.availableItem(jeongdok, bib, general, "EMT-TEST-1"));
		jeongdokCopy2 = itemRepository.save(BookFixtures.availableItem(jeongdok, bib, general, "EMT-TEST-2"));
	}

	private LoanRequest request(String requestNo, Patron requester, Item item) {
		return LoanRequest.create(requestNo, requester, item);
	}

	@Test
	@DisplayName("요청을 저장하고 다시 읽으면 요청관은 이용자 도서관, 제공관과 서지는 배정 자료에서 온 값이다")
	void saveAndFind() {
		// given
		loanRequestRepository.save(request("LR-TEST-0001", patron, jeongdokCopy1));
		entityManager.flush();
		entityManager.clear();

		// when
		LoanRequest found = loanRequestRepository.findByRequestNo("LR-TEST-0001").orElseThrow();

		// then
		assertThat(found.getBorrowingLibrary().getCode()).isEqualTo("MA");
		assertThat(found.getLendingLibrary().getCode()).isEqualTo("MT");
		assertThat(found.getBibRecord().getIsbn13()).isEqualTo("9788985130691");
		assertThat(found.getItem().getBarcode()).isEqualTo("EMT-TEST-1");
		assertThat(found.getStatus()).isEqualTo(LoanRequestStatus.REQUESTED);
		assertThat(found.getPickupDueDate()).isNull();
		assertThat(found.getVersion()).isZero();
	}

	@Test
	@DisplayName("자기 도서관 자료는 상호대차로 신청할 수 없다")
	void cannotRequestOwnLibraryItem() {
		MaterialType general = materialTypeRepository.findById("GENERAL").orElseThrow();
		Item gangnamCopy = itemRepository.save(BookFixtures.availableItem(gangnam, bib, general, "EMA-TEST-1"));

		assertThatThrownBy(() -> request("LR-TEST-0002", patron, gangnamCopy))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	@DisplayName("BR-04 DB는 같은 자료에 진행 중인 요청 두 개를 막고, 앞의 요청이 끝나면 허용한다")
	void oneActiveRequestPerItem() {
		// given: 다른 이용자 두 명이 같은 자료를 노린다
		Patron another = patronRepository.save(MemberFixtures.activePatron(gangnam, "MA-TEST-2"));
		loanRequestRepository.saveAndFlush(request("LR-TEST-0003", patron, jeongdokCopy1));

		// when, then: 진행 중이면 막힌다
		assertThatThrownBy(() -> loanRequestRepository.saveAndFlush(request("LR-TEST-0004", another, jeongdokCopy1)))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	@DisplayName("BR-04 앞의 요청이 취소되면 같은 자료로 새 요청을 만들 수 있다")
	void itemReusableAfterCancel() {
		// given
		Patron another = patronRepository.save(MemberFixtures.activePatron(gangnam, "MA-TEST-2"));
		LoanRequest first = loanRequestRepository.saveAndFlush(request("LR-TEST-0005", patron, jeongdokCopy1));
		jdbcTemplate.update("update loan_request set status = 'CANCELLED' where id = ?", first.getId());

		// when
		LoanRequest second = loanRequestRepository.saveAndFlush(request("LR-TEST-0006", another, jeongdokCopy1));

		// then
		assertThat(second.getId()).isNotNull();
	}

	@Test
	@DisplayName("BR-20 DB는 같은 이용자가 같은 서지를 진행 중으로 두 번 신청하는 것을 막는다")
	void oneActiveRequestPerPatronAndBib() {
		loanRequestRepository.saveAndFlush(request("LR-TEST-0007", patron, jeongdokCopy1));

		// 다른 권이라도 같은 서지면 막힌다
		assertThatThrownBy(() -> loanRequestRepository.saveAndFlush(request("LR-TEST-0008", patron, jeongdokCopy2)))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	@DisplayName("BR-20 발송 불가 확인된 건을 취소하기 전에는 같은 도서관의 다른 권으로 다시 신청할 수 없다")
	void unfulfillableBlocksRerequestUntilCancelled() {
		// given: 1권이 서가에 없어 발송 불가 확인됐다
		LoanRequest first = loanRequestRepository.saveAndFlush(request("LR-TEST-0012", patron, jeongdokCopy1));
		jdbcTemplate.update("update loan_request set status = 'UNFULFILLABLE' where id = ?", first.getId());

		// when, then: 취소 전에는 2권으로 재신청이 막힌다
		assertThatThrownBy(() -> loanRequestRepository.saveAndFlush(request("LR-TEST-0013", patron, jeongdokCopy2)))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	@DisplayName("BR-20 발송 불가 확인된 건을 취소하면 다른 권으로 다시 신청할 수 있다")
	void rerequestAfterUnfulfillableCancelled() {
		// given
		LoanRequest first = loanRequestRepository.saveAndFlush(request("LR-TEST-0014", patron, jeongdokCopy1));
		jdbcTemplate.update("update loan_request set status = 'CANCELLED' where id = ?", first.getId());

		// when
		LoanRequest again = loanRequestRepository.saveAndFlush(request("LR-TEST-0015", patron, jeongdokCopy2));

		// then
		assertThat(again.getId()).isNotNull();
	}

	@Test
	@DisplayName("BR-20 반납한 뒤에는 같은 서지를 다시 신청할 수 있다")
	void patronCanRequestAgainAfterReturn() {
		// given: 앞의 요청이 반납까지 끝났다
		LoanRequest first = loanRequestRepository.saveAndFlush(request("LR-TEST-0009", patron, jeongdokCopy1));
		jdbcTemplate.update("update loan_request set status = 'RETURNED', pickup_due_date = ? where id = ?",
				PICKUP_DUE, first.getId());

		// when
		LoanRequest again = loanRequestRepository.saveAndFlush(request("LR-TEST-0010", patron, jeongdokCopy2));

		// then
		assertThat(again.getId()).isNotNull();
	}

	@Test
	@DisplayName("DB는 수령 기한 없이 도착 상태가 되는 것을 막는다")
	void arrivedRequiresPickupDueDate() {
		LoanRequest saved = loanRequestRepository.saveAndFlush(request("LR-TEST-0011", patron, jeongdokCopy1));

		assertThatThrownBy(() -> jdbcTemplate.update(
				"update loan_request set status = 'ARRIVED' where id = ?", saved.getId()))
				.isInstanceOf(DataIntegrityViolationException.class);
	}
}
