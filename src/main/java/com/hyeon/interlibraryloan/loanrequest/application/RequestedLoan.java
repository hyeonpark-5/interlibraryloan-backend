package com.hyeon.interlibraryloan.loanrequest.application;

import com.hyeon.interlibraryloan.loanrequest.domain.vo.RequestNo;

/** 신청 결과. 엔티티 대신 돌려준다 */
public record RequestedLoan(Long loanRequestId, RequestNo requestNo) {
}
