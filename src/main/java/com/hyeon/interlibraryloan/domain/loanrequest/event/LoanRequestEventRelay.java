package com.hyeon.interlibraryloan.domain.loanrequest.event;

import com.hyeon.interlibraryloan.global.config.LoanRequestEventProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 요청에 일어난 일을 Kafka로 내보낸다.
 * <p>
 * 일을 한 트랜잭션이 커밋된 뒤에만 내보낸다. 되돌려진 일은 일어나지 않은 일이므로 알리지 않는다.
 * 같은 요청의 일이 일어난 순서대로 전해지도록 요청 식별자를 메시지 키로 쓴다.
 * <p>
 * 약점이 하나 있다. 커밋은 됐는데 내보내기가 실패하면 그 일은 밖에 전해지지 않는다.
 * 이때 할 수 있는 일은 기록을 남기는 것뿐이다. 본래 일은 이미 끝났으므로 되돌리지 않는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LoanRequestEventRelay {

	private final KafkaTemplate<String, Object> kafkaTemplate;
	private final LoanRequestEventProperties properties;

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void relay(LoanRequestEvent event) {
		try {
			kafkaTemplate.send(properties.topic(), String.valueOf(event.loanRequestId()), event)
					.whenComplete((result, failure) -> {
						if (failure != null) {
							logLost(event, failure);
						}
					});
		} catch (RuntimeException failure) {
			logLost(event, failure);
		}
	}

	private void logLost(LoanRequestEvent event, Throwable failure) {
		log.error("요청 이벤트를 내보내지 못했습니다. eventId={}, type={}, loanRequestId={}",
				event.eventId(), event.type(), event.loanRequestId(), failure);
	}
}
