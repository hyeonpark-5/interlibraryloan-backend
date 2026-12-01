package com.hyeon.interlibraryloan.infrastructure.holdingapi.dto;

/**
 * 바깥에서 받아온 소장 자료 한 권. 우리 쪽에서 쓰는 모양이다.
 * <p>
 * 바깥 응답의 항목 이름과 모양이 바뀌어도 이 모양은 그대로 둔다. 바뀐 부분은 바깥 응답을 이 모양으로 옮기는 곳만 고친다.
 * 값은 받은 그대로 담는다. ISBN을 정리하고 연도를 숫자로 바꾸는 일은 책 쪽이 한다.
 *
 * @param sourceBookKey 바깥 시스템의 책 고유키. 다시 받아올 때 같은 자료를 알아보는 데 쓴다
 * @param libraryCode   소장 도서관 코드. 예) MA
 * @param barcode       등록번호
 * @param isbn          ISBN. 없을 수 있고, 10자리이거나 하이픈이 섞여 있을 수 있다
 * @param publishedYear 출판 연도. 숫자가 아닌 글자가 섞여 있을 수 있다
 * @param hasAppendix   부록이 딸려 있는가
 */
public record HoldingRecord(Long sourceBookKey, String libraryCode, String barcode, String callNumber,
		String shelfLocation, String title, String volume, String volumeTitle, String author, String publisher,
		String publishedYear, String isbn, boolean hasAppendix) {
}
