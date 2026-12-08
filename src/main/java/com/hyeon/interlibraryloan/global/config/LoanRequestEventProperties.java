package com.hyeon.interlibraryloan.global.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 요청 이벤트 설정. application.yaml의 app.loan-request-event 항목에서 읽는다.
 *
 * @param topic      이벤트를 쌓는 Kafka 토픽의 이름
 * @param partitions    토픽을 몇 갈래로 나누는가. 같은 요청의 이벤트는 늘 같은 갈래로 간다
 * @param maxAttempts   받은 이벤트 하나를 처리해 보는 횟수. 처음 한 번을 포함한다
 * @param retryInterval 실패한 뒤 다시 해 보기까지 두는 사이
 * @param outbox        적어 둔 이벤트를 Kafka로 내보내는 스케줄러의 설정
 */
@ConfigurationProperties("app.loan-request-event")
public record LoanRequestEventProperties(String topic, int partitions, int maxAttempts,
		Duration retryInterval, Outbox outbox) {

	public LoanRequestEventProperties {
		if (topic == null || topic.isBlank()) {
			throw new IllegalArgumentException("app.loan-request-event.topic이 있어야 합니다");
		}
		if (partitions < 1) {
			throw new IllegalArgumentException(
					"app.loan-request-event.partitions는 1 이상이어야 합니다: " + partitions);
		}
		if (maxAttempts < 1) {
			throw new IllegalArgumentException(
					"app.loan-request-event.max-attempts는 1 이상이어야 합니다: " + maxAttempts);
		}
		if (retryInterval == null || retryInterval.isNegative()) {
			throw new IllegalArgumentException("app.loan-request-event.retry-interval이 있어야 합니다");
		}
		if (outbox == null) {
			throw new IllegalArgumentException("app.loan-request-event.outbox가 있어야 합니다");
		}
	}

	/**
	 * 적어 둔 이벤트를 Kafka로 내보내는 스케줄러의 설정.
	 *
	 * @param pollInterval 한 번 돈 뒤 다음에 돌기까지 쉬는 시간
	 * @param batchSize    한 번에 읽어 내보내는 줄 수
	 * @param sendTimeout  이벤트 하나를 내보내고 Kafka가 받았다고 답하기까지 기다리는 시간
	 */
	public record Outbox(Duration pollInterval, int batchSize, Duration sendTimeout) {

		public Outbox {
			if (pollInterval == null || pollInterval.isNegative() || pollInterval.isZero()) {
				throw new IllegalArgumentException(
						"app.loan-request-event.outbox.poll-interval은 0보다 커야 합니다");
			}
			if (batchSize < 1) {
				throw new IllegalArgumentException(
						"app.loan-request-event.outbox.batch-size는 1 이상이어야 합니다: " + batchSize);
			}
			if (sendTimeout == null || sendTimeout.isNegative() || sendTimeout.isZero()) {
				throw new IllegalArgumentException(
						"app.loan-request-event.outbox.send-timeout은 0보다 커야 합니다");
			}
		}
	}
}
