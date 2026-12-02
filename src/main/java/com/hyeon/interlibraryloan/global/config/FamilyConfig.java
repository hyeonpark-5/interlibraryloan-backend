package com.hyeon.interlibraryloan.global.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 가족 설정을 읽어 들인다.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(FamilyProperties.class)
public class FamilyConfig {
}
