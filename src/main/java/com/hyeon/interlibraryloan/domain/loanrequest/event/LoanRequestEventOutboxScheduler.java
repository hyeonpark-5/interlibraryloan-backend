package com.hyeon.interlibraryloan.domain.loanrequest.event;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 아웃박스에 저장한 요청 이벤트를 정해 둔 주기마다 발행하게 한다.
 * <p>
 * 한 번 돌 때 남은 행이 없어질 때까지 배치를 이어서 발행한다. 밀린 것이 있을 때 주기를 기다리지 않기 위해서다.
 * 발행하다 실패하면 그만두고 다음 주기를 기다린다.
 */
@Component
@RequiredArgsConstructor
public class LoanRequestEventOutboxScheduler {

	private final LoanRequestEventOutboxPublisher publisher;

	@Scheduled(fixedDelayString = "${app.loan-request-event.outbox.poll-interval}")
	public void publishPending() {
		boolean mayHaveMore = true;
		while (mayHaveMore) {
			mayHaveMore = publisher.publishBatch();
		}
	}
}
