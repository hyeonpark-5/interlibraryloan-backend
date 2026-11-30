package com.hyeon.interlibraryloan.global.config;

import com.hyeon.interlibraryloan.domain.member.service.ActorLookupService;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.CurrentActor;
import com.hyeon.interlibraryloan.global.exception.UnauthenticatedException;
import lombok.RequiredArgsConstructor;
import org.springframework.core.MethodParameter;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * 컨트롤러의 {@link CurrentActor} 파라미터를 채운다.
 * <p>
 * 로그인이 생기기 전까지 쓰는 임시 방식이다. 요청 헤더 {@value #USER_ID_HEADER}의 계정 id를 그대로 믿는다.
 * 누구나 남의 id를 넣을 수 있으므로 운영에는 쓸 수 없다. Spring Security를 붙일 때 이 클래스만 바꾼다.
 */
@Component
@RequiredArgsConstructor
public class CurrentActorArgumentResolver implements HandlerMethodArgumentResolver {

	public static final String USER_ID_HEADER = "X-User-Id";

	private final ActorLookupService actorLookupService;

	@Override
	public boolean supportsParameter(MethodParameter parameter) {
		return parameter.hasParameterAnnotation(CurrentActor.class)
				&& Actor.class.equals(parameter.getParameterType());
	}

	@Override
	public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
			NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
		String raw = webRequest.getHeader(USER_ID_HEADER);
		if (raw == null || raw.isBlank()) {
			throw new UnauthenticatedException(USER_ID_HEADER + " 헤더가 없습니다");
		}
		long userId;
		try {
			userId = Long.parseLong(raw.trim());
		} catch (NumberFormatException e) {
			throw new UnauthenticatedException(USER_ID_HEADER + " 헤더는 계정 id 숫자여야 합니다");
		}
		return actorLookupService.actorOf(userId);
	}
}
