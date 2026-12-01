package com.hyeon.interlibraryloan.domain.loanrequest.service;

import com.hyeon.interlibraryloan.domain.loanrequest.dto.request.StaffLoanRequestSearch;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.PatronLoanRequestDetail;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.PatronLoanRequestSummary;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.StaffLoanRequestDetail;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.StaffLoanRequestSummary;
import com.hyeon.interlibraryloan.domain.loanrequest.type.PatronRequestScope;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import com.hyeon.interlibraryloan.global.exception.InvalidInputException;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import org.springframework.data.domain.Page;

/**
 * 상호대차 요청 조회. 상태를 바꾸지 않는다.
 * <p>
 * 보는 사람에 따라 보여주는 내용이 다르다. 이용자에게는 내부 상태 대신 이용자 표시 단계를 준다.
 */
public interface LoanRequestQueryService {

	/**
	 * 이용자가 자기 신청 한 건을 본다.
	 *
	 * @throws NotFoundException 요청이 없거나, 신청자 본인이 아닌 경우.
	 *                           남의 요청이 있는지 알 수 없도록 둘을 구분하지 않는다
	 */
	PatronLoanRequestDetail patronDetail(Long loanRequestId, Actor actor);

	/**
	 * 이용자가 자기 신청 목록을 본다. 최근에 신청한 것부터 나온다.
	 *
	 * @param page 쪽 번호. 0부터 센다
	 * @param size 한 쪽에 담는 건수
	 * @throws ForbiddenException 이용자가 아닌 경우
	 */
	Page<PatronLoanRequestSummary> patronList(PatronRequestScope scope, int page, int size, Actor actor);

	/**
	 * 사서가 요청 한 건을 본다. 요청관, 제공관뿐 아니라 그 밖의 참여 도서관 사서도 볼 수 있다.
	 * 반납은 참여 도서관 어디서나 받기 때문이다.
	 * <ul>
	 *   <li>지금 그 사서가 할 수 있는 행동 목록을 담는다. 미수령 처리는 수령 기한이 지났을 때만 넣는다.</li>
	 *   <li>이용자 id와 이름, 회원번호는 요청관 사서에게만 그대로 보여준다.
	 *       그 밖의 사서에게는 이름을 가리고 이용자 id와 회원번호를 뺀다.</li>
	 * </ul>
	 *
	 * @throws NotFoundException 요청이 없거나, 참여 도서관의 사서가 아닌 경우
	 */
	StaffLoanRequestDetail staffDetail(Long loanRequestId, Actor actor);

	/**
	 * 사서가 자기 도서관의 요청 목록을 본다. 일감 목록이라 먼저 들어온 것부터 나온다.
	 * <ul>
	 *   <li>요청 번호가 있으면 그 번호의 요청 하나만 찾는다. 참여 도서관의 사서면 어느 도서관의 요청이든 찾을 수 있다.
	 *       요청관도 제공관도 아닌 도서관에서 반납받을 때 이렇게 찾는다. 없으면 빈 목록이다.</li>
	 *   <li>요청 번호가 없으면 어느 쪽 목록인지에 따라 우리 도서관의 요청을 보여주고, 상태로 거를 수 있다.</li>
	 *   <li>이용자 이름은 요청관 사서에게만 그대로 보여준다.</li>
	 * </ul>
	 *
	 * @param page 쪽 번호. 0부터 센다
	 * @param size 한 쪽에 담는 건수
	 * @throws ForbiddenException    사서가 아닌 경우
	 * @throws InvalidInputException 요청 번호도, 어느 쪽 목록인지도 없는 경우
	 */
	Page<StaffLoanRequestSummary> staffList(StaffLoanRequestSearch search, int page, int size, Actor actor);
}
