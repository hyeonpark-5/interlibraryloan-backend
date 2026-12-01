package com.hyeon.interlibraryloan.infrastructure.holdingapi.config;

import com.hyeon.interlibraryloan.infrastructure.holdingapi.client.HoldingApiClient;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

/**
 * 소장도서정보 API 호출에 필요한 것을 만든다. 설정을 읽고, 타임아웃을 건 HTTP 클라이언트로 호출 인터페이스의 구현을 만든다.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(HoldingApiProperties.class)
public class HoldingApiConfig {

	@Bean
	HoldingApiClient holdingApiClient(HoldingApiProperties properties) {
		SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
		requestFactory.setConnectTimeout(properties.connectTimeout());
		requestFactory.setReadTimeout(properties.readTimeout());
		return createClient(RestClient.builder()
				.baseUrl(properties.baseUrl())
				.requestFactory(requestFactory)
				.build());
	}

	/** 호출 인터페이스의 구현을 만든다. 테스트는 가짜 서버에 묶은 클라이언트를 넘겨 같은 방식으로 만든다 */
	public static HoldingApiClient createClient(RestClient restClient) {
		return HttpServiceProxyFactory.builderFor(RestClientAdapter.create(restClient))
				.build()
				.createClient(HoldingApiClient.class);
	}
}
