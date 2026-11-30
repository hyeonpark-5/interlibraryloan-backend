package com.hyeon.interlibraryloan.domain.loanrequest.service;

import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestTransitionException;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CancelLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.MarkUnfulfillableCommand;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.InvalidInputException;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;

/**
 * 발송 전 흐름. 취소, 발송 불가 확인, 발송 재개.
 * <p>
 * 자료는 취소될 때 사유에 따라 처리한다. 발송 불가 확인만 한 동안에는 자료가 배정된 채로 남는다.
 */
public interface LoanRequestCancelService {

	/**
	 * 발송 불가 확인. 사유를 기록하고 요청을 이용자의 취소를 기다리는 상태로 둔다.
	 *
	 * @throws LoanRequestTransitionException 제공관 사서가 아니거나, 발송 전 상태가 아니거나, 제공관 사유가 아닌 경우
	 * @throws InvalidInputException          사유가 요구하는 메모가 없는 경우
	 * @throws NotFoundException              요청이 없는 경우
	 */
	void markUnfulfillable(MarkUnfulfillableCommand command, Actor actor);

	/**
	 * 발송 재개. 발송 불가로 확인했던 책을 다시 찾았을 때, 이용자와 협의한 뒤 발송 대기로 되돌린다.
	 * 기록해 둔 발송 불가 사유는 지운다. 확인했다가 되돌린 사실은 상태 이력에 남는다.
	 * 자료는 그동안 배정된 채로 있었으므로 손대지 않는다.
	 *
	 * @throws LoanRequestTransitionException 제공관 사서가 아니거나 발송 불가 확인 상태가 아닌 경우
	 * @throws NotFoundException              요청이 없는 경우
	 */
	void resume(Long loanRequestId, Actor actor);

	/**
	 * 취소. 사유를 남기고, 사유에 따라 배정 자료를 처리한다.
	 * 발송 불가 확인 뒤의 취소는 누가 하든 그때 기록한 사유로 처리한다.
	 *
	 * @throws LoanRequestTransitionException 이 관계로는 취소할 수 없거나, 취소할 수 없는 상태이거나, 고를 수 없는 사유인 경우
	 * @throws InvalidInputException          사유가 없거나, 사유가 요구하는 메모가 없는 경우
	 * @throws NotFoundException              요청이 없는 경우
	 */
	void cancel(CancelLoanCommand command, Actor actor);
}
