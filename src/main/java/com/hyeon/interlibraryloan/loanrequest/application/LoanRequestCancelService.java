package com.hyeon.interlibraryloan.loanrequest.application;

import com.hyeon.interlibraryloan.book.domain.entity.Item;
import com.hyeon.interlibraryloan.book.domain.repository.ItemRepository;
import com.hyeon.interlibraryloan.common.vo.Actor;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.CancelReason;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.LoanRequest;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.LoanRequestCancellation;
import com.hyeon.interlibraryloan.loanrequest.domain.exception.LoanRequestTransitionException;
import com.hyeon.interlibraryloan.loanrequest.domain.repository.CancelReasonRepository;
import com.hyeon.interlibraryloan.loanrequest.domain.repository.LoanRequestCancellationRepository;
import com.hyeon.interlibraryloan.loanrequest.domain.repository.LoanRequestRepository;
import com.hyeon.interlibraryloan.loanrequest.domain.type.ActorRelation;
import com.hyeon.interlibraryloan.loanrequest.domain.type.CancelReasonCode;
import com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestAction;
import com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus;
import java.time.Clock;
import java.util.NoSuchElementException;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 발송 전 흐름. 취소, 발송 불가 확인, 발송 재개.
 * <p>
 * 요청 행을 먼저 잠근다. 이용자의 취소와 사서의 발송이 동시에 들어와도 한 줄로 서서,
 * 뒤에 온 쪽은 바뀐 상태를 보고 상태머신에서 거부된다.
 * <p>
 * 자료는 취소될 때 사유에 따라 처리한다. 발송 불가 확인만 한 동안에는 자료가 배정된 채로 남는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LoanRequestCancelService {

	private final LoanRequestRepository loanRequestRepository;
	private final LoanRequestCancellationRepository cancellationRepository;
	private final CancelReasonRepository cancelReasonRepository;
	private final ItemRepository itemRepository;
	private final ActorRelationService actorRelationService;
	private final LoanRequestHistoryRecorder historyRecorder;
	private final Clock clock;

	/**
	 * 발송 불가 확인. 사유를 기록하고 요청을 이용자의 취소를 기다리는 상태로 둔다.
	 *
	 * @throws LoanRequestTransitionException 제공관 사서가 아니거나, 발송 전 상태가 아니거나, 제공관 사유가 아닌 경우
	 * @throws IllegalArgumentException       사유가 요구하는 메모가 없는 경우
	 * @throws NoSuchElementException         요청이 없는 경우
	 */
	@Transactional
	public void markUnfulfillable(MarkUnfulfillableCommand command, Actor actor) {
		Objects.requireNonNull(command, "command");
		Objects.requireNonNull(actor, "actor");
		LoanRequest loanRequest = lock(command.loanRequestId());
		ActorRelation relation = actorRelationService.relationOf(actor, loanRequest);
		LoanRequestStatus from = loanRequest.getStatus();
		LoanRequestCancellation cancellation = cancellationOf(loanRequest, command.reason(), command.memo());

		loanRequest.markUnfulfillable(command.reason(), relation);
		cancellationRepository.save(cancellation);
		historyRecorder.record(loanRequest, from, LoanRequestAction.MARK_UNFULFILLABLE, actor,
				command.reason().name(), clock.instant());
	}

	/**
	 * 발송 재개. 발송 불가로 확인했던 책을 다시 찾았을 때, 이용자와 협의한 뒤 발송 대기로 되돌린다.
	 * 기록해 둔 발송 불가 사유는 지운다. 확인했다가 되돌린 사실은 상태 이력에 남는다.
	 * 자료는 그동안 배정된 채로 있었으므로 손대지 않는다.
	 *
	 * @throws LoanRequestTransitionException 제공관 사서가 아니거나 발송 불가 확인 상태가 아닌 경우
	 * @throws NoSuchElementException         요청이 없는 경우
	 */
	@Transactional
	public void resume(Long loanRequestId, Actor actor) {
		Objects.requireNonNull(loanRequestId, "loanRequestId");
		Objects.requireNonNull(actor, "actor");
		LoanRequest loanRequest = lock(loanRequestId);
		ActorRelation relation = actorRelationService.relationOf(actor, loanRequest);
		LoanRequestStatus from = loanRequest.getStatus();

		loanRequest.resume(relation);
		cancellationRepository.deleteById(loanRequest.getId());
		historyRecorder.record(loanRequest, from, LoanRequestAction.RESUME, actor, null, clock.instant());
	}

	/**
	 * 취소. 사유를 남기고, 사유에 따라 배정 자료를 처리한다.
	 * 발송 불가 확인 뒤의 취소는 누가 하든 그때 기록한 사유로 처리한다.
	 *
	 * @throws LoanRequestTransitionException 이 관계로는 취소할 수 없거나, 취소할 수 없는 상태이거나, 고를 수 없는 사유인 경우
	 * @throws IllegalArgumentException       사유가 없거나, 사유가 요구하는 메모가 없는 경우
	 * @throws NoSuchElementException         요청이 없는 경우
	 */
	@Transactional
	public void cancel(CancelLoanCommand command, Actor actor) {
		Objects.requireNonNull(command, "command");
		Objects.requireNonNull(actor, "actor");
		LoanRequest loanRequest = lock(command.loanRequestId());
		ActorRelation relation = actorRelationService.relationOf(actor, loanRequest);
		LoanRequestStatus from = loanRequest.getStatus();

		CancelReasonCode reason;
		if (from == LoanRequestStatus.UNFULFILLABLE) {
			reason = recordedReasonOf(loanRequest);
			loanRequest.cancel(reason, relation);
		} else {
			reason = requireReason(command.reason());
			LoanRequestCancellation cancellation = cancellationOf(loanRequest, reason, command.memo());
			loanRequest.cancel(reason, relation);
			cancellationRepository.save(cancellation);
		}

		releaseItem(loanRequest, reason);
		historyRecorder.record(loanRequest, from, LoanRequestAction.CANCEL, actor, reason.name(), clock.instant());
	}

	private LoanRequest lock(Long loanRequestId) {
		return loanRequestRepository.findByIdForUpdate(loanRequestId)
				.orElseThrow(() -> new NoSuchElementException("요청이 없습니다: " + loanRequestId));
	}

	/** 취소 사유 행을 만든다. 저장은 상태머신이 허용한 뒤에 한다. 메모가 필요한데 없으면 여기서 걸린다 */
	private LoanRequestCancellation cancellationOf(LoanRequest loanRequest, CancelReasonCode reason, String memo) {
		CancelReason cancelReason = cancelReasonRepository.findById(reason.name())
				.orElseThrow(() -> new IllegalStateException("취소 사유 코드가 테이블에 없습니다: " + reason));
		return LoanRequestCancellation.of(loanRequest, cancelReason, memo);
	}

	private CancelReasonCode recordedReasonOf(LoanRequest loanRequest) {
		LoanRequestCancellation recorded = cancellationRepository.findById(loanRequest.getId())
				.orElseThrow(() -> new IllegalStateException("발송 불가 확인 사유가 없습니다: " + loanRequest.getId()));
		return CancelReasonCode.valueOf(recorded.getCancelReason().getCode());
	}

	private static CancelReasonCode requireReason(CancelReasonCode reason) {
		if (reason == null) {
			throw new IllegalArgumentException("취소 사유를 골라야 합니다");
		}
		return reason;
	}

	/** 배정을 풀고 사유에 따라 자료를 처리한다. 서가로 돌아가거나, 소재 불명이나 훼손으로 남는다 */
	private void releaseItem(LoanRequest loanRequest, CancelReasonCode reason) {
		Long itemId = loanRequest.getItem().getId();
		Item item = itemRepository.findByIdForUpdate(itemId)
				.orElseThrow(() -> new IllegalStateException("배정 자료가 없습니다: " + itemId));
		item.apply(reason.getItemEvent());
	}
}
