package com.hyeon.interlibraryloan.domain.loanrequest.event;

import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequestEventOutbox;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestEventOutboxRepository;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 요청에 일어난 일을 아웃박스 행으로 저장한다.
 * <p>
 * 일을 한 트랜잭션 안에서 바로 저장한다. 일이 저장되면 이 행도 함께 저장되고, 일이 되돌려지면 이 행도 함께 사라진다.
 * 트랜잭션 없이 불리면 그 약속을 지킬 수 없으므로 적지 않고 실패한다.
 */
@Component
@RequiredArgsConstructor
public class LoanRequestEventOutboxWriter {

	private final LoanRequestEventOutboxRepository outboxRepository;
	private final Clock clock;

	@EventListener
	@Transactional(propagation = Propagation.MANDATORY)
	public void write(LoanRequestEvent event) {
		outboxRepository.save(LoanRequestEventOutbox.of(event, clock.instant()));
	}
}
