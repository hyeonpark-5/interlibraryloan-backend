package com.hyeon.interlibraryloan.infrastructure.holdingapi.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/**
 * 소장도서정보 API의 응답 모양 그대로. 항목 이름은 바깥이 정한 것이다.
 * <p>
 * 우리 쪽 코드는 이 모양을 직접 쓰지 않고 {@link HoldingRecord}로 옮겨서 쓴다.
 * 바깥이 항목을 더해도 깨지지 않도록 모르는 항목은 무시한다.
 *
 * @param body 자료가 한 건도 없으면 null이다
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record HoldingApiResponse(Header header, Body body) {

	/** @param resultCode 00이면 정상, 03이면 자료 없음 */
	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Header(String resultCode, String resultMsg) {
	}

	/** @param totalCount 조건에 맞는 전체 건수 */
	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Body(Items items, Integer numOfRows, Integer pageNo, Integer totalCount) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Items(List<Item> item) {
	}

	/**
	 * 자료 한 권.
	 *
	 * @param bookKey      책 고유키
	 * @param manageCode   도서관 코드
	 * @param regNo        등록번호
	 * @param callNo       청구기호
	 * @param shelfLocName 자료실. 예) [강남]4층 종합자료실
	 * @param vol          권차. 없으면 null
	 * @param pubYear      출판 연도. "2000(2002년 복간)"처럼 글자가 섞여 오기도 한다
	 * @param appendixYn   부록 여부. Y 또는 N
	 * @param isbn         없으면 null. 10자리나 13자리이고, 가끔 자릿수가 맞지 않는 값도 온다
	 */
	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Item(Long bookKey, String manageCode, String regNo, String callNo, String shelfLocName,
			String title, String vol, String volTitle, String author, String publisher, String pubYear,
			String appendixYn, String isbn) {

		public HoldingRecord toRecord() {
			return new HoldingRecord(bookKey, manageCode, regNo, callNo, shelfLocName, title, vol, volTitle, author,
					publisher, pubYear, isbn, "Y".equalsIgnoreCase(appendixYn));
		}
	}
}
