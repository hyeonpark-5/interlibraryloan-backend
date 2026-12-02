package com.hyeon.interlibraryloan.domain.family.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.TestcontainersConfiguration;
import com.hyeon.interlibraryloan.domain.book.entity.BibRecord;
import com.hyeon.interlibraryloan.domain.book.entity.Item;
import com.hyeon.interlibraryloan.domain.book.fixture.BookFixtures;
import com.hyeon.interlibraryloan.domain.book.repository.BibRecordRepository;
import com.hyeon.interlibraryloan.domain.book.repository.ItemRepository;
import com.hyeon.interlibraryloan.domain.book.repository.MaterialTypeRepository;
import com.hyeon.interlibraryloan.domain.family.dto.response.FamilyMemberView;
import com.hyeon.interlibraryloan.domain.family.entity.FamilyMember;
import com.hyeon.interlibraryloan.domain.family.exception.FamilyLinkException;
import com.hyeon.interlibraryloan.domain.family.exception.FamilyLinkException.Rejection;
import com.hyeon.interlibraryloan.domain.family.repository.FamilyGroupRepository;
import com.hyeon.interlibraryloan.domain.family.repository.FamilyMemberRepository;
import com.hyeon.interlibraryloan.domain.family.service.command.LinkFamilyCommand;
import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.library.repository.LibraryRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.service.FixedClockTestConfiguration;
import com.hyeon.interlibraryloan.domain.member.entity.AppUser;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.entity.Staff;
import com.hyeon.interlibraryloan.domain.member.repository.AppUserRepository;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.domain.member.repository.StaffRepository;
import com.hyeon.interlibraryloan.domain.member.type.PatronStatus;
import com.hyeon.interlibraryloan.domain.member.type.UserRole;
import com.hyeon.interlibraryloan.domain.restriction.entity.PatronRestriction;
import com.hyeon.interlibraryloan.domain.restriction.repository.PatronRestrictionRepository;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.config.FamilyProperties;
import com.hyeon.interlibraryloan.global.exception.ErrorCode;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import com.hyeon.interlibraryloan.global.exception.InvalidInputException;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

/**
 * 강남도서관(MA) 사서가 가족을 묶고 푼다. 정독도서관(MT)은 가족 일부가 다니는 다른 도서관,
 * 강동도서관(MB)은 이 가족과 상관없는 도서관이다.
 */
@SpringBootTest
@Transactional
@Import({TestcontainersConfiguration.class, FixedClockTestConfiguration.class})
class FamilyServiceTest {

	@Autowired
	FamilyService familyService;

	@Autowired
	FamilyQueryService familyQueryService;

	@Autowired
	FamilyMemberRepository familyMemberRepository;

	@Autowired
	FamilyGroupRepository familyGroupRepository;

	@Autowired
	PatronRepository patronRepository;

	@Autowired
	AppUserRepository appUserRepository;

	@Autowired
	StaffRepository staffRepository;

	@Autowired
	LibraryRepository libraryRepository;

	@Autowired
	FamilyProperties familyProperties;

	@Autowired
	PatronRestrictionRepository restrictionRepository;

	@Autowired
	LoanRequestRepository loanRequestRepository;

	@Autowired
	BibRecordRepository bibRecordRepository;

	@Autowired
	ItemRepository itemRepository;

	@Autowired
	MaterialTypeRepository materialTypeRepository;

	@Autowired
	EntityManager entityManager;

	Library gangnam;
	Library jeongdok;
	Library gangdong;
	Actor gangnamLibrarian;
	Actor gangdongLibrarian;
	int cardSequence;

	@BeforeEach
	void setUp() {
		gangnam = libraryRepository.findByCode("MA").orElseThrow();
		jeongdok = libraryRepository.findByCode("MT").orElseThrow();
		gangdong = libraryRepository.findByCode("MB").orElseThrow();
		gangnamLibrarian = librarianAt(gangnam, "family-test-gangnam");
		gangdongLibrarian = librarianAt(gangdong, "family-test-gangdong");
	}

	private Actor librarianAt(Library library, String loginId) {
		AppUser account = appUserRepository.save(AppUser.create(loginId, UserRole.LIBRARIAN));
		staffRepository.save(Staff.create(account, "김사서", library));
		return Actor.librarian(account.getId(), library.getId());
	}

	private Patron patron(Library library, String name) {
		return patron(library, name, PatronStatus.ACTIVE);
	}

	private Patron patron(Library library, String name, PatronStatus status) {
		return patronRepository.save(Patron.builder()
				.library(library)
				.cardNumber("FAM-" + (++cardSequence))
				.name(name)
				.status(status)
				.build());
	}

	/**
	 * 제한의 근거가 될 요청을 하나 만든다. 그 이용자가 정독도서관 책을 신청한 것으로 한다.
	 *
	 * @param isbn 테스트 안에서 겹치지 않는 ISBN
	 */
	private Long requestOf(Patron patron, String isbn) {
		BibRecord bib = bibRecordRepository.save(BookFixtures.bibRecord(isbn));
		Item item = itemRepository.save(BookFixtures.availableItem(jeongdok, bib,
				materialTypeRepository.findById("GENERAL").orElseThrow(), "EMT-FAM-" + isbn));
		return loanRequestRepository.save(LoanRequest.create("LR-FAM-" + isbn, patron, item)).getId();
	}

	private Long link(Actor actor, Patron... patrons) {
		List<Long> ids = new ArrayList<>();
		for (Patron patron : patrons) {
			ids.add(patron.getId());
		}
		Long groupId = familyService.link(new LinkFamilyCommand(ids), actor);
		flushAndClear();
		return groupId;
	}

	private void flushAndClear() {
		entityManager.flush();
		entityManager.clear();
	}

	private List<Long> memberIdsOf(Long groupId) {
		return familyMemberRepository.findPatronIdsByFamilyGroupId(groupId).stream().sorted().toList();
	}

	private static void assertRejected(ThrowingCallable call, Rejection rejection) {
		assertThatThrownBy(call)
				.isInstanceOfSatisfying(FamilyLinkException.class,
						e -> assertThat(e.getRejection()).isEqualTo(rejection));
	}

	@Test
	@DisplayName("가족이 없는 이용자들을 묶으면 새 가족이 생기고 확인한 사서가 남는다")
	void linkCreatesNewFamily() {
		// given
		Patron parent = patron(gangnam, "홍길동");
		Patron child = patron(jeongdok, "홍길순");

		// when
		Long groupId = link(gangnamLibrarian, parent, child);

		// then
		assertThat(memberIdsOf(groupId)).containsExactly(parent.getId(), child.getId());
		FamilyMember member = familyMemberRepository.findById(child.getId()).orElseThrow();
		assertThat(member.getVerifiedBy().getUserId()).isEqualTo(gangnamLibrarian.userId());
		assertThat(member.getJoinedAt()).isEqualTo(FixedClockTestConfiguration.NOW);
		assertThat(familyMemberRepository.existsInSameGroup(parent.getId(), child.getId())).isTrue();
	}

	@Test
	@DisplayName("일부가 이미 가족이면 나머지를 그 가족에 넣는다")
	void linkAddsToExistingFamily() {
		// given
		Patron parent = patron(gangnam, "홍길동");
		Patron child = patron(gangnam, "홍길순");
		Patron grandparent = patron(jeongdok, "홍판서");
		Long groupId = link(gangnamLibrarian, parent, child);

		// when
		Long sameGroupId = link(gangnamLibrarian, parent, grandparent);

		// then
		assertThat(sameGroupId).isEqualTo(groupId);
		assertThat(memberIdsOf(groupId)).containsExactly(parent.getId(), child.getId(), grandparent.getId());
	}

	@Test
	@DisplayName("모두 이미 같은 가족이면 아무것도 바뀌지 않는다")
	void linkSameFamilyAgainChangesNothing() {
		// given
		Patron parent = patron(gangnam, "홍길동");
		Patron child = patron(gangnam, "홍길순");
		Long groupId = link(gangnamLibrarian, parent, child);

		// when
		Long sameGroupId = link(gangnamLibrarian, child, parent);

		// then
		assertThat(sameGroupId).isEqualTo(groupId);
		assertThat(memberIdsOf(groupId)).containsExactly(parent.getId(), child.getId());
		assertThat(familyGroupRepository.count()).isEqualTo(1);
	}

	@Test
	@DisplayName("서로 다른 가족에 속한 이용자를 함께 묶을 수 없다")
	void linkAcrossTwoFamiliesIsRejected() {
		// given
		Patron parent = patron(gangnam, "홍길동");
		Patron child = patron(gangnam, "홍길순");
		Patron neighbor = patron(gangnam, "김철수");
		Patron neighborChild = patron(gangnam, "김영희");
		link(gangnamLibrarian, parent, child);
		link(gangnamLibrarian, neighbor, neighborChild);

		// when, then
		assertRejected(() -> link(gangnamLibrarian, parent, neighbor), Rejection.GROUP_CONFLICT);
	}

	@Test
	@DisplayName("한 명만 보내거나 같은 사람을 두 번 보내면 받지 않는다")
	void linkNeedsTwoDistinctPatrons() {
		// given
		Patron parent = patron(gangnam, "홍길동");

		// when, then
		assertThatThrownBy(() -> link(gangnamLibrarian, parent)).isInstanceOf(InvalidInputException.class);
		assertThatThrownBy(() -> link(gangnamLibrarian, parent, parent)).isInstanceOf(InvalidInputException.class);
		assertThatThrownBy(() -> familyService.link(new LinkFamilyCommand(null), gangnamLibrarian))
				.isInstanceOf(InvalidInputException.class);
	}

	@Test
	@DisplayName("묶는 이용자 가운데 소속 도서관 이용자가 한 명도 없으면 묶을 수 없다")
	void linkNeedsOwnLibraryPatron() {
		// given
		Patron parent = patron(gangnam, "홍길동");
		Patron child = patron(jeongdok, "홍길순");

		// when, then
		assertRejected(() -> link(gangdongLibrarian, parent, child), Rejection.NOT_PERMITTED);
	}

	@Test
	@DisplayName("탈퇴한 이용자는 가족으로 묶을 수 없다")
	void withdrawnPatronCannotBeLinked() {
		// given
		Patron parent = patron(gangnam, "홍길동");
		Patron withdrawn = patron(gangnam, "홍길순", PatronStatus.WITHDRAWN);

		// when, then
		assertRejected(() -> link(gangnamLibrarian, parent, withdrawn), Rejection.MEMBER_NOT_ELIGIBLE);
	}

	@Test
	@DisplayName("미수령 제한 중인 이용자는 가족으로 묶을 수 없고, 제한 마지막 날이 지났으면 묶을 수 있다")
	void restrictedPatronCannotBeLinked() {
		// given
		LocalDate today = FixedClockTestConfiguration.TODAY;
		Patron parent = patron(gangnam, "홍길동");
		Patron restrictedToday = patron(gangnam, "홍길순");
		Patron restrictionOver = patron(gangnam, "홍길자");
		restrictionRepository.save(PatronRestriction.unclaimed(restrictedToday, requestOf(restrictedToday, "9791190000079"),
				today.minusDays(29), today, FixedClockTestConfiguration.NOW));
		restrictionRepository.save(PatronRestriction.unclaimed(restrictionOver, requestOf(restrictionOver, "9791190000024"),
				today.minusDays(30), today.minusDays(1), FixedClockTestConfiguration.NOW));

		// when, then
		assertRejected(() -> link(gangnamLibrarian, parent, restrictedToday), Rejection.MEMBER_NOT_ELIGIBLE);
		Long groupId = link(gangnamLibrarian, parent, restrictionOver);
		assertThat(memberIdsOf(groupId)).containsExactly(parent.getId(), restrictionOver.getId());
	}

	@Test
	@DisplayName("한 도서관에서만 연체 제한 중인 이용자는 가족으로 묶을 수 있다")
	void overdueRestrictedPatronCanBeLinked() {
		// given
		LocalDate today = FixedClockTestConfiguration.TODAY;
		Patron parent = patron(gangnam, "홍길동");
		Patron overdue = patron(gangnam, "홍길순");
		restrictionRepository.save(PatronRestriction.overdue(overdue, jeongdok, requestOf(overdue, "9791190000079"), today,
				today.plusDays(3), FixedClockTestConfiguration.NOW));

		// when
		Long groupId = link(gangnamLibrarian, parent, overdue);

		// then
		assertThat(memberIdsOf(groupId)).containsExactly(parent.getId(), overdue.getId());
	}

	@Test
	@DisplayName("한 가족은 정해진 인원까지만 묶을 수 있다")
	void familySizeIsLimited() {
		// given
		int max = familyProperties.maxMembers();
		Patron[] full = new Patron[max];
		for (int i = 0; i < max; i++) {
			full[i] = patron(gangnam, "홍길동");
		}
		Patron oneMore = patron(gangnam, "홍길순");
		Long groupId = link(gangnamLibrarian, full);

		// when, then
		assertThat(memberIdsOf(groupId)).hasSize(max);
		assertRejected(() -> link(gangnamLibrarian, full[0], oneMore), Rejection.SIZE_EXCEEDED);
	}

	@Test
	@DisplayName("없는 이용자가 섞여 있으면 묶을 수 없다")
	void linkUnknownPatron() {
		// given
		Patron parent = patron(gangnam, "홍길동");

		// when, then
		assertThatThrownBy(() -> familyService.link(
				new LinkFamilyCommand(List.of(parent.getId(), -1L)), gangnamLibrarian))
				.isInstanceOfSatisfying(NotFoundException.class,
						e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PATRON_NOT_FOUND));
	}

	@Test
	@DisplayName("이용자는 가족을 묶거나 풀거나 볼 수 없다")
	void patronCannotManageFamily() {
		// given
		Patron parent = patron(gangnam, "홍길동");
		Patron child = patron(gangnam, "홍길순");
		Actor patronActor = Actor.patron(1L, parent.getId(), gangnam.getId());

		// when, then
		assertThatThrownBy(() -> link(patronActor, parent, child)).isInstanceOf(ForbiddenException.class);
		assertThatThrownBy(() -> familyService.remove(parent.getId(), patronActor))
				.isInstanceOf(ForbiddenException.class);
		assertThatThrownBy(() -> familyQueryService.familyOf(parent.getId(), patronActor))
				.isInstanceOf(ForbiddenException.class);
	}

	@Test
	@DisplayName("세 명인 가족에서 한 명을 빼면 두 명이 남는다")
	void removeLeavesTheRest() {
		// given
		Patron parent = patron(gangnam, "홍길동");
		Patron child = patron(gangnam, "홍길순");
		Patron grandparent = patron(jeongdok, "홍판서");
		Long groupId = link(gangnamLibrarian, parent, child, grandparent);

		// when
		familyService.remove(grandparent.getId(), gangnamLibrarian);
		flushAndClear();

		// then
		assertThat(memberIdsOf(groupId)).containsExactly(parent.getId(), child.getId());
		assertThat(familyMemberRepository.existsInSameGroup(parent.getId(), grandparent.getId())).isFalse();
	}

	@Test
	@DisplayName("두 명인 가족에서 한 명을 빼면 남은 사람도 빠지고 가족이 없어진다")
	void removeFromPairDissolvesFamily() {
		// given
		Patron parent = patron(gangnam, "홍길동");
		Patron child = patron(gangnam, "홍길순");
		Long groupId = link(gangnamLibrarian, parent, child);

		// when
		familyService.remove(child.getId(), gangnamLibrarian);
		flushAndClear();

		// then
		assertThat(memberIdsOf(groupId)).isEmpty();
		assertThat(familyGroupRepository.existsById(groupId)).isFalse();
		assertThat(familyMemberRepository.existsById(parent.getId())).isFalse();
	}

	@Test
	@DisplayName("가족으로 묶여 있지 않은 이용자는 뺄 수 없다")
	void removeWithoutFamily() {
		// given
		Patron alone = patron(gangnam, "홍길동");

		// when, then
		assertThatThrownBy(() -> familyService.remove(alone.getId(), gangnamLibrarian))
				.isInstanceOfSatisfying(NotFoundException.class,
						e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FAMILY_NOT_FOUND));
	}

	@Test
	@DisplayName("소속 도서관 이용자가 한 명도 없는 가족은 풀거나 볼 수 없다")
	void unrelatedLibrarianCannotTouchFamily() {
		// given
		Patron parent = patron(gangnam, "홍길동");
		Patron child = patron(jeongdok, "홍길순");
		link(gangnamLibrarian, parent, child);

		// when, then
		assertRejected(() -> familyService.remove(child.getId(), gangdongLibrarian), Rejection.NOT_PERMITTED);
		assertRejected(() -> familyQueryService.familyOf(child.getId(), gangdongLibrarian), Rejection.NOT_PERMITTED);
	}

	@Test
	@DisplayName("가족 구성원을 연결된 순서로 보여주고, 다른 도서관 이용자는 이름을 가리고 회원증 번호를 뺀다")
	void familyOfMasksOtherLibraryPatrons() {
		// given
		Patron parent = patron(gangnam, "홍길동");
		Patron child = patron(jeongdok, "홍길순");
		link(gangnamLibrarian, parent, child);

		// when
		List<FamilyMemberView> members = familyQueryService.familyOf(child.getId(), gangnamLibrarian);

		// then
		assertThat(members).extracting(FamilyMemberView::patronId).containsExactly(parent.getId(), child.getId());
		FamilyMemberView own = members.get(0);
		assertThat(own.name()).isEqualTo("홍길동");
		assertThat(own.nameMasked()).isFalse();
		assertThat(own.cardNumber()).isEqualTo(parent.getCardNumber());
		assertThat(own.libraryName()).isEqualTo(gangnam.getName());
		FamilyMemberView other = members.get(1);
		assertThat(other.name()).isEqualTo("홍*순");
		assertThat(other.nameMasked()).isTrue();
		assertThat(other.cardNumber()).isNull();
		assertThat(other.joinedAt()).isEqualTo(FixedClockTestConfiguration.NOW);
	}

	@Test
	@DisplayName("가족이 없는 이용자의 가족 목록은 비어 있고, 없는 이용자는 찾을 수 없다고 답한다")
	void familyOfWithoutFamily() {
		// given
		Patron alone = patron(gangnam, "홍길동");

		// when, then
		assertThat(familyQueryService.familyOf(alone.getId(), gangnamLibrarian)).isEmpty();
		assertThatThrownBy(() -> familyQueryService.familyOf(-1L, gangnamLibrarian))
				.isInstanceOfSatisfying(NotFoundException.class,
						e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PATRON_NOT_FOUND));
	}
}
