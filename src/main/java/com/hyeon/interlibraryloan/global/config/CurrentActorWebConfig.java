package com.hyeon.interlibraryloan.global.config;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * {@link CurrentActorArgumentResolver}를 Spring MVC에 등록한다.
 */
@Configuration
@RequiredArgsConstructor
public class CurrentActorWebConfig implements WebMvcConfigurer {

	private final CurrentActorArgumentResolver currentActorArgumentResolver;

	@Override
	public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
		resolvers.add(currentActorArgumentResolver);
	}
}
