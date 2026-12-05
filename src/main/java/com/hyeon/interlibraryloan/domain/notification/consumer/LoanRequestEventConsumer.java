package com.hyeon.interlibraryloan.domain.notification.consumer;

import com.hyeon.interlibraryloan.domain.loanrequest.event.LoanRequestEvent;
import com.hyeon.interlibraryloan.domain.notification.service.LoanRequestNotificationService;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.listener.BatchListenerFailedException;
import org.springframework.stereotype.Component;

/**
 * Kafka에서 요청 이벤트를 받는 입구. 받은 이벤트를 알림 만드는 쪽에 넘기기만 한다.
 * <p>
 * 이벤트를 묶음으로 받아 한 번에 넘긴다. 하나씩 넘기면 이벤트마다 DB 연결을 새로 얻어야 해서, 요청이 몰릴 때 크게 밀린다.
 * <p>
 * 묶음이 실패하면 하나씩 다시 넘겨서 어느 이벤트가 문제인지 가려낸다. 그 이벤트의 자리를 알려 주면,
 * 앞의 이벤트들은 끝난 것으로 치고 그 이벤트부터 정해 둔 횟수만큼 다시 받는다.
 * 그래도 실패하면 그 이벤트 하나만 기록을 남기고 건너뛴다. 한 건 때문에 묶음 전체를 버리지 않는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LoanRequestEventConsumer {

	/** 알림을 만드는 소비자들의 묶음 이름. 같은 묶음 안에서는 이벤트 하나를 한 곳만 받는다 */
	static final String GROUP = "notification";

	private final LoanRequestNotificationService loanRequestNotificationService;

	@KafkaListener(topics = "${app.loan-request-event.topic}", groupId = GROUP, batch = "true")
	public void consume(List<LoanRequestEvent> events) {
		// 읽을 수 없는 메시지는 null로 온다. 다시 받아도 읽을 수 없으므로 버린다
		List<LoanRequestEvent> readable = events.stream().filter(Objects::nonNull).toList();
		if (readable.size() < events.size()) {
			log.error("읽을 수 없는 요청 이벤트 {}건을 건너뜁니다", events.size() - readable.size());
		}
		try {
			loanRequestNotificationService.notifyAll(readable);
		} catch (RuntimeException batchFailure) {
			log.warn("요청 이벤트 {}건을 한 번에 처리하지 못해 하나씩 다시 합니다", readable.size(), batchFailure);
			consumeOneByOne(events);
		}
	}

	private void consumeOneByOne(List<LoanRequestEvent> events) {
		for (int index = 0; index < events.size(); index++) {
			LoanRequestEvent event = events.get(index);
			if (event == null) {
				continue;
			}
			try {
				loanRequestNotificationService.notifyOf(event);
			} catch (RuntimeException failure) {
				throw new BatchListenerFailedException("요청 이벤트를 처리하지 못했습니다: " + event.eventId(),
						failure, index);
			}
		}
	}
}
