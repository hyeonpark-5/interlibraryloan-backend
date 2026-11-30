package com.hyeon.interlibraryloan.loanrequest.application;

import com.hyeon.interlibraryloan.common.vo.Actor;
import com.hyeon.interlibraryloan.library.application.LibraryCalendarService;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.Loan;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.LoanRequest;
import com.hyeon.interlibraryloan.loanrequest.domain.exception.LoanRequestTransitionException;
import com.hyeon.interlibraryloan.loanrequest.domain.repository.LoanRepository;
import com.hyeon.interlibraryloan.loanrequest.domain.repository.LoanRequestRepository;
import com.hyeon.interlibraryloan.loanrequest.domain.type.ActorRelation;
import com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestAction;
import com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.member.domain.entity.Patron;
import com.hyeon.interlibraryloan.member.domain.repository.PatronRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.NoSuchElementException;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 도착한 책의 수령. 이용자가 찾아가면 대출 처리하고, 수령 기한이 지나도록 찾아가지 않으면 미수령으로 처리한다.
 * <p>
 * 요청 행을 먼저 잠근다. 데스크의 대출 처리와 배치의 미수령 처리가 동시에 들어와도 한 줄로 서서,
 * 뒤에 온 쪽은 바뀐 상태를 보고 상태머신에서 거부된다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LoanRequestPickupService {

	private final LoanRequestRepository loanRequestRepository;
	private final LoanRepository loanRepository;
	private final PatronRepository patronRepository;
	private final ActorRelationService actorRelationService;
	private final LibraryCalendarService libraryCalendarService;
	private final LoanRequestHistoryRecorder historyRecorder;
	private final Clock clock;

	/**
	 * 대출 처리. 대출 기록을 만들고 반납예정일을 정한다.
	 * 반납예정일은 대출한 날의 요청관 정책과 달력으로 계산해 저장하고, 이후 정책이 바뀌어도 그대로 둔다.
	 * 수령 기한이 지났더라도 아직 미수령으로 처리되지 않았다면 대출할 수 있다.
	 *
	 * @throws LoanRequestTransitionException 요청관 사서가 아니거나, 도착한 상태가 아니거나,
	 *                                        받는 사람이 신청자 본인이나 가족이 아닌 경우
	 * @throws NoSuchElementException         요청이나 받는 이용자가 없는 경우
	 */
	@Transactional
	public void checkOut(CheckOutLoanCommand command, Actor actor) {
		Objects.requireNonNull(command, "command");
		Objects.requireNonNull(actor, "actor");
		LoanRequest loanRequest = lock(command.loanRequestId());
		ActorRelation relation = actorRelationService.relationOf(actor, loanRequest);
		LoanRequestStatus from = loanRequest.getStatus();
		Instant now = clock.instant();
		Patron receiver = patronRepository.findById(command.receiverPatronId())
				.orElseThrow(() -> new NoSuchElementException("받는 이용자가 없습니다: " + command.receiverPatronId()));
		ActorRelation receiverRelation = actorRelationService.receiverRelationOf(receiver.getId(), loanRequest);
		LocalDate dueDate = libraryCalendarService.loanDueDate(
				loanRequest.getBorrowingLibrary().getId(), LocalDate.now(clock));

		loanRequest.checkOut(relation, receiverRelation);
		loanRepository.save(Loan.checkOut(loanRequest, receiver, now, dueDate));
		historyRecorder.record(loanRequest, from, LoanRequestAction.CHECK_OUT, actor, null, now);
	}

	/**
	 * 미수령 처리. 수령 기한이 지난 요청을 미수령으로 바꾼다. 책은 요청관이 제공관으로 돌려보내게 된다.
	 * 배치가 시스템으로 부르거나, 요청관 사서가 직접 부른다.
	 *
	 * @throws LoanRequestTransitionException 시스템이나 요청관 사서가 아니거나, 도착한 상태가 아니거나,
	 *                                        수령 기한이 아직 지나지 않은 경우
	 * @throws NoSuchElementException         요청이 없는 경우
	 */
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
				.orElseThrow(() -> new NoSuchElementException("요청이 없습니다: " + loanRequestId));
	}
}
