package com.hyeon.interlibraryloan.domain.book.service;

import com.hyeon.interlibraryloan.domain.book.exception.HoldingSourceException;
import com.hyeon.interlibraryloan.infrastructure.holdingapi.dto.HoldingPage;

/**
 * 도서관의 소장 자료를 주는 바깥 시스템.
 * <p>
 * 책 쪽은 이 인터페이스만 안다. 실제로 무엇을 어떻게 부르는지는 infrastructure의 구현이 안다.
 * 그래서 테스트에서는 바깥을 부르지 않는 가짜 구현으로 바꿔 끼울 수 있다.
 */
public interface HoldingSource {

	/**
	 * 한 도서관의 자료 가운데 제목에 검색어가 든 것을 한 쪽 받아온다.
	 *
	 * @param libraryCode 도서관 코드. 예) MA
	 * @param keyword     제목 검색어
	 * @param page        쪽 번호. 1부터 센다
	 * @param size        한 쪽에 받는 건수
	 * @throws HoldingSourceException 받아오지 못한 경우. 이유가 함께 담긴다
	 */
	HoldingPage fetch(String libraryCode, String keyword, int page, int size);
}
