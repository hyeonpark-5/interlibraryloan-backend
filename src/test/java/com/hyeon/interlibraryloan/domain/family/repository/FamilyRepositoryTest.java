package com.hyeon.interlibraryloan.domain.family.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.TestcontainersConfiguration;
import com.hyeon.interlibraryloan.domain.family.entity.FamilyGroup;
import com.hyeon.interlibraryloan.domain.family.entity.FamilyMember;
import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.library.repository.LibraryRepository;
import com.hyeon.interlibraryloan.domain.member.entity.AppUser;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.entity.Staff;
import com.hyeon.interlibraryloan.domain.member.fixture.MemberFixtures;
import com.hyeon.interlibraryloan.domain.member.repository.AppUserRepository;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.domain.member.repository.StaffRepository;
import com.hyeon.interlibraryloan.domain.member.type.UserRole;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@Import(TestcontainersConfiguration.class)
class FamilyRepositoryTest {

	static final Instant NOW = Instant.parse("2026-12-02T01:00:00Z");

	@Autowired
	FamilyGroupRepository familyGroupRepository;

	@Autowired
	FamilyMemberRepository familyMemberRepository;

	@Autowired
	PatronRepository patronRepository;

	@Autowired
	AppUserRepository appUserRepository;

	@Autowired
	StaffRepository staffRepository;

	@Autowired
	LibraryRepository libraryRepository;

	@Autowired
	EntityManager entityManager;

	@Autowired
	JdbcTemplate jdbcTemplate;

	Library gangnam;
	Library jeongdok;
	Staff librarian;

	@BeforeEach
	void setUp() {
		gangnam = libraryRepository.findByCode("MA").orElseThrow();
		jeongdok = libraryRepository.findByCode("MT").orElseThrow();
		AppUser account = appUserRepository.save(AppUser.create("family-test-librarian", UserRole.LIBRARIAN));
		librarian = staffRepository.save(Staff.create(account, "김사서", gangnam));
	}

	private Patron savedPatron(Library library, String cardNumber) {
		return patronRepository.save(MemberFixtures.activePatron(library, cardNumber));
	}

	private FamilyGroup savedGroup(Patron... members) {
		FamilyGroup group = familyGroupRepository.save(FamilyGroup.create(NOW));
		for (Patron member : members) {
			familyMemberRepository.save(FamilyMember.join(group, member, librarian, NOW));
		}
		return group;
	}

	@Test
	@DisplayName("가족 구성원은 이용자 id를 PK로 공유하고 다시 읽어도 그룹과 확인한 직원이 그대로다")
	void memberSharesPatronId() {
		// given
		Patron parent = savedPatron(gangnam, "FAM-0001");
		Patron child = savedPatron(jeongdok, "FAM-0002");
		FamilyGroup group = savedGroup(parent, child);
		entityManager.flush();
		entityManager.clear();

		// when
		FamilyMember found = familyMemberRepository.findById(child.getId()).orElseThrow();

		// then
		assertThat(found.getPatronId()).isEqualTo(child.getId());
		assertThat(found.getFamilyGroup().getId()).isEqualTo(group.getId());
		assertThat(found.getVerifiedBy().getUserId()).isEqualTo(librarian.getUserId());
		assertThat(found.getJoinedAt()).isEqualTo(NOW);
	}

	@Test
	@DisplayName("같은 그룹의 두 이용자는 가족이고, 소속 도서관이 달라도 된다")
	void sameGroupIsFamily() {
		// given
		Patron parent = savedPatron(gangnam, "FAM-0001");
		Patron child = savedPatron(jeongdok, "FAM-0002");
		savedGroup(parent, child);
		entityManager.flush();

		// when, then
		assertThat(familyMemberRepository.existsInSameGroup(parent.getId(), child.getId())).isTrue();
		assertThat(familyMemberRepository.existsInSameGroup(child.getId(), parent.getId())).isTrue();
	}

	@Test
	@DisplayName("서로 다른 그룹의 이용자와 그룹이 없는 이용자는 가족이 아니다")
	void differentGroupOrNoGroupIsNotFamily() {
		// given
		Patron parent = savedPatron(gangnam, "FAM-0001");
		Patron child = savedPatron(gangnam, "FAM-0002");
		Patron neighbor = savedPatron(gangnam, "FAM-0003");
		Patron neighborChild = savedPatron(gangnam, "FAM-0004");
		Patron alone = savedPatron(gangnam, "FAM-0005");
		savedGroup(parent, child);
		savedGroup(neighbor, neighborChild);
		entityManager.flush();

		// when, then
		assertThat(familyMemberRepository.existsInSameGroup(parent.getId(), neighbor.getId())).isFalse();
		assertThat(familyMemberRepository.existsInSameGroup(parent.getId(), alone.getId())).isFalse();
		assertThat(familyMemberRepository.existsInSameGroup(alone.getId(), parent.getId())).isFalse();
	}

	@Test
	@DisplayName("한 이용자를 두 그룹에 넣을 수 없다")
	void onePatronInOneGroupOnly() {
		// given
		Patron parent = savedPatron(gangnam, "FAM-0001");
		Patron child = savedPatron(gangnam, "FAM-0002");
		savedGroup(parent, child);
		FamilyGroup another = familyGroupRepository.save(FamilyGroup.create(NOW));
		entityManager.flush();

		// when, then
		assertThatThrownBy(() -> jdbcTemplate.update(
				"insert into family_member (patron_id, family_group_id, verified_by_user_id, joined_at)"
						+ " values (?, ?, ?, now())",
				parent.getId(), another.getId(), librarian.getUserId()))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("pk_family_member");
	}

	@Test
	@DisplayName("직원이 아닌 계정은 가족을 확인한 사람이 될 수 없다")
	void verifierMustBeStaff() {
		// given
		AppUser patronAccount = appUserRepository.save(AppUser.create("family-test-patron", UserRole.PATRON));
		Patron parent = savedPatron(gangnam, "FAM-0001");
		FamilyGroup group = familyGroupRepository.save(FamilyGroup.create(NOW));
		entityManager.flush();

		// when, then
		assertThatThrownBy(() -> jdbcTemplate.update(
				"insert into family_member (patron_id, family_group_id, verified_by_user_id, joined_at)"
						+ " values (?, ?, ?, now())",
				parent.getId(), group.getId(), patronAccount.getId()))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("fk_family_member_verified_by_user_id");
	}
}
