package com.hyeon.interlibraryloan;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.listener.MessageListenerContainer;

/**
 * 실제로 커밋하는 테스트가 만든 데이터를 지우기 전에, 이벤트를 받는 쪽이 받은 것을 다 처리할 때까지 기다린다.
 * <p>
 * 이벤트를 내보내는 스케줄러와 받는 쪽은 테스트와 다른 스레드에서 돈다. 테스트가 낸 이벤트가 아직 나가는 중이거나
 * 받는 쪽이 처리하는 중인데 데이터를 지우면, 지우는 사이에 알림이 새로 생겨 지우기가 실패한다.
 * 그래서 적어 둔 이벤트가 모두 나가고, 받는 쪽이 기록해 둔 읽은 자리 뒤에 읽지 않은 메시지가 없어진 뒤에 지운다.
 * 받는 쪽은 처리를 끝낸 뒤에야 읽은 자리를 기록하므로, 그 뒤에 메시지가 없으면 처리도 끝난 것이다.
 * <p>
 * 받는 쪽이 돌고 있지 않으면 받는 쪽은 기다리지 않는다. 그때는 끼어들 것이 없다.
 */
public final class EventListenerAwait {

	private static final Duration POLL_INTERVAL = Duration.ofMillis(20);

	/** 읽은 자리부터 끝까지 읽어 보는 데 쓰는 가장 긴 시간. 넘기면 아직 다 처리하지 못한 것으로 보고 다시 해 본다 */
	private static final Duration PROBE_TIMEOUT = Duration.ofSeconds(5);

	private EventListenerAwait() {
	}

	/**
	 * 적어 둔 이벤트가 모두 나가고, 돌고 있는 받는 쪽이 모두 토픽의 끝까지 처리할 때까지 기다린다.
	 *
	 * @throws AssertionError 정한 시간 안에 끝나지 않았을 때
	 */
	public static void untilCaughtUp(JdbcTemplate jdbcTemplate, KafkaListenerEndpointRegistry registry,
			KafkaAdmin kafkaAdmin, Duration timeout) {
		long deadline = System.nanoTime() + timeout.toNanos();
		untilAllPublished(jdbcTemplate, deadline, timeout);
		List<MessageListenerContainer> running = registry.getListenerContainers().stream()
				.filter(MessageListenerContainer::isRunning)
				.toList();
		if (running.isEmpty()) {
			return;
		}
		Map<String, Object> connection = kafkaAdmin.getConfigurationProperties();
		try (AdminClient admin = AdminClient.create(connection)) {
			while (!running.stream().allMatch(container -> caughtUp(admin, connection, container))) {
				if (System.nanoTime() > deadline) {
					throw new AssertionError("이벤트를 받는 쪽이 " + timeout + " 안에 받은 것을 다 처리하지 못했습니다");
				}
				Thread.sleep(POLL_INTERVAL);
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new AssertionError("이벤트를 받는 쪽을 기다리다 중단됐습니다", e);
		}
	}

	private static void untilAllPublished(JdbcTemplate jdbcTemplate, long deadline, Duration timeout) {
		try {
			while (jdbcTemplate.queryForObject(
					"select count(*) from loan_request_event_outbox where published_at is null", Long.class) > 0) {
				if (System.nanoTime() > deadline) {
					throw new AssertionError("적어 둔 이벤트가 " + timeout + " 안에 모두 나가지 못했습니다");
				}
				Thread.sleep(POLL_INTERVAL);
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new AssertionError("이벤트가 나가기를 기다리다 중단됐습니다", e);
		}
	}

	/**
	 * 그 받는 쪽이 기록해 둔 읽은 자리 뒤에, 아직 읽지 않은 메시지가 하나도 없는가.
	 * <p>
	 * 읽은 자리와 토픽의 끝을 숫자로만 견주면 안 된다. 프로듀서가 트랜잭션을 쓰면 토픽에 커밋 표시가 한 칸씩 끼는데,
	 * 받는 쪽은 메시지를 처리했을 때만 읽은 자리를 기록하므로 마지막 커밋 표시 한 칸은 기록에 들어가지 않는다.
	 * 그래서 읽은 자리부터 끝까지 직접 읽어 보고, 메시지가 하나도 나오지 않으면 다 처리한 것으로 본다.
	 */
	private static boolean caughtUp(AdminClient admin, Map<String, Object> connection,
			MessageListenerContainer container) {
		try {
			String[] topics = container.getContainerProperties().getTopics();
			List<TopicPartition> partitions = admin.describeTopics(List.of(topics)).allTopicNames().get()
					.values().stream()
					.flatMap(topic -> topic.partitions().stream()
							.map(partition -> new TopicPartition(topic.name(), partition.partition())))
					.toList();
			Map<TopicPartition, OffsetAndMetadata> committed = admin
					.listConsumerGroupOffsets(container.getGroupId()).partitionsToOffsetAndMetadata().get();
			return nothingUnreadAfter(connection, partitions, committed);
		} catch (ExecutionException e) {
			throw new AssertionError("이벤트를 받는 쪽이 어디까지 읽었는지 알아내지 못했습니다", e);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new AssertionError("이벤트를 받는 쪽을 기다리다 중단됐습니다", e);
		}
	}

	/** 받는 쪽과 같은 조건(커밋된 트랜잭션의 메시지만)으로, 읽은 자리부터 끝까지 읽어 메시지가 없는지 본다 */
	private static boolean nothingUnreadAfter(Map<String, Object> connection, List<TopicPartition> partitions,
			Map<TopicPartition, OffsetAndMetadata> committed) {
		Map<String, Object> config = new HashMap<>(connection);
		config.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class);
		config.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class);
		config.put(ConsumerConfig.ISOLATION_LEVEL_CONFIG, "read_committed");
		config.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
		long deadline = System.nanoTime() + PROBE_TIMEOUT.toNanos();
		try (KafkaConsumer<byte[], byte[]> probe = new KafkaConsumer<>(config)) {
			probe.assign(partitions);
			for (TopicPartition partition : partitions) {
				OffsetAndMetadata read = committed.get(partition);
				if (read == null) {
					probe.seekToBeginning(List.of(partition));
				} else {
					probe.seek(partition, read.offset());
				}
			}
			Map<TopicPartition, Long> ends = probe.endOffsets(partitions);
			while (partitions.stream().anyMatch(partition -> probe.position(partition) < ends.get(partition))) {
				if (!probe.poll(POLL_INTERVAL).isEmpty() || System.nanoTime() > deadline) {
					return false;
				}
			}
			return true;
		}
	}
}
