package com.hyeon.interlibraryloan.domain.loanrequest.service;

import com.hyeon.interlibraryloan.domain.loanrequest.dto.request.StaffItemSearch;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.StaffItemSummary;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import com.hyeon.interlibraryloan.global.exception.InvalidInputException;
import org.springframework.data.domain.Page;

/**
 * 사서의 자료 찾기. 데스크에서 책을 스캔하거나 제목으로 찾아, 그 책에 걸린 진행 중인 요청을 본다.
 */
public interface StaffItemQueryService {

	/**
	 * <ul>
	 *   <li>등록번호로 찾으면 모든 도서관의 자료에서 찾는다. 다른 도서관 책도 데스크에 오기 때문이다.
	 *       등록번호는 도서관 안에서만 유일해서 여러 도서관의 자료가 함께 나올 수 있다.</li>
	 *   <li>검색어로 찾으면 우리 도서관의 자료만 제목 순서로 찾는다.</li>
	 * </ul>
	 *
	 * @param page 쪽 번호. 0부터 센다
	 * @param size 한 쪽에 담는 건수
	 * @throws ForbiddenException    사서가 아닌 경우
	 * @throws InvalidInputException 등록번호도 검색어도 없거나, 검색어가 너무 짧은 경우
	 */
	Page<StaffItemSummary> search(StaffItemSearch search, int page, int size, Actor actor);
}
