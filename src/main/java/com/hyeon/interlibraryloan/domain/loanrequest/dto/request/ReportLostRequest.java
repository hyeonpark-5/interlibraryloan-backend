package com.hyeon.interlibraryloan.domain.loanrequest.dto.request;

import jakarta.validation.constraints.Size;

/**
 * 분실 처리 입력.
 *
 * @param note 분실 경위. 없어도 된다
 */
public record ReportLostRequest(@Size(max = 500, message = "분실 경위는 500자까지입니다") String note) {

	/** 본문 없이 보낸 분실 처리 */
	public static ReportLostRequest empty() {
		return new ReportLostRequest(null);
	}
}
