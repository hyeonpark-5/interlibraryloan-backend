package com.hyeon.interlibraryloan.domain.member.fixture;

import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.member.entity.AppUser;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.type.PatronStatus;

/**
 * 회원 도메인 테스트용 픽스처.
 */
public final class MemberFixtures {

	private MemberFixtures() {
	}

	/** 계정 없이 데스크에서 등록된 정상 이용자 */
	public static Patron activePatron(Library library, String cardNumber) {
		return Patron.builder()
				.library(library)
				.cardNumber(cardNumber)
				.name("테스트이용자")
				.status(PatronStatus.ACTIVE)
				.build();
	}

	/** 온라인 계정이 있는 정상 이용자. 이용자가 직접 신청하는 흐름에 쓴다 */
	public static Patron patronWithAccount(Library library, String cardNumber, AppUser appUser) {
		return Patron.builder()
				.library(library)
				.cardNumber(cardNumber)
				.name("테스트이용자")
				.status(PatronStatus.ACTIVE)
				.appUser(appUser)
				.build();
	}
}
