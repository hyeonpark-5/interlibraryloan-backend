package com.hyeon.interlibraryloan.global.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 소장 자료 받아오기 설정을 읽어 들인다.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(HoldingImportProperties.class)
public class HoldingImportConfig {
}
