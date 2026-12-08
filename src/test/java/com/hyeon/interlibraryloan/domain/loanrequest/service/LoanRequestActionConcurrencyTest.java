package com.hyeon.interlibraryloan.domain.loanrequest.service;

import static org.assertj.core.api.Assertions.assertThat;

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
import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestTransitionException;
import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestTransitionException.Rejection;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CancelLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CheckOutLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.RequestLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.ShipLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.type.CancelReasonCode;
import com.hyeon.interlibraryloan.domain.member.entity.AppUser;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.fixture.MemberFixtures;
import com.hyeon.interlibraryloan.domain.member.repository.AppUserRepository;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.domain.member.type.UserRole;
import com.hyeon.interlibraryloan.global.common.Actor;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaAdmin;

/**
 * 신청 뒤의 행동이 같은 요청에 동시에 들어올 때. 실제로 스레드 두 개를 한꺼번에 출발시킨다.
 * <p>
 * 모든 행동은 요청 행을 먼저 잠근다. 그래서 뒤에 온 쪽은 기다렸다가 바뀐 상태를 보고 상태머신에게 거절당해야 한다.
 * 진 쪽의 예외가 상태머신의 거절이 아니라 DB 제약 위반이나 버전 충돌이라면 잠금이 줄을 세우지 못한 것이다.
 * <p>
 * 두 스레드가 실제로 겹칠지는 실행마다 달라서 같은 테스트를 여러 번 되풀이한다.
 * 스레드마다 트랜잭션이 따로라서 테스트에 트랜잭션을 걸지 않고, 끝나면 만든 데이터를 지운다.
 */
@SpringBootTest
@Import({TestcontainersConfiguration.class, FixedClockTestConfiguration.class})
class LoanRequestActionConcurrencyTest {

	static final int REPEAT = 5;
	static final String REPEAT_NAME = "{displayName} ({currentRepetition}/{totalRepetitions})";
	static final String ISBN = "9791190000215";
	static final String BARCODE = "EMT-ACTCONC-1";

	@Autowired
	LoanRequestService requestService;

	@Autowired
	LoanRequestCancelService cancelService;

	@Autowired
	LoanRequestShipmentService shipmentService;

	@Autowired
	LoanRequestPickupService pickupService;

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
	AdjustableClock clock;

	Actor requester;
	Actor borrowingLibrarianA;
	Actor borrowingLibrarianB;
	Actor lendingLibrarianA;
	Actor lendingLibrarianB;

	Long patronId;
	Long itemId;
	Long requestId;

	@BeforeEach
	void requestLoan() {
		Library gangnam = libraryRepository.findByCode("MA").orElseThrow();
		Library jeongdok = libraryRepository.findByCode("MT").orElseThrow();
		MaterialType general = materialTypeRepository.findById("GENERAL").orElseThrow();

		AppUser account = appUserRepository.save(AppUser.create("actconc-patron", UserRole.PATRON));
		Patron patron = patronRepository.save(MemberFixtures.patronWithAccount(gangnam, "MA-ACTCONC-1", account));
		patronId = patron.getId();
		requester = Actor.patron(account.getId(), patronId, gangnam.getId());
		borrowingLibrarianA = librarianAt(gangnam, "actconc-borrowing-a");
		borrowingLibrarianB = librarianAt(gangnam, "actconc-borrowing-b");
		lendingLibrarianA = librarianAt(jeongdok, "actconc-lending-a");
		lendingLibrarianB = librarianAt(jeongdok, "actconc-lending-b");

		BibRecord bib = bibRecordRepository.save(BookFixtures.bibRecord(ISBN));
		itemId = itemRepository.save(BookFixtures.availableItem(jeongdok, bib, general, BARCODE)).getId();
		requestId = requestService.request(new RequestLoanCommand(itemId), requester).loanRequestId();
	}

	@AfterEach
	void cleanUp() {
		clock.reset();
		EventListenerAwait.untilCaughtUp(jdbcTemplate, listenerRegistry, kafkaAdmin, Duration.ofSeconds(30));
		String requests = "select r.id from loan_request r join item i on i.id = r.item_id where i.barcode = '"
				+ BARCODE + "'";
		for (String table : List.of("loan", "shipment", "loan_request_cancellation", "loan_request_history",
				"notification")) {
			jdbcTemplate.update("delete from " + table + " where loan_request_id in (" + requests + ")");
		}
		jdbcTemplate.update("delete from loan_request where id in (" + requests + ")");
		jdbcTemplate.update("delete from patron where card_number like 'MA-ACTCONC-%'");
		jdbcTemplate.update("delete from app_user where login_id like 'actconc-%'");
		jdbcTemplate.update("delete from item where barcode = ?", BARCODE);
		jdbcTemplate.update("delete from bib_record where isbn13 = ?", ISBN);
		jdbcTemplate.update("delete from loan_request_no_counter where request_date = ?",
				FixedClockTestConfiguration.TODAY);
	}

	private Actor librarianAt(Library library, String loginId) {
		AppUser account = appUserRepository.save(AppUser.create(loginId, UserRole.LIBRARIAN));
		return Actor.librarian(account.getId(), library.getId());
	}

	/** 책이 요청관에 도착한 상태까지 차례로 진행해 둔다 */
	private void shipAndArrive() {
		shipmentService.ship(new ShipLoanCommand(requestId, null, null), lendingLibrarianA);
		shipmentService.arrive(requestId, borrowingLibrarianA);
	}

	/**
	 * 두 행동을 한꺼번에 출발시킨다. 정확히 하나만 성공하고, 진 쪽은 상태머신에게
	 * "지금 상태에서는 할 수 없음"으로 거절당했는지 확인한 뒤, 이긴 쪽이 몇 번째인지 돌려준다.
	 *
	 * @return 첫 번째 행동이 이겼으면 0, 두 번째가 이겼으면 1
	 */
	private int raceAndGetWinner(Callable<Void> first, Callable<Void> second) throws Exception {
		ExecutorService pool = Executors.newFixedThreadPool(2);
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);
		List<Future<Void>> futures = new ArrayList<>();
		for (Callable<Void> action : List.of(first, second)) {
			futures.add(pool.submit(() -> {
				ready.countDown();
				start.await();
				return action.call();
			}));
		}
		ready.await(10, TimeUnit.SECONDS);
		start.countDown();

		List<Integer> winners = new ArrayList<>();
		List<Throwable> failures = new ArrayList<>();
		for (int i = 0; i < futures.size(); i++) {
			try {
				futures.get(i).get(30, TimeUnit.SECONDS);
				winners.add(i);
			} catch (ExecutionException e) {
				failures.add(e.getCause());
			}
		}
		pool.shutdown();

		assertThat(winners).as("성공한 행동은 하나뿐이어야 한다").hasSize(1);
		assertThat(failures).singleElement().satisfies(failure -> {
			assertThat(failure).isInstanceOf(LoanRequestTransitionException.class);
			assertThat(((LoanRequestTransitionException) failure).getRejection()).isEqualTo(Rejection.INVALID_STATE);
		});
		return winners.get(0);
	}

	private static Callable<Void> action(Runnable runnable) {
		return () -> {
			runnable.run();
			return null;
		};
	}

	private String requestStatus() {
		return jdbcTemplate.queryForObject("select status from loan_request where id = ?", String.class, requestId);
	}

	private String itemStatus() {
		return jdbcTemplate.queryForObject("select status from item where id = ?", String.class, itemId);
	}

	private int count(String table) {
		return jdbcTemplate.queryForObject(
				"select count(*) from " + table + " where loan_request_id = ?", Integer.class, requestId);
	}

	private int historyCount(String action) {
		return jdbcTemplate.queryForObject(
				"select count(*) from loan_request_history where loan_request_id = ? and action = ?",
				Integer.class, requestId, action);
	}

	@RepeatedTest(value = REPEAT, name = REPEAT_NAME)
	@DisplayName("이용자의 취소와 제공관 사서의 발송이 동시에 오면 한쪽만 되고, 책 상태는 이긴 쪽과 맞는다")
	void cancelVersusShip() throws Exception {
		// when
		int winner = raceAndGetWinner(
				action(() -> cancelService.cancel(
						new CancelLoanCommand(requestId, CancelReasonCode.PATRON_CANCEL, null), requester)),
				action(() -> shipmentService.ship(new ShipLoanCommand(requestId, "T-1", null), lendingLibrarianA)));

		// then
		if (winner == 0) {
			// 취소가 이겼다. 책은 서가로 돌아가고 배송 기록은 없다
			assertThat(requestStatus()).isEqualTo("CANCELLED");
			assertThat(itemStatus()).isEqualTo("AVAILABLE");
			assertThat(count("shipment")).isZero();
			assertThat(count("loan_request_cancellation")).isEqualTo(1);
			assertThat(historyCount("CANCEL")).isEqualTo(1);
			assertThat(historyCount("SHIP")).isZero();
		} else {
			// 발송이 이겼다. 책은 나갔고 취소 기록은 없다
			assertThat(requestStatus()).isEqualTo("SHIPPED");
			assertThat(itemStatus()).isEqualTo("LENT_OUT");
			assertThat(count("shipment")).isEqualTo(1);
			assertThat(count("loan_request_cancellation")).isZero();
			assertThat(historyCount("SHIP")).isEqualTo(1);
			assertThat(historyCount("CANCEL")).isZero();
		}
	}

	@RepeatedTest(value = REPEAT, name = REPEAT_NAME)
	@DisplayName("사서 두 명이 같은 요청을 동시에 발송하면 한 번만 되고, 배송 기록과 이력도 한 건이다")
	void doubleShip() throws Exception {
		// when
		raceAndGetWinner(
				action(() -> shipmentService.ship(new ShipLoanCommand(requestId, "T-A", null), lendingLibrarianA)),
				action(() -> shipmentService.ship(new ShipLoanCommand(requestId, "T-B", null), lendingLibrarianB)));

		// then
		assertThat(requestStatus()).isEqualTo("SHIPPED");
		assertThat(itemStatus()).isEqualTo("LENT_OUT");
		assertThat(count("shipment")).isEqualTo(1);
		assertThat(historyCount("SHIP")).isEqualTo(1);
	}

	@RepeatedTest(value = REPEAT, name = REPEAT_NAME)
	@DisplayName("사서 두 명이 동시에 대출 처리하면 한 번만 되고, 대출 기록과 이력도 한 건이다")
	void doubleCheckOut() throws Exception {
		// given
		shipAndArrive();

		// when
		raceAndGetWinner(
				action(() -> pickupService.checkOut(new CheckOutLoanCommand(requestId, patronId), borrowingLibrarianA)),
				action(() -> pickupService.checkOut(new CheckOutLoanCommand(requestId, patronId), borrowingLibrarianB)));

		// then
		assertThat(requestStatus()).isEqualTo("ON_LOAN");
		assertThat(count("loan")).isEqualTo(1);
		assertThat(historyCount("CHECK_OUT")).isEqualTo(1);
	}

	@RepeatedTest(value = REPEAT, name = REPEAT_NAME)
	@DisplayName("수령 기한이 지난 날 대출 처리와 미수령 처리가 동시에 오면 한쪽만 되고, 대출 기록은 이긴 쪽과 맞는다")
	void checkOutVersusExpirePickup() throws Exception {
		// given: 6월 1일 도착, 수령 기한 6월 9일. 다음 날로 옮긴다
		shipAndArrive();
		clock.moveTo(LocalDate.of(2098, 6, 10));

		// when
		int winner = raceAndGetWinner(
				action(() -> pickupService.checkOut(new CheckOutLoanCommand(requestId, patronId), borrowingLibrarianA)),
				action(() -> pickupService.expirePickup(requestId, borrowingLibrarianB)));

		// then
		if (winner == 0) {
			// 대출이 이겼다
			assertThat(requestStatus()).isEqualTo("ON_LOAN");
			assertThat(count("loan")).isEqualTo(1);
			assertThat(historyCount("CHECK_OUT")).isEqualTo(1);
			assertThat(historyCount("EXPIRE_PICKUP")).isZero();
		} else {
			// 미수령 처리가 이겼다
			assertThat(requestStatus()).isEqualTo("UNCLAIMED");
			assertThat(count("loan")).isZero();
			assertThat(historyCount("EXPIRE_PICKUP")).isEqualTo(1);
			assertThat(historyCount("CHECK_OUT")).isZero();
		}
	}
}
