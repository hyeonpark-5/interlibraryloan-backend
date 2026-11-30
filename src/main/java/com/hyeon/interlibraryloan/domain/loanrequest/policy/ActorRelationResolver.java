package com.hyeon.interlibraryloan.domain.loanrequest.policy;

import com.hyeon.interlibraryloan.domain.loanrequest.type.ActorRelation;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.vo.RequestParties;
import com.hyeon.interlibraryloan.global.common.Actor;
import java.util.Objects;

/**
 * 행위자가 이 요청에서 어느 쪽인지 가린다. 한 사람은 한 요청에서 관계가 하나다.
 * <p>
 * 기준 표는 .claude/skills/loan-request-state/references/transitions.md 1절이다.
 * Spring과 DB에 의존하지 않는다. DB를 봐야 아는 사실 두 가지는 값으로 받는다.
 */
public final class ActorRelationResolver {

	private ActorRelationResolver() {
	}

	/**
	 * @param familyOfRequester         행위자 이용자가 신청자와 같은 가족 그룹의 활성 구성원인가
	 * @param actorLibraryParticipating 행위자 사서의 소속 도서관이 상호대차에 참여하는가
	 */
	public static ActorRelation resolve(Actor actor, RequestParties parties, boolean familyOfRequester,
			boolean actorLibraryParticipating) {
		Objects.requireNonNull(actor, "actor");
		Objects.requireNonNull(parties, "parties");
		return switch (actor.type()) {
			case SYSTEM -> ActorRelation.SYSTEM;
			case PATRON -> resolvePatron(actor.patronId(), parties, familyOfRequester);
			case LIBRARIAN -> librarianRelation(actor, parties, actorLibraryParticipating);
		};
	}

	/**
	 * 이용자 한 명이 이 요청에서 어느 쪽인지. 책을 받으러 온 사람처럼 행위자가 아닌 이용자에게도 쓴다.
	 *
	 * @param familyOfRequester 그 이용자가 신청자와 같은 가족 그룹의 활성 구성원인가
	 */
	public static ActorRelation resolvePatron(Long patronId, RequestParties parties, boolean familyOfRequester) {
		Objects.requireNonNull(patronId, "patronId");
		Objects.requireNonNull(parties, "parties");
		if (Objects.equals(patronId, parties.requesterPatronId())) {
			return ActorRelation.REQUESTER;
		}
		return familyOfRequester ? ActorRelation.FAMILY : ActorRelation.NONE;
	}

	/**
	 * 반납된 상태에서는 책을 반납받은 도서관을 먼저 본다. 책을 가진 쪽이 회송하기 때문이다.
	 * 요청관에서 반납받았다면 요청관 사서가 이 상태에서는 반납 도서관 사서가 된다.
	 */
	private static ActorRelation librarianRelation(Actor actor, RequestParties parties,
			boolean actorLibraryParticipating) {
		Long libraryId = actor.libraryId();
		if (parties.status() == LoanRequestStatus.RETURNED && Objects.equals(libraryId, parties.returnedLibraryId())) {
			return ActorRelation.RETURN_LIBRARIAN;
		}
		if (Objects.equals(libraryId, parties.lendingLibraryId())) {
			return ActorRelation.LENDING_LIBRARIAN;
		}
		if (Objects.equals(libraryId, parties.borrowingLibraryId())) {
			return ActorRelation.BORROWING_LIBRARIAN;
		}
		return actorLibraryParticipating ? ActorRelation.OTHER_LIBRARIAN : ActorRelation.NONE;
	}
}
