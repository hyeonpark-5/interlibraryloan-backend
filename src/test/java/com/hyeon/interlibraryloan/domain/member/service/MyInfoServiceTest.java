package com.hyeon.interlibraryloan.domain.member.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.hyeon.interlibraryloan.TestcontainersConfiguration;
import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.library.repository.LibraryRepository;
import com.hyeon.interlibraryloan.domain.member.dto.response.MyInfoResponse;
import com.hyeon.interlibraryloan.domain.member.entity.AppUser;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.entity.Staff;
import com.hyeon.interlibraryloan.domain.member.fixture.MemberFixtures;
import com.hyeon.interlibraryloan.domain.member.repository.AppUserRepository;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.domain.member.repository.StaffRepository;
import com.hyeon.interlibraryloan.domain.member.type.UserRole;
import com.hyeon.interlibraryloan.global.common.ActorType;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

/**
 * 내 정보. 계정 id로 행위자를 만든 뒤, 그 행위자의 이름과 도서관을 DB에서 읽는지 본다.
 */
@SpringBootTest
@Transactional
@Import(TestcontainersConfiguration.class)
class MyInfoServiceTest {

	@Autowired
	MyInfoService service;

	@Autowired
	ActorLookupService actorLookupService;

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

	Library gangnam;

	@BeforeEach
	void setUp() {
		gangnam = libraryRepository.findByCode("MA").orElseThrow();
	}

	/** DB에 쓴 뒤, 실제 요청처럼 계정 id로 행위자를 만들어 내 정보를 읽는다 */
	private MyInfoResponse myInfoOf(AppUser account) {
		entityManager.flush();
		entityManager.clear();
		return service.myInfo(actorLookupService.actorOf(account.getId()));
	}

	@Test
	@DisplayName("이용자는 이름과 소속 도서관, 이용자 id가 나온다")
	void patron() {
		// given
		AppUser account = appUserRepository.save(AppUser.create("me-test-patron", UserRole.PATRON));
		Patron patron = patronRepository.save(MemberFixtures.patronWithAccount(gangnam, "MA-ME-1", account));

		// when
		MyInfoResponse me = myInfoOf(account);

		// then
		assertThat(me.userId()).isEqualTo(account.getId());
		assertThat(me.loginId()).isEqualTo("me-test-patron");
		assertThat(me.type()).isEqualTo(ActorType.PATRON);
		assertThat(me.role()).isEqualTo(UserRole.PATRON);
		assertThat(me.name()).isEqualTo("테스트이용자");
		assertThat(me.library().libraryId()).isEqualTo(gangnam.getId());
		assertThat(me.library().code()).isEqualTo("MA");
		assertThat(me.library().name()).isEqualTo(gangnam.getName());
		assertThat(me.patronId()).isEqualTo(patron.getId());
	}

	@Test
	@DisplayName("사서는 이름과 근무 도서관이 나오고 이용자 id는 없다")
	void librarian() {
		// given
		AppUser account = appUserRepository.save(AppUser.create("me-test-librarian", UserRole.LIBRARIAN));
		staffRepository.save(Staff.create(account, "테스트사서", gangnam));

		// when
		MyInfoResponse me = myInfoOf(account);

		// then
		assertThat(me.type()).isEqualTo(ActorType.LIBRARIAN);
		assertThat(me.role()).isEqualTo(UserRole.LIBRARIAN);
		assertThat(me.name()).isEqualTo("테스트사서");
		assertThat(me.library().code()).isEqualTo("MA");
		assertThat(me.patronId()).isNull();
	}

	@Test
	@DisplayName("도서관 관리자는 화면을 가르는 유형으로는 사서이고, 역할로는 도서관 관리자다")
	void libraryManager() {
		// given
		AppUser account = appUserRepository.save(AppUser.create("me-test-manager", UserRole.LIBRARY_MANAGER));
		staffRepository.save(Staff.create(account, "테스트관리자", gangnam));

		// when
		MyInfoResponse me = myInfoOf(account);

		// then
		assertThat(me.type()).isEqualTo(ActorType.LIBRARIAN);
		assertThat(me.role()).isEqualTo(UserRole.LIBRARY_MANAGER);
		assertThat(me.name()).isEqualTo("테스트관리자");
	}
}
