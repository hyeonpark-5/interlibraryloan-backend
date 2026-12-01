package com.hyeon.interlibraryloan.domain.book.type;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 바깥에서 받아온 소장 자료를 넣지 않고 건너뛰는 이유. 적재 결과에 이유별 건수를 남긴다.
 */
@Getter
@RequiredArgsConstructor
public enum HoldingSkipReason {

	MISSING_REQUIRED_VALUE("책 고유키, 도서관 코드, 등록번호, 제목 가운데 없는 것이 있거나 너무 깁니다"),
	NO_ISBN("ISBN이 없습니다"),
	INVALID_ISBN("ISBN의 자릿수나 검증 숫자가 맞지 않습니다"),
	OTHER_LIBRARY("요청한 도서관의 자료가 아닙니다");

	private final String description;
}
