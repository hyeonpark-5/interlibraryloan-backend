package com.hyeon.interlibraryloan.domain.loanrequest.service;

import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestTransitionException;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.ShipLoanCommand;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;

/**
 * 발송과 도착. 책이 제공관을 떠나 요청관에 닿기까지다.
 */
public interface LoanRequestShipmentService {

	/**
	 * 발송. 배송 기록을 남기고 자료를 상호대차로 나간 상태로 바꾼다. 이때부터 이용자는 취소할 수 없다.
	 *
	 * @throws LoanRequestTransitionException 제공관 사서가 아니거나 발송 대기 상태가 아닌 경우
	 * @throws NotFoundException              요청이 없는 경우
	 */
	void ship(ShipLoanCommand command, Actor actor);

	/**
	 * 도착 확인. 발송 배송을 받은 것으로 기록하고 수령 기한을 정한다.
	 * 수령 기한은 도착한 날의 요청관 정책과 달력으로 계산해 저장하고, 이후 정책이 바뀌어도 그대로 둔다.
	 *
	 * @throws LoanRequestTransitionException 요청관 사서가 아니거나 발송된 상태가 아닌 경우
	 * @throws NotFoundException              요청이 없는 경우
	 */
	void arrive(Long loanRequestId, Actor actor);
}
