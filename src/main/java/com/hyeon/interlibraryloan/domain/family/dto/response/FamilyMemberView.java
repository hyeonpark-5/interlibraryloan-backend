package com.hyeon.interlibraryloan.domain.family.dto.response;

import java.time.Instant;

/**
 * 사서가 보는 가족 구성원 한 명.
 *
 * @param name        이름. 사서의 소속 도서관 이용자가 아니면 가운데를 가린다
 * @param nameMasked  이름을 가렸는가
 * @param cardNumber  회원증 번호. 사서의 소속 도서관 이용자가 아니면 null
 * @param joinedAt    가족으로 연결된 시각
 */
public record FamilyMemberView(Long patronId, String name, boolean nameMasked, String cardNumber,
		Long libraryId, String libraryName, Instant joinedAt) {
}
