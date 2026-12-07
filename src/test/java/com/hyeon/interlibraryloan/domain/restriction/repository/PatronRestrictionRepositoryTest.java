package com.hyeon.interlibraryloan.domain.restriction.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.TestcontainersConfiguration;
import com.hyeon.interlibraryloan.domain.book.entity.BibRecord;
import com.hyeon.interlibraryloan.domain.book.entity.Item;
import com.hyeon.interlibraryloan.domain.book.fixture.BookFixtures;
import com.hyeon.interlibraryloan.domain.book.repository.BibRecordRepository;
import com.hyeon.interlibraryloan.domain.book.repository.ItemRepository;
import com.hyeon.interlibraryloan.domain.book.repository.MaterialTypeRepository;
import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.library.repository.LibraryRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestRepository;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.fixture.MemberFixtures;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.domain.restriction.entity.PatronRestriction;
import com.hyeon.interlibraryloan.domain.restriction.type.RestrictionReason;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@Import(TestcontainersConfiguration.class)
class PatronRestrictionRepositoryTest {

	static final Instant NOW = Instant.parse("2026-12-02T01:00:00Z");
	static final LocalDate FIRST_DAY = LocalDate.of(2026, 12, 13);
	static final LocalDate LAST_DAY = LocalDate.of(2026, 12, 15);

	@Autowired
	PatronRestrictionRepository restrictionRepository;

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
	Library another;
	Patron patron;
	LoanRequest loanRequest;

	@BeforeEach
	void setUp() {
		gangnam = libraryRepository.findByCode("MA").orElseThrow();
		jeongdok = libraryRepository.findByCode("MT").orElseThrow();
		another = libraryRepository.findByCode("MB").orElseThrow();
		patron = patronRepository.save(MemberFixtures.activePatron(gangnam, "RES-0001"));
		BibRecord bib = bibRecordRepository.save(BookFixtures.bibRecord("9788985130691"));
		Item item = itemRepository.save(BookFixtures.availableItem(
				jeongdok, bib, materialTypeRepository.findById("GENERAL").orElseThrow(), "EMT-RES-1"));
		loanRequest = loanRequestRepository.save(LoanRequest.create("LR-RES-0001", patron, item));
	}

	private PatronRestriction savedOverdue() {
		return restrictionRepository.saveAndFlush(PatronRestriction.overdue(
				patron, jeongdok, loanRequest.getId(), FIRST_DAY, LAST_DAY, NOW));
	}

	@Test
	@DisplayName("연체 제한은 다시 읽어도 도서관, 사유, 기간, 근거 요청이 그대로다")
	void overdueRestrictionRoundTrip() {
		// given
		PatronRestriction saved = savedOverdue();
		entityManager.clear();

		// when
		PatronRestriction found = restrictionRepository.findById(saved.getId()).orElseThrow();

		// then
		assertThat(found.getPatron().getId()).isEqualTo(patron.getId());
		assertThat(found.getLibrary().getId()).isEqualTo(jeongdok.getId());
		assertThat(found.getReason()).isEqualTo(RestrictionReason.OVERDUE);
		assertThat(found.getStartsOn()).isEqualTo(FIRST_DAY);
		assertThat(found.getEndsOn()).isEqualTo(LAST_DAY);
		assertThat(found.getLoanRequestId()).isEqualTo(loanRequest.getId());
		assertThat(found.getCreatedAt()).isEqualTo(NOW);
	}

	@Test
	@DisplayName("연체 제한은 첫날부터 마지막 날까지만 걸린다")
	void overdueRestrictionActiveWithinPeriod() {
		// given
		savedOverdue();

		// when, then
		assertThat(restrictionRepository.existsActiveAtLibrary(patron.getId(), jeongdok.getId(), FIRST_DAY.minusDays(1)))
				.isFalse();
		assertThat(restrictionRepository.existsActiveAtLibrary(patron.getId(), jeongdok.getId(), FIRST_DAY)).isTrue();
		assertThat(restrictionRepository.existsActiveAtLibrary(patron.getId(), jeongdok.getId(), LAST_DAY)).isTrue();
		assertThat(restrictionRepository.existsActiveAtLibrary(patron.getId(), jeongdok.getId(), LAST_DAY.plusDays(1)))
				.isFalse();
	}

	@Test
	@DisplayName("연체 제한은 그 도서관에만 걸리고 다른 도서관과 다른 이용자에게는 걸리지 않는다")
	void overdueRestrictionOnlyAtThatLibrary() {
		// given
		savedOverdue();
		Patron other = patronRepository.save(MemberFixtures.activePatron(gangnam, "RES-0002"));

		// when, then
		assertThat(restrictionRepository.existsActiveAtLibrary(patron.getId(), another.getId(), FIRST_DAY)).isFalse();
		assertThat(restrictionRepository.existsActiveAtLibrary(other.getId(), jeongdok.getId(), FIRST_DAY)).isFalse();
	}

	@Test
	@DisplayName("미수령 제한은 사유로 찾고, 도서관에 걸린 제한으로는 잡히지 않는다")
	void unclaimedRestrictionFoundByReason() {
		// given
		restrictionRepository.saveAndFlush(PatronRestriction.unclaimed(
				patron, loanRequest.getId(), FIRST_DAY, LAST_DAY, NOW));

		// when, then
		assertThat(restrictionRepository.existsActiveByReason(patron.getId(), RestrictionReason.UNCLAIMED,
				FIRST_DAY.minusDays(1))).isFalse();
		assertThat(restrictionRepository.existsActiveByReason(patron.getId(), RestrictionReason.UNCLAIMED, FIRST_DAY))
				.isTrue();
		assertThat(restrictionRepository.existsActiveByReason(patron.getId(), RestrictionReason.UNCLAIMED, LAST_DAY))
				.isTrue();
		assertThat(restrictionRepository.existsActiveByReason(patron.getId(), RestrictionReason.UNCLAIMED,
				LAST_DAY.plusDays(1))).isFalse();
		assertThat(restrictionRepository.existsActiveByReason(patron.getId(), RestrictionReason.OVERDUE, FIRST_DAY))
				.isFalse();
		assertThat(restrictionRepository.existsActiveAtLibrary(patron.getId(), jeongdok.getId(), FIRST_DAY))
				.isFalse();
	}

	@Test
	@DisplayName("그날 걸려 있는 제한을 도서관과 함께 모두 읽는다. 먼저 풀리는 것부터 나오고 기간 밖의 것은 빠진다")
	void activeRestrictionsWithLibrary() {
		// given: 정독도서관 연체 제한(13일~15일), 모든 도서관 미수령 제한(13일~14일)
		PatronRestriction overdue = savedOverdue();
		PatronRestriction unclaimed = restrictionRepository.saveAndFlush(PatronRestriction.unclaimed(
				patron, loanRequest.getId(), FIRST_DAY, LAST_DAY.minusDays(1), NOW));
		Patron other = patronRepository.save(MemberFixtures.activePatron(gangnam, "RES-0002"));
		entityManager.clear();

		// when
		List<PatronRestriction> onFirstDay = restrictionRepository.findActiveWithLibrary(patron.getId(), FIRST_DAY);

		// then
		assertThat(onFirstDay).extracting(PatronRestriction::getId)
				.containsExactly(unclaimed.getId(), overdue.getId());
		assertThat(onFirstDay.get(0).getLibrary()).isNull();
		assertThat(onFirstDay.get(1).getLibrary().getName()).isEqualTo(jeongdok.getName());
		assertThat(restrictionRepository.findActiveWithLibrary(patron.getId(), LAST_DAY))
				.extracting(PatronRestriction::getId).containsExactly(overdue.getId());
		assertThat(restrictionRepository.findActiveWithLibrary(patron.getId(), FIRST_DAY.minusDays(1))).isEmpty();
		assertThat(restrictionRepository.findActiveWithLibrary(patron.getId(), LAST_DAY.plusDays(1))).isEmpty();
		assertThat(restrictionRepository.findActiveWithLibrary(other.getId(), FIRST_DAY)).isEmpty();
	}

	@Test
	@DisplayName("제한의 마지막 날은 사유별로 찾고, 받은 적이 없으면 비어 있다")
	void lastEndsOnByReason() {
		// given
		savedOverdue();

		// when, then
		assertThat(restrictionRepository.findLastEndsOn(patron.getId(), RestrictionReason.OVERDUE))
				.contains(LAST_DAY);
		assertThat(restrictionRepository.findLastEndsOn(patron.getId(), RestrictionReason.UNCLAIMED))
				.isEmpty();
	}

	@Test
	@DisplayName("같은 요청에서 같은 사유의 제한을 두 번 만들 수 없다")
	void oneRestrictionPerRequestAndReason() {
		// given
		savedOverdue();

		// when, then
		assertThatThrownBy(() -> jdbcTemplate.update(
				"insert into patron_restriction"
						+ " (id, patron_id, library_id, reason, starts_on, ends_on, loan_request_id, created_at)"
						+ " values (nextval('patron_restriction_seq'), ?, ?, 'OVERDUE', ?, ?, ?, now())",
				patron.getId(), jeongdok.getId(), FIRST_DAY, LAST_DAY, loanRequest.getId()))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("uk_patron_restriction_loan_request_id_reason");
	}

	@Test
	@DisplayName("도서관 없는 연체 제한은 만들 수 없다")
	void overdueNeedsLibrary() {
		// when, then
		assertThatThrownBy(() -> jdbcTemplate.update(
				"insert into patron_restriction"
						+ " (id, patron_id, library_id, reason, starts_on, ends_on, loan_request_id, created_at)"
						+ " values (nextval('patron_restriction_seq'), ?, null, 'OVERDUE', ?, ?, ?, now())",
				patron.getId(), FIRST_DAY, LAST_DAY, loanRequest.getId()))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ck_patron_restriction_scope");
	}

	@Test
	@DisplayName("도서관 있는 미수령 제한은 만들 수 없다")
	void unclaimedHasNoLibrary() {
		// when, then
		assertThatThrownBy(() -> jdbcTemplate.update(
				"insert into patron_restriction"
						+ " (id, patron_id, library_id, reason, starts_on, ends_on, loan_request_id, created_at)"
						+ " values (nextval('patron_restriction_seq'), ?, ?, 'UNCLAIMED', ?, ?, ?, now())",
				patron.getId(), jeongdok.getId(), FIRST_DAY, LAST_DAY, loanRequest.getId()))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ck_patron_restriction_scope");
	}

	@Test
	@DisplayName("마지막 날이 첫날보다 앞선 제한은 만들 수 없다")
	void periodMustNotBeReversed() {
		// when, then
		assertThatThrownBy(() -> jdbcTemplate.update(
				"insert into patron_restriction"
						+ " (id, patron_id, library_id, reason, starts_on, ends_on, loan_request_id, created_at)"
						+ " values (nextval('patron_restriction_seq'), ?, ?, 'OVERDUE', ?, ?, ?, now())",
				patron.getId(), jeongdok.getId(), LAST_DAY, FIRST_DAY, loanRequest.getId()))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ck_patron_restriction_period");
		assertThatThrownBy(() -> PatronRestriction.overdue(
				patron, jeongdok, loanRequest.getId(), LAST_DAY, FIRST_DAY, NOW))
				.isInstanceOf(IllegalArgumentException.class);
	}
}
