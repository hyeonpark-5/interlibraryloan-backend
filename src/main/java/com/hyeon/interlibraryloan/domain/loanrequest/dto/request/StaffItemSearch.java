package com.hyeon.interlibraryloan.domain.loanrequest.dto.request;

/**
 * 사서의 자료 찾기 조건. 주소의 쿼리 파라미터로 받는다.
 * <p>
 * 등록번호가 있으면 그 번호로만 찾고 검색어는 보지 않는다. 둘 중 하나는 꼭 있어야 한다.
 *
 * @param barcode 등록번호. 책을 스캔해서 찾을 때 쓴다. 정확히 같아야 한다
 * @param keyword 제목이나 저자에 들어 있는 말. 우리 도서관의 자료만 찾는다
 */
public record StaffItemSearch(String barcode, String keyword) {

	public boolean hasBarcode() {
		return barcode != null && !barcode.isBlank();
	}
}
