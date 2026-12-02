package com.hyeon.interlibraryloan.domain.family.service.command;

import java.util.List;

/**
 * 가족으로 묶을 이용자들.
 *
 * @param patronIds 이용자 id. 서로 다른 두 명 이상이어야 한다
 */
public record LinkFamilyCommand(List<Long> patronIds) {

	public LinkFamilyCommand {
		patronIds = patronIds == null ? List.of() : List.copyOf(patronIds);
	}
}
