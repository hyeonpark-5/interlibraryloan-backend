package com.hyeon.interlibraryloan.domain.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.TestcontainersConfiguration;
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
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import com.hyeon.interlibraryloan.global.exception.UnauthenticatedException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * 계정 id로 행위자를 만든다. 계정 역할에 맞는 이용자 정보나 직원 정보를 DB에서 읽는지 본다.
 */
@SpringBootTest
@Transactional
@Import(TestcontainersConfiguration.class)
class ActorLookupServiceTest {

	@Autowired
	ActorLookupService service;

	@Autowired
	LibraryRepository libraryRepository;

	@Autowired
	AppUserRepository appUserRepository;

	@Autowired
	PatronRepository patronRepository;

	@Autowired
	StaffRepository staffRepository;

	@Autowired
	EntityManager entityManager;

	@Autowired
	JdbcTemplate jdbcTemplate;

	Library gangnam;

	@BeforeEach
	void setUp() {
		gangnam = libraryRepository.findByCode("MA").orElseThrow();
	}

	private AppUser account(String loginId, UserRole role) {
		return appUserRepository.save(AppUser.create(loginId, role));
	}

	/** DB에 쓰고, 서비스가 DB 값을 다시 읽도록 비운다 */
	private void flushAndClear() {
		entityManager.flush();
		entityManager.clear();
	}

	@Test
	@DisplayName("이용자 계정은 이용자 id와 소속 도서관을 가진 이용자 행위자가 된다")
	void patronAccount() {
		// given
		AppUser account = account("actor-test-patron", UserRole.PATRON);
		Patron patron = patronRepository.save(MemberFixtures.patronWithAccount(gangnam, "MA-ACTOR-1", account));
		flushAndClear();

		// when
		Actor actor = service.actorOf(account.getId());

		// then
		assertThat(actor).isEqualTo(Actor.patron(account.getId(), patron.getId(), gangnam.getId()));
	}

	@ParameterizedTest
	@EnumSource(value = UserRole.class, names = {"LIBRARIAN", "LIBRARY_MANAGER"})
	@DisplayName("사서와 도서관 관리자 계정은 근무 도서관을 가진 사서 행위자가 된다")
	void staffAccount(UserRole role) {
		// given
		AppUser account = account("actor-test-staff", role);
		staffRepository.save(Staff.create(account, "테스트직원", gangnam));
		flushAndClear();

		// when
		Actor actor = service.actorOf(account.getId());

		// then
		assertThat(actor).isEqualTo(Actor.librarian(account.getId(), gangnam.getId()));
	}

	@Test
	@DisplayName("없는 계정은 행위자가 될 수 없다")
	void unknownAccount() {
		assertThatThrownBy(() -> service.actorOf(-1L)).isInstanceOf(UnauthenticatedException.class);
	}

	@Test
	@DisplayName("사용 중지된 계정은 행위자가 될 수 없다")
	void disabledAccount() {
		// given
		AppUser account = account("actor-test-disabled", UserRole.PATRON);
		patronRepository.save(MemberFixtures.patronWithAccount(gangnam, "MA-ACTOR-2", account));
		entityManager.flush();
		jdbcTemplate.update("update app_user set enabled = false where id = ?", account.getId());
		entityManager.clear();

		// when, then
		assertThatThrownBy(() -> service.actorOf(account.getId())).isInstanceOf(UnauthenticatedException.class);
	}

	@Test
	@DisplayName("이용자 정보가 연결되지 않은 이용자 계정은 행위자가 될 수 없다")
	void patronAccountWithoutPatron() {
		// given
		AppUser account = account("actor-test-no-patron", UserRole.PATRON);
		flushAndClear();

		// when, then
		assertThatThrownBy(() -> service.actorOf(account.getId())).isInstanceOf(UnauthenticatedException.class);
	}

	@Test
	@DisplayName("직원 정보가 없는 사서 계정은 행위자가 될 수 없다")
	void librarianAccountWithoutStaff() {
		// given
		AppUser account = account("actor-test-no-staff", UserRole.LIBRARIAN);
		flushAndClear();

		// when, then
		assertThatThrownBy(() -> service.actorOf(account.getId())).isInstanceOf(UnauthenticatedException.class);
	}

	@Test
	@DisplayName("시스템 관리자 계정은 상호대차 업무의 행위자가 될 수 없다")
	void systemAdminAccount() {
		// given
		AppUser account = account("actor-test-admin", UserRole.SYSTEM_ADMIN);
		staffRepository.save(Staff.create(account, "테스트관리자", null));
		flushAndClear();

		// when, then
		assertThatThrownBy(() -> service.actorOf(account.getId())).isInstanceOf(ForbiddenException.class);
	}
}
