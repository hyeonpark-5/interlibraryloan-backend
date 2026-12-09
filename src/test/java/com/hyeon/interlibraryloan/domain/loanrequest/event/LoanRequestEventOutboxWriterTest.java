package com.hyeon.interlibraryloan.domain.loanrequest.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.TestcontainersConfiguration;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequestEventOutbox;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestEventOutboxRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 요청 이벤트가 아웃박스 행으로 저장되는 때.
 * <p>
 * 커밋과 롤백을 실제로 일으켜야 해서 테스트에 트랜잭션을 걸지 않고, 필요한 곳에서 직접 연다.
 * 커밋된 행은 스케줄러가 곧 발행하므로, 발행했는지는 여기서 보지 않는다. 테스트가 끝나면 행을 지운다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class LoanRequestEventOutboxWriterTest {

	static final Instant OCCURRED_AT = Instant.parse("2026-12-08T01:02:03Z");

	@Autowired
	ApplicationEventPublisher eventPublisher;

	@Autowired
	TransactionTemplate transactionTemplate;

	@Autowired
	LoanRequestEventOutboxRepository outboxRepository;

	final List<UUID> writtenEventIds = new ArrayList<>();

	private LoanRequestEvent anyEvent(LoanRequestEventType type) {
		Long requestId = ThreadLocalRandom.current().nextLong(1_000_000_000L, Long.MAX_VALUE);
		LoanRequestEvent event = LoanRequestEvent.of(type, requestId, OCCURRED_AT);
		writtenEventIds.add(event.eventId());
		return event;
	}

	@AfterEach
	void deleteWritten() {
		writtenEventIds.forEach(eventId -> outboxRepository.findByEventId(eventId).ifPresent(outboxRepository::delete));
	}

	@Test
	@DisplayName("일을 한 트랜잭션이 커밋되면 이벤트가 아웃박스 행으로 남는다")
	void writtenWithCommit() {
		// given
		LoanRequestEvent event = anyEvent(LoanRequestEventType.ARRIVED);
		Instant before = Instant.now();

		// when
		transactionTemplate.executeWithoutResult(status -> eventPublisher.publishEvent(event));

		// then
		LoanRequestEventOutbox row = outboxRepository.findByEventId(event.eventId()).orElseThrow();
		assertThat(row.toEvent()).isEqualTo(event);
		assertThat(row.getCreatedAt()).isBetween(before.minusSeconds(1), Instant.now().plusSeconds(1));
	}

	@Test
	@DisplayName("일이 되돌려지면 행도 남지 않는다")
	void notWrittenAfterRollback() {
		// given
		LoanRequestEvent event = anyEvent(LoanRequestEventType.MARKED_UNFULFILLABLE);

		// when
		transactionTemplate.executeWithoutResult(status -> {
			eventPublisher.publishEvent(event);
			status.setRollbackOnly();
		});

		// then
		assertThat(outboxRepository.findByEventId(event.eventId())).isEmpty();
	}

	@Test
	@DisplayName("트랜잭션 없이 이벤트를 내면 적지 않고 실패한다")
	void rejectsWithoutTransaction() {
		// given
		LoanRequestEvent event = anyEvent(LoanRequestEventType.ARRIVED);

		// when, then
		assertThatThrownBy(() -> eventPublisher.publishEvent(event))
				.isInstanceOf(IllegalTransactionStateException.class);
		assertThat(outboxRepository.findByEventId(event.eventId())).isEmpty();
	}

	@Test
	@DisplayName("같은 이벤트는 두 행으로 저장되지 않는다")
	void sameEventTwiceIsRejected() {
		// given
		LoanRequestEvent event = anyEvent(LoanRequestEventType.ARRIVED);
		transactionTemplate.executeWithoutResult(status -> eventPublisher.publishEvent(event));

		// when, then
		assertThatThrownBy(() -> transactionTemplate
				.executeWithoutResult(status -> eventPublisher.publishEvent(event)))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	@DisplayName("처음에는 발행하지 않은 행이고, 발행한 것으로 표시하면 처음 표시한 시각이 남는다")
	void markPublishedKeepsFirstTime() {
		// given
		LoanRequestEventOutbox row = LoanRequestEventOutbox.of(anyEvent(LoanRequestEventType.ARRIVED), OCCURRED_AT);
		Instant first = OCCURRED_AT.plusSeconds(1);
		assertThat(row.isPublished()).isFalse();

		// when
		row.markPublished(first);
		row.markPublished(first.plusSeconds(60));

		// then
		assertThat(row.isPublished()).isTrue();
		assertThat(row.getPublishedAt()).isEqualTo(first);
	}
}
