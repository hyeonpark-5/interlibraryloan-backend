package com.hyeon.interlibraryloan.domain.loanrequest.service;

import com.hyeon.interlibraryloan.domain.loanrequest.vo.RequestNo;

/** 신청 결과. 엔티티 대신 돌려준다 */
public record RequestedLoan(Long loanRequestId, RequestNo requestNo) {
}
