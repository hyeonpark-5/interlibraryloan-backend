package com.hyeon.interlibraryloan.global.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 브라우저에서 API를 부를 수 있는 화면 주소. application.yaml의 app.cors 항목에서 읽는다.
 *
 * @param allowedOrigins 허용하는 출처(주소의 앞부분). 예) http://localhost:5173
 */
@ConfigurationProperties("app.cors")
public record CorsProperties(List<String> allowedOrigins) {

	public CorsProperties {
		allowedOrigins = allowedOrigins == null ? List.of() : List.copyOf(allowedOrigins);
	}
}
