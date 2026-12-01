package com.hyeon.interlibraryloan.domain.book.vo;

import com.hyeon.interlibraryloan.domain.book.entity.HoldingImportProgress;
import java.util.List;

/**
 * 소장 자료 받아오기 한 번의 계획.
 *
 * @param keywords 제목 검색어. 도서관마다 이 검색어들로 받는다
 * @param pageSize 한 쪽에 받는 건수
 * @param maxCalls 이번 실행에서 바깥을 부르는 횟수의 상한. 하루 호출 한도를 다 쓰지 않으려고 둔다
 */
public record HoldingImportPlan(List<String> keywords, int pageSize, int maxCalls) {

	public HoldingImportPlan {
		keywords = keywords == null ? List.of()
				: keywords.stream().filter(k -> k != null && !k.isBlank()).map(String::strip).distinct().toList();
		if (keywords.isEmpty()) {
			throw new IllegalArgumentException("검색어가 하나는 있어야 합니다");
		}
		if (pageSize < 1 || pageSize > HoldingImportProgress.MAX_PAGE_SIZE) {
			throw new IllegalArgumentException("pageSize는 1에서 " + HoldingImportProgress.MAX_PAGE_SIZE + " 사이여야 합니다");
		}
		if (maxCalls < 1) {
			throw new IllegalArgumentException("maxCalls는 1 이상이어야 합니다");
		}
	}
}
