package com.hyeon.interlibraryloan.domain.loanrequest.service;

import static com.hyeon.interlibraryloan.domain.loanrequest.service.FixedClockTestConfiguration.TODAY;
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
import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestBlockedException;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.RequestLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.type.RequestBlockReason;
import com.hyeon.interlibraryloan.domain.member.entity.AppUser;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.fixture.MemberFixtures;
import com.hyeon.interlibraryloan.domain.member.repository.AppUserRepository;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.domain.member.type.UserRole;
import com.hyeon.interlibraryloan.global.common.Actor;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 동시에 들어온 신청. 각 신청이 실제로 커밋되어야 잠금을 확인할 수 있으므로 테스트 트랜잭션을 쓰지 않는다.
 * 만든 데이터는 끝나면 지운다. 테스트 데이터는 이름에 CONC를 붙여 구분한다.
 */
@SpringBootTest
@Import({TestcontainersConfiguration.class, FixedClockTestConfiguration.class})
class LoanRequestServiceConcurrencyTest {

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
	JdbcTemplate jdbcTemplate;

	Library gangnam;
	Item copy1;
	Item copy2;

	@BeforeEach
	void setUp() {
		gangnam = libraryRepository.findByCode("MA").orElseThrow();
		Library jeongdok = libraryRepository.findByCode("MT").orElseThrow();
		MaterialType general = materialTypeRepository.findById("GENERAL").orElseThrow();
		BibRecord bib = bibRecordRepository.save(BookFixtures.bibRecord("9791190000048"));
		copy1 = itemRepository.save(BookFixtures.availableItem(jeongdok, bib, general, "EMT-CONC-1"));
		copy2 = itemRepository.save(BookFixtures.availableItem(jeongdok, bib, general, "EMT-CONC-2"));
	}

	@AfterEach
	void cleanUp() {
		jdbcTemplate.update("""
				delete from loan_request_history where loan_request_id in (
				    select r.id from loan_request r join patron p on p.id = r.patron_id
				    where p.card_number like 'MA-CONC-%')
				""");
		jdbcTemplate.update("""
				delete from loan_request where patron_id in (
				    select id from patron where card_number like 'MA-CONC-%')
				""");
		jdbcTemplate.update("delete from patron where card_number like 'MA-CONC-%'");
		jdbcTemplate.update("delete from app_user where login_id like 'conc-test-%'");
		jdbcTemplate.update("delete from item where barcode like 'EMT-CONC-%'");
		jdbcTemplate.update("delete from bib_record where isbn13 = '9791190000048'");
		jdbcTemplate.update("delete from loan_request_no_counter where request_date = ?", TODAY);
	}

	private Actor newPatron(int n) {
		AppUser account = appUserRepository.save(AppUser.create("conc-test-" + n, UserRole.PATRON));
		Patron patron = patronRepository.save(MemberFixtures.patronWithAccount(gangnam, "MA-CONC-" + n, account));
		return Actor.patron(account.getId(), patron.getId(), gangnam.getId());
	}

	/** 두 신청을 한꺼번에 출발시키고, 성공 건수와 차단 이유를 모은다 */
	private Outcome runTogether(Actor actorA, Item itemA, Actor actorB, Item itemB) throws Exception {
		ExecutorService pool = Executors.newFixedThreadPool(2);
		CountDownLatch start = new CountDownLatch(1);
		List<Future<RequestedLoan>> futures = new ArrayList<>();
		futures.add(pool.submit(() -> {
			start.await();
			return service.request(new RequestLoanCommand(itemA.getId()), actorA);
		}));
		futures.add(pool.submit(() -> {
			start.await();
			return service.request(new RequestLoanCommand(itemB.getId()), actorB);
		}));
		start.countDown();

		Outcome outcome = new Outcome();
		for (Future<RequestedLoan> future : futures) {
			try {
				future.get(30, TimeUnit.SECONDS);
				outcome.succeeded++;
			} catch (ExecutionException e) {
				// 잠금이 제대로 줄을 세웠다면 DB 제약 위반이 아니라 사전 차단으로 막혀야 한다
				assertThat(e.getCause()).isInstanceOf(LoanRequestBlockedException.class);
				outcome.blockedReasons.addAll(((LoanRequestBlockedException) e.getCause()).getReasons());
			}
		}
		pool.shutdown();
		return outcome;
	}

	private static final class Outcome {
		int succeeded;
		final List<RequestBlockReason> blockedReasons = new ArrayList<>();
	}

	@Test
	@DisplayName("BR-04 두 이용자가 같은 자료를 동시에 신청하면 한 명만 배정받고, 다른 한 명은 배정된 자료라는 이유로 차단된다")
	void sameItemAtOnce() throws Exception {
		// given
		Actor first = newPatron(1);
		Actor second = newPatron(2);

		// when
		Outcome outcome = runTogether(first, copy1, second, copy1);

		// then
		assertThat(outcome.succeeded).isEqualTo(1);
		assertThat(outcome.blockedReasons).containsExactly(RequestBlockReason.ITEM_NOT_AVAILABLE);
	}

	@Test
	@DisplayName("BR-20 한 이용자가 같은 책의 두 권을 동시에 신청하면 한 건만 받고, 다른 건은 같은 책 진행 중이라는 이유로 차단된다")
	void sameBibAtOnce() throws Exception {
		// given
		Actor patron = newPatron(1);

		// when
		Outcome outcome = runTogether(patron, copy1, patron, copy2);

		// then
		assertThat(outcome.succeeded).isEqualTo(1);
		assertThat(outcome.blockedReasons).containsExactly(RequestBlockReason.SAME_BIB_IN_PROGRESS);
	}
}
