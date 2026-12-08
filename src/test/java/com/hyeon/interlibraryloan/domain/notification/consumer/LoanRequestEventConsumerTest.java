package com.hyeon.interlibraryloan.domain.notification.consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.hyeon.interlibraryloan.EventListenerAwait;
import com.hyeon.interlibraryloan.TestcontainersConfiguration;
import com.hyeon.interlibraryloan.domain.book.entity.BibRecord;
import com.hyeon.interlibraryloan.domain.book.entity.MaterialType;
import com.hyeon.interlibraryloan.domain.book.fixture.BookFixtures;
import com.hyeon.interlibraryloan.domain.book.repository.BibRecordRepository;
import com.hyeon.interlibraryloan.domain.book.repository.ItemRepository;
import com.hyeon.interlibraryloan.domain.book.repository.MaterialTypeRepository;
import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.library.repository.LibraryRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.service.FixedClockTestConfiguration;
import com.hyeon.interlibraryloan.domain.loanrequest.service.LoanRequestCancelService;
import com.hyeon.interlibraryloan.domain.loanrequest.service.LoanRequestService;
import com.hyeon.interlibraryloan.domain.loanrequest.service.LoanRequestShipmentService;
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
import com.hyeon.interlibraryloan.domain.notification.service.LoanRequestNotificationService;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.config.LoanRequestEventProperties;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * 도착 확인과 발송 불가 확인이 Kafka를 거쳐 알림이 되기까지.
 * <p>
 * 알림은 본래 일이 끝난 뒤에 따로 만들어진다. 그래서 알림은 조금 뒤에 나타나고, 알림을 남기지 못해도 본래 일은 그대로 남는다.
 * 사서는 알림이 고장 나도 도착 확인을 할 수 있다.
 * <p>
 * 실제로 커밋이 일어나야 이벤트가 나가므로 테스트에 트랜잭션을 걸지 않고, 끝나면 만든 데이터를 지운다.
 * 다른 테스트에서는 꺼 두는 이벤트 받는 쪽을 여기서는 켠다.
 */
@SpringBootTest(properties = "spring.kafka.listener.auto-startup=true")
@Import({TestcontainersConfiguration.class, FixedClockTestConfiguration.class})
class LoanRequestEventConsumerTest {

	static final Duration WAIT = Duration.ofSeconds(20);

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
	KafkaListenerEndpointRegistry listenerRegistry;

	@Autowired
	KafkaAdmin kafkaAdmin;

	@Autowired
	JdbcTemplate jdbcTemplate;

	@Autowired
	LoanRequestEventProperties properties;

	@MockitoSpyBean
	LoanRequestNotificationService loanRequestNotificationService;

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
		EventListenerAwait.untilCaughtUp(jdbcTemplate, listenerRegistry, kafkaAdmin, Duration.ofSeconds(30));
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

	/** 알림을 한 번에 남기는 것도 하나씩 남기는 것도 실패하게 한다 */
	private void notificationBroken() {
		willThrow(new IllegalStateException("알림 고장")).given(loanRequestNotificationService).notifyAll(any());
		willThrow(new IllegalStateException("알림 고장")).given(loanRequestNotificationService).notifyOf(any());
	}

	private List<Map<String, Object>> notifications() {
		return jdbcTemplate.queryForList(
				"select type, message, source_event_id from notification where loan_request_id = ?", requestId);
	}

	@Test
	@DisplayName("도착 확인을 하면 조금 뒤에 신청자의 알림함에 도착 알림이 한 건 생긴다")
	void arrivedNotification() {
		// given
		shipmentService.ship(new ShipLoanCommand(requestId, null, null), lendingLibrarian);

		// when
		shipmentService.arrive(requestId, borrowingLibrarian);

		// then
		await().atMost(WAIT).untilAsserted(() -> assertThat(notifications()).singleElement().satisfies(row -> {
			assertThat(row.get("type")).isEqualTo("ARRIVED");
			assertThat((String) row.get("message")).contains("강남도서관에 도착했습니다", "까지 찾아가 주세요");
			assertThat(row.get("source_event_id")).isNotNull();
		}));
	}

	@Test
	@DisplayName("발송 불가 확인을 하면 조금 뒤에 신청자의 알림함에 발송 불가 알림이 한 건 생긴다")
	void unfulfillableNotification() {
		// when
		cancelService.markUnfulfillable(
				new MarkUnfulfillableCommand(requestId, CancelReasonCode.NOT_ON_SHELF, null), lendingLibrarian);

		// then
		await().atMost(WAIT).untilAsserted(() -> assertThat(notifications()).singleElement().satisfies(row -> {
			assertThat(row.get("type")).isEqualTo("UNFULFILLABLE");
			assertThat(row.get("source_event_id")).isNotNull();
		}));
	}

	@Test
	@DisplayName("알림을 남기지 못해도 도착 확인은 그대로 남는다. 알림은 정해 둔 횟수만큼 다시 해 보고 그만둔다")
	void arriveSurvivesNotificationFailure() {
		// given: 발송까지 됐고, 알림이 고장 났다
		shipmentService.ship(new ShipLoanCommand(requestId, null, null), lendingLibrarian);
		notificationBroken();

		// when: 예외 없이 끝난다
		shipmentService.arrive(requestId, borrowingLibrarian);

		// then: 도착 확인이 한 일은 모두 남았다
		assertThat(status()).isEqualTo("ARRIVED");
		assertThat(jdbcTemplate.queryForObject("select pickup_due_date from loan_request where id = ?",
				java.sql.Date.class, requestId)).isNotNull();
		assertThat(historyRows()).isEqualTo(3);

		// then: 알림은 정해 둔 횟수만큼 해 보았고, 끝내 남지 않았다
		verify(loanRequestNotificationService, timeout(WAIT.toMillis()).times(properties.maxAttempts()))
				.notifyOf(any());
		assertThat(notifications()).isEmpty();
	}

	@Test
	@DisplayName("알림을 남기지 못해도 발송 불가 확인은 그대로 남는다")
	void markUnfulfillableSurvivesNotificationFailure() {
		// given: 알림이 고장 났다
		notificationBroken();

		// when: 예외 없이 끝난다
		cancelService.markUnfulfillable(
				new MarkUnfulfillableCommand(requestId, CancelReasonCode.NOT_ON_SHELF, null), lendingLibrarian);

		// then
		assertThat(status()).isEqualTo("UNFULFILLABLE");
		assertThat(jdbcTemplate.queryForObject(
				"select count(*) from loan_request_cancellation where loan_request_id = ?",
				Integer.class, requestId)).isEqualTo(1);
		assertThat(historyRows()).isEqualTo(2);
		verify(loanRequestNotificationService, timeout(WAIT.toMillis()).times(properties.maxAttempts()))
				.notifyOf(any());
		assertThat(notifications()).isEmpty();
	}
}
