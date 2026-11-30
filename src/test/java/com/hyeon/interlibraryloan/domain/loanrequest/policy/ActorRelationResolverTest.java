package com.hyeon.interlibraryloan.domain.loanrequest.policy;

import static org.assertj.core.api.Assertions.assertThat;

import com.hyeon.interlibraryloan.domain.loanrequest.type.ActorRelation;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.vo.RequestParties;
import com.hyeon.interlibraryloan.global.common.Actor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * 요청관은 1번 도서관, 제공관은 2번 도서관, 3번 도서관은 이 요청과 상관없는 도서관이다.
 * 신청자는 10번 이용자다.
 */
class ActorRelationResolverTest {

	static final long BORROWING = 1L;
	static final long LENDING = 2L;
	static final long THIRD = 3L;
	static final long REQUESTER = 10L;
	static final long ANOTHER_PATRON = 11L;
	static final long USER = 100L;

	static RequestParties parties(LoanRequestStatus status, Long returnedLibraryId) {
		return new RequestParties(REQUESTER, BORROWING, LENDING, status, returnedLibraryId);
	}

	static RequestParties requested() {
		return parties(LoanRequestStatus.REQUESTED, null);
	}

	static Actor librarianAt(long libraryId) {
		return Actor.librarian(USER, libraryId);
	}

	static ActorRelation resolve(Actor actor, RequestParties parties) {
		return ActorRelationResolver.resolve(actor, parties, false, true);
	}

	@Nested
	@DisplayName("이용자")
	class Patrons {

		@Test
		@DisplayName("신청한 이용자 본인은 신청자다")
		void requester() {
			Actor actor = Actor.patron(USER, REQUESTER, BORROWING);

			assertThat(resolve(actor, requested())).isEqualTo(ActorRelation.REQUESTER);
		}

		@Test
		@DisplayName("BR-15 신청자와 같은 가족 그룹의 이용자는 가족이다")
		void family() {
			Actor actor = Actor.patron(USER, ANOTHER_PATRON, BORROWING);

			assertThat(ActorRelationResolver.resolve(actor, requested(), true, false))
					.isEqualTo(ActorRelation.FAMILY);
		}

		@Test
		@DisplayName("신청자도 가족도 아닌 이용자는 관계가 없다. 요청관이나 제공관 소속이어도 마찬가지다")
		void unrelatedPatron() {
			assertThat(resolve(Actor.patron(USER, ANOTHER_PATRON, BORROWING), requested()))
					.isEqualTo(ActorRelation.NONE);
			assertThat(resolve(Actor.patron(USER, ANOTHER_PATRON, LENDING), requested()))
					.isEqualTo(ActorRelation.NONE);
		}

		@Test
		@DisplayName("신청자 본인은 가족 여부와 상관없이 신청자다")
		void requesterComesBeforeFamily() {
			Actor actor = Actor.patron(USER, REQUESTER, BORROWING);

			assertThat(ActorRelationResolver.resolve(actor, requested(), true, false))
					.isEqualTo(ActorRelation.REQUESTER);
		}
	}

	@Nested
	@DisplayName("사서")
	class Librarians {

		@Test
		@DisplayName("같은 사서 역할이어도 소속 도서관이 요청관이면 요청관 사서, 제공관이면 제공관 사서다")
		void borrowingAndLending() {
			assertThat(resolve(librarianAt(BORROWING), requested())).isEqualTo(ActorRelation.BORROWING_LIBRARIAN);
			assertThat(resolve(librarianAt(LENDING), requested())).isEqualTo(ActorRelation.LENDING_LIBRARIAN);
		}

		@Test
		@DisplayName("요청관도 제공관도 아닌 참여 도서관의 사서는 다른 도서관 사서다")
		void otherParticipatingLibrary() {
			assertThat(ActorRelationResolver.resolve(librarianAt(THIRD), requested(), false, true))
					.isEqualTo(ActorRelation.OTHER_LIBRARIAN);
		}

		@Test
		@DisplayName("요청관도 제공관도 아닌 미참여 도서관의 사서는 관계가 없다")
		void nonParticipatingLibrary() {
			assertThat(ActorRelationResolver.resolve(librarianAt(THIRD), requested(), false, false))
					.isEqualTo(ActorRelation.NONE);
		}

		@Test
		@DisplayName("요청관과 제공관 사서는 도서관이 참여를 멈춘 뒤에도 진행 중인 요청을 마무리할 수 있다")
		void partiesKeepRelationAfterLeaving() {
			assertThat(ActorRelationResolver.resolve(librarianAt(BORROWING), requested(), false, false))
					.isEqualTo(ActorRelation.BORROWING_LIBRARIAN);
			assertThat(ActorRelationResolver.resolve(librarianAt(LENDING), requested(), false, false))
					.isEqualTo(ActorRelation.LENDING_LIBRARIAN);
		}
	}

	@Nested
	@DisplayName("반납받은 도서관")
	class ReturnLibrary {

		@Test
		@DisplayName("반납된 상태에서 책을 반납받은 도서관의 사서는 반납 도서관 사서다")
		void returnedAtThirdLibrary() {
			RequestParties returned = parties(LoanRequestStatus.RETURNED, THIRD);

			assertThat(resolve(librarianAt(THIRD), returned)).isEqualTo(ActorRelation.RETURN_LIBRARIAN);
			assertThat(resolve(librarianAt(BORROWING), returned)).isEqualTo(ActorRelation.BORROWING_LIBRARIAN);
			assertThat(resolve(librarianAt(LENDING), returned)).isEqualTo(ActorRelation.LENDING_LIBRARIAN);
		}

		@Test
		@DisplayName("요청관에서 반납받았다면 요청관 사서가 반납 도서관 사서로 먼저 판단된다")
		void returnedAtBorrowingLibrary() {
			RequestParties returned = parties(LoanRequestStatus.RETURNED, BORROWING);

			assertThat(resolve(librarianAt(BORROWING), returned)).isEqualTo(ActorRelation.RETURN_LIBRARIAN);
		}

		@ParameterizedTest(name = "{0}")
		@EnumSource(value = LoanRequestStatus.class, mode = EnumSource.Mode.EXCLUDE, names = "RETURNED")
		@DisplayName("반납된 상태가 아니면 반납받은 도서관이라는 이유로 관계가 바뀌지 않는다")
		void onlyInReturnedStatus(LoanRequestStatus status) {
			assertThat(resolve(librarianAt(THIRD), parties(status, THIRD))).isEqualTo(ActorRelation.OTHER_LIBRARIAN);
			assertThat(resolve(librarianAt(BORROWING), parties(status, BORROWING)))
					.isEqualTo(ActorRelation.BORROWING_LIBRARIAN);
		}
	}

	@ParameterizedTest(name = "{0}")
	@EnumSource(LoanRequestStatus.class)
	@DisplayName("스케줄러와 배치는 어느 상태에서든 시스템이다")
	void system(LoanRequestStatus status) {
		assertThat(resolve(Actor.system(), parties(status, null))).isEqualTo(ActorRelation.SYSTEM);
	}
}
