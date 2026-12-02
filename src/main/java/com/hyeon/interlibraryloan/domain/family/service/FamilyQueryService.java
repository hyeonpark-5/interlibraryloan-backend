package com.hyeon.interlibraryloan.domain.family.service;

import com.hyeon.interlibraryloan.domain.family.dto.response.FamilyMemberView;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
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

	/**
	 * 두 이용자가 가족인가. 같은 가족 그룹에 속해 있으면 가족이다.
	 * 같은 사람이거나 한쪽이라도 가족 그룹이 없으면 아니다.
	 * 다른 기능이 권한을 가릴 때 쓰는 조회라 행위자를 받지 않는다.
	 */
	boolean isFamily(Long patronId, Long otherPatronId);

	/**
	 * 그 이용자와 가족으로 묶인 다른 이용자들. 본인은 들어 있지 않다. 가족이 없으면 빈 목록이다.
	 * 소속 도서관을 함께 읽어 돌려준다. 다른 기능이 쓰는 조회라 행위자를 받지 않는다.
	 */
	List<Patron> familyPatronsOf(Long patronId);
}
