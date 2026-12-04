package com.hyeon.interlibraryloan.global.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 요청 이벤트 설정. application.yaml의 app.loan-request-event 항목에서 읽는다.
 *
 * @param topic      이벤트를 쌓는 Kafka 토픽의 이름
 * @param partitions 토픽을 몇 갈래로 나누는가. 같은 요청의 이벤트는 늘 같은 갈래로 간다
 */
@ConfigurationProperties("app.loan-request-event")
public record LoanRequestEventProperties(String topic, int partitions) {

	public LoanRequestEventProperties {
		if (topic == null || topic.isBlank()) {
			throw new IllegalArgumentException("app.loan-request-event.topic이 있어야 합니다");
		}
		if (partitions < 1) {
			throw new IllegalArgumentException(
					"app.loan-request-event.partitions는 1 이상이어야 합니다: " + partitions);
		}
	}
}
