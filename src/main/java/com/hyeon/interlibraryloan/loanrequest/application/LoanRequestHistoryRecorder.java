package com.hyeon.interlibraryloan.loanrequest.application;

import com.hyeon.interlibraryloan.common.type.ActorType;
import com.hyeon.interlibraryloan.common.vo.Actor;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.LoanRequest;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.LoanRequestHistory;
import com.hyeon.interlibraryloan.loanrequest.domain.repository.LoanRequestHistoryRepository;
import com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestAction;
import com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.member.domain.entity.AppUser;
import com.hyeon.interlibraryloan.member.domain.repository.AppUserRepository;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 상태 이력 남기기 (BR-18). 상태를 바꾼 서비스가 같은 트랜잭션 안에서 부른다.
 */
@Component
@RequiredArgsConstructor
public class LoanRequestHistoryRecorder {

	private final LoanRequestHistoryRepository historyRepository;
	private final AppUserRepository appUserRepository;

	/**
	 * 요청의 지금 상태를 바뀐 뒤 상태로 보고 한 행을 남긴다.
	 *
	 * @param fromStatus 바뀌기 전 상태
	 * @param note       사유. 없으면 null
	 */
	public void record(LoanRequest loanRequest, LoanRequestStatus fromStatus, LoanRequestAction action, Actor actor,
			String note, Instant occurredAt) {
		// 시스템이 한 행동은 행위자 계정이 없다
		AppUser actorUser = actor.type() == ActorType.SYSTEM ? null : appUserRepository.getReferenceById(actor.userId());
		historyRepository.save(LoanRequestHistory.record(loanRequest, fromStatus, loanRequest.getStatus(), action,
				actor.type(), actorUser, note, occurredAt));
	}
}
