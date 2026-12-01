package com.hyeon.interlibraryloan.domain.book.vo;

/**
 * 바깥에서 받아온 소장 자료 한 권을 우리 규칙대로 다듬은 것. 서지와 자료를 만드는 데 필요한 값이 모두 들어 있다.
 * <p>
 * 앞의 여덟 값은 서지(책)의 것이고, 나머지는 자료(실물 한 권)의 것이다.
 *
 * @param isbn             13자리로 맞춘 ISBN. 같은 ISBN은 서지 하나로 묶는다
 * @param publishedYear    출판 연도. 읽어낼 수 없으면 null
 * @param kdc              한국십진분류 번호. 청구기호에서 뽑는다. 뽑을 수 없으면 null
 * @param sourceBookKey    바깥 시스템의 책 고유키. 다시 받아올 때 같은 자료를 알아보는 데 쓴다
 * @param materialTypeCode 자료 유형 코드. 바깥이 알려주지 않아 자료실 이름으로 짐작한 값이다
 * @param accessoryNote    부록 설명. 부록이 없으면 null
 */
public record ImportedHolding(Isbn isbn, String title, String volume, String volumeTitle, String author,
		String publisher, Short publishedYear, String kdc, Long sourceBookKey, String libraryCode, String barcode,
		String callNumber, String shelfLocation, String materialTypeCode, String accessoryNote) {
}
