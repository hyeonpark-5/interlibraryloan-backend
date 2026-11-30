package com.hyeon.interlibraryloan.domain.loanrequest.service;

import com.hyeon.interlibraryloan.domain.library.service.LibraryCalendarService;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.Loan;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CheckOutLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.type.ActorRelation;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.ErrorCode;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link LoanRequestPickupService} 구현.
 * <p>
 * 요청 행을 먼저 잠근다. 데스크의 대출 처리와 배치의 미수령 처리가 동시에 들어와도 한 줄로 서서,
 * 뒤에 온 쪽은 바뀐 상태를 보고 상태머신에서 거부된다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LoanRequestPickupServiceImpl implements LoanRequestPickupService {

	private final LoanRequestRepository loanRequestRepository;
	private final LoanRepository loanRepository;
	private final PatronRepository patronRepository;
	private final ActorRelationService actorRelationService;
	private final LibraryCalendarService libraryCalendarService;
	private final LoanRequestHistoryRecorder historyRecorder;
	private final Clock clock;

	@Override
	@Transactional
	public void checkOut(CheckOutLoanCommand command, Actor actor) {
		Objects.requireNonNull(command, "command");
		Objects.requireNonNull(actor, "actor");
		LoanRequest loanRequest = lock(command.loanRequestId());
		ActorRelation relation = actorRelationService.relationOf(actor, loanRequest);
		LoanRequestStatus from = loanRequest.getStatus();
		Instant now = clock.instant();
		Patron receiver = patronRepository.findById(command.receiverPatronId())
				.orElseThrow(() -> new NotFoundException(ErrorCode.PATRON_NOT_FOUND,
						"받는 이용자가 없습니다: " + command.receiverPatronId()));
		ActorRelation receiverRelation = actorRelationService.receiverRelationOf(receiver.getId(), loanRequest);
		LocalDate dueDate = libraryCalendarService.loanDueDate(
				loanRequest.getBorrowingLibrary().getId(), LocalDate.now(clock));

		loanRequest.checkOut(relation, receiverRelation);
		loanRepository.save(Loan.checkOut(loanRequest, receiver, now, dueDate));
		historyRecorder.record(loanRequest, from, LoanRequestAction.CHECK_OUT, actor, null, now);
	}

	@Override
	@Transactional
	public void expirePickup(Long loanRequestId, Actor actor) {
		Objects.requireNonNull(loanRequestId, "loanRequestId");
		Objects.requireNonNull(actor, "actor");
		LoanRequest loanRequest = lock(loanRequestId);
		ActorRelation relation = actorRelationService.relationOf(actor, loanRequest);
		LoanRequestStatus from = loanRequest.getStatus();

		loanRequest.expirePickup(relation, LocalDate.now(clock));
		historyRecorder.record(loanRequest, from, LoanRequestAction.EXPIRE_PICKUP, actor, null, clock.instant());
	}

	private LoanRequest lock(Long loanRequestId) {
		return loanRequestRepository.findByIdForUpdate(loanRequestId)
				.orElseThrow(() -> new NotFoundException(ErrorCode.LOAN_REQUEST_NOT_FOUND,
						"요청이 없습니다: " + loanRequestId));
	}
}
