package com.hyeon.interlibraryloan.domain.member.service;

import com.hyeon.interlibraryloan.domain.member.entity.AppUser;
import com.hyeon.interlibraryloan.domain.member.repository.AppUserRepository;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.domain.member.repository.StaffRepository;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.config.CacheConfig;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import com.hyeon.interlibraryloan.global.exception.UnauthenticatedException;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link ActorLookupService} 구현. 계정 역할에 따라 이용자 정보나 직원 정보를 읽어 행위자를 만든다.
 * <p>
 * 찾은 행위자는 잠깐 기억해 둔다. 모든 요청이 맨 먼저 행위자를 찾는데, 그때마다 DB에 물으면
 * 요청 하나가 연결을 두 번 얻게 된다. 찾지 못해 예외가 난 경우는 기억하지 않는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ActorLookupServiceImpl implements ActorLookupService {

	private final AppUserRepository appUserRepository;
	private final PatronRepository patronRepository;
	private final StaffRepository staffRepository;

	@Override
	@Cacheable(CacheConfig.ACTORS)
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
