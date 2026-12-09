package com.hyeon.interlibraryloan.domain.loanrequest.event;

import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequestEventOutbox;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestEventOutboxRepository;
import com.hyeon.interlibraryloan.global.config.LoanRequestEventProperties;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 아웃박스에 저장한 요청 이벤트를 Kafka로 발행한다.
 * <p>
 * 아직 발행하지 않은 행을 저장된 순서대로 한 배치 읽어 Kafka 트랜잭션 하나로 보낸다.
 * 배치는 모두 실리거나 하나도 실리지 않는다. 하나라도 실패하면 Kafka 트랜잭션을 되돌리고 행은 그대로 둔다.
 * 그래서 뒤의 이벤트가 앞의 이벤트를 앞질러 전해지지 않는다. 컨슈머는 커밋된 트랜잭션의 메시지만 읽는다.
 * 같은 요청의 이벤트가 일어난 순서대로 전해지도록 요청 식별자를 메시지 키로 쓴다.
 * <p>
 * Kafka 트랜잭션을 먼저 커밋하고, 그 뒤에 행에 발행 시각을 기록해 DB 트랜잭션을 커밋한다.
 * 그 사이에 멈추면 같은 배치가 다시 발행된다. 컨슈머는 이벤트 식별자로 한 번만 처리한다.
 * 순서가 반대라면 발행했다고 기록해 놓고 실제로는 발행하지 못한 이벤트가 생길 수 있다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LoanRequestEventOutboxPublisher {

	private final LoanRequestEventOutboxRepository outboxRepository;
	private final KafkaTemplate<String, Object> kafkaTemplate;
	private final LoanRequestEventProperties properties;
	private final Clock clock;

	/**
	 * 한 배치를 발행한다.
	 *
	 * @return 읽은 행을 모두 발행했고 그 수가 배치 크기와 같으면 true. 남은 행이 더 있을 수 있다는 뜻이다
	 */
	@Transactional
	public boolean publishBatch() {
		int batchSize = properties.outbox().batchSize();
		List<LoanRequestEventOutbox> rows = outboxRepository.findUnpublishedForUpdate(batchSize);
		if (rows.isEmpty()) {
			return false;
		}
		try {
			kafkaTemplate.executeInTransaction(operations -> {
				rows.forEach(row -> operations.send(properties.topic(), String.valueOf(row.getLoanRequestId()),
						row.toEvent()));
				return null;
			});
		} catch (RuntimeException failure) {
			log.warn("요청 이벤트 {}건을 발행하지 못했습니다. 다음에 다시 발행합니다. 첫 eventId={}",
					rows.size(), rows.get(0).getEventId(), failure);
			return false;
		}
		Instant now = clock.instant();
		rows.forEach(row -> row.markPublished(now));
		return rows.size() == batchSize;
	}
}
