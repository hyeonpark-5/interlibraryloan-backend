package com.hyeon.interlibraryloan.domain.loanrequest.repository;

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
import com.hyeon.interlibraryloan.domain.loanrequest.entity.CancelReason;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.Loan;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequestCancellation;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequestHistory;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.Shipment;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.type.ShipmentDirection;
import com.hyeon.interlibraryloan.domain.member.entity.AppUser;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.fixture.MemberFixtures;
import com.hyeon.interlibraryloan.domain.member.repository.AppUserRepository;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.domain.member.type.UserRole;
import com.hyeon.interlibraryloan.global.common.ActorType;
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

/**
 * 요청에 딸린 기록들: 상태 이력, 배송, 대출, 취소 정보.
 */
@SpringBootTest
@Transactional
@Import(TestcontainersConfiguration.class)
class LoanRequestRecordsTest {

	private static final Instant T0 = Instant.parse("2026-11-26T01:00:00Z");

	@Autowired
	LoanRequestRepository loanRequestRepository;

	@Autowired
	LoanRequestHistoryRepository historyRepository;

	@Autowired
	ShipmentRepository shipmentRepository;

	@Autowired
	LoanRepository loanRepository;

	@Autowired
	LoanRequestCancellationRepository cancellationRepository;

	@Autowired
	CancelReasonRepository cancelReasonRepository;

	@Autowired
	LibraryRepository libraryRepository;

	@Autowired
	PatronRepository patronRepository;

	@Autowired
	AppUserRepository appUserRepository;

	@Autowired
	BibRecordRepository bibRecordRepository;

	@Autowired
	ItemRepository itemRepository;

	@Autowired
	MaterialTypeRepository materialTypeRepository;

	@Autowired
	JdbcTemplate jdbcTemplate;

	Library gangnam;
	Library jeongdok;
	Library another;
	Patron patron;
	LoanRequest loanRequest;
	AppUser librarianUser;

	@BeforeEach
	void setUp() {
		gangnam = libraryRepository.findByCode("MA").orElseThrow();
		jeongdok = libraryRepository.findByCode("MT").orElseThrow();
		another = libraryRepository.findByCode("MB").orElseThrow();
		patron = patronRepository.save(MemberFixtures.activePatron(gangnam, "MA-TEST-1"));
		BibRecord bib = bibRecordRepository.save(BookFixtures.bibRecord("9788985130691"));
		Item item = itemRepository.save(BookFixtures.availableItem(
				jeongdok, bib, materialTypeRepository.findById("GENERAL").orElseThrow(), "EMT-TEST-1"));
		loanRequest = loanRequestRepository.save(
				LoanRequest.create("LR-TEST-0001", patron, item));
		librarianUser = appUserRepository.save(AppUser.create("mt-test-librarian", UserRole.LIBRARIAN));
	}

	@Test
	@DisplayName("BR-18 상태 이력은 일어난 순서대로 읽힌다")
	void historyInOrder() {
		// given
		historyRepository.save(LoanRequestHistory.record(loanRequest, null, LoanRequestStatus.REQUESTED,
				LoanRequestAction.REQUEST, ActorType.PATRON, appUserRepository.save(
						AppUser.create("ma-test-patron", UserRole.PATRON)), null, T0));
		historyRepository.save(LoanRequestHistory.record(loanRequest, LoanRequestStatus.REQUESTED,
				LoanRequestStatus.SHIPPED, LoanRequestAction.SHIP, ActorType.LIBRARIAN, librarianUser, null,
				T0.plusSeconds(3600)));
		historyRepository.flush();

		// when
		List<LoanRequestHistory> timeline = historyRepository.findByLoanRequestIdOrderByOccurredAtAscIdAsc(
				loanRequest.getId());

		// then
		assertThat(timeline).extracting(LoanRequestHistory::getAction)
				.containsExactly(LoanRequestAction.REQUEST, LoanRequestAction.SHIP);
	}

	@Test
	@DisplayName("신청 이력만 이전 상태가 없고, 시스템 이력만 행위자 계정이 없다")
	void historyRules() {
		assertThatThrownBy(() -> LoanRequestHistory.record(loanRequest, LoanRequestStatus.REQUESTED,
				LoanRequestStatus.REQUESTED, LoanRequestAction.REQUEST, ActorType.PATRON, librarianUser, null, T0))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> LoanRequestHistory.record(loanRequest, LoanRequestStatus.REQUESTED,
				LoanRequestStatus.CANCELLED, LoanRequestAction.CANCEL, ActorType.SYSTEM, librarianUser, null, T0))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> LoanRequestHistory.record(loanRequest, LoanRequestStatus.REQUESTED,
				LoanRequestStatus.SHIPPED, LoanRequestAction.SHIP, ActorType.LIBRARIAN, null, null, T0))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	@DisplayName("발송은 제공관에서 요청관으로 가고, 보낼 때의 자료 상태를 기록한다")
	void outboundGoesFromLenderToBorrower() {
		Shipment outbound = shipmentRepository.save(Shipment.outbound(loanRequest, "1234", " 표지 모서리 접힘 ", T0));

		assertThat(outbound.getDirection()).isEqualTo(ShipmentDirection.OUTBOUND);
		assertThat(outbound.getFromLibrary().getCode()).isEqualTo("MT");
		assertThat(outbound.getToLibrary().getCode()).isEqualTo("MA");
		assertThat(outbound.getConditionNote()).isEqualTo("표지 모서리 접힘");
	}

	@Test
	@DisplayName("회송은 반납받은 다른 도서관에서 제공관으로 바로 간다")
	void returnGoesFromReturnLibraryToLender() {
		Shipment back = shipmentRepository.save(Shipment.returnToLender(loanRequest, another, "5678", null, T0));

		assertThat(back.getDirection()).isEqualTo(ShipmentDirection.RETURN);
		assertThat(back.getFromLibrary().getCode()).isEqualTo("MB");
		assertThat(back.getToLibrary().getCode()).isEqualTo("MT");
		assertThat(back.getConditionNote()).isNull();
	}

	@Test
	@DisplayName("제공관이 자기 자신에게 회송할 수는 없다")
	void cannotReturnFromLenderToItself() {
		assertThatThrownBy(() -> Shipment.returnToLender(loanRequest, jeongdok, null, null, T0))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	@DisplayName("DB는 출발 도서관과 도착 도서관이 같은 배송을 막는다")
	void dbRejectsSameLibraryShipment() {
		Shipment outbound = shipmentRepository.saveAndFlush(Shipment.outbound(loanRequest, "1234", null, T0));

		assertThatThrownBy(() -> jdbcTemplate.update(
				"update shipment set to_library_id = from_library_id where id = ?", outbound.getId()))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	@DisplayName("배송은 도착 처리를 한 번만 할 수 있고, 발송보다 이른 도착은 안 된다")
	void shipmentReceive() {
		Shipment outbound = shipmentRepository.save(Shipment.outbound(loanRequest, "1234", null, T0));

		assertThatThrownBy(() -> outbound.receive(T0.minusSeconds(1))).isInstanceOf(IllegalArgumentException.class);

		outbound.receive(T0.plusSeconds(86400));
		assertThat(outbound.getReceivedAt()).isEqualTo(T0.plusSeconds(86400));
		assertThatThrownBy(() -> outbound.receive(T0.plusSeconds(90000))).isInstanceOf(IllegalStateException.class);
	}

	@Test
	@DisplayName("DB는 같은 요청에 같은 방향 배송 두 건을 막는다")
	void oneShipmentPerDirection() {
		shipmentRepository.saveAndFlush(Shipment.outbound(loanRequest, "1111", null, T0));

		assertThatThrownBy(() -> shipmentRepository.saveAndFlush(Shipment.outbound(loanRequest, "2222", null, T0)))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	@DisplayName("대출은 요청 id를 공유하고, 반납은 다른 참여 도서관에서 한 번만 할 수 있다")
	void loanReturn() {
		// given
		Loan loan = loanRepository.saveAndFlush(Loan.checkOut(loanRequest, patron, T0, LocalDate.of(2026, 12, 10)));

		// when: 요청관도 제공관도 아닌 도서관에 반납했다
		loan.markReturned(another, T0.plusSeconds(86400));

		// then
		assertThat(loan.getLoanRequestId()).isEqualTo(loanRequest.getId());
		assertThat(loan.isReturned()).isTrue();
		assertThat(loan.getReturnedLibrary().getCode()).isEqualTo("MB");
		assertThat(loan.isReturnedAtLendingLibrary()).isFalse();
		assertThatThrownBy(() -> loan.markReturned(gangnam, T0.plusSeconds(90000)))
				.isInstanceOf(IllegalStateException.class);
	}

	@Test
	@DisplayName("제공관에 반납하면 제공관 반납으로 알아본다")
	void returnAtLendingLibrary() {
		Loan loan = loanRepository.saveAndFlush(Loan.checkOut(loanRequest, patron, T0, LocalDate.of(2026, 12, 10)));

		loan.markReturned(jeongdok, T0.plusSeconds(86400));

		assertThat(loan.isReturnedAtLendingLibrary()).isTrue();
	}

	@Test
	@DisplayName("DB는 반납받은 도서관 없이 반납 시각만 있는 대출을 막는다")
	void dbRequiresReturnedLibraryWithReturnedAt() {
		Loan loan = loanRepository.saveAndFlush(Loan.checkOut(loanRequest, patron, T0, LocalDate.of(2026, 12, 10)));

		assertThatThrownBy(() -> jdbcTemplate.update(
				"update loan set returned_at = checked_out_at where loan_request_id = ?", loan.getLoanRequestId()))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	@DisplayName("BR-05 기타 사유로 취소할 때는 도서관 간 메모가 필요하다")
	void otherReasonRequiresMemo() {
		CancelReason other = cancelReasonRepository.findById("OTHER").orElseThrow();

		assertThatThrownBy(() -> LoanRequestCancellation.of(loanRequest, other, " "))
				.isInstanceOf(IllegalArgumentException.class);

		LoanRequestCancellation saved = cancellationRepository.saveAndFlush(
				LoanRequestCancellation.of(loanRequest, other, "3층 서가 재확인 필요"));
		assertThat(saved.getLoanRequestId()).isEqualTo(loanRequest.getId());
		assertThat(saved.getCreatedAt()).isNotNull();
	}
}
