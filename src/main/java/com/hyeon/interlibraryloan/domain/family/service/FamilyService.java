package com.hyeon.interlibraryloan.domain.family.service;

import com.hyeon.interlibraryloan.domain.family.service.command.LinkFamilyCommand;
import com.hyeon.interlibraryloan.global.common.Actor;

/**
 * 가족 묶기와 풀기. 사서가 서류(가족관계증명서와 전원의 신분증)를 확인한 뒤에 한다.
 * 가족으로 묶인 이용자는 서로의 상호대차 책을 대신 받을 수 있다.
 */
public interface FamilyService {

	/**
	 * 이용자들을 한 가족으로 묶는다.
	 * <ul>
	 *   <li>아무도 가족이 없으면 새 가족을 만든다.</li>
	 *   <li>일부가 이미 한 가족이면 나머지를 그 가족에 넣는다.</li>
	 *   <li>모두 이미 같은 가족이면 아무것도 바꾸지 않는다.</li>
	 * </ul>
	 * 묶는 이용자 가운데 한 명 이상이 사서의 소속 도서관 이용자여야 한다.
	 * 탈퇴했거나 미수령 제한 중인 이용자는 묶을 수 없다. 이미 가족인 사람이 나중에 제한돼도 가족은 그대로다.
	 *
	 * @return 가족 그룹 id
	 * @throws com.hyeon.interlibraryloan.global.exception.ForbiddenException 사서가 아닌 경우
	 * @throws com.hyeon.interlibraryloan.global.exception.InvalidInputException 서로 다른 이용자가 두 명 미만인 경우
	 * @throws com.hyeon.interlibraryloan.global.exception.NotFoundException 없는 이용자가 있는 경우
	 * @throws com.hyeon.interlibraryloan.domain.family.exception.FamilyLinkException 소속 도서관 이용자가 없거나,
	 *         서로 다른 가족에 걸쳐 있거나, 탈퇴했거나 미수령 제한 중인 이용자가 있거나, 최대 인원을 넘는 경우
	 */
	Long link(LinkFamilyCommand command, Actor actor);

	/**
	 * 이용자를 가족에서 뺀다. 빼고 나서 한 명만 남으면 그 사람도 빼고 가족을 없앤다.
	 * 그 가족 구성원 가운데 한 명 이상이 사서의 소속 도서관 이용자여야 한다.
	 *
	 * @throws com.hyeon.interlibraryloan.global.exception.ForbiddenException 사서가 아닌 경우
	 * @throws com.hyeon.interlibraryloan.global.exception.NotFoundException 가족으로 묶여 있지 않은 이용자인 경우
	 * @throws com.hyeon.interlibraryloan.domain.family.exception.FamilyLinkException 그 가족에 소속 도서관 이용자가 없는 경우
	 */
	void remove(Long patronId, Actor actor);
}
