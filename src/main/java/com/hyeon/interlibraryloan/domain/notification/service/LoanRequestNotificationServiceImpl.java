package com.hyeon.interlibraryloan.domain.notification.service;

import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.event.LoanRequestEvent;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestRepository;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link LoanRequestNotificationService} 구현.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LoanRequestNotificationServiceImpl implements LoanRequestNotificationService {

	private final LoanRequestRepository loanRequestRepository;
	private final NotificationService notificationService;

	@Override
	@Transactional
	public void notifyOf(LoanRequestEvent event) {
		notifyRequester(event);
	}

	@Override
	@Transactional
	public void notifyAll(List<LoanRequestEvent> events) {
		Objects.requireNonNull(events, "events");
		events.forEach(this::notifyRequester);
	}

	private void notifyRequester(LoanRequestEvent event) {
		Objects.requireNonNull(event, "event");
		Optional<LoanRequest> found = loanRequestRepository.findWithPartiesById(event.loanRequestId());
		if (found.isEmpty()) {
			log.warn("이벤트가 가리키는 요청이 없어 알림을 남기지 않습니다. eventId={}, loanRequestId={}",
					event.eventId(), event.loanRequestId());
			return;
		}
		LoanRequest loanRequest = found.get();
		String bookTitle = loanRequest.getBibRecord().getTitle();
		switch (event.type()) {
			case ARRIVED -> notificationService.notifyArrived(loanRequest.getPatron(), loanRequest.getId(),
					bookTitle, loanRequest.getBorrowingLibrary().getName(), loanRequest.getPickupDueDate(),
					event.eventId());
			case MARKED_UNFULFILLABLE -> notificationService.notifyUnfulfillable(loanRequest.getPatron(),
					loanRequest.getId(), bookTitle, event.eventId());
		}
	}
}
