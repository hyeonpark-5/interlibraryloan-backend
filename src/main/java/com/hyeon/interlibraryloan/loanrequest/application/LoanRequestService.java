package com.hyeon.interlibraryloan.loanrequest.application;

import com.hyeon.interlibraryloan.book.domain.entity.Item;
import com.hyeon.interlibraryloan.book.domain.repository.ItemRepository;
import com.hyeon.interlibraryloan.common.type.ActorType;
import com.hyeon.interlibraryloan.common.vo.Actor;
import com.hyeon.interlibraryloan.library.domain.entity.Library;
import com.hyeon.interlibraryloan.library.domain.entity.LibraryPolicy;
import com.hyeon.interlibraryloan.library.domain.repository.LibraryPolicyRepository;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.LoanRequest;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.LoanRequestHistory;
import com.hyeon.interlibraryloan.loanrequest.domain.exception.LoanRequestBlockedException;
import com.hyeon.interlibraryloan.loanrequest.domain.exception.LoanRequestTransitionException;
import com.hyeon.interlibraryloan.loanrequest.domain.exception.LoanRequestTransitionException.Rejection;
import com.hyeon.interlibraryloan.loanrequest.domain.policy.LoanRequestEligibility;
import com.hyeon.interlibraryloan.loanrequest.domain.policy.LoanRequestStateMachine;
import com.hyeon.interlibraryloan.loanrequest.domain.repository.LoanRepository;
import com.hyeon.interlibraryloan.loanrequest.domain.repository.LoanRequestHistoryRepository;
import com.hyeon.interlibraryloan.loanrequest.domain.repository.LoanRequestRepository;
import com.hyeon.interlibraryloan.loanrequest.domain.type.ActorRelation;
import com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestAction;
import com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.loanrequest.domain.type.RequestBlockReason;
import com.hyeon.interlibraryloan.loanrequest.domain.vo.RequestConditions;
import com.hyeon.interlibraryloan.loanrequest.domain.vo.RequestNo;
import com.hyeon.interlibraryloan.member.domain.entity.Patron;
import com.hyeon.interlibraryloan.member.domain.repository.PatronRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 상호대차 신청. 사전 차단을 확인하고, 자료를 배정하고, 요청 번호를 받아 요청과 신청 이력을 남긴다.
 * <p>
 * 동시에 들어온 신청은 행 잠금으로 줄을 세운다.
 * <ul>
 *   <li>이용자 행을 먼저 잠근다. 같은 이용자가 동시에 두 건을 신청해 진행 중 한도를 넘거나 같은 서지를 두 번 신청하는 일을 막는다.</li>
 *   <li>그다음 자료 행을 잠근다. 같은 자료를 두 사람이 동시에 신청하면 뒤 사람은 기다렸다가 이미 배정된 자료를 보고 차단된다.</li>
 *   <li>요청 번호는 모든 확인이 끝난 뒤 받는다. 차단된 신청은 번호를 쓰지 않는다.</li>
 * </ul>
 * 모든 신청이 이용자, 자료, 번호 카운터 순서로 잠그므로 서로 기다리다 멈추는 일이 없다.
 * DB의 부분 유니크 인덱스는 이 잠금을 우회한 경우를 막는 마지막 안전장치로 남는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LoanRequestService {

	private final PatronRepository patronRepository;
	private final ItemRepository itemRepository;
	private final LibraryPolicyRepository libraryPolicyRepository;
	private final LoanRequestRepository loanRequestRepository;
	private final LoanRepository loanRepository;
	private final LoanRequestHistoryRepository historyRepository;
	private final RequestNoIssuer requestNoIssuer;
	private final Clock clock;

	/**
	 * @throws LoanRequestTransitionException 이용자 본인이 아닌 행위자가 신청한 경우
	 * @throws LoanRequestBlockedException    사전 차단에 걸린 경우. 걸린 이유를 모두 담는다
	 * @throws NoSuchElementException         이용자나 자료가 없는 경우
	 */
	@Transactional
	public RequestedLoan request(RequestLoanCommand command, Actor actor) {
		Objects.requireNonNull(command, "command");
		Objects.requireNonNull(actor, "actor");
		LoanRequestStateMachine.request(relationOf(actor));
		Instant now = clock.instant();
		LocalDate today = LocalDate.now(clock);

		Patron patron = patronRepository.findByIdForUpdate(actor.patronId())
				.orElseThrow(() -> new NoSuchElementException("이용자가 없습니다: " + actor.patronId()));
		requireOwnAccount(patron, actor);
		Item item = itemRepository.findByIdForUpdate(command.itemId())
				.orElseThrow(() -> new NoSuchElementException("자료가 없습니다: " + command.itemId()));
		LibraryPolicy lendingPolicy = policyOf(item.getLibrary());

		Set<RequestBlockReason> reasons = LoanRequestEligibility.evaluate(conditions(patron, item, lendingPolicy, today));
		if (!reasons.isEmpty()) {
			throw new LoanRequestBlockedException(reasons);
		}

		item.reserveForInterlibrary(lendingPolicy.getNewBookBlockDays(), today);
		RequestNo requestNo = requestNoIssuer.issue(today);
		LoanRequest loanRequest = loanRequestRepository.save(LoanRequest.create(requestNo.value(), patron, item));
		historyRepository.save(LoanRequestHistory.record(loanRequest, null, LoanRequestStatus.REQUESTED,
				LoanRequestAction.REQUEST, ActorType.PATRON, patron.getAppUser(), null, now));
		return new RequestedLoan(loanRequest.getId(), requestNo);
	}

	/**
	 * 사전 차단에 필요한 사실을 모은다.
	 * 진행 중 한도는 요청관(이용자 소속 도서관) 정책을, 신간 제한은 제공관(자료 소장 도서관) 정책을 따른다.
	 */
	private RequestConditions conditions(Patron patron, Item item, LibraryPolicy lendingPolicy, LocalDate today) {
		Library borrowing = patron.getLibrary();
		Library lending = item.getLibrary();
		Set<LoanRequestStatus> active = LoanRequestStatus.patronActiveStatuses();
		return new RequestConditions(
				patron.getStatus(),
				patron.getSuspendedUntil(),
				loanRepository.existsOverdueAtLendingLibrary(patron.getId(), lending.getId(), today),
				Math.toIntExact(loanRequestRepository.countByPatronIdAndStatusIn(patron.getId(), active)),
				policyOf(borrowing).getMaxActiveRequests(),
				loanRequestRepository.existsByPatronIdAndBibRecordIdAndStatusIn(
						patron.getId(), item.getBibRecord().getId(), active),
				Objects.equals(borrowing.getId(), lending.getId()),
				borrowing.isInterlibraryEnabled(),
				lending.isInterlibraryEnabled(),
				item.interlibraryIneligibleReasons(lendingPolicy.getNewBookBlockDays(), today),
				today);
	}

	/** 아직 요청이 없으므로 신청에서는 이용자 본인이면 신청자, 그 밖에는 관계 없음이다 */
	private static ActorRelation relationOf(Actor actor) {
		return actor.type() == ActorType.PATRON ? ActorRelation.REQUESTER : ActorRelation.NONE;
	}

	/** 행위자 계정이 그 이용자의 계정이어야 한다. 이력에 남길 계정이기도 하다 */
	private static void requireOwnAccount(Patron patron, Actor actor) {
		if (patron.getAppUser() == null || !Objects.equals(patron.getAppUser().getId(), actor.userId())) {
			throw new LoanRequestTransitionException(Rejection.NOT_PERMITTED, "본인 계정으로만 신청할 수 있습니다");
		}
	}

	private LibraryPolicy policyOf(Library library) {
		return libraryPolicyRepository.findById(library.getId())
				.orElseThrow(() -> new IllegalStateException("도서관 정책이 없습니다: " + library.getCode()));
	}
}
