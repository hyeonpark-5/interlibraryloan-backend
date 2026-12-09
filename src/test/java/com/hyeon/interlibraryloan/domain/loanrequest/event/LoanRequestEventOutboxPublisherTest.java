package com.hyeon.interlibraryloan.domain.loanrequest.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.willThrow;

import com.hyeon.interlibraryloan.TestcontainersConfiguration;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequestEventOutbox;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestEventOutboxRepository;
import com.hyeon.interlibraryloan.global.config.LoanRequestEventProperties;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.kafka.KafkaContainer;

/**
 * 아웃박스에 저장한 요청 이벤트가 Kafka에 실리는 때와 모양.
 * <p>
 * 스케줄러는 실제처럼 뒤에서 주기마다 돈다. 그래서 테스트는 스케줄러를 직접 부르지 않고, 조금 뒤에 실렸는지를 기다려서 본다.
 * 커밋과 롤백을 실제로 일으켜야 해서 테스트에 트랜잭션을 걸지 않고, 필요한 곳에서 직접 연다.
 * 토픽은 다른 테스트와 함께 쓰므로 이 테스트가 보낸 메시지는 키(요청 식별자)로 가려낸다.
 * 메시지는 컨슈머와 같은 조건으로, 커밋된 트랜잭션의 것만 읽는다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class LoanRequestEventOutboxPublisherTest {

	static final Instant OCCURRED_AT = Instant.parse("2026-12-05T01:02:03Z");
	static final Duration WAIT = Duration.ofSeconds(20);

	@Autowired
	ApplicationEventPublisher eventPublisher;

	@Autowired
	TransactionTemplate transactionTemplate;

	@Autowired
	LoanRequestEventProperties properties;

	@Autowired
	LoanRequestEventOutboxRepository outboxRepository;

	@Autowired
	KafkaContainer kafkaContainer;

	@MockitoSpyBean
	KafkaTemplate<?, ?> kafkaTemplate;

	final List<UUID> writtenEventIds = new ArrayList<>();

	private LoanRequestEvent anyEvent(LoanRequestEventType type) {
		Long requestId = ThreadLocalRandom.current().nextLong(1_000_000_000L, Long.MAX_VALUE);
		LoanRequestEvent event = LoanRequestEvent.of(type, requestId, OCCURRED_AT);
		writtenEventIds.add(event.eventId());
		return event;
	}

	/** 앱이 쓰는 것과 같은 타입(문자열 키, 아무 값)으로 본 KafkaTemplate */
	@SuppressWarnings("unchecked")
	private KafkaTemplate<String, Object> stringKeyed() {
		return (KafkaTemplate<String, Object>) kafkaTemplate;
	}

	private void commit(LoanRequestEvent event) {
		transactionTemplate.executeWithoutResult(status -> eventPublisher.publishEvent(event));
	}

	private LoanRequestEventOutbox rowOf(LoanRequestEvent event) {
		return outboxRepository.findByEventId(event.eventId()).orElseThrow();
	}

	@AfterEach
	void deleteWritten() {
		Mockito.reset(kafkaTemplate);
		writtenEventIds.forEach(eventId -> outboxRepository.findByEventId(eventId).ifPresent(outboxRepository::delete));
	}

	/** 토픽을 처음부터 읽어 그 키의 메시지를 모은다. 기다리는 동안 하나도 오지 않으면 빈 목록이다 */
	private List<ConsumerRecord<String, String>> messagesOf(Long requestId, Duration wait) {
		Map<String, Object> config = Map.of(
				ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafkaContainer.getBootstrapServers(),
				ConsumerConfig.GROUP_ID_CONFIG, "outbox-test-" + UUID.randomUUID(),
				ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
				ConsumerConfig.ISOLATION_LEVEL_CONFIG, "read_committed",
				ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
				ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
		List<ConsumerRecord<String, String>> found = new ArrayList<>();
		long deadline = System.nanoTime() + wait.toNanos();
		try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(config)) {
			consumer.subscribe(List.of(properties.topic()));
			while (found.isEmpty() && System.nanoTime() < deadline) {
				for (ConsumerRecord<String, String> record : consumer.poll(Duration.ofMillis(200))) {
					if (record.key().equals(String.valueOf(requestId))) {
						found.add(record);
					}
				}
			}
		}
		return found;
	}

	@Test
	@DisplayName("일을 한 트랜잭션이 커밋되면 조금 뒤에 이벤트가 요청 식별자를 키로 해서 JSON으로 실리고, 행은 발행한 것으로 표시된다")
	void publishedAfterCommit() {
		// given
		LoanRequestEvent event = anyEvent(LoanRequestEventType.ARRIVED);

		// when
		commit(event);

		// then
		List<ConsumerRecord<String, String>> messages = messagesOf(event.loanRequestId(), WAIT);
		assertThat(messages).hasSize(1);
		assertThat(messages.get(0).value())
				.contains("\"eventId\":\"" + event.eventId() + "\"")
				.contains("\"type\":\"ARRIVED\"")
				.contains("\"loanRequestId\":" + event.loanRequestId())
				.contains("\"occurredAt\":\"2026-12-05T01:02:03Z\"");
		await().atMost(WAIT).untilAsserted(() -> assertThat(rowOf(event).isPublished()).isTrue());
	}

	@Test
	@DisplayName("일이 되돌려지면 이벤트는 실리지 않는다")
	void notPublishedAfterRollback() {
		// given
		LoanRequestEvent event = anyEvent(LoanRequestEventType.MARKED_UNFULFILLABLE);

		// when
		transactionTemplate.executeWithoutResult(status -> {
			eventPublisher.publishEvent(event);
			status.setRollbackOnly();
		});

		// then
		assertThat(messagesOf(event.loanRequestId(), Duration.ofSeconds(3))).isEmpty();
	}

	@Test
	@DisplayName("배치의 뒤쪽 이벤트가 실패하면 앞쪽 이벤트도 전해지지 않고 둘 다 행으로 남는다. 다시 발행할 수 있게 되면 둘 다 한 번씩 전해진다")
	void batchIsAllOrNothing() {
		// given: 한 배치로 읽히도록 두 이벤트를 한 트랜잭션에서 저장한다. 뒤의 이벤트만 발행이 실패한다
		LoanRequestEvent first = anyEvent(LoanRequestEventType.ARRIVED);
		LoanRequestEvent second = anyEvent(LoanRequestEventType.ARRIVED);
		willThrow(new IllegalStateException("Kafka 고장")).given(stringKeyed())
				.send(anyString(), eq(String.valueOf(second.loanRequestId())), any());

		// when
		transactionTemplate.executeWithoutResult(status -> {
			eventPublisher.publishEvent(first);
			eventPublisher.publishEvent(second);
		});

		// then: 스케줄러가 여러 번 돌 시간을 줘도 둘 다 발행되지 않고 남아 있고, 앞의 이벤트도 컨슈머에게 보이지 않는다
		await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
			assertThat(rowOf(first).isPublished()).isFalse();
			assertThat(rowOf(second).isPublished()).isFalse();
		});
		assertThat(messagesOf(first.loanRequestId(), Duration.ofSeconds(1))).isEmpty();

		// when: 다시 발행할 수 있게 된다
		Mockito.reset(kafkaTemplate);

		// then
		await().atMost(WAIT).untilAsserted(() -> {
			assertThat(rowOf(first).isPublished()).isTrue();
			assertThat(rowOf(second).isPublished()).isTrue();
		});
		assertThat(messagesOf(first.loanRequestId(), WAIT)).hasSize(1);
		assertThat(messagesOf(second.loanRequestId(), WAIT)).hasSize(1);
	}
}
