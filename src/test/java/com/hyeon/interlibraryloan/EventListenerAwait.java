package com.hyeon.interlibraryloan;

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.stream.Collectors;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.ListOffsetsResult.ListOffsetsResultInfo;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.TopicPartition;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.listener.MessageListenerContainer;

/**
 * 실제로 커밋하는 테스트가 만든 데이터를 지우기 전에, 이벤트를 받는 쪽이 받은 것을 다 처리할 때까지 기다린다.
 * <p>
 * 이벤트를 내보내는 스케줄러와 받는 쪽은 테스트와 다른 스레드에서 돈다. 테스트가 낸 이벤트가 아직 나가는 중이거나
 * 받는 쪽이 처리하는 중인데 데이터를 지우면, 지우는 사이에 알림이 새로 생겨 지우기가 실패한다.
 * 그래서 적어 둔 이벤트가 모두 나가고, 받는 쪽이 토픽의 끝까지 읽고 그 자리를 기록한 뒤에 지운다.
 * 받는 쪽은 처리를 끝낸 뒤에야 읽은 자리를 기록하므로, 기록이 끝에 닿았으면 처리도 끝난 것이다.
 * <p>
 * 받는 쪽이 돌고 있지 않으면 받는 쪽은 기다리지 않는다. 그때는 끼어들 것이 없다.
 */
public final class EventListenerAwait {

	private static final Duration POLL_INTERVAL = Duration.ofMillis(20);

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
		try (AdminClient admin = AdminClient.create(kafkaAdmin.getConfigurationProperties())) {
			while (!running.stream().allMatch(container -> caughtUp(admin, container))) {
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

	/** 그 받는 쪽이 읽는 토픽의 모든 갈래에서, 기록해 둔 읽은 자리가 끝에 닿았는가 */
	private static boolean caughtUp(AdminClient admin, MessageListenerContainer container) {
		try {
			String[] topics = container.getContainerProperties().getTopics();
			Collection<TopicPartition> partitions = admin.describeTopics(List.of(topics)).allTopicNames().get()
					.values().stream()
					.flatMap(topic -> topic.partitions().stream()
							.map(partition -> new TopicPartition(topic.name(), partition.partition())))
					.toList();
			Map<TopicPartition, ListOffsetsResultInfo> ends = admin
					.listOffsets(partitions.stream().collect(Collectors.toMap(tp -> tp, tp -> OffsetSpec.latest())))
					.all().get();
			Map<TopicPartition, OffsetAndMetadata> committed = admin
					.listConsumerGroupOffsets(container.getGroupId()).partitionsToOffsetAndMetadata().get();
			return partitions.stream().allMatch(partition -> {
				long end = ends.get(partition).offset();
				OffsetAndMetadata read = committed.get(partition);
				return end == 0 || (read != null && read.offset() >= end);
			});
		} catch (ExecutionException e) {
			throw new AssertionError("이벤트를 받는 쪽이 어디까지 읽었는지 알아내지 못했습니다", e);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new AssertionError("이벤트를 받는 쪽을 기다리다 중단됐습니다", e);
		}
	}
}
