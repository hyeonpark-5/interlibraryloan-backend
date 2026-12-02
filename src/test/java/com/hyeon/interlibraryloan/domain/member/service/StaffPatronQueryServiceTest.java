package com.hyeon.interlibraryloan.domain.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.TestcontainersConfiguration;
import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.library.repository.LibraryRepository;
import com.hyeon.interlibraryloan.domain.member.dto.response.StaffPatronSummary;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.domain.member.type.PatronStatus;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.ErrorCode;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import com.hyeon.interlibraryloan.global.exception.InvalidInputException;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@Import(TestcontainersConfiguration.class)
class StaffPatronQueryServiceTest {

	@Autowired
	StaffPatronQueryService staffPatronQueryService;

	@Autowired
	PatronRepository patronRepository;

	@Autowired
	LibraryRepository libraryRepository;

	Library gangnam;
	Library jeongdok;
	Actor gangnamLibrarian;
	Patron own;
	Patron other;

	@BeforeEach
	void setUp() {
		gangnam = libraryRepository.findByCode("MA").orElseThrow();
		jeongdok = libraryRepository.findByCode("MT").orElseThrow();
		gangnamLibrarian = Actor.librarian(1L, gangnam.getId());
		own = patronRepository.save(patron(gangnam, "LOOKUP-1", "홍길동"));
		// 회원증 번호는 도서관 안에서만 유일하다. 다른 도서관에 같은 번호가 있을 수 있다.
		other = patronRepository.save(patron(jeongdok, "LOOKUP-1", "홍길순"));
	}

	private static Patron patron(Library library, String cardNumber, String name) {
		return Patron.builder().library(library).cardNumber(cardNumber).name(name).status(PatronStatus.ACTIVE).build();
	}

	@Test
	@DisplayName("도서관을 주지 않으면 사서의 소속 도서관에서 찾고 이름을 그대로 보여준다")
	void findsInOwnLibraryByDefault() {
		// when
		StaffPatronSummary found = staffPatronQueryService.findByCardNumber(null, " LOOKUP-1 ", gangnamLibrarian);

		// then
		assertThat(found.patronId()).isEqualTo(own.getId());
		assertThat(found.name()).isEqualTo("홍길동");
		assertThat(found.nameMasked()).isFalse();
		assertThat(found.libraryName()).isEqualTo(gangnam.getName());
		assertThat(found.status()).isEqualTo(PatronStatus.ACTIVE);
	}

	@Test
	@DisplayName("다른 도서관의 이용자는 그 도서관을 골라서 찾고 이름을 가려서 보여준다")
	void findsInOtherLibraryMasked() {
		// when
		StaffPatronSummary found = staffPatronQueryService.findByCardNumber(jeongdok.getId(), "LOOKUP-1",
				gangnamLibrarian);

		// then
		assertThat(found.patronId()).isEqualTo(other.getId());
		assertThat(found.name()).isEqualTo("홍*순");
		assertThat(found.nameMasked()).isTrue();
		assertThat(found.libraryId()).isEqualTo(jeongdok.getId());
	}

	@Test
	@DisplayName("그런 이용자가 없으면 찾을 수 없다고 답하고, 회원증 번호가 비어 있으면 받지 않는다")
	void notFoundOrBlank() {
		assertThatThrownBy(() -> staffPatronQueryService.findByCardNumber(null, "NO-SUCH-CARD", gangnamLibrarian))
				.isInstanceOfSatisfying(NotFoundException.class,
						e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PATRON_NOT_FOUND));
		assertThatThrownBy(() -> staffPatronQueryService.findByCardNumber(null, "  ", gangnamLibrarian))
				.isInstanceOf(InvalidInputException.class);
	}

	@Test
	@DisplayName("이용자는 다른 이용자를 찾을 수 없다")
	void patronCannotSearch() {
		// given
		Actor patronActor = Actor.patron(1L, own.getId(), gangnam.getId());

		// when, then
		assertThatThrownBy(() -> staffPatronQueryService.findByCardNumber(null, "LOOKUP-1", patronActor))
				.isInstanceOf(ForbiddenException.class);
	}
}
