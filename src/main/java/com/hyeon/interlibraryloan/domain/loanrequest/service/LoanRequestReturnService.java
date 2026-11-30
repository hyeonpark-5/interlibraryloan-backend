package com.hyeon.interlibraryloan.domain.loanrequest.service;

import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestTransitionException;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CheckInLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CompleteLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.ReturnShipLoanCommand;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.InvalidInputException;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;

/**
 * 책이 제공관으로 돌아가 요청이 끝나기까지. 반납, 분실, 회송, 완료.
 */
public interface LoanRequestReturnService {

	/**
	 * 반납. 사서의 소속 도서관이 책을 반납받은 도서관으로 대출 기록에 남는다.
	 * 누가 가져왔는지는 따지지 않는다. 가족이나 다른 사람이 대신 반납해도 된다.
	 * <ul>
	 *   <li>제공관에서 받으면 그 자리에서 검수하고 바로 완료한다. 자료는 검수 결과대로 처리한다.</li>
	 *   <li>요청관이나 다른 참여 도서관에서 받으면 반납됨이 되고, 그 도서관이 제공관으로 회송한다.</li>
	 * </ul>
	 *
	 * @throws LoanRequestTransitionException 참여 도서관 사서가 아니거나, 대출 중이 아니거나, 부록을 확인하지 않은 경우
	 * @throws InvalidInputException          제공관에서 받는데 검수 결과가 없는 경우
	 * @throws NotFoundException              요청이 없는 경우
	 */
	void checkIn(CheckInLoanCommand command, Actor actor);

	/**
	 * 분실 처리. 요청과 자료가 모두 분실로 끝난다. 변상 절차는 다루지 않고 사유만 이력에 남긴다.
	 *
	 * @param note 분실 경위. 없어도 된다
	 * @throws LoanRequestTransitionException 요청관 사서가 아니거나 대출 중이 아닌 경우
	 * @throws NotFoundException              요청이 없는 경우
	 */
	void reportLost(Long loanRequestId, String note, Actor actor);

	/**
	 * 회송. 책을 가진 도서관에서 제공관으로 보내는 배송 기록을 남긴다.
	 * 반납된 책은 반납받은 도서관 사서가, 찾아가지 않은 책은 요청관 사서가 보낸다.
	 * 어느 쪽이든 보내는 사서의 소속 도서관이 출발지다.
	 *
	 * @throws LoanRequestTransitionException 책을 가진 도서관의 사서가 아니거나, 반납됨이나 미수령 상태가 아닌 경우
	 * @throws NotFoundException              요청이 없는 경우
	 */
	void returnShip(ReturnShipLoanCommand command, Actor actor);

	/**
	 * 완료. 회송 배송을 받은 것으로 기록하고, 검수 결과대로 자료를 처리한다.
	 * 정상이면 서가로 돌아가 다시 신청받을 수 있고, 훼손이면 훼손 상태로 남는다.
	 *
	 * @throws LoanRequestTransitionException 제공관 사서가 아니거나 회송된 상태가 아닌 경우
	 * @throws NotFoundException              요청이 없는 경우
	 */
	void complete(CompleteLoanCommand command, Actor actor);
}
