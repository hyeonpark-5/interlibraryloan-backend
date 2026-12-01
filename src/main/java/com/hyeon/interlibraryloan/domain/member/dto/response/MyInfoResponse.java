package com.hyeon.interlibraryloan.domain.member.dto.response;

import com.hyeon.interlibraryloan.domain.member.type.UserRole;
import com.hyeon.interlibraryloan.global.common.ActorType;

/**
 * 지금 요청한 사람의 정보. 화면이 이용자용과 사서용 가운데 무엇을 보여줄지, 누구로 표시할지 정하는 데 쓴다.
 *
 * @param type     이용자인지 사서인지. 화면을 가르는 기준이다. 도서관 관리자도 사서다
 * @param role     계정 역할. 사서와 도서관 관리자를 구분할 때 쓴다
 * @param library  이용자는 소속 도서관, 사서는 근무 도서관
 * @param patronId 이용자 id. 이용자일 때만 있다
 */
public record MyInfoResponse(Long userId, String loginId, ActorType type, UserRole role, String name,
		LibraryInfo library, Long patronId) {

	public record LibraryInfo(Long libraryId, String code, String name) {
	}
}
