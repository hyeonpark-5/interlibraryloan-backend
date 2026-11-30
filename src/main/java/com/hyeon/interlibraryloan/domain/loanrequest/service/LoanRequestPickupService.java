package com.hyeon.interlibraryloan.domain.loanrequest.service;

import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestTransitionException;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CheckOutLoanCommand;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;

/**
 * 도착한 책의 수령. 이용자가 찾아가면 대출 처리하고, 수령 기한이 지나도록 찾아가지 않으면 미수령으로 처리한다.
 */
public interface LoanRequestPickupService {

	/**
	 * 대출 처리. 대출 기록을 만들고 반납예정일을 정한다.
	 * 반납예정일은 대출한 날의 요청관 정책과 달력으로 계산해 저장하고, 이후 정책이 바뀌어도 그대로 둔다.
	 * 수령 기한이 지났더라도 아직 미수령으로 처리되지 않았다면 대출할 수 있다.
	 *
	 * @throws LoanRequestTransitionException 요청관 사서가 아니거나, 도착한 상태가 아니거나,
	 *                                        받는 사람이 신청자 본인이나 가족이 아닌 경우
	 * @throws NotFoundException              요청이나 받는 이용자가 없는 경우
	 */
	void checkOut(CheckOutLoanCommand command, Actor actor);

	/**
	 * 미수령 처리. 수령 기한이 지난 요청을 미수령으로 바꾼다. 책은 요청관이 제공관으로 돌려보내게 된다.
	 * 배치가 시스템으로 부르거나, 요청관 사서가 직접 부른다.
	 *
	 * @throws LoanRequestTransitionException 시스템이나 요청관 사서가 아니거나, 도착한 상태가 아니거나,
	 *                                        수령 기한이 아직 지나지 않은 경우
	 * @throws NotFoundException              요청이 없는 경우
	 */
	void expirePickup(Long loanRequestId, Actor actor);
}
