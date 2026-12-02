package com.hyeon.interlibraryloan.domain.family.service;

import com.hyeon.interlibraryloan.domain.family.dto.response.FamilyMemberView;
import com.hyeon.interlibraryloan.global.common.Actor;
import java.util.List;

/**
 * 사서용 가족 조회.
 */
public interface FamilyQueryService {

	/**
	 * 그 이용자의 가족 구성원. 본인도 들어 있다. 가족이 없으면 빈 목록이다.
	 * 연결된 순서대로 돌려준다. 사서의 소속 도서관 이용자가 아닌 사람은 이름을 가리고 회원증 번호를 뺀다.
	 *
	 * @throws com.hyeon.interlibraryloan.global.exception.ForbiddenException 사서가 아닌 경우
	 * @throws com.hyeon.interlibraryloan.global.exception.NotFoundException 없는 이용자인 경우
	 * @throws com.hyeon.interlibraryloan.domain.family.exception.FamilyLinkException 그 가족에 소속 도서관 이용자가 없는 경우
	 */
	List<FamilyMemberView> familyOf(Long patronId, Actor actor);
}
