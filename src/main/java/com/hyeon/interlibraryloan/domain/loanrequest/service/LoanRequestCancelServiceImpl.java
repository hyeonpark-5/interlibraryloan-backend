package com.hyeon.interlibraryloan.domain.loanrequest.service;

import com.hyeon.interlibraryloan.domain.book.entity.Item;
import com.hyeon.interlibraryloan.domain.book.repository.ItemRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.CancelReason;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequestCancellation;
import com.hyeon.interlibraryloan.domain.loanrequest.event.LoanRequestEvent;
import com.hyeon.interlibraryloan.domain.loanrequest.event.LoanRequestEventType;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.CancelReasonRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestCancellationRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CancelLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.MarkUnfulfillableCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.type.ActorRelation;
import com.hyeon.interlibraryloan.domain.loanrequest.type.CancelReasonCode;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.notification.service.NotificationService;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.ErrorCode;
import com.hyeon.interlibraryloan.global.exception.InvalidInputException;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link LoanRequestCancelService} 구현.
 * <p>
 * 요청 행을 먼저 잠근다. 이용자의 취소와 사서의 발송이 동시에 들어와도 한 줄로 서서,
 * 뒤에 온 쪽은 바뀐 상태를 보고 상태머신에서 거부된다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LoanRequestCancelServiceImpl implements LoanRequestCancelService {

	private final LoanRequestRepository loanRequestRepository;
	private final LoanRequestCancellationRepository cancellationRepository;
	private final CancelReasonRepository cancelReasonRepository;
	private final ItemRepository itemRepository;
	private final ActorRelationService actorRelationService;
	private final LoanRequestHistoryRecorder historyRecorder;
	private final NotificationService notificationService;
	private final ApplicationEventPublisher eventPublisher;
	private final Clock clock;

	@Override
	@Transactional
	public void markUnfulfillable(MarkUnfulfillableCommand command, Actor actor) {
		Objects.requireNonNull(command, "command");
		Objects.requireNonNull(actor, "actor");
		LoanRequest loanRequest = lock(command.loanRequestId());
		ActorRelation relation = actorRelationService.relationOf(actor, loanRequest);
		LoanRequestStatus from = loanRequest.getStatus();
		LoanRequestCancellation cancellation = cancellationOf(loanRequest, command.reason(), command.memo());
		Instant now = clock.instant();

		loanRequest.markUnfulfillable(command.reason(), relation);
		cancellationRepository.save(cancellation);
		historyRecorder.record(loanRequest, from, LoanRequestAction.MARK_UNFULFILLABLE, actor,
				command.reason().name(), now);
		notificationService.notifyUnfulfillable(loanRequest.getPatron(), loanRequest.getId(),
				loanRequest.getBibRecord().getTitle());
		eventPublisher.publishEvent(
				LoanRequestEvent.of(LoanRequestEventType.MARKED_UNFULFILLABLE, loanRequest.getId(), now));
	}

	@Override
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

	@Override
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
				.orElseThrow(() -> new NotFoundException(ErrorCode.LOAN_REQUEST_NOT_FOUND,
						"요청이 없습니다: " + loanRequestId));
	}

	/** 취소 사유 행을 만든다. 저장은 상태머신이 허용한 뒤에 한다. 메모가 필요한데 없으면 여기서 걸린다 */
	private LoanRequestCancellation cancellationOf(LoanRequest loanRequest, CancelReasonCode reason, String memo) {
		CancelReason cancelReason = cancelReasonRepository.findById(reason.name())
				.orElseThrow(() -> new IllegalStateException("취소 사유 코드가 테이블에 없습니다: " + reason));
		if (cancelReason.isMemoRequired() && (memo == null || memo.isBlank())) {
			throw new InvalidInputException(cancelReason.getName() + " 사유는 메모를 적어야 합니다");
		}
		return LoanRequestCancellation.of(loanRequest, cancelReason, memo);
	}

	private CancelReasonCode recordedReasonOf(LoanRequest loanRequest) {
		LoanRequestCancellation recorded = cancellationRepository.findById(loanRequest.getId())
				.orElseThrow(() -> new IllegalStateException("발송 불가 확인 사유가 없습니다: " + loanRequest.getId()));
		return CancelReasonCode.valueOf(recorded.getCancelReason().getCode());
	}

	private static CancelReasonCode requireReason(CancelReasonCode reason) {
		if (reason == null) {
			throw new InvalidInputException("취소 사유를 골라야 합니다");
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
