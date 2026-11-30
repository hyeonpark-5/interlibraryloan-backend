package com.hyeon.interlibraryloan.loanrequest.application;

import com.hyeon.interlibraryloan.common.type.ActorType;
import com.hyeon.interlibraryloan.common.vo.Actor;
import com.hyeon.interlibraryloan.library.domain.entity.Library;
import com.hyeon.interlibraryloan.library.domain.repository.LibraryRepository;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.Loan;
import com.hyeon.interlibraryloan.loanrequest.domain.entity.LoanRequest;
import com.hyeon.interlibraryloan.loanrequest.domain.policy.ActorRelationResolver;
import com.hyeon.interlibraryloan.loanrequest.domain.repository.LoanRepository;
import com.hyeon.interlibraryloan.loanrequest.domain.type.ActorRelation;
import com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.loanrequest.domain.vo.RequestParties;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 행위자와 요청의 관계 계산. DB를 봐야 아는 사실을 모아 {@link ActorRelationResolver}에 넘긴다.
 * 상태를 바꾸는 서비스는 모두 이 관계를 구한 뒤 상태머신에 넘긴다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ActorRelationService {

	private final LoanRepository loanRepository;
	private final LibraryRepository libraryRepository;

	public ActorRelation relationOf(Actor actor, LoanRequest loanRequest) {
		Objects.requireNonNull(actor, "actor");
		Objects.requireNonNull(loanRequest, "loanRequest");
		RequestParties parties = new RequestParties(
				loanRequest.getPatron().getId(),
				loanRequest.getBorrowingLibrary().getId(),
				loanRequest.getLendingLibrary().getId(),
				loanRequest.getStatus(),
				returnedLibraryIdOf(loanRequest));
		return ActorRelationResolver.resolve(actor, parties,
				isFamilyOfRequester(actor, loanRequest), isActorLibraryParticipating(actor));
	}

	/** 반납받은 도서관은 반납된 상태에서만 관계를 가르므로 그때만 읽는다 */
	private Long returnedLibraryIdOf(LoanRequest loanRequest) {
		if (loanRequest.getStatus() != LoanRequestStatus.RETURNED) {
			return null;
		}
		return loanRepository.findById(loanRequest.getId())
				.map(Loan::getReturnedLibrary)
				.map(Library::getId)
				.orElse(null);
	}

	/** 가족 그룹은 가족 단계에서 만든다. 그때까지는 가족인 사람이 없다 */
	private boolean isFamilyOfRequester(Actor actor, LoanRequest loanRequest) {
		return false;
	}

	private boolean isActorLibraryParticipating(Actor actor) {
		if (actor.type() != ActorType.LIBRARIAN) {
			return false;
		}
		return libraryRepository.findById(actor.libraryId())
				.map(Library::isInterlibraryEnabled)
				.orElse(false);
	}
}
