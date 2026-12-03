package com.hyeon.interlibraryloan.global.config;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 다른 주소에서 띄운 화면이 브라우저로 API를 부를 수 있게 한다.
 * <p>
 * 브라우저는 화면과 API의 주소(출처)가 다르면 응답을 막는다. 화면 개발 서버는 API 서버와 포트가 달라서 여기에 걸린다.
 * 허용할 출처를 서버가 응답 헤더로 알려주면 브라우저가 풀어준다. 브라우저만 지키는 규칙이라 권한 검사를 대신하지 않는다.
 * <ul>
 *   <li>설정에 적어 둔 출처만 허용한다.</li>
 *   <li>임시 행위자 헤더({@value CurrentActorArgumentResolver#USER_ID_HEADER})를 보낼 수 있게 한다.</li>
 *   <li>신청 응답의 Location 헤더를 화면의 스크립트가 읽을 수 있게 한다.</li>
 *   <li>쿠키는 쓰지 않으므로 자격 증명은 허용하지 않는다.</li>
 * </ul>
 */
@Configuration
@EnableConfigurationProperties(CorsProperties.class)
@RequiredArgsConstructor
public class CorsConfig implements WebMvcConfigurer {

	/** 브라우저가 사전 확인(preflight) 결과를 기억해 두는 시간(초) */
	private static final long MAX_AGE_SECONDS = 3600;

	private final CorsProperties properties;

	@Override
	public void addCorsMappings(CorsRegistry registry) {
		registry.addMapping("/api/**")
				.allowedOrigins(properties.allowedOrigins().toArray(String[]::new))
				.allowedMethods("GET", "POST", "PUT", "DELETE")
				.allowedHeaders(HttpHeaders.CONTENT_TYPE, CurrentActorArgumentResolver.USER_ID_HEADER)
				.exposedHeaders(HttpHeaders.LOCATION)
				.allowCredentials(false)
				.maxAge(MAX_AGE_SECONDS);
	}
}
