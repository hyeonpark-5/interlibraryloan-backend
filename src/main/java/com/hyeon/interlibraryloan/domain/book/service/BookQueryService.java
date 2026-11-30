package com.hyeon.interlibraryloan.domain.book.service;

import com.hyeon.interlibraryloan.domain.book.dto.response.BookDetail;
import com.hyeon.interlibraryloan.domain.book.dto.response.BookSummary;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import com.hyeon.interlibraryloan.global.exception.InvalidInputException;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import org.springframework.data.domain.Page;

/**
 * 이용자의 책 찾기. 제목이나 저자로 책을 찾고, 그 책을 가진 도서관의 자료를 본다.
 */
public interface BookQueryService {

	/** 검색어의 가장 짧은 길이. 이보다 짧으면 결과가 너무 많다 */
	int MIN_KEYWORD_LENGTH = 2;

	/**
	 * 제목이나 저자에 검색어가 들어 있는 책을 제목 순서로 찾는다. 영문은 대소문자를 가리지 않는다.
	 *
	 * @param keyword 검색어. 앞뒤 공백을 뺀 뒤 {@value #MIN_KEYWORD_LENGTH}글자 이상이어야 한다
	 * @param page    쪽 번호. 0부터 센다
	 * @param size    한 쪽에 담는 건수
	 * @throws InvalidInputException 검색어가 너무 짧은 경우
	 */
	Page<BookSummary> search(String keyword, int page, int size);

	/**
	 * 책 한 권과 소장 자료 목록. 자료마다 보는 이용자가 신청할 수 있는지와, 안 되면 그 이유를 담는다.
	 * 제적됐거나 분실된 자료는 보여주지 않는다.
	 *
	 * @throws NotFoundException  책이 없는 경우
	 * @throws ForbiddenException 이용자가 아닌 경우
	 */
	BookDetail detail(Long bibRecordId, Actor actor);
}
