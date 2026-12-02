package com.hyeon.interlibraryloan.domain.loanrequest.service;

import com.hyeon.interlibraryloan.domain.book.entity.Item;
import com.hyeon.interlibraryloan.domain.book.repository.ItemRepository;
import com.hyeon.interlibraryloan.domain.book.type.ItemEvent;
import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.library.repository.LibraryRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.Loan;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.Shipment;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.ShipmentRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CheckInLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CompleteLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.ReturnShipLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.type.ActorRelation;
import com.hyeon.interlibraryloan.domain.loanrequest.type.InspectionResult;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.type.ShipmentDirection;
import com.hyeon.interlibraryloan.domain.restriction.service.PatronRestrictionService;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.ErrorCode;
import com.hyeon.interlibraryloan.global.exception.InvalidInputException;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link LoanRequestReturnService} 구현.
 * <p>
 * 요청 행을 먼저 잠근다. 두 도서관에서 같은 책을 동시에 반납 처리하는 일은 없겠지만,
 * 반납과 분실 처리가 겹쳐도 한 줄로 서서 뒤에 온 쪽이 상태머신에서 거부된다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LoanRequestReturnServiceImpl implements LoanRequestReturnService {

	private final LoanRequestRepository loanRequestRepository;
	private final LoanRepository loanRepository;
	private final ShipmentRepository shipmentRepository;
	private final ItemRepository itemRepository;
	private final LibraryRepository libraryRepository;
	private final ActorRelationService actorRelationService;
	private final LoanRequestHistoryRecorder historyRecorder;
	private final PatronRestrictionService restrictionService;
	private final Clock clock;

	@Override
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
			throw new InvalidInputException("제공관에서 반납받을 때는 검수 결과가 있어야 합니다");
		}

		loanRequest.checkIn(relation, command.accessoryConfirmed());
		Loan loan = loanOf(loanRequest);
		loan.markReturned(libraryOf(actor), now);
		// 연체였으면 연체한 날수만큼 이 책의 도서관에서 제한한다. 어느 도서관에서 반납받았는지는 상관없다
		restrictionService.restrictForOverdueReturn(loanRequest.getPatron(), loanRequest.getLendingLibrary(),
				loanRequest.getId(), loan.getDueDate(), LocalDate.now(clock));
		InspectionResult inspection = atLendingLibrary ? command.inspection() : null;
		if (inspection != null) {
			lockItemOf(loanRequest).apply(inspection.getItemEvent());
		}
		historyRecorder.record(loanRequest, from, LoanRequestAction.CHECK_IN, actor,
				inspection == null ? null : inspection.name(), now);
	}

	@Override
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

	@Override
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

	@Override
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
				.orElseThrow(() -> new NotFoundException(ErrorCode.LOAN_REQUEST_NOT_FOUND,
						"요청이 없습니다: " + loanRequestId));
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
