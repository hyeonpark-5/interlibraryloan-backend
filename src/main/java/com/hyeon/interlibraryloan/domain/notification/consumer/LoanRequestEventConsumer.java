package com.hyeon.interlibraryloan.domain.notification.consumer;

import com.hyeon.interlibraryloan.domain.loanrequest.event.LoanRequestEvent;
import com.hyeon.interlibraryloan.domain.notification.service.LoanRequestNotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Kafka에서 요청 이벤트를 받는 입구. 받은 이벤트를 알림 만드는 쪽에 넘기기만 한다.
 * <p>
 * 넘긴 일이 실패하면 예외가 그대로 밖으로 나가고, 정해 둔 횟수만큼 같은 이벤트를 다시 받는다.
 * 그래도 실패하면 기록을 남기고 다음 이벤트로 넘어간다.
 */
@Component
@RequiredArgsConstructor
public class LoanRequestEventConsumer {

	/** 알림을 만드는 소비자들의 묶음 이름. 같은 묶음 안에서는 이벤트 하나를 한 곳만 받는다 */
	static final String GROUP = "notification";

	private final LoanRequestNotificationService loanRequestNotificationService;

	@KafkaListener(topics = "${app.loan-request-event.topic}", groupId = GROUP)
	public void consume(LoanRequestEvent event) {
		loanRequestNotificationService.notifyOf(event);
	}
}
