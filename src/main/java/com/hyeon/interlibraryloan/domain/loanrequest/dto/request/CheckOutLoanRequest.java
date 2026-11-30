package com.hyeon.interlibraryloan.domain.loanrequest.dto.request;

import jakarta.validation.constraints.NotNull;

/**
 * 대출 처리 입력.
 *
 * @param receiverPatronId 데스크에서 책을 받는 이용자. 신청자 본인이나 가족이어야 한다
 */
public record CheckOutLoanRequest(@NotNull(message = "책을 받는 이용자를 골라야 합니다") Long receiverPatronId) {
}
