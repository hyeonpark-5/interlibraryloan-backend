package com.hyeon.interlibraryloan.domain.loanrequest.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.hyeon.interlibraryloan.TestcontainersConfiguration;
import com.hyeon.interlibraryloan.domain.book.entity.BibRecord;
import com.hyeon.interlibraryloan.domain.book.entity.Item;
import com.hyeon.interlibraryloan.domain.book.entity.MaterialType;
import com.hyeon.interlibraryloan.domain.book.fixture.BookFixtures;
import com.hyeon.interlibraryloan.domain.book.repository.BibRecordRepository;
import com.hyeon.interlibraryloan.domain.book.repository.ItemRepository;
import com.hyeon.interlibraryloan.domain.book.repository.MaterialTypeRepository;
import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.library.repository.LibraryRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.Loan;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.type.ActorRelation;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.fixture.MemberFixtures;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.global.common.Actor;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * 저장된 요청으로 관계를 계산한다. 가르는 규칙 자체는 ActorRelationResolverTest가 확인한다.
 * 여기서는 요청, 대출, 도서관에서 필요한 사실을 제대로 읽어 오는지를 본다.
 * <p>
 * 강남도서관(MA) 이용자가 정독도서관(MT) 책을 신청했다. 강동도서관(MB)은 이 요청과 상관없는 도서관이다.
 */
@SpringBootTest
@Transactional
@Import(TestcontainersConfiguration.class)
class ActorRelationServiceTest {

	static final long ANY_USER = 1L;
	static final Instant CHECKED_OUT_AT = Instant.parse("2026-12-01T01:00:00Z");

	@Autowired
	ActorRelationService service;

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
	LoanRequestRepository loanRequestRepository;

	@Autowired
	LoanRepository loanRepository;

	@Autowired
	EntityManager entityManager;

	@Autowired
	JdbcTemplate jdbcTemplate;

	Library gangnam;
	Library jeongdok;
	Library gangdong;
	Patron patron;
	LoanRequest loanRequest;

	@BeforeEach
	void setUp() {
		gangnam = libraryRepository.findByCode("MA").orElseThrow();
		jeongdok = libraryRepository.findByCode("MT").orElseThrow();
		gangdong = libraryRepository.findByCode("MB").orElseThrow();
		MaterialType general = materialTypeRepository.findById("GENERAL").orElseThrow();

		patron = patronRepository.save(MemberFixtures.activePatron(gangnam, "MA-REL-1"));
		BibRecord bib = bibRecordRepository.save(BookFixtures.bibRecord("9791190000055"));
		Item item = itemRepository.save(BookFixtures.availableItem(jeongdok, bib, general, "EMT-REL-1"));
		loanRequest = loanRequestRepository.save(LoanRequest.create("LR-TEST-REL-1", patron, item));
	}

	private Actor librarianAt(Library library) {
		return Actor.librarian(ANY_USER, library.getId());
	}

	/** 대출한 책을 그 도서관에 반납해 반납된 상태로 만든 뒤, 요청을 다시 읽는다 */
	private LoanRequest returnedAt(Library returnedLibrary) {
		Loan loan = Loan.checkOut(loanRequest, patron, CHECKED_OUT_AT, LocalDate.of(2026, 12, 16));
		loan.markReturned(returnedLibrary, CHECKED_OUT_AT.plusSeconds(86_400L * 10));
		loanRepository.saveAndFlush(loan);
		// 상태를 바꾸는 행동은 아직 없어서 직접 바꾼다
		jdbcTemplate.update("update loan_request set status = 'RETURNED', pickup_due_date = ? where id = ?",
				LocalDate.of(2026, 12, 8), loanRequest.getId());
		entityManager.clear();
		return loanRequestRepository.findById(loanRequest.getId()).orElseThrow();
	}

	@Test
	@DisplayName("신청한 이용자는 신청자, 다른 이용자는 관계 없음이다")
	void patrons() {
		Patron another = patronRepository.save(MemberFixtures.activePatron(gangnam, "MA-REL-2"));

		assertThat(service.relationOf(Actor.patron(ANY_USER, patron.getId(), gangnam.getId()), loanRequest))
				.isEqualTo(ActorRelation.REQUESTER);
		assertThat(service.relationOf(Actor.patron(ANY_USER, another.getId(), gangnam.getId()), loanRequest))
				.isEqualTo(ActorRelation.NONE);
	}

	@Test
	@DisplayName("신청자와 가족으로 묶인 이용자는 가족이고, 가족에서 빠지면 관계 없음이다")
	void family() {
		Patron family = patronRepository.save(MemberFixtures.activePatron(jeongdok, "MT-REL-FAMILY"));
		Actor familyActor = Actor.patron(ANY_USER, family.getId(), jeongdok.getId());
		jdbcTemplate.update("insert into app_user (id, login_id, role, enabled, created_at, updated_at)"
				+ " values (-901, 'rel-test-verifier', 'LIBRARIAN', true, now(), now())");
		jdbcTemplate.update("insert into staff (user_id, role, name, library_id, created_at, updated_at)"
				+ " values (-901, 'LIBRARIAN', '김사서', ?, now(), now())", gangnam.getId());
		jdbcTemplate.update("insert into family_group (id, created_at) values (-901, now())");
		entityManager.flush();
		for (Patron member : List.of(patron, family)) {
			jdbcTemplate.update("insert into family_member (patron_id, family_group_id, verified_by_user_id, joined_at)"
					+ " values (?, -901, -901, now())", member.getId());
		}

		assertThat(service.relationOf(familyActor, loanRequest)).isEqualTo(ActorRelation.FAMILY);
		assertThat(service.receiverRelationOf(family.getId(), loanRequest)).isEqualTo(ActorRelation.FAMILY);
		assertThat(service.receiverRelationOf(patron.getId(), loanRequest)).isEqualTo(ActorRelation.REQUESTER);

		jdbcTemplate.update("delete from family_member where patron_id = ?", family.getId());

		assertThat(service.relationOf(familyActor, loanRequest)).isEqualTo(ActorRelation.NONE);
	}

	@Test
	@DisplayName("요청의 요청관과 제공관을 읽어 사서의 관계를 가린다")
	void librarians() {
		assertThat(service.relationOf(librarianAt(gangnam), loanRequest)).isEqualTo(ActorRelation.BORROWING_LIBRARIAN);
		assertThat(service.relationOf(librarianAt(jeongdok), loanRequest)).isEqualTo(ActorRelation.LENDING_LIBRARIAN);
		assertThat(service.relationOf(librarianAt(gangdong), loanRequest)).isEqualTo(ActorRelation.OTHER_LIBRARIAN);
	}

	@Test
	@DisplayName("상호대차에 참여하지 않는 도서관의 사서는 관계 없음이다")
	void nonParticipatingLibrary() {
		// given: 강서도서관(MC)이 참여를 멈췄다
		Long gangseoId = jdbcTemplate.queryForObject("select id from library where code = 'MC'", Long.class);
		jdbcTemplate.update("update library set interlibrary_enabled = false where id = ?", gangseoId);

		// when, then
		assertThat(service.relationOf(Actor.librarian(ANY_USER, gangseoId), loanRequest))
				.isEqualTo(ActorRelation.NONE);
	}

	@Test
	@DisplayName("반납된 요청에서는 대출 기록의 반납 도서관을 읽어 그 도서관 사서를 반납 도서관 사서로 본다")
	void returnLibrarian() {
		// given: 요청관도 제공관도 아닌 강동도서관에 반납했다
		LoanRequest returned = returnedAt(gangdong);

		// when, then
		assertThat(service.relationOf(librarianAt(gangdong), returned)).isEqualTo(ActorRelation.RETURN_LIBRARIAN);
		assertThat(service.relationOf(librarianAt(gangnam), returned)).isEqualTo(ActorRelation.BORROWING_LIBRARIAN);
		assertThat(service.relationOf(librarianAt(jeongdok), returned)).isEqualTo(ActorRelation.LENDING_LIBRARIAN);
	}

	@Test
	@DisplayName("요청관에 반납했다면 요청관 사서가 반납 도서관 사서다")
	void returnedAtBorrowingLibrary() {
		LoanRequest returned = returnedAt(gangnam);

		assertThat(service.relationOf(librarianAt(gangnam), returned)).isEqualTo(ActorRelation.RETURN_LIBRARIAN);
	}

	@Test
	@DisplayName("스케줄러는 시스템이다")
	void system() {
		assertThat(service.relationOf(Actor.system(), loanRequest)).isEqualTo(ActorRelation.SYSTEM);
	}
}
