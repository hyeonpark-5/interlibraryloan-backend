package com.hyeon.interlibraryloan.domain.loanrequest.service;

import com.hyeon.interlibraryloan.domain.book.entity.BibRecord;
import com.hyeon.interlibraryloan.domain.book.entity.Item;
import com.hyeon.interlibraryloan.domain.family.service.FamilyQueryService;
import com.hyeon.interlibraryloan.domain.member.type.PatronStatus;
import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.request.StaffLoanRequestSearch;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.PatronLoanRequestDetail;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.PatronLoanRequestSummary;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.StaffLoanRequestDetail;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.StaffLoanRequestSummary;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.StageView;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.Loan;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequestCancellation;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequestHistory;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.Shipment;
import com.hyeon.interlibraryloan.domain.loanrequest.policy.LoanRequestStateMachine;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestCancellationRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestHistoryRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.ShipmentRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.type.ActorRelation;
import com.hyeon.interlibraryloan.domain.loanrequest.type.CancelReasonCode;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.type.PatronRequestScope;
import com.hyeon.interlibraryloan.domain.loanrequest.type.PatronStage;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.policy.PatronNameMask;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.ActorType;
import com.hyeon.interlibraryloan.global.exception.ErrorCode;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import com.hyeon.interlibraryloan.global.exception.InvalidInputException;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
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

	/** 사서로서 요청을 볼 수 있는 관계. 참여 도서관의 사서면 모두 해당한다 */
	private static final Set<ActorRelation> LIBRARIAN_RELATIONS = EnumSet.of(ActorRelation.BORROWING_LIBRARIAN,
			ActorRelation.LENDING_LIBRARIAN, ActorRelation.RETURN_LIBRARIAN, ActorRelation.OTHER_LIBRARIAN);

	private final LoanRequestRepository loanRequestRepository;
	private final LoanRepository loanRepository;
	private final LoanRequestCancellationRepository cancellationRepository;
	private final ShipmentRepository shipmentRepository;
	private final LoanRequestHistoryRepository historyRepository;
	private final ActorRelationService actorRelationService;
	private final FamilyQueryService familyQueryService;
	private final ReceivingRestrictionChecker receivingRestrictionChecker;
	private final Clock clock;

	@Override
	public PatronLoanRequestDetail patronDetail(Long loanRequestId, Actor actor) {
		Objects.requireNonNull(loanRequestId, "loanRequestId");
		Objects.requireNonNull(actor, "actor");
		LoanRequest request = loanRequestRepository.findWithBookAndLibrariesById(loanRequestId)
				.filter(found -> isRequesterSide(actor, found))
				.orElseThrow(() -> notFound(loanRequestId));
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

	@Override
	public StaffLoanRequestDetail staffDetail(Long loanRequestId, Actor actor) {
		Objects.requireNonNull(loanRequestId, "loanRequestId");
		Objects.requireNonNull(actor, "actor");
		LoanRequest request = loanRequestRepository.findWithPartiesById(loanRequestId)
				.orElseThrow(() -> notFound(loanRequestId));
		ActorRelation relation = actorRelationService.relationOf(actor, request);
		if (!LIBRARIAN_RELATIONS.contains(relation)) {
			throw notFound(loanRequestId);
		}
		LocalDate today = LocalDate.now(clock);
		Item item = request.getItem();
		BibRecord bib = request.getBibRecord();
		Boolean requesterEligible = requesterEligible(request, actor, today);

		return new StaffLoanRequestDetail(
				request.getId(),
				request.getRequestNo(),
				request.getStatus(),
				relation,
				availableActions(request, relation, today),
				patronInfo(request, actor),
				requesterEligible,
				familyReceivers(request, actor, today, requesterEligible),
				new StaffLoanRequestDetail.Book(bib.getTitle(), bib.getVolume(), bib.getAuthor(),
						bib.getPublisher(), bib.getPublishedYear(), bib.getIsbn13()),
				new StaffLoanRequestDetail.ItemInfo(item.getId(), item.getBarcode(), item.getCallNumber(),
						item.getShelfLocation(), item.getAccessoryNote(), item.getStatus()),
				libraryInfo(request.getLendingLibrary()),
				libraryInfo(request.getBorrowingLibrary()),
				request.getCreatedAt(),
				request.getPickupDueDate(),
				loanRepository.findWithReceiverAndReturnedLibraryById(loanRequestId)
						.map(loan -> loanInfo(loan, request, actor)).orElse(null),
				shipmentRepository.findWithLibrariesByLoanRequestId(loanRequestId).stream()
						.map(LoanRequestQueryServiceImpl::shipmentInfo).toList(),
				cancellationRepository.findWithReasonByLoanRequestIdIn(List.of(loanRequestId)).stream()
						.findFirst().map(LoanRequestQueryServiceImpl::cancellationInfo).orElse(null),
				historyRepository.findByLoanRequestIdOrderByOccurredAtAscIdAsc(loanRequestId).stream()
						.map(LoanRequestQueryServiceImpl::historyRow).toList());
	}

	@Override
	public Page<StaffLoanRequestSummary> staffList(StaffLoanRequestSearch search, int page, int size, Actor actor) {
		Objects.requireNonNull(search, "search");
		Objects.requireNonNull(actor, "actor");
		if (actor.type() != ActorType.LIBRARIAN) {
			throw new ForbiddenException("사서만 도서관의 요청 목록을 볼 수 있습니다");
		}
		Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "id"));
		Page<LoanRequest> requests = search.hasRequestNo()
				? findByRequestNo(search.requestNo().strip(), actor, pageable)
				: findBySide(search, actor.libraryId(), pageable);
		return requests.map(request -> staffSummary(request, actor));
	}

	/** 요청 번호로 하나를 찾는다. 참여 도서관의 사서에게만 보여준다 */
	private Page<LoanRequest> findByRequestNo(String requestNo, Actor actor, Pageable pageable) {
		List<LoanRequest> found = loanRequestRepository.findWithPartiesByRequestNo(requestNo)
				.filter(request -> LIBRARIAN_RELATIONS.contains(actorRelationService.relationOf(actor, request)))
				.map(List::of)
				.orElse(List.of());
		return new PageImpl<>(pageable.getPageNumber() == 0 ? found : List.of(), pageable, found.size());
	}

	private Page<LoanRequest> findBySide(StaffLoanRequestSearch search, Long libraryId, Pageable pageable) {
		if (search.side() == null) {
			throw new InvalidInputException("어느 쪽 목록인지(side)나 요청 번호(requestNo) 중 하나는 있어야 합니다");
		}
		Set<LoanRequestStatus> statuses = search.status() == null
				? EnumSet.allOf(LoanRequestStatus.class)
				: EnumSet.of(search.status());
		return switch (search.side()) {
			case LENDING -> loanRequestRepository.findPageByLendingLibraryIdAndStatusIn(libraryId, statuses, pageable);
			case BORROWING ->
					loanRequestRepository.findPageByBorrowingLibraryIdAndStatusIn(libraryId, statuses, pageable);
			// 반납받아 가지고 있는 요청은 모두 반납됨 상태다. 다른 상태로 거르면 나올 것이 없다
			case RETURNED_HERE -> statuses.contains(LoanRequestStatus.RETURNED)
					? loanRequestRepository.findPageReturnedAtThirdLibrary(libraryId, pageable)
					: Page.empty(pageable);
		};
	}

	private static StaffLoanRequestSummary staffSummary(LoanRequest request, Actor actor) {
		Item item = request.getItem();
		return new StaffLoanRequestSummary(
				request.getId(),
				request.getRequestNo(),
				request.getStatus(),
				request.getBibRecord().getTitle(),
				item.getBarcode(),
				item.getCallNumber(),
				patronInfo(request, actor).name(),
				request.getLendingLibrary().getName(),
				request.getBorrowingLibrary().getName(),
				request.getCreatedAt(),
				request.getPickupDueDate());
	}

	private static NotFoundException notFound(Long loanRequestId) {
		return new NotFoundException(ErrorCode.LOAN_REQUEST_NOT_FOUND, "요청이 없습니다: " + loanRequestId);
	}

	/**
	 * 상태머신이 허용하는 행동 중에서 지금 눌러도 되는 것만 남긴다.
	 * 미수령 처리는 수령 기한이 지나야 할 수 있으므로 그 전에는 뺀다.
	 */
	private static List<LoanRequestAction> availableActions(LoanRequest request, ActorRelation relation,
			LocalDate today) {
		return LoanRequestStateMachine.availableActions(request.getStatus(), relation).stream()
				.filter(action -> action != LoanRequestAction.EXPIRE_PICKUP || request.isPickupDeadlinePassed(today))
				.toList();
	}

	/**
	 * 요청관 사서에게만 이용자 id와 이름, 회원번호를 그대로 보여준다.
	 * 관계가 아니라 소속 도서관으로 가린다. 요청관에서 반납받으면 그 사서의 관계가 반납 도서관 사서로 바뀌기 때문이다.
	 */
	private static StaffLoanRequestDetail.PatronInfo patronInfo(LoanRequest request, Actor actor) {
		Patron patron = request.getPatron();
		boolean borrowingSide = Objects.equals(actor.libraryId(), request.getBorrowingLibrary().getId());
		return borrowingSide
				? new StaffLoanRequestDetail.PatronInfo(patron.getId(), patron.getName(), patron.getCardNumber(), false)
				: new StaffLoanRequestDetail.PatronInfo(null, PatronNameMask.mask(patron.getName()), null, true);
	}

	/** 신청자가 지금 책을 받을 수 있는가. 요청관 사서가 아니면 null */
	private Boolean requesterEligible(LoanRequest request, Actor actor, LocalDate today) {
		if (!Objects.equals(actor.libraryId(), request.getBorrowingLibrary().getId())) {
			return null;
		}
		return !receivingRestrictionChecker.isRestricted(request.getPatron().getId(),
				request.getLendingLibrary().getId(), today);
	}

	/** 신청자 대신 받을 수 있는 가족. 책을 건네는 요청관 사서에게만 보여준다 */
	private List<StaffLoanRequestDetail.FamilyReceiver> familyReceivers(LoanRequest request, Actor actor,
			LocalDate today, Boolean requesterEligible) {
		if (requesterEligible == null) {
			return List.of();
		}
		return familyQueryService.familyPatronsOf(request.getPatron().getId()).stream()
				.map(family -> new StaffLoanRequestDetail.FamilyReceiver(family.getId(), family.getName(),
						family.getLibrary().getName(),
						requesterEligible
								&& family.getStatus() != PatronStatus.WITHDRAWN
								&& !receivingRestrictionChecker.isRestricted(family.getId(),
										request.getLendingLibrary().getId(), today)))
				.toList();
	}

	private static StaffLoanRequestDetail.LibraryInfo libraryInfo(Library library) {
		return new StaffLoanRequestDetail.LibraryInfo(library.getId(), library.getCode(), library.getName());
	}

	private static StaffLoanRequestDetail.LoanInfo loanInfo(Loan loan, LoanRequest request, Actor actor) {
		return new StaffLoanRequestDetail.LoanInfo(receiverInfo(loan, request, actor), loan.getCheckedOutAt(),
				loan.getDueDate(), loan.getReturnedAt(),
				loan.getReturnedLibrary() == null ? null : loan.getReturnedLibrary().getName());
	}

	/** 받아간 사람의 이름은 신청자 이름과 같은 기준으로 가린다. 요청관 사서에게만 그대로 보여준다 */
	private static StaffLoanRequestDetail.ReceiverInfo receiverInfo(Loan loan, LoanRequest request, Actor actor) {
		Patron receiver = loan.getReceivedBy();
		boolean requester = Objects.equals(receiver.getId(), request.getPatron().getId());
		boolean borrowingSide = Objects.equals(actor.libraryId(), request.getBorrowingLibrary().getId());
		return borrowingSide
				? new StaffLoanRequestDetail.ReceiverInfo(receiver.getName(), requester, false)
				: new StaffLoanRequestDetail.ReceiverInfo(PatronNameMask.mask(receiver.getName()), requester, true);
	}

	private static StaffLoanRequestDetail.ShipmentInfo shipmentInfo(Shipment shipment) {
		return new StaffLoanRequestDetail.ShipmentInfo(shipment.getDirection(), shipment.getFromLibrary().getName(),
				shipment.getToLibrary().getName(), shipment.getTrackingNo(), shipment.getConditionNote(),
				shipment.getShippedAt(), shipment.getReceivedAt());
	}

	private static StaffLoanRequestDetail.CancellationInfo cancellationInfo(LoanRequestCancellation cancellation) {
		return new StaffLoanRequestDetail.CancellationInfo(cancellation.getCancelReason().getCode(),
				cancellation.getCancelReason().getName(), cancellation.getMemo(), cancellation.getCreatedAt());
	}

	private static StaffLoanRequestDetail.HistoryRow historyRow(LoanRequestHistory row) {
		return new StaffLoanRequestDetail.HistoryRow(row.getAction(), row.getFromStatus(), row.getToStatus(),
				row.getActorType(), row.getNote(), row.getOccurredAt());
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
