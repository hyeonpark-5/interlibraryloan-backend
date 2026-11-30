package com.hyeon.interlibraryloan.domain.loanrequest.service;

import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestBlockedException;
import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestTransitionException;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.RequestLoanCommand;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;

/**
 * 상호대차 신청. 사전 차단을 확인하고, 자료를 배정하고, 요청 번호를 받아 요청과 신청 이력을 남긴다.
 */
public interface LoanRequestService {

	/**
	 * @throws LoanRequestTransitionException 이용자 본인이 아닌 행위자가 신청한 경우
	 * @throws LoanRequestBlockedException    사전 차단에 걸린 경우. 걸린 이유를 모두 담는다
	 * @throws NotFoundException              이용자나 자료가 없는 경우
	 */
	RequestedLoan request(RequestLoanCommand command, Actor actor);
}
