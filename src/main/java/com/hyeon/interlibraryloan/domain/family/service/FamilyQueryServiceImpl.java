package com.hyeon.interlibraryloan.domain.family.service;

import com.hyeon.interlibraryloan.domain.family.dto.response.FamilyMemberView;
import com.hyeon.interlibraryloan.domain.family.entity.FamilyMember;
import com.hyeon.interlibraryloan.domain.family.exception.FamilyLinkException;
import com.hyeon.interlibraryloan.domain.family.exception.FamilyLinkException.Rejection;
import com.hyeon.interlibraryloan.domain.family.repository.FamilyMemberRepository;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.policy.PatronNameMask;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.ActorType;
import com.hyeon.interlibraryloan.global.exception.ErrorCode;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link FamilyQueryService} 구현. 구성원을 이용자, 소속 도서관과 함께 한 번에 읽는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FamilyQueryServiceImpl implements FamilyQueryService {

	private final FamilyMemberRepository familyMemberRepository;
	private final PatronRepository patronRepository;

	@Override
	public List<FamilyMemberView> familyOf(Long patronId, Actor actor) {
		Objects.requireNonNull(patronId, "patronId");
		Objects.requireNonNull(actor, "actor");
		if (actor.type() != ActorType.LIBRARIAN) {
			throw new ForbiddenException("가족은 사서만 볼 수 있습니다");
		}
		if (!patronRepository.existsById(patronId)) {
			throw new NotFoundException(ErrorCode.PATRON_NOT_FOUND, "이용자가 없습니다: " + patronId);
		}
		List<FamilyMember> members = familyMemberRepository.findById(patronId)
				.map(member -> familyMemberRepository.findWithPatronByFamilyGroupId(member.getFamilyGroup().getId()))
				.orElse(List.of());
		if (members.isEmpty()) {
			return List.of();
		}
		boolean hasOwn = members.stream().anyMatch(member -> isOwnLibrary(member.getPatron(), actor));
		if (!hasOwn) {
			throw new FamilyLinkException(Rejection.NOT_PERMITTED, "소속 도서관 이용자가 한 명도 없는 가족입니다");
		}
		return members.stream().map(member -> view(member, actor)).toList();
	}

	@Override
	public boolean isFamily(Long patronId, Long otherPatronId) {
		Objects.requireNonNull(patronId, "patronId");
		Objects.requireNonNull(otherPatronId, "otherPatronId");
		if (patronId.equals(otherPatronId)) {
			return false;
		}
		return familyMemberRepository.existsInSameGroup(patronId, otherPatronId);
	}

	@Override
	public List<Patron> familyPatronsOf(Long patronId) {
		Objects.requireNonNull(patronId, "patronId");
		return familyMemberRepository.findOtherPatronsInGroupOf(patronId);
	}

	private static FamilyMemberView view(FamilyMember member, Actor actor) {
		Patron patron = member.getPatron();
		boolean own = isOwnLibrary(patron, actor);
		return new FamilyMemberView(patron.getId(),
				own ? patron.getName() : PatronNameMask.mask(patron.getName()), !own,
				own ? patron.getCardNumber() : null,
				patron.getLibrary().getId(), patron.getLibrary().getName(), member.getJoinedAt());
	}

	private static boolean isOwnLibrary(Patron patron, Actor actor) {
		return patron.getLibrary().getId().equals(actor.libraryId());
	}
}
