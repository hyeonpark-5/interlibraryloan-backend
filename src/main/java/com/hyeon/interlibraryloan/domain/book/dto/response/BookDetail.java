package com.hyeon.interlibraryloan.domain.book.dto.response;

import java.util.List;

/**
 * 책 한 권과 그 책을 가진 도서관의 자료 목록. 이용자는 여기서 자료 하나를 골라 신청한다.
 *
 * @param holdings 소장 자료. 신청할 수 있는 것이 먼저 나온다
 */
public record BookDetail(Long bibRecordId, String isbn13, String title, String volume, String volumeTitle,
		String author, String publisher, Short publishedYear, String kdc, List<Holding> holdings) {

	/**
	 * 도서관이 가진 실물 한 권.
	 *
	 * @param itemId        신청할 때 넣는 자료 id
	 * @param accessoryNote 부록 설명. 부록이 없으면 null
	 * @param requestable   보는 이용자가 지금 이 자료를 신청할 수 있는가
	 * @param blockReasons  신청할 수 없는 이유. 신청할 수 있으면 비어 있다
	 */
	public record Holding(Long itemId, Long libraryId, String libraryName, String callNumber, String shelfLocation,
			String accessoryNote, boolean requestable, List<BlockReason> blockReasons) {
	}

	/**
	 * 신청할 수 없는 이유.
	 *
	 * @param code    화면이 분기에 쓰는 코드
	 * @param message 그대로 보여줄 수 있는 안내 문구
	 */
	public record BlockReason(String code, String message) {
	}
}
