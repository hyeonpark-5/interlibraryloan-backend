package com.hyeon.interlibraryloan.loanrequest.domain.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.TestcontainersConfiguration;
import com.hyeon.interlibraryloan.book.domain.entity.BibRecord;
import com.hyeon.interlibraryloan.book.domain.entity.Item;
import com.hyeon.interlibraryloan.book.domain.fixture.BookFixtures;
import com.hyeon.interlibraryloan.book.domain.repository.BibRecordRepository;
import com.hyeon.interlibraryloan.book.domain.repository.ItemRepository;
import com.hyeon.interlibraryloan.book.domain.repository.MaterialTypeRepository;
import com.hyeon.interlibraryloan.common.type.ActorType;
import com.hyeon.interlibraryloan.library.domain.entity.Library;
import com.hyeon.interlibraryloan.library.domain.repository.LibraryRepository;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.CancelReason;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.Loan;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.LoanRequest;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.LoanRequestCancellation;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.LoanRequestHistory;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.Shipment;
import com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestAction;
import com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.loanrequest.domain.type.ShipmentDirection;
import com.hyeon.interlibraryloan.member.domain.entity.AppUser;
import com.hyeon.interlibraryloan.member.domain.entity.Patron;
import com.hyeon.interlibraryloan.member.domain.fixture.MemberFixtures;
import com.hyeon.interlibraryloan.member.domain.repository.AppUserRepository;
import com.hyeon.interlibraryloan.member.domain.repository.PatronRepository;
import com.hyeon.interlibraryloan.member.domain.type.UserRole;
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

	Patron patron;
	LoanRequest loanRequest;
	AppUser librarianUser;

	@BeforeEach
	void setUp() {
		Library gangnam = libraryRepository.findByCode("MA").orElseThrow();
		Library jeongdok = libraryRepository.findByCode("MT").orElseThrow();
		patron = patronRepository.save(MemberFixtures.activePatron(gangnam, "MA-TEST-1"));
		BibRecord bib = bibRecordRepository.save(BookFixtures.bibRecord("9788985130691"));
		Item item = itemRepository.save(BookFixtures.availableItem(
				jeongdok, bib, materialTypeRepository.findById("GENERAL").orElseThrow(), "EMT-TEST-1"));
		loanRequest = loanRequestRepository.save(
				LoanRequest.create("LR-TEST-0001", patron, item, LocalDate.of(2026, 11, 29)));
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
	@DisplayName("배송은 도착 처리를 한 번만 할 수 있고, 발송보다 이른 도착은 안 된다")
	void shipmentReceive() {
		Shipment outbound = shipmentRepository.save(Shipment.send(loanRequest, ShipmentDirection.OUTBOUND, "1234", T0));

		assertThatThrownBy(() -> outbound.receive(T0.minusSeconds(1))).isInstanceOf(IllegalArgumentException.class);

		outbound.receive(T0.plusSeconds(86400));
		assertThat(outbound.getReceivedAt()).isEqualTo(T0.plusSeconds(86400));
		assertThatThrownBy(() -> outbound.receive(T0.plusSeconds(90000))).isInstanceOf(IllegalStateException.class);
	}

	@Test
	@DisplayName("DB는 같은 요청에 같은 방향 배송 두 건을 막는다")
	void oneShipmentPerDirection() {
		shipmentRepository.saveAndFlush(Shipment.send(loanRequest, ShipmentDirection.OUTBOUND, "1111", T0));

		assertThatThrownBy(() -> shipmentRepository.saveAndFlush(
				Shipment.send(loanRequest, ShipmentDirection.OUTBOUND, "2222", T0)))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	@DisplayName("대출은 요청 id를 공유하고, 반납은 한 번만 할 수 있다")
	void loanReturn() {
		// given
		Loan loan = loanRepository.saveAndFlush(Loan.checkOut(loanRequest, patron, T0, LocalDate.of(2026, 12, 10)));

		// when
		loan.markReturned(T0.plusSeconds(86400));

		// then
		assertThat(loan.getLoanRequestId()).isEqualTo(loanRequest.getId());
		assertThat(loan.isReturned()).isTrue();
		assertThatThrownBy(() -> loan.markReturned(T0.plusSeconds(90000))).isInstanceOf(IllegalStateException.class);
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
