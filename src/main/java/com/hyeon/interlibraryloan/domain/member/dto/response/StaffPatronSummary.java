package com.hyeon.interlibraryloan.domain.member.dto.response;

import com.hyeon.interlibraryloan.domain.member.type.PatronStatus;

/**
 * 사서가 회원증 번호로 찾은 이용자 한 명.
 *
 * @param name       이름. 사서의 소속 도서관 이용자가 아니면 가운데를 가린다
 * @param nameMasked 이름을 가렸는가
 * @param status     이용자 상태
 */
public record StaffPatronSummary(Long patronId, String name, boolean nameMasked, String cardNumber,
		Long libraryId, String libraryName, PatronStatus status) {
}
