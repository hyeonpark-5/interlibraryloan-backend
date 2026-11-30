package com.hyeon.interlibraryloan.domain.loanrequest.dto.request;

import jakarta.validation.constraints.NotNull;

/**
 * 상호대차 신청 입력. 이용자가 고른 자료 한 권이다. 신청자는 요청한 사람으로 정해진다.
 */
public record RequestLoanRequest(@NotNull(message = "신청할 자료를 골라야 합니다") Long itemId) {
}
