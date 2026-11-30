package com.hyeon.interlibraryloan.domain.loanrequest.dto.request;

import com.hyeon.interlibraryloan.domain.loanrequest.type.InspectionResult;
import jakarta.validation.constraints.NotNull;

/**
 * 완료 입력.
 *
 * @param inspection 돌아온 책의 검수 결과. 정상이면 서가로 돌아가고, 훼손이면 훼손 상태로 남는다
 */
public record CompleteLoanRequest(@NotNull(message = "검수 결과를 골라야 합니다") InspectionResult inspection) {
}
