package com.hyeon.interlibraryloan.domain.family.dto.response;

import java.util.List;

/**
 * 사서가 보는 한 가족.
 *
 * @param members 가족 구성원. 연결된 순서다. 가족이 없으면 비어 있다
 */
public record FamilyView(List<FamilyMemberView> members) {

	public FamilyView {
		members = List.copyOf(members);
	}
}
