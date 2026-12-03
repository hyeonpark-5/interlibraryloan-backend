package com.hyeon.interlibraryloan.domain.loanrequest.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willThrow;

import com.hyeon.interlibraryloan.TestcontainersConfiguration;
import com.hyeon.interlibraryloan.domain.book.entity.BibRecord;
import com.hyeon.interlibraryloan.domain.book.entity.MaterialType;
import com.hyeon.interlibraryloan.domain.book.fixture.BookFixtures;
import com.hyeon.interlibraryloan.domain.book.repository.BibRecordRepository;
import com.hyeon.interlibraryloan.domain.book.repository.ItemRepository;
import com.hyeon.interlibraryloan.domain.book.repository.MaterialTypeRepository;
import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.library.repository.LibraryRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.MarkUnfulfillableCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.RequestLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.ShipLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.type.CancelReasonCode;
import com.hyeon.interlibraryloan.domain.member.entity.AppUser;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.fixture.MemberFixtures;
import com.hyeon.interlibraryloan.domain.member.repository.AppUserRepository;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.domain.member.type.UserRole;
import com.hyeon.interlibraryloan.domain.notification.service.NotificationService;
import com.hyeon.interlibraryloan.global.common.Actor;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * 알림을 남기지 못할 때 본래 일이 어떻게 되는지.
 * <p>
 * 지금은 알림을 도착 확인이나 발송 불가 확인과 같은 트랜잭션에서 남긴다. 그래서 알림이 실패하면 본래 일도 되돌려진다.
 * 사서는 책을 받았는데도 도착 확인을 하지 못한다. 이 테스트는 그 약점을 그대로 적어 둔 것이다.
 * 알림을 요청 밖으로 떼어 내면 이 테스트의 기대가 "본래 일은 성공한다"로 바뀌어야 한다.
 * <p>
 * 되돌려지는 것을 보려면 실제로 커밋과 롤백이 일어나야 해서 테스트에 트랜잭션을 걸지 않고, 끝나면 만든 데이터를 지운다.
 */
@SpringBootTest
@Import({TestcontainersConfiguration.class, FixedClockTestConfiguration.class})
class LoanRequestNotificationFailureTest {

	static final String ISBN = "9791190000222";
	static final String BARCODE = "EMT-NOTIFAIL-1";

	@Autowired
	LoanRequestService requestService;

	@Autowired
	LoanRequestShipmentService shipmentService;

	@Autowired
	LoanRequestCancelService cancelService;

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
	JdbcTemplate jdbcTemplate;

	@MockitoBean
	NotificationService notificationService;

	Actor borrowingLibrarian;
	Actor lendingLibrarian;
	Long requestId;

	@BeforeEach
	void requestLoan() {
		Library gangnam = libraryRepository.findByCode("MA").orElseThrow();
		Library jeongdok = libraryRepository.findByCode("MT").orElseThrow();
		MaterialType general = materialTypeRepository.findById("GENERAL").orElseThrow();

		AppUser account = appUserRepository.save(AppUser.create("notifail-patron", UserRole.PATRON));
		Patron patron = patronRepository.save(MemberFixtures.patronWithAccount(gangnam, "MA-NOTIFAIL-1", account));
		Actor requester = Actor.patron(account.getId(), patron.getId(), gangnam.getId());
		borrowingLibrarian = librarianAt(gangnam, "notifail-borrowing");
		lendingLibrarian = librarianAt(jeongdok, "notifail-lending");

		BibRecord bib = bibRecordRepository.save(BookFixtures.bibRecord(ISBN));
		Long itemId = itemRepository.save(BookFixtures.availableItem(jeongdok, bib, general, BARCODE)).getId();
		requestId = requestService.request(new RequestLoanCommand(itemId), requester).loanRequestId();
	}

	@AfterEach
	void cleanUp() {
		String requests = "select r.id from loan_request r join item i on i.id = r.item_id where i.barcode = '"
				+ BARCODE + "'";
		for (String table : List.of("loan", "shipment", "loan_request_cancellation", "loan_request_history",
				"notification")) {
			jdbcTemplate.update("delete from " + table + " where loan_request_id in (" + requests + ")");
		}
		jdbcTemplate.update("delete from loan_request where id in (" + requests + ")");
		jdbcTemplate.update("delete from patron where card_number like 'MA-NOTIFAIL-%'");
		jdbcTemplate.update("delete from app_user where login_id like 'notifail-%'");
		jdbcTemplate.update("delete from item where barcode = ?", BARCODE);
		jdbcTemplate.update("delete from bib_record where isbn13 = ?", ISBN);
		jdbcTemplate.update("delete from loan_request_no_counter where request_date = ?",
				FixedClockTestConfiguration.TODAY);
	}

	private Actor librarianAt(Library library, String loginId) {
		AppUser account = appUserRepository.save(AppUser.create(loginId, UserRole.LIBRARIAN));
		return Actor.librarian(account.getId(), library.getId());
	}

	private String status() {
		return jdbcTemplate.queryForObject("select status from loan_request where id = ?", String.class, requestId);
	}

	private int historyRows() {
		return jdbcTemplate.queryForObject(
				"select count(*) from loan_request_history where loan_request_id = ?", Integer.class, requestId);
	}

	@Test
	@DisplayName("도착 알림을 남기지 못하면 도착 확인도 되돌려진다. 요청은 발송된 상태로 남고 수령 기한도 정해지지 않는다")
	void arriveRolledBack() {
		// given: 발송까지 됐고, 알림이 고장 났다
		shipmentService.ship(new ShipLoanCommand(requestId, null, null), lendingLibrarian);
		willThrow(new IllegalStateException("알림 고장")).given(notificationService)
				.notifyArrived(any(), any(), any(), any(), any());

		// when
		assertThatThrownBy(() -> shipmentService.arrive(requestId, borrowingLibrarian))
				.isInstanceOf(IllegalStateException.class);

		// then: 도착 확인이 한 일이 하나도 남지 않았다
		assertThat(status()).isEqualTo("SHIPPED");
		assertThat(jdbcTemplate.queryForObject("select pickup_due_date from loan_request where id = ?",
				java.sql.Date.class, requestId)).isNull();
		assertThat(jdbcTemplate.queryForObject(
				"select count(*) from shipment where loan_request_id = ? and received_at is not null",
				Integer.class, requestId)).isZero();
		assertThat(historyRows()).isEqualTo(2);
	}

	@Test
	@DisplayName("발송 불가 알림을 남기지 못하면 발송 불가 확인도 되돌려진다. 요청은 신청된 상태로 남고 사유도 기록되지 않는다")
	void markUnfulfillableRolledBack() {
		// given: 알림이 고장 났다
		willThrow(new IllegalStateException("알림 고장")).given(notificationService)
				.notifyUnfulfillable(any(), any(), any());

		// when
		assertThatThrownBy(() -> cancelService.markUnfulfillable(
				new MarkUnfulfillableCommand(requestId, CancelReasonCode.NOT_ON_SHELF, null), lendingLibrarian))
				.isInstanceOf(IllegalStateException.class);

		// then
		assertThat(status()).isEqualTo("REQUESTED");
		assertThat(jdbcTemplate.queryForObject(
				"select count(*) from loan_request_cancellation where loan_request_id = ?",
				Integer.class, requestId)).isZero();
		assertThat(historyRows()).isEqualTo(1);
	}
}
