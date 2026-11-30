package com.hyeon.interlibraryloan.loanrequest.application.query;

import com.hyeon.interlibraryloan.common.exception.ForbiddenException;
import com.hyeon.interlibraryloan.common.exception.NotFoundException;
import com.hyeon.interlibraryloan.common.vo.Actor;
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
}
