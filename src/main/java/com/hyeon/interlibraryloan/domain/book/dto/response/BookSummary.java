package com.hyeon.interlibraryloan.domain.book.dto.response;

/**
 * 책 검색 결과 한 줄.
 *
 * @param holdingLibraryCount  이 책을 가진 도서관 수
 * @param requestableItemCount 지금 상호대차로 내줄 수 있는 자료 수. 자료 쪽 조건만 본 값이라,
 *                             보는 이용자가 실제로 신청할 수 있는지는 상세에서 확인한다
 */
public record BookSummary(Long bibRecordId, String title, String volume, String volumeTitle, String author,
		String publisher, Short publishedYear, int holdingLibraryCount, int requestableItemCount) {
}
