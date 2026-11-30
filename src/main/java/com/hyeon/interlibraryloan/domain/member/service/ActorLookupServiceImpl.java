package com.hyeon.interlibraryloan.domain.member.service;

import com.hyeon.interlibraryloan.domain.member.entity.AppUser;
import com.hyeon.interlibraryloan.domain.member.repository.AppUserRepository;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.domain.member.repository.StaffRepository;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import com.hyeon.interlibraryloan.global.exception.UnauthenticatedException;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link ActorLookupService} 구현. 계정 역할에 따라 이용자 정보나 직원 정보를 읽어 행위자를 만든다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ActorLookupServiceImpl implements ActorLookupService {

	private final AppUserRepository appUserRepository;
	private final PatronRepository patronRepository;
	private final StaffRepository staffRepository;

	@Override
	public Actor actorOf(Long userId) {
		Objects.requireNonNull(userId, "userId");
		AppUser user = appUserRepository.findById(userId)
				.filter(AppUser::isEnabled)
				.orElseThrow(() -> new UnauthenticatedException("쓸 수 있는 계정이 아닙니다: " + userId));
		return switch (user.getRole()) {
			case PATRON -> patronRepository.findByAppUserId(userId)
					.map(patron -> Actor.patron(userId, patron.getId(), patron.getLibrary().getId()))
					.orElseThrow(() -> new UnauthenticatedException("이용자 정보가 없는 계정입니다: " + userId));
			case LIBRARIAN, LIBRARY_MANAGER -> staffRepository.findById(userId)
					.map(staff -> Actor.librarian(userId, staff.getLibrary().getId()))
					.orElseThrow(() -> new UnauthenticatedException("직원 정보가 없는 계정입니다: " + userId));
			case SYSTEM_ADMIN -> throw new ForbiddenException("시스템 관리자는 상호대차 업무를 할 수 없습니다");
		};
	}
}
