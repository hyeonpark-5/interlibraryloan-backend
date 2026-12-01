package com.hyeon.interlibraryloan.domain.loanrequest.dto.response;

import com.hyeon.interlibraryloan.domain.book.type.ItemStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;

/**
 * 사서의 자료 찾기 결과 한 줄. 실물 한 권과, 그 책에 걸린 진행 중인 상호대차 요청이다.
 *
 * @param libraryName   이 자료를 가진 도서관
 * @param accessoryNote 부록 설명. 부록이 없으면 null
 * @param activeRequest 진행 중인 상호대차 요청. 없으면 null
 */
public record StaffItemSummary(Long itemId, String barcode, Long libraryId, String libraryName, String title,
		String volume, String author, String callNumber, String shelfLocation, String accessoryNote,
		ItemStatus status, ActiveRequest activeRequest) {

	/** 요청 id로 사서 상세를 열면 지금 할 수 있는 행동이 나온다 */
	public record ActiveRequest(Long loanRequestId, String requestNo, LoanRequestStatus status) {
	}
}
