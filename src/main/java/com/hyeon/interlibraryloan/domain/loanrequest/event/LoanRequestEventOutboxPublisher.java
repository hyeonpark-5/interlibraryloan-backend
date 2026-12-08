package com.hyeon.interlibraryloan.domain.loanrequest.event;

import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequestEventOutbox;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestEventOutboxRepository;
import com.hyeon.interlibraryloan.global.config.LoanRequestEventProperties;
import java.time.Clock;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 적어 둔 요청 이벤트를 Kafka로 내보낸다.
 * <p>
 * 아직 내보내지 않은 줄을 적힌 순서대로 한 묶음 읽어, 하나씩 내보내고 Kafka가 받았다고 답하면 내보낸 것으로 표시한다.
 * 같은 요청의 일이 일어난 순서대로 전해지도록 요청 식별자를 메시지 키로 쓴다.
 * <p>
 * 하나가 실패하면 거기서 멈춘다. 그 줄과 뒤의 줄은 그대로 남아 다음에 다시 나간다.
 * 건너뛰고 뒤의 것을 먼저 내보내면 순서가 뒤집힐 수 있기 때문이다.
 * <p>
 * 내보낸 뒤 표시를 저장하기 전에 멈추면 같은 이벤트가 다시 나간다. 받는 쪽은 이벤트 식별자로 한 번만 처리한다.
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
	 * 한 묶음을 내보낸다.
	 *
	 * @return 읽은 줄을 모두 내보냈고 그 수가 묶음 크기와 같으면 true. 남은 줄이 더 있을 수 있다는 뜻이다
	 */
	@Transactional
	public boolean publishBatch() {
		int batchSize = properties.outbox().batchSize();
		List<LoanRequestEventOutbox> rows = outboxRepository.findUnpublishedForUpdate(batchSize);
		for (LoanRequestEventOutbox row : rows) {
			if (!send(row)) {
				return false;
			}
			row.markPublished(clock.instant());
		}
		return rows.size() == batchSize;
	}

	/** 이벤트 하나를 내보내고 Kafka의 답을 기다린다. 내보내지 못했으면 기록을 남기고 false를 돌려준다 */
	private boolean send(LoanRequestEventOutbox row) {
		try {
			kafkaTemplate.send(properties.topic(), String.valueOf(row.getLoanRequestId()), row.toEvent())
					.get(properties.outbox().sendTimeout().toMillis(), TimeUnit.MILLISECONDS);
			return true;
		} catch (InterruptedException failure) {
			Thread.currentThread().interrupt();
			logFailed(row, failure);
			return false;
		} catch (ExecutionException | TimeoutException | RuntimeException failure) {
			logFailed(row, failure);
			return false;
		}
	}

	private void logFailed(LoanRequestEventOutbox row, Throwable failure) {
		log.warn("요청 이벤트를 내보내지 못했습니다. 다음에 다시 내보냅니다. eventId={}, type={}, loanRequestId={}",
				row.getEventId(), row.getType(), row.getLoanRequestId(), failure);
	}
}
