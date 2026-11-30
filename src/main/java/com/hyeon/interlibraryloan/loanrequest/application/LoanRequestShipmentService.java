package com.hyeon.interlibraryloan.loanrequest.application;

import com.hyeon.interlibraryloan.book.domain.entity.Item;
import com.hyeon.interlibraryloan.book.domain.repository.ItemRepository;
import com.hyeon.interlibraryloan.book.domain.type.ItemEvent;
import com.hyeon.interlibraryloan.common.vo.Actor;
import com.hyeon.interlibraryloan.library.application.LibraryCalendarService;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.LoanRequest;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.Shipment;
import com.hyeon.interlibraryloan.loanrequest.domain.exception.LoanRequestTransitionException;
import com.hyeon.interlibraryloan.loanrequest.domain.repository.LoanRequestRepository;
import com.hyeon.interlibraryloan.loanrequest.domain.repository.ShipmentRepository;
import com.hyeon.interlibraryloan.loanrequest.domain.type.ActorRelation;
import com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestAction;
import com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.loanrequest.domain.type.ShipmentDirection;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.NoSuchElementException;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 발송과 도착. 책이 제공관을 떠나 요청관에 닿기까지다.
 * <p>
 * 요청 행을 먼저 잠근다. 제공관 사서의 발송과 이용자의 취소가 동시에 들어오면 한 줄로 서서,
 * 뒤에 온 쪽은 바뀐 상태를 보고 상태머신에서 거부된다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LoanRequestShipmentService {

	private final LoanRequestRepository loanRequestRepository;
	private final ShipmentRepository shipmentRepository;
	private final ItemRepository itemRepository;
	private final ActorRelationService actorRelationService;
	private final LibraryCalendarService libraryCalendarService;
	private final LoanRequestHistoryRecorder historyRecorder;
	private final Clock clock;

	/**
	 * 발송. 배송 기록을 남기고 자료를 상호대차로 나간 상태로 바꾼다. 이때부터 이용자는 취소할 수 없다.
	 *
	 * @throws LoanRequestTransitionException 제공관 사서가 아니거나 발송 대기 상태가 아닌 경우
	 * @throws NoSuchElementException         요청이 없는 경우
	 */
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

	/**
	 * 도착 확인. 발송 배송을 받은 것으로 기록하고 수령 기한을 정한다.
	 * 수령 기한은 도착한 날의 요청관 정책과 달력으로 계산해 저장하고, 이후 정책이 바뀌어도 그대로 둔다.
	 *
	 * @throws LoanRequestTransitionException 요청관 사서가 아니거나 발송된 상태가 아닌 경우
	 * @throws NoSuchElementException         요청이 없는 경우
	 */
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
	}

	private LoanRequest lock(Long loanRequestId) {
		return loanRequestRepository.findByIdForUpdate(loanRequestId)
				.orElseThrow(() -> new NoSuchElementException("요청이 없습니다: " + loanRequestId));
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
