package com.hyeon.interlibraryloan.domain.loanrequest.service;

import com.hyeon.interlibraryloan.domain.book.entity.Item;
import com.hyeon.interlibraryloan.domain.book.repository.ItemRepository;
import com.hyeon.interlibraryloan.domain.book.type.ItemEvent;
import com.hyeon.interlibraryloan.domain.library.service.LibraryCalendarService;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.Shipment;
import com.hyeon.interlibraryloan.domain.loanrequest.event.LoanRequestEvent;
import com.hyeon.interlibraryloan.domain.loanrequest.event.LoanRequestEventType;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.ShipmentRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.ShipLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.type.ActorRelation;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.type.ShipmentDirection;
import com.hyeon.interlibraryloan.domain.notification.service.NotificationService;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.ErrorCode;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link LoanRequestShipmentService} 구현.
 * <p>
 * 요청 행을 먼저 잠근다. 제공관 사서의 발송과 이용자의 취소가 동시에 들어오면 한 줄로 서서,
 * 뒤에 온 쪽은 바뀐 상태를 보고 상태머신에서 거부된다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LoanRequestShipmentServiceImpl implements LoanRequestShipmentService {

	private final LoanRequestRepository loanRequestRepository;
	private final ShipmentRepository shipmentRepository;
	private final ItemRepository itemRepository;
	private final ActorRelationService actorRelationService;
	private final LibraryCalendarService libraryCalendarService;
	private final LoanRequestHistoryRecorder historyRecorder;
	private final NotificationService notificationService;
	private final ApplicationEventPublisher eventPublisher;
	private final Clock clock;

	@Override
	@Transactional
	public void ship(ShipLoanCommand command, Actor actor) {
		Objects.requireNonNull(command, "command");
		Objects.requireNonNull(actor, "actor");
		LoanRequest loanRequest = lock(command.loanRequestId());
		ActorRelation relation = actorRelationService.relationOf(actor, loanRequest);
		LoanRequestStatus from = loanRequest.getStatus();
		Instant now = clock.instant();

		loanRequest.ship(relation);
		lockItemOf(loanRequest).apply(ItemEvent.LEND_OUT);
		shipmentRepository.save(Shipment.outbound(loanRequest, command.trackingNo(), command.conditionNote(), now));
		historyRecorder.record(loanRequest, from, LoanRequestAction.SHIP, actor, null, now);
	}

	@Override
	@Transactional
	public void arrive(Long loanRequestId, Actor actor) {
		Objects.requireNonNull(loanRequestId, "loanRequestId");
		Objects.requireNonNull(actor, "actor");
		LoanRequest loanRequest = lock(loanRequestId);
		ActorRelation relation = actorRelationService.relationOf(actor, loanRequest);
		LoanRequestStatus from = loanRequest.getStatus();
		Instant now = clock.instant();
		LocalDate pickupDueDate = libraryCalendarService.pickupDueDate(
				loanRequest.getBorrowingLibrary().getId(), LocalDate.now(clock));

		loanRequest.arrive(relation, pickupDueDate);
		outboundShipmentOf(loanRequest).receive(now);
		historyRecorder.record(loanRequest, from, LoanRequestAction.ARRIVE, actor, null, now);
		notificationService.notifyArrived(loanRequest.getPatron(), loanRequest.getId(),
				loanRequest.getBibRecord().getTitle(), loanRequest.getBorrowingLibrary().getName(), pickupDueDate);
		eventPublisher.publishEvent(LoanRequestEvent.of(LoanRequestEventType.ARRIVED, loanRequest.getId(), now));
	}

	private LoanRequest lock(Long loanRequestId) {
		return loanRequestRepository.findByIdForUpdate(loanRequestId)
				.orElseThrow(() -> new NotFoundException(ErrorCode.LOAN_REQUEST_NOT_FOUND,
						"요청이 없습니다: " + loanRequestId));
	}

	private Item lockItemOf(LoanRequest loanRequest) {
		Long itemId = loanRequest.getItem().getId();
		return itemRepository.findByIdForUpdate(itemId)
				.orElseThrow(() -> new IllegalStateException("배정 자료가 없습니다: " + itemId));
	}

	private Shipment outboundShipmentOf(LoanRequest loanRequest) {
		return shipmentRepository.findByLoanRequestIdAndDirection(loanRequest.getId(), ShipmentDirection.OUTBOUND)
				.orElseThrow(() -> new IllegalStateException("발송 기록이 없습니다: " + loanRequest.getId()));
	}
}
