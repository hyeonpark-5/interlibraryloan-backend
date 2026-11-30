package com.hyeon.interlibraryloan.domain.loanrequest.dto.request;

import com.hyeon.interlibraryloan.domain.loanrequest.type.CancelReasonCode;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 발송 불가 확인 입력.
 *
 * @param reason 제공관 사유 (서가에 없음, 훼손 등)
 * @param memo   도서관 간 메모. 기타 사유면 꼭 있어야 한다
 */
public record MarkUnfulfillableRequest(
		@NotNull(message = "발송할 수 없는 사유를 골라야 합니다") CancelReasonCode reason,
		@Size(max = 500, message = "메모는 500자까지입니다") String memo) {
}
