package com.hyeon.interlibraryloan.domain.member.service;

import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.member.dto.response.MyInfoResponse;
import com.hyeon.interlibraryloan.domain.member.entity.AppUser;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.entity.Staff;
import com.hyeon.interlibraryloan.domain.member.repository.AppUserRepository;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.domain.member.repository.StaffRepository;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.UnauthenticatedException;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link MyInfoService} 구현. 행위자 유형에 따라 이용자 정보나 직원 정보를 읽는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MyInfoServiceImpl implements MyInfoService {

	private final AppUserRepository appUserRepository;
	private final PatronRepository patronRepository;
	private final StaffRepository staffRepository;

	@Override
	public MyInfoResponse myInfo(Actor actor) {
		Objects.requireNonNull(actor, "actor");
		Long userId = actor.userId();
		AppUser user = appUserRepository.findById(userId).orElseThrow(() -> gone(userId));
		return switch (actor.type()) {
			case PATRON -> {
				Patron patron = patronRepository.findByAppUserId(userId).orElseThrow(() -> gone(userId));
				yield response(user, actor, patron.getName(), patron.getLibrary(), patron.getId());
			}
			case LIBRARIAN -> {
				Staff staff = staffRepository.findById(userId).orElseThrow(() -> gone(userId));
				yield response(user, actor, staff.getName(), staff.getLibrary(), null);
			}
			case SYSTEM -> throw new IllegalArgumentException("시스템 행위자는 계정이 없습니다");
		};
	}

	private static MyInfoResponse response(AppUser user, Actor actor, String name, Library library, Long patronId) {
		return new MyInfoResponse(user.getId(), user.getLoginId(), actor.type(), user.getRole(), name,
				new MyInfoResponse.LibraryInfo(library.getId(), library.getCode(), library.getName()), patronId);
	}

	/** 행위자를 만든 뒤 그 사이에 계정이 지워진 경우다 */
	private static UnauthenticatedException gone(Long userId) {
		return new UnauthenticatedException("쓸 수 있는 계정이 아닙니다: " + userId);
	}
}
