package com.hyeon.interlibraryloan.infrastructure.holdingapi.client;

import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;

/**
 * 소장도서정보 API의 HTTP 호출. 구현은 Spring이 만든다.
 * <p>
 * 응답을 글자 그대로 받는다. 정상 응답과 오류 응답의 모양이 서로 달라서, 받은 뒤에 내용을 보고 가른다.
 */
public interface HoldingApiClient {

	/**
	 * 한 도서관의 자료 가운데 제목에 검색어가 든 것을 한 쪽 받는다.
	 *
	 * @param title    제목 검색어. 꼭 있어야 한다. 한 글자도 된다
	 * @param manageCd 도서관 코드. 꼭 있어야 한다. 예) MA
	 * @param pageNo   쪽 번호. 1부터 센다
	 * @param type     응답 형식. json
	 */
	@GetExchange("/getList")
	String getList(@RequestParam("serviceKey") String serviceKey, @RequestParam("pageNo") int pageNo,
			@RequestParam("numOfRows") int numOfRows, @RequestParam("title") String title,
			@RequestParam("manageCd") String manageCd, @RequestParam("type") String type);
}
