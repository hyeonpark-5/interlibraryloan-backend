package com.hyeon.interlibraryloan.domain.loanrequest.vo;

import com.hyeon.interlibraryloan.domain.loanrequest.type.UrgencyKind;
import java.time.LocalDate;
import java.util.Objects;

/**
 * 이용자가 가장 먼저 챙겨야 하는 요청.
 *
 * @param date 기준이 되는 기한. 연체와 반납은 반납예정일, 수령은 수령 기한이다. 취소 필요는 기한이 없어 null
 */
public record UrgentRequest(ActiveRequest request, UrgencyKind kind, LocalDate date) {

	public UrgentRequest {
		Objects.requireNonNull(request, "request");
		Objects.requireNonNull(kind, "kind");
	}
}
