package com.hyeon.interlibraryloan.domain.loanrequest.service;

import com.hyeon.interlibraryloan.domain.family.service.FamilyQueryService;
import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.library.repository.LibraryRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.Loan;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.policy.ActorRelationResolver;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.type.ActorRelation;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.vo.RequestParties;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.ActorType;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link ActorRelationService} 구현.
 * <p>
 * DB를 봐야 아는 사실을 모아 {@link ActorRelationResolver}에 넘긴다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ActorRelationServiceImpl implements ActorRelationService {

	private final LoanRepository loanRepository;
	private final LibraryRepository libraryRepository;
	private final FamilyQueryService familyQueryService;

	@Override
	public ActorRelation relationOf(Actor actor, LoanRequest loanRequest) {
		Objects.requireNonNull(actor, "actor");
		Objects.requireNonNull(loanRequest, "loanRequest");
		return ActorRelationResolver.resolve(actor, partiesOf(loanRequest),
				isFamilyOfRequester(actor.patronId(), loanRequest), isActorLibraryParticipating(actor));
	}

	@Override
	public ActorRelation receiverRelationOf(Long receiverPatronId, LoanRequest loanRequest) {
		Objects.requireNonNull(receiverPatronId, "receiverPatronId");
		Objects.requireNonNull(loanRequest, "loanRequest");
		return ActorRelationResolver.resolvePatron(receiverPatronId, partiesOf(loanRequest),
				isFamilyOfRequester(receiverPatronId, loanRequest));
	}

	private RequestParties partiesOf(LoanRequest loanRequest) {
		return new RequestParties(
				loanRequest.getPatron().getId(),
				loanRequest.getBorrowingLibrary().getId(),
				loanRequest.getLendingLibrary().getId(),
				loanRequest.getStatus(),
				returnedLibraryIdOf(loanRequest));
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

	/** 그 이용자가 신청자와 가족으로 묶여 있는가. 이용자가 아니거나 신청자 본인이면 가족을 찾아보지 않는다 */
	private boolean isFamilyOfRequester(Long patronId, LoanRequest loanRequest) {
		Long requesterId = loanRequest.getPatron().getId();
		if (patronId == null || patronId.equals(requesterId)) {
			return false;
		}
		return familyQueryService.isFamily(patronId, requesterId);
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
