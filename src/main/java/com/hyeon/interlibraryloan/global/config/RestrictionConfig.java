package com.hyeon.interlibraryloan.global.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 이용 제한 설정을 읽어 들인다.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(RestrictionProperties.class)
public class RestrictionConfig {
}
