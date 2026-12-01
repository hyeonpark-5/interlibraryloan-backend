package com.hyeon.interlibraryloan.infrastructure.holdingapi.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 소장도서정보 API 호출에 필요한 설정을 읽어 들인다.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(HoldingApiProperties.class)
public class HoldingApiConfig {
}
