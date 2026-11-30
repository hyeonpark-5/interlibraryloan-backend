package com.hyeon.interlibraryloan.global.common;

import java.util.List;
import org.springframework.data.domain.Page;

/**
 * 목록 응답. 한 쪽 분량의 항목과 쪽 정보를 담는다.
 * Spring의 Page를 그대로 내보내면 응답 모양이 라이브러리 내부 구조에 묶이므로 필요한 값만 옮긴다.
 *
 * @param page 지금 쪽 번호. 0부터 센다
 * @param size 한 쪽에 담는 건수
 */
public record PageResponse<T>(List<T> items, int page, int size, long totalElements, int totalPages, boolean hasNext) {

	public static <T> PageResponse<T> from(Page<T> page) {
		return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
				page.getTotalElements(), page.getTotalPages(), page.hasNext());
	}
}
