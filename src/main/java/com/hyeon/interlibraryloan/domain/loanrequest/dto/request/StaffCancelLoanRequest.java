package com.hyeon.interlibraryloan.domain.loanrequest.dto.request;

import com.hyeon.interlibraryloan.domain.loanrequest.type.CancelReasonCode;
import jakarta.validation.constraints.Size;

/**
 * 사서의 취소 입력.
 *
 * @param reason 취소 사유. 발송 전 요청을 취소할 때는 꼭 있어야 한다.
 *               발송 불가 확인 뒤의 취소는 그때 기록한 사유를 쓰므로 없어도 된다
 * @param memo   도서관 간 메모. 기타 사유면 꼭 있어야 한다
 */
public record StaffCancelLoanRequest(
		CancelReasonCode reason,
		@Size(max = 500, message = "메모는 500자까지입니다") String memo) {

	/** 본문 없이 보낸 취소. 발송 불가 확인 뒤의 취소에 쓴다 */
	public static StaffCancelLoanRequest empty() {
		return new StaffCancelLoanRequest(null, null);
	}
}
