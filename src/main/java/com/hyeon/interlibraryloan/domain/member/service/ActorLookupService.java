package com.hyeon.interlibraryloan.domain.member.service;

import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import com.hyeon.interlibraryloan.global.exception.UnauthenticatedException;

/**
 * 계정으로 행위자를 찾는다. 요청한 사람이 이용자인지 사서인지, 어느 도서관 소속인지 채운다.
 */
public interface ActorLookupService {

	/**
	 * 계정 id로 행위자를 만든다.
	 * 이용자 계정이면 이용자 행위자, 사서나 도서관 관리자 계정이면 사서 행위자다.
	 *
	 * @throws UnauthenticatedException 계정이 없거나, 사용 중지된 계정이거나, 이용자 정보나 직원 정보가 없는 계정인 경우
	 * @throws ForbiddenException       시스템 관리자 계정인 경우. 시스템 관리자는 상호대차 업무를 할 수 없다
	 */
	Actor actorOf(Long userId);
}
