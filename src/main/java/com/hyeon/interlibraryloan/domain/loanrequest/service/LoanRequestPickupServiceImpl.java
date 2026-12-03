package com.hyeon.interlibraryloan.domain.loanrequest.service;

import com.hyeon.interlibraryloan.domain.library.service.LibraryCalendarService;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.Loan;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestTransitionException;
import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestTransitionException.Rejection;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestHistoryRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CheckOutLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.type.ActorRelation;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.domain.member.type.PatronStatus;
import com.hyeon.interlibraryloan.domain.restriction.service.PatronRestrictionService;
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
	private final LoanRequestHistoryRepository historyRepository;
	private final PatronRestrictionService restrictionService;
	private final ReceivingRestrictionChecker receivingRestrictionChecker;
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
		// 반납예정일은 책을 가진 도서관(제공관)의 대출 일수와 휴관일을 따른다
		LocalDate dueDate = libraryCalendarService.loanDueDate(
				loanRequest.getLendingLibrary().getId(), LocalDate.now(clock));

		loanRequest.checkOut(relation, receiverRelation);
		requireUnrestrictedRequester(loanRequest, LocalDate.now(clock));
		requireEligibleProxy(receiver, receiverRelation, loanRequest, LocalDate.now(clock));
		loanRepository.save(Loan.checkOut(loanRequest, receiver, now, dueDate));
		historyRecorder.record(loanRequest, from, LoanRequestAction.CHECK_OUT, actor, null, now);
	}

	/**
	 * 신청자가 이용 제한 중이면 본인도 가족도 책을 받을 수 없다.
	 * 책은 도착 상태로 남고, 수령 기한이 지나면 미수령으로 처리된다.
	 */
	private void requireUnrestrictedRequester(LoanRequest loanRequest, LocalDate today) {
		Long requesterId = loanRequest.getPatron().getId();
		if (receivingRestrictionChecker.isRestricted(requesterId, loanRequest.getLendingLibrary().getId(), today)) {
			throw new LoanRequestTransitionException(Rejection.REQUESTER_RESTRICTED,
					"신청자가 이용 제한 중입니다: " + requesterId);
		}
	}

	/**
	 * 가족이 대신 받으려면 탈퇴하지 않았고, 그 가족도 이용 제한 중이 아니어야 한다.
	 * 신청자 본인이 받는 경우에는 이 확인을 하지 않는다.
	 */
	private void requireEligibleProxy(Patron receiver, ActorRelation receiverRelation, LoanRequest loanRequest,
			LocalDate today) {
		if (receiverRelation != ActorRelation.FAMILY) {
			return;
		}
		if (receiver.getStatus() == PatronStatus.WITHDRAWN) {
			throw new LoanRequestTransitionException(Rejection.RECEIVER_NOT_ELIGIBLE,
					"탈퇴한 이용자는 대신 받을 수 없습니다: " + receiver.getId());
		}
		if (receivingRestrictionChecker.isRestricted(receiver.getId(),
				loanRequest.getLendingLibrary().getId(), today)) {
			throw new LoanRequestTransitionException(Rejection.RECEIVER_NOT_ELIGIBLE,
					"이용이 제한된 기간인 이용자는 대신 받을 수 없습니다: " + receiver.getId());
		}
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
		restrictIfRepeatedlyUnclaimed(loanRequest);
	}

	/**
	 * 미수령이 거듭됐으면 신청을 제한한다. 방금 남긴 이력까지 센다.
	 * 이용자 행을 잠가, 같은 이용자의 두 요청이 동시에 미수령 처리돼도 횟수를 놓치지 않게 한다.
	 */
	private void restrictIfRepeatedlyUnclaimed(LoanRequest loanRequest) {
		Long patronId = loanRequest.getPatron().getId();
		Patron patron = patronRepository.findByIdForUpdate(patronId)
				.orElseThrow(() -> new IllegalStateException("신청자가 없습니다: " + patronId));
		long unclaimedCount = historyRepository.countUnclaimedSince(patronId,
				restrictionService.unclaimedCountingSince(patronId));
		restrictionService.restrictIfRepeatedlyUnclaimed(patron, loanRequest.getId(), unclaimedCount);
	}

	private LoanRequest lock(Long loanRequestId) {
		return loanRequestRepository.findByIdForUpdate(loanRequestId)
				.orElseThrow(() -> new NotFoundException(ErrorCode.LOAN_REQUEST_NOT_FOUND,
						"요청이 없습니다: " + loanRequestId));
	}
}
