package com.hyeon.interlibraryloan.domain.member.service;

import com.hyeon.interlibraryloan.domain.member.dto.response.StaffPatronSummary;
import com.hyeon.interlibraryloan.global.common.Actor;

/**
 * 사서용 이용자 찾기.
 */
public interface StaffPatronQueryService {

	/**
	 * 회원증 번호로 이용자 한 명을 찾는다. 회원증 번호는 도서관 안에서만 유일하므로 도서관과 함께 찾는다.
	 * 사서의 소속 도서관 이용자가 아니면 이름을 가린다.
	 *
	 * @param libraryId 회원증을 발급한 도서관. null이면 사서의 소속 도서관
	 * @throws com.hyeon.interlibraryloan.global.exception.ForbiddenException 사서가 아닌 경우
	 * @throws com.hyeon.interlibraryloan.global.exception.InvalidInputException 회원증 번호가 비어 있는 경우
	 * @throws com.hyeon.interlibraryloan.global.exception.NotFoundException 그런 이용자가 없는 경우
	 */
	StaffPatronSummary findByCardNumber(Long libraryId, String cardNumber, Actor actor);
}
