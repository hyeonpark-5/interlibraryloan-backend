package com.hyeon.interlibraryloan.global.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 가족 설정. application.yaml의 app.family 항목에서 읽는다.
 *
 * @param maxMembers 한 가족에 묶을 수 있는 최대 인원
 */
@ConfigurationProperties("app.family")
public record FamilyProperties(int maxMembers) {

	public FamilyProperties {
		if (maxMembers < 2) {
			throw new IllegalArgumentException("app.family.max-members는 2 이상이어야 합니다: " + maxMembers);
		}
	}
}
