package com.hyeon.interlibraryloan.loanrequest.application;

import com.hyeon.interlibraryloan.book.domain.entity.Item;
import com.hyeon.interlibraryloan.book.domain.repository.ItemRepository;
import com.hyeon.interlibraryloan.book.domain.type.ItemEvent;
import com.hyeon.interlibraryloan.common.vo.Actor;
import com.hyeon.interlibraryloan.library.domain.entity.Library;
import com.hyeon.interlibraryloan.library.domain.repository.LibraryRepository;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.Loan;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.LoanRequest;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.Shipment;
import com.hyeon.interlibraryloan.loanrequest.domain.exception.LoanRequestTransitionException;
import com.hyeon.interlibraryloan.loanrequest.domain.repository.LoanRepository;
import com.hyeon.interlibraryloan.loanrequest.domain.repository.LoanRequestRepository;
import com.hyeon.interlibraryloan.loanrequest.domain.repository.ShipmentRepository;
import com.hyeon.interlibraryloan.loanrequest.domain.type.ActorRelation;
import com.hyeon.interlibraryloan.loanrequest.domain.type.InspectionResult;
import com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestAction;
import com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.loanrequest.domain.type.ShipmentDirection;
import java.time.Clock;
import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 책이 제공관으로 돌아가 요청이 끝나기까지. 반납, 분실, 회송, 완료.
 * <p>
 * 요청 행을 먼저 잠근다. 두 도서관에서 같은 책을 동시에 반납 처리하는 일은 없겠지만,
 * 반납과 분실 처리가 겹쳐도 한 줄로 서서 뒤에 온 쪽이 상태머신에서 거부된다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LoanRequestReturnService {

	private final LoanRequestRepository loanRequestRepository;
	private final LoanRepository loanRepository;
	private final ShipmentRepository shipmentRepository;
	private final ItemRepository itemRepository;
	private final LibraryRepository libraryRepository;
	private final ActorRelationService actorRelationService;
	private final LoanRequestHistoryRecorder historyRecorder;
	private final Clock clock;

	/**
	 * 반납. 사서의 소속 도서관이 책을 반납받은 도서관으로 대출 기록에 남는다.
	 * 누가 가져왔는지는 따지지 않는다. 가족이나 다른 사람이 대신 반납해도 된다.
	 * <ul>
	 *   <li>제공관에서 받으면 그 자리에서 검수하고 바로 완료한다. 자료는 검수 결과대로 처리한다.</li>
	 *   <li>요청관이나 다른 참여 도서관에서 받으면 반납됨이 되고, 그 도서관이 제공관으로 회송한다.</li>
	 * </ul>
	 *
	 * @throws LoanRequestTransitionException 참여 도서관 사서가 아니거나, 대출 중이 아니거나, 부록을 확인하지 않은 경우
	 * @throws IllegalArgumentException       제공관에서 받는데 검수 결과가 없는 경우
	 * @throws NoSuchElementException         요청이 없는 경우
	 */
	@Transactional
	public void checkIn(CheckInLoanCommand command, Actor actor) {
		Objects.requireNonNull(command, "command");
		Objects.requireNonNull(actor, "actor");
		LoanRequest loanRequest = lock(command.loanRequestId());
		ActorRelation relation = actorRelationService.relationOf(actor, loanRequest);
		LoanRequestStatus from = loanRequest.getStatus();
		Instant now = clock.instant();
		boolean atLendingLibrary = relation == ActorRelation.LENDING_LIBRARIAN;
		if (atLendingLibrary && command.inspection() == null) {
			throw new IllegalArgumentException("제공관에서 반납받을 때는 검수 결과가 있어야 합니다");
		}

		loanRequest.checkIn(relation, command.accessoryConfirmed());
		loanOf(loanRequest).markReturned(libraryOf(actor), now);
		InspectionResult inspection = atLendingLibrary ? command.inspection() : null;
		if (inspection != null) {
			lockItemOf(loanRequest).apply(inspection.getItemEvent());
		}
		historyRecorder.record(loanRequest, from, LoanRequestAction.CHECK_IN, actor,
				inspection == null ? null : inspection.name(), now);
	}

	/**
	 * 분실 처리. 요청과 자료가 모두 분실로 끝난다. 변상 절차는 다루지 않고 사유만 이력에 남긴다.
	 *
	 * @param note 분실 경위. 없어도 된다
	 * @throws LoanRequestTransitionException 요청관 사서가 아니거나 대출 중이 아닌 경우
	 * @throws NoSuchElementException         요청이 없는 경우
	 */
	@Transactional
	public void reportLost(Long loanRequestId, String note, Actor actor) {
		Objects.requireNonNull(loanRequestId, "loanRequestId");
		Objects.requireNonNull(actor, "actor");
		LoanRequest loanRequest = lock(loanRequestId);
		ActorRelation relation = actorRelationService.relationOf(actor, loanRequest);
		LoanRequestStatus from = loanRequest.getStatus();

		loanRequest.reportLost(relation);
		lockItemOf(loanRequest).apply(ItemEvent.LOSE);
		historyRecorder.record(loanRequest, from, LoanRequestAction.REPORT_LOST, actor,
				note == null || note.isBlank() ? null : note.strip(), clock.instant());
	}

	/**
	 * 회송. 책을 가진 도서관에서 제공관으로 보내는 배송 기록을 남긴다.
	 * 반납된 책은 반납받은 도서관 사서가, 찾아가지 않은 책은 요청관 사서가 보낸다.
	 * 어느 쪽이든 보내는 사서의 소속 도서관이 출발지다.
	 *
	 * @throws LoanRequestTransitionException 책을 가진 도서관의 사서가 아니거나, 반납됨이나 미수령 상태가 아닌 경우
	 * @throws NoSuchElementException         요청이 없는 경우
	 */
	@Transactional
	public void returnShip(ReturnShipLoanCommand command, Actor actor) {
		Objects.requireNonNull(command, "command");
		Objects.requireNonNull(actor, "actor");
		LoanRequest loanRequest = lock(command.loanRequestId());
		ActorRelation relation = actorRelationService.relationOf(actor, loanRequest);
		LoanRequestStatus from = loanRequest.getStatus();
		Instant now = clock.instant();

		loanRequest.returnShip(relation);
		shipmentRepository.save(Shipment.returnToLender(loanRequest, libraryOf(actor), command.trackingNo(),
				command.conditionNote(), now));
		historyRecorder.record(loanRequest, from, LoanRequestAction.RETURN_SHIP, actor, null, now);
	}

	/**
	 * 완료. 회송 배송을 받은 것으로 기록하고, 검수 결과대로 자료를 처리한다.
	 * 정상이면 서가로 돌아가 다시 신청받을 수 있고, 훼손이면 훼손 상태로 남는다.
	 *
	 * @throws LoanRequestTransitionException 제공관 사서가 아니거나 회송된 상태가 아닌 경우
	 * @throws NoSuchElementException         요청이 없는 경우
	 */
	@Transactional
	public void complete(CompleteLoanCommand command, Actor actor) {
		Objects.requireNonNull(command, "command");
		Objects.requireNonNull(actor, "actor");
		LoanRequest loanRequest = lock(command.loanRequestId());
		ActorRelation relation = actorRelationService.relationOf(actor, loanRequest);
		LoanRequestStatus from = loanRequest.getStatus();
		Instant now = clock.instant();

		loanRequest.complete(relation);
		returnShipmentOf(loanRequest).receive(now);
		lockItemOf(loanRequest).apply(command.inspection().getItemEvent());
		historyRecorder.record(loanRequest, from, LoanRequestAction.COMPLETE, actor, command.inspection().name(),
				now);
	}

	private LoanRequest lock(Long loanRequestId) {
		return loanRequestRepository.findByIdForUpdate(loanRequestId)
				.orElseThrow(() -> new NoSuchElementException("요청이 없습니다: " + loanRequestId));
	}

	private Loan loanOf(LoanRequest loanRequest) {
		return loanRepository.findById(loanRequest.getId())
				.orElseThrow(() -> new IllegalStateException("대출 기록이 없습니다: " + loanRequest.getId()));
	}

	private Shipment returnShipmentOf(LoanRequest loanRequest) {
		return shipmentRepository.findByLoanRequestIdAndDirection(loanRequest.getId(), ShipmentDirection.RETURN)
				.orElseThrow(() -> new IllegalStateException("회송 기록이 없습니다: " + loanRequest.getId()));
	}

	/** 상태머신이 사서임을 확인한 뒤에 부른다 */
	private Library libraryOf(Actor actor) {
		return libraryRepository.findById(actor.libraryId())
				.orElseThrow(() -> new IllegalStateException("사서의 소속 도서관이 없습니다: " + actor.libraryId()));
	}

	private Item lockItemOf(LoanRequest loanRequest) {
		Long itemId = loanRequest.getItem().getId();
		return itemRepository.findByIdForUpdate(itemId)
				.orElseThrow(() -> new IllegalStateException("배정 자료가 없습니다: " + itemId));
	}
}
