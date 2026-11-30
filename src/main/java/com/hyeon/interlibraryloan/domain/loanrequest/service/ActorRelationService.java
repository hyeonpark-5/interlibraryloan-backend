package com.hyeon.interlibraryloan.domain.loanrequest.service;

import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.type.ActorRelation;
import com.hyeon.interlibraryloan.global.common.Actor;

/**
 * 행위자와 요청의 관계 계산.
 * 상태를 바꾸는 서비스는 모두 이 관계를 구한 뒤 상태머신에 넘긴다.
 */
public interface ActorRelationService {

	/**
	 * 행위자가 이 요청에서 어느 쪽인지. 신청자, 요청관 사서, 제공관 사서, 반납 도서관 사서 등을 가린다.
	 */
	ActorRelation relationOf(Actor actor, LoanRequest loanRequest);

	/**
	 * 책을 받으러 온 이용자가 이 요청에서 어느 쪽인지. 신청자 본인이나 가족이어야 대출받을 수 있다 (BR-16).
	 */
	ActorRelation receiverRelationOf(Long receiverPatronId, LoanRequest loanRequest);
}
