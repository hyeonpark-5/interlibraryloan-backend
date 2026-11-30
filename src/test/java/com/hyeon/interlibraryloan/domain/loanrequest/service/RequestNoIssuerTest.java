package com.hyeon.interlibraryloan.domain.loanrequest.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.TestcontainersConfiguration;
import com.hyeon.interlibraryloan.domain.loanrequest.vo.RequestNo;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 요청 번호 발급. 동시 발급을 확인하려면 각 발급이 실제로 커밋되어야 하므로 테스트 트랜잭션을 쓰지 않는다.
 * 다른 테스트와 겹치지 않게 먼 미래 날짜를 쓰고, 끝나면 지운다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class RequestNoIssuerTest {

	private static final LocalDate DAY = LocalDate.of(2099, 1, 1);

	@Autowired
	RequestNoIssuer issuer;

	@Autowired
	JdbcTemplate jdbcTemplate;

	@Autowired
	TransactionTemplate transactionTemplate;

	@AfterEach
	void cleanUp() {
		jdbcTemplate.update("delete from loan_request_no_counter where request_date >= ?", DAY);
	}

	@Test
	@DisplayName("그날 첫 번호는 000001이고, 다음 번호는 1씩 늘어난다")
	void sequential() {
		assertThat(issuer.issue(DAY)).isEqualTo(new RequestNo("LR-20990101-000001"));
		assertThat(issuer.issue(DAY)).isEqualTo(new RequestNo("LR-20990101-000002"));
	}

	@Test
	@DisplayName("날짜가 바뀌면 일련번호는 다시 1부터 센다")
	void restartsEachDay() {
		issuer.issue(DAY);
		issuer.issue(DAY);

		assertThat(issuer.issue(DAY.plusDays(1))).isEqualTo(new RequestNo("LR-20990102-000001"));
	}

	@Test
	@DisplayName("여러 신청이 동시에 번호를 받아도 겹치거나 빠지는 번호가 없다")
	void concurrent() throws Exception {
		// given: 40건을 8개 스레드가 한꺼번에 받는다
		int count = 40;
		ExecutorService pool = Executors.newFixedThreadPool(8);
		CountDownLatch start = new CountDownLatch(1);
		List<Future<RequestNo>> futures = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			Callable<RequestNo> task = () -> {
				start.await();
				return issuer.issue(DAY);
			};
			futures.add(pool.submit(task));
		}

		// when
		start.countDown();
		List<Integer> sequences = new ArrayList<>();
		for (Future<RequestNo> future : futures) {
			sequences.add(future.get(30, TimeUnit.SECONDS).sequence());
		}
		pool.shutdown();

		// then: 1부터 40까지 한 번씩
		assertThat(sequences).containsExactlyInAnyOrderElementsOf(IntStream.rangeClosed(1, count).boxed().toList());
	}

	@Test
	@DisplayName("신청이 실패해 되돌려지면 받았던 번호도 되돌려져 다음 신청이 그 번호를 받는다")
	void rollbackReturnsNumber() {
		// given: 번호를 받은 뒤 신청이 실패한다
		assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
			issuer.issue(DAY);
			throw new IllegalStateException("신청 실패");
		})).isInstanceOf(IllegalStateException.class);

		// when
		RequestNo next = issuer.issue(DAY);

		// then
		assertThat(next.sequence()).isEqualTo(1);
	}

	@Test
	@DisplayName("하루 999999건을 넘으면 DB가 더 발급하지 않는다")
	void dailyLimit() {
		jdbcTemplate.update("insert into loan_request_no_counter (request_date, last_no) values (?, 999999)", DAY);

		assertThatThrownBy(() -> issuer.issue(DAY)).isInstanceOf(DataIntegrityViolationException.class);
	}
}
