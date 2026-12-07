package com.hyeon.interlibraryloan.domain.loanrequest.service;

import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.PatronHomeResponse;
import com.hyeon.interlibraryloan.global.common.Actor;

/**
 * 이용자 홈 화면 조회.
 */
public interface PatronHomeService {

	/**
	 * 이용자 본인의 홈 화면에 필요한 것을 한 번에 돌려준다.
	 * 이용 제한, 반납하지 않은 연체, 신청 한도, 단계별 건수, 가장 급한 한 건, 소속 도서관의 오늘 사정이다.
	 *
	 * @throws com.hyeon.interlibraryloan.global.exception.ForbiddenException 이용자가 아닐 때
	 */
	PatronHomeResponse home(Actor actor);
}
