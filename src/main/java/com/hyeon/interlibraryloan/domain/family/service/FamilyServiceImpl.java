package com.hyeon.interlibraryloan.domain.family.service;

import com.hyeon.interlibraryloan.domain.family.entity.FamilyGroup;
import com.hyeon.interlibraryloan.domain.family.entity.FamilyMember;
import com.hyeon.interlibraryloan.domain.family.exception.FamilyLinkException;
import com.hyeon.interlibraryloan.domain.family.exception.FamilyLinkException.Rejection;
import com.hyeon.interlibraryloan.domain.family.repository.FamilyGroupRepository;
import com.hyeon.interlibraryloan.domain.family.repository.FamilyMemberRepository;
import com.hyeon.interlibraryloan.domain.family.service.command.LinkFamilyCommand;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.entity.Staff;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.domain.member.repository.StaffRepository;
import com.hyeon.interlibraryloan.domain.member.type.PatronStatus;
import com.hyeon.interlibraryloan.domain.restriction.service.PatronRestrictionQueryService;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.ActorType;
import com.hyeon.interlibraryloan.global.config.FamilyProperties;
import com.hyeon.interlibraryloan.global.exception.ErrorCode;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import com.hyeon.interlibraryloan.global.exception.InvalidInputException;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link FamilyService} 구현.
 * <p>
 * 동시에 들어온 묶기와 풀기는 이용자 행 잠금으로 줄을 세운다.
 * <ul>
 *   <li>관련된 이용자 행을 모두, id가 작은 것부터 잠근다. 순서가 같으므로 서로 기다리다 멈추는 일이 없다.</li>
 *   <li>풀 때는 그 가족 구성원 전원을 잠근다. 같은 가족에 누군가를 넣는 일과 겹치지 않게 하려는 것이다.</li>
 *   <li>잠근 뒤에 가족 구성을 읽는다. 기다리는 동안 다른 사서가 바꾼 내용을 보고 판단한다.</li>
 * </ul>
 * family_member의 PK(이용자 id)는 이 잠금을 우회한 경우를 막는 마지막 안전장치로 남는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FamilyServiceImpl implements FamilyService {

	private static final int MIN_MEMBERS = 2;

	private final FamilyGroupRepository familyGroupRepository;
	private final FamilyMemberRepository familyMemberRepository;
	private final PatronRepository patronRepository;
	private final StaffRepository staffRepository;
	private final PatronRestrictionQueryService restrictionQueryService;
	private final FamilyProperties familyProperties;
	private final Clock clock;

	@Override
	@Transactional
	public Long link(LinkFamilyCommand command, Actor actor) {
		Objects.requireNonNull(command, "command");
		requireLibrarian(actor);
		Set<Long> patronIds = distinctPatronIds(command.patronIds());

		List<Patron> patrons = lockInOrder(patronIds);
		requireLinkable(patrons, LocalDate.now(clock));
		requireOwnLibraryPatron(patrons, actor);

		List<FamilyMember> existing = familyMemberRepository.findAllById(patronIds);
		Set<Long> groupIds = existing.stream()
				.map(member -> member.getFamilyGroup().getId())
				.collect(Collectors.toSet());
		if (groupIds.size() > 1) {
			throw new FamilyLinkException(Rejection.GROUP_CONFLICT,
					"서로 다른 가족에 속한 이용자가 섞여 있습니다. 한쪽을 먼저 풀어야 합니다");
		}

		Instant now = clock.instant();
		FamilyGroup group = existing.isEmpty()
				? familyGroupRepository.save(FamilyGroup.create(now))
				: existing.getFirst().getFamilyGroup();
		Set<Long> alreadyMembers = existing.stream().map(FamilyMember::getPatronId).collect(Collectors.toSet());
		requireWithinLimit(group, existing.isEmpty(), patrons.size() - alreadyMembers.size());
		Staff verifiedBy = staffOf(actor);
		for (Patron patron : patrons) {
			if (!alreadyMembers.contains(patron.getId())) {
				familyMemberRepository.save(FamilyMember.join(group, patron, verifiedBy, now));
			}
		}
		return group.getId();
	}

	@Override
	@Transactional
	public void remove(Long patronId, Actor actor) {
		Objects.requireNonNull(patronId, "patronId");
		requireLibrarian(actor);
		Long groupId = familyMemberRepository.findById(patronId)
				.map(member -> member.getFamilyGroup().getId())
				.orElseThrow(() -> notInFamily(patronId));

		// 가족 전원을 잠근 뒤에 구성을 다시 읽는다. 기다리는 동안 바뀌었을 수 있다.
		lockInOrder(new TreeSet<>(familyMemberRepository.findPatronIdsByFamilyGroupId(groupId)));
		List<FamilyMember> members = familyMemberRepository.findWithPatronByFamilyGroupId(groupId);
		FamilyMember target = members.stream()
				.filter(member -> member.getPatronId().equals(patronId))
				.findFirst()
				.orElseThrow(() -> notInFamily(patronId));
		requireOwnLibraryPatron(members.stream().map(FamilyMember::getPatron).toList(), actor);

		List<FamilyMember> leaving = new ArrayList<>(List.of(target));
		if (members.size() - 1 < MIN_MEMBERS) {
			// 혼자 남는 가족은 의미가 없다. 남은 사람도 빼고 그룹을 없앤다.
			leaving = members;
		}
		familyMemberRepository.deleteAll(leaving);
		if (leaving.size() == members.size()) {
			familyMemberRepository.flush();
			familyGroupRepository.deleteById(groupId);
		}
	}

	private static void requireLibrarian(Actor actor) {
		Objects.requireNonNull(actor, "actor");
		if (actor.type() != ActorType.LIBRARIAN) {
			throw new ForbiddenException("가족은 사서만 묶거나 풀 수 있습니다");
		}
	}

	private static Set<Long> distinctPatronIds(List<Long> patronIds) {
		if (patronIds.stream().anyMatch(Objects::isNull)) {
			throw new InvalidInputException("이용자 id가 비어 있습니다");
		}
		Set<Long> distinct = new TreeSet<>(patronIds);
		if (distinct.size() != patronIds.size()) {
			throw new InvalidInputException("같은 이용자를 두 번 넣을 수 없습니다");
		}
		if (distinct.size() < MIN_MEMBERS) {
			throw new InvalidInputException("가족으로 묶으려면 이용자가 " + MIN_MEMBERS + "명 이상이어야 합니다");
		}
		return distinct;
	}

	/** id가 작은 것부터 잠그고 읽는다 */
	private List<Patron> lockInOrder(Set<Long> sortedPatronIds) {
		List<Patron> patrons = new ArrayList<>();
		for (Long patronId : sortedPatronIds) {
			patrons.add(patronRepository.findByIdForUpdate(patronId)
					.orElseThrow(() -> new NotFoundException(ErrorCode.PATRON_NOT_FOUND, "이용자가 없습니다: " + patronId)));
		}
		return patrons;
	}

	/**
	 * 탈퇴했거나 미수령 제한 중인 이용자는 새로 묶을 수 없다.
	 * 한 도서관에만 걸린 연체 제한은 막지 않는다.
	 */
	private void requireLinkable(Collection<Patron> patrons, LocalDate today) {
		for (Patron patron : patrons) {
			if (patron.getStatus() == PatronStatus.WITHDRAWN) {
				throw new FamilyLinkException(Rejection.MEMBER_NOT_ELIGIBLE,
						"탈퇴한 이용자는 가족으로 묶을 수 없습니다: " + patron.getId());
			}
			if (restrictionQueryService.isRestrictedForUnclaimed(patron.getId(), today)) {
				throw new FamilyLinkException(Rejection.MEMBER_NOT_ELIGIBLE,
						"이용이 제한된 기간인 이용자는 가족으로 묶을 수 없습니다: " + patron.getId());
			}
		}
	}

	/** 새로 들어올 사람까지 더한 인원이 최대 인원 안이어야 한다 */
	private void requireWithinLimit(FamilyGroup group, boolean newGroup, int joining) {
		int current = newGroup ? 0 : familyMemberRepository.findPatronIdsByFamilyGroupId(group.getId()).size();
		if (current + joining > familyProperties.maxMembers()) {
			throw new FamilyLinkException(Rejection.SIZE_EXCEEDED,
					"한 가족은 " + familyProperties.maxMembers() + "명까지입니다. 묶으면 " + (current + joining) + "명이 됩니다");
		}
	}

	/** 사서의 소속 도서관 이용자가 한 명은 있어야 한다 */
	private static void requireOwnLibraryPatron(Collection<Patron> patrons, Actor actor) {
		boolean hasOwn = patrons.stream()
				.anyMatch(patron -> patron.getLibrary().getId().equals(actor.libraryId()));
		if (!hasOwn) {
			throw new FamilyLinkException(Rejection.NOT_PERMITTED, "소속 도서관 이용자가 한 명도 없는 가족입니다");
		}
	}

	private Staff staffOf(Actor actor) {
		return staffRepository.findById(actor.userId())
				.orElseThrow(() -> new IllegalStateException("직원 정보가 없는 사서 계정입니다: " + actor.userId()));
	}

	private static NotFoundException notInFamily(Long patronId) {
		return new NotFoundException(ErrorCode.FAMILY_NOT_FOUND, "가족으로 묶여 있지 않은 이용자입니다: " + patronId);
	}
}
