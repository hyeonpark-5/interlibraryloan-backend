package com.hyeon.interlibraryloan.loanrequest.application.query;

import com.hyeon.interlibraryloan.book.domain.entity.BibRecord;
import com.hyeon.interlibraryloan.common.exception.ErrorCode;
import com.hyeon.interlibraryloan.common.exception.ForbiddenException;
import com.hyeon.interlibraryloan.common.exception.NotFoundException;
import com.hyeon.interlibraryloan.common.type.ActorType;
import com.hyeon.interlibraryloan.common.vo.Actor;
import com.hyeon.interlibraryloan.loanrequest.application.ActorRelationService;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.Loan;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.LoanRequest;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.LoanRequestCancellation;
import com.hyeon.interlibraryloan.loanrequest.domain.policy.LoanRequestStateMachine;
import com.hyeon.interlibraryloan.loanrequest.domain.repository.LoanRepository;
import com.hyeon.interlibraryloan.loanrequest.domain.repository.LoanRequestCancellationRepository;
import com.hyeon.interlibraryloan.loanrequest.domain.repository.LoanRequestRepository;
import com.hyeon.interlibraryloan.loanrequest.domain.type.ActorRelation;
import com.hyeon.interlibraryloan.loanrequest.domain.type.CancelReasonCode;
import com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestAction;
import com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.loanrequest.domain.type.PatronStage;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link LoanRequestQueryService} 구현.
 * <p>
 * 응답 객체는 이 안에서 만들어 돌려준다. 트랜잭션이 끝난 뒤에는 지연 로딩을 할 수 없기 때문이다.
 * 쿼리 수를 건수와 상관없이 고정하려고 이렇게 읽는다.
 * <ul>
 *   <li>요청은 서지, 제공관, 요청관을 한 쿼리로 함께 읽는다.</li>
 *   <li>목록의 대출 기록과 취소 사유는 그 쪽에 나온 요청 id로 한 번씩만 읽는다.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LoanRequestQueryServiceImpl implements LoanRequestQueryService {

	/** 제공 도서관이 보낼 수 없다고 확인했지만 아직 취소되지 않은 요청의 안내 문구 */
	static final String CANCEL_REQUIRED_NOTICE = "제공 도서관에서 자료를 보낼 수 없다고 확인했습니다. 신청을 취소해 주세요";

	private final LoanRequestRepository loanRequestRepository;
	private final LoanRepository loanRepository;
	private final LoanRequestCancellationRepository cancellationRepository;
	private final ActorRelationService actorRelationService;

	@Override
	public PatronLoanRequestDetail patronDetail(Long loanRequestId, Actor actor) {
		Objects.requireNonNull(loanRequestId, "loanRequestId");
		Objects.requireNonNull(actor, "actor");
		LoanRequest request = loanRequestRepository.findWithBookAndLibrariesById(loanRequestId)
				.filter(found -> isRequesterSide(actor, found))
				.orElseThrow(() -> new NotFoundException(ErrorCode.LOAN_REQUEST_NOT_FOUND,
						"요청이 없습니다: " + loanRequestId));
		ActorRelation relation = actorRelationService.relationOf(actor, request);
		LoanRequestCancellation cancellation = cancellationRepository
				.findWithReasonByLoanRequestIdIn(List.of(loanRequestId)).stream().findFirst().orElse(null);
		Loan loan = loanRepository.findById(loanRequestId).orElse(null);

		BibRecord bib = request.getBibRecord();
		return new PatronLoanRequestDetail(
				request.getId(),
				request.getRequestNo(),
				stageOf(request, cancellation),
				new PatronLoanRequestDetail.Book(bib.getTitle(), bib.getVolume(), bib.getAuthor(),
						bib.getPublisher(), bib.getPublishedYear()),
				request.getLendingLibrary().getName(),
				request.getBorrowingLibrary().getName(),
				request.getCreatedAt(),
				pickupDueDateOf(request),
				dueDateOf(request, loan),
				noticeOf(request, cancellation),
				LoanRequestStateMachine.availableActions(request.getStatus(), relation)
						.contains(LoanRequestAction.CANCEL));
	}

	@Override
	public Page<PatronLoanRequestSummary> patronList(PatronRequestScope scope, int page, int size, Actor actor) {
		Objects.requireNonNull(scope, "scope");
		Objects.requireNonNull(actor, "actor");
		if (actor.type() != ActorType.PATRON) {
			throw new ForbiddenException("이용자만 내 신청 목록을 볼 수 있습니다");
		}
		Page<LoanRequest> requests = loanRequestRepository.findPageByPatronIdAndStatusIn(
				actor.patronId(), scope.statuses(), PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id")));

		List<Long> ids = requests.getContent().stream().map(LoanRequest::getId).toList();
		Map<Long, Loan> loans = loanRepository.findAllById(ids).stream()
				.collect(Collectors.toMap(Loan::getLoanRequestId, Function.identity()));
		Map<Long, LoanRequestCancellation> cancellations = cancellationRepository
				.findWithReasonByLoanRequestIdIn(ids).stream()
				.collect(Collectors.toMap(LoanRequestCancellation::getLoanRequestId, Function.identity()));

		return requests.map(request -> new PatronLoanRequestSummary(
				request.getId(),
				request.getRequestNo(),
				stageOf(request, cancellations.get(request.getId())),
				request.getBibRecord().getTitle(),
				request.getBibRecord().getAuthor(),
				request.getLendingLibrary().getName(),
				request.getCreatedAt(),
				pickupDueDateOf(request),
				dueDateOf(request, loans.get(request.getId()))));
	}

	/** 신청자 본인이나 가족인가. 이용자용 조회는 이 둘에게만 보여준다 */
	private boolean isRequesterSide(Actor actor, LoanRequest request) {
		if (actor.type() != ActorType.PATRON) {
			return false;
		}
		ActorRelation relation = actorRelationService.relationOf(actor, request);
		return relation == ActorRelation.REQUESTER || relation == ActorRelation.FAMILY;
	}

	private static StageView stageOf(LoanRequest request, LoanRequestCancellation cancellation) {
		CancelReasonCode reason = request.getStatus() == LoanRequestStatus.CANCELLED
				? CancelReasonCode.valueOf(cancellation.getCancelReason().getCode())
				: null;
		return StageView.of(PatronStage.of(request.getStatus(), reason));
	}

	/** 수령 기한은 찾아갈 수 있는 동안에만 보여준다 */
	private static LocalDate pickupDueDateOf(LoanRequest request) {
		return request.getStatus() == LoanRequestStatus.ARRIVED ? request.getPickupDueDate() : null;
	}

	/** 반납예정일은 빌려 가 있는 동안에만 보여준다 */
	private static LocalDate dueDateOf(LoanRequest request, Loan loan) {
		return request.getStatus() == LoanRequestStatus.ON_LOAN && loan != null ? loan.getDueDate() : null;
	}

	private static String noticeOf(LoanRequest request, LoanRequestCancellation cancellation) {
		return switch (request.getStatus()) {
			case UNFULFILLABLE -> CANCEL_REQUIRED_NOTICE;
			case CANCELLED -> cancellation.getCancelReason().getPatronMessage();
			default -> null;
		};
	}
}
