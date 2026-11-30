package com.hyeon.interlibraryloan.loanrequest.api.dto;

import com.hyeon.interlibraryloan.loanrequest.domain.type.InspectionResult;
import jakarta.validation.constraints.NotNull;

/**
 * 완료 입력.
 *
 * @param inspection 돌아온 책의 검수 결과. 정상이면 서가로 돌아가고, 훼손이면 훼손 상태로 남는다
 */
public record CompleteLoanRequest(@NotNull(message = "검수 결과를 골라야 합니다") InspectionResult inspection) {
}
