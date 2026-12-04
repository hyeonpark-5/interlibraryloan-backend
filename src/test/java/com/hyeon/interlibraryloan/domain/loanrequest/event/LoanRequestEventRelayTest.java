package com.hyeon.interlibraryloan.domain.loanrequest.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.hyeon.interlibraryloan.TestcontainersConfiguration;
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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.kafka.KafkaContainer;

/**
 * 요청 이벤트가 Kafka에 실리는 때와 모양.
 * <p>
 * 커밋과 롤백을 실제로 일으켜야 해서 테스트에 트랜잭션을 걸지 않고, 필요한 곳에서 직접 연다.
 * 토픽은 다른 테스트와 함께 쓰므로 이 테스트가 보낸 메시지는 키(요청 식별자)로 가려낸다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class LoanRequestEventRelayTest {

	static final Instant OCCURRED_AT = Instant.parse("2026-12-05T01:02:03Z");

	@Autowired
	ApplicationEventPublisher eventPublisher;

	@Autowired
	TransactionTemplate transactionTemplate;

	@Autowired
	LoanRequestEventProperties properties;

	@Autowired
	KafkaContainer kafkaContainer;

	private static Long anyRequestId() {
		return ThreadLocalRandom.current().nextLong(1_000_000_000L, Long.MAX_VALUE);
	}

	/** 토픽을 처음부터 읽어 그 키의 메시지를 모은다. 기다리는 동안 하나도 오지 않으면 빈 목록이다 */
	private List<ConsumerRecord<String, String>> messagesOf(Long requestId, Duration wait) {
		Map<String, Object> config = Map.of(
				ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafkaContainer.getBootstrapServers(),
				ConsumerConfig.GROUP_ID_CONFIG, "relay-test-" + UUID.randomUUID(),
				ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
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
	@DisplayName("일을 한 트랜잭션이 커밋되면 이벤트가 요청 식별자를 키로 해서 JSON으로 실린다")
	void sentAfterCommit() {
		// given
		Long requestId = anyRequestId();
		LoanRequestEvent event = LoanRequestEvent.of(LoanRequestEventType.ARRIVED, requestId, OCCURRED_AT);

		// when
		transactionTemplate.executeWithoutResult(status -> eventPublisher.publishEvent(event));

		// then
		List<ConsumerRecord<String, String>> messages = messagesOf(requestId, Duration.ofSeconds(10));
		assertThat(messages).hasSize(1);
		assertThat(messages.get(0).value())
				.contains("\"eventId\":\"" + event.eventId() + "\"")
				.contains("\"type\":\"ARRIVED\"")
				.contains("\"loanRequestId\":" + requestId)
				.contains("\"occurredAt\":\"2026-12-05T01:02:03Z\"");
	}

	@Test
	@DisplayName("일이 되돌려지면 이벤트는 실리지 않는다")
	void notSentAfterRollback() {
		// given
		Long requestId = anyRequestId();
		LoanRequestEvent event = LoanRequestEvent.of(LoanRequestEventType.MARKED_UNFULFILLABLE, requestId,
				OCCURRED_AT);

		// when
		transactionTemplate.executeWithoutResult(status -> {
			eventPublisher.publishEvent(event);
			status.setRollbackOnly();
		});

		// then
		assertThat(messagesOf(requestId, Duration.ofSeconds(3))).isEmpty();
	}
}
