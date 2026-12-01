package com.hyeon.interlibraryloan.infrastructure.holdingapi.config;

import java.time.Duration;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 소장도서정보 API 설정. application.yaml의 holding-api 항목에서 읽는다.
 *
 * @param baseUrl        호출 주소의 앞부분
 * @param serviceKey     공공데이터포털에서 받은 서비스 키. 환경 변수로만 넣고 파일에 적지 않는다.
 *                       비어 있어도 앱은 뜨고, 실제로 부를 때 거절된다
 * @param connectTimeout 연결을 기다리는 시간. 넘으면 포기한다
 * @param readTimeout    응답을 기다리는 시간. 넘으면 포기한다
 * @param callsPerSecond 1초에 부를 수 있는 횟수. 바깥이 정한 한도(초당 30건)보다 낮게 잡는다
 */
@ConfigurationProperties("holding-api")
public record HoldingApiProperties(String baseUrl, String serviceKey, Duration connectTimeout, Duration readTimeout,
		int callsPerSecond, Retry retry, CircuitBreaker circuitBreaker) {

	public HoldingApiProperties {
		Objects.requireNonNull(baseUrl, "holding-api.base-url");
		Objects.requireNonNull(connectTimeout, "holding-api.connect-timeout");
		Objects.requireNonNull(readTimeout, "holding-api.read-timeout");
		Objects.requireNonNull(retry, "holding-api.retry");
		Objects.requireNonNull(circuitBreaker, "holding-api.circuit-breaker");
		if (callsPerSecond < 1) {
			throw new IllegalArgumentException("holding-api.calls-per-second는 1 이상이어야 합니다");
		}
		serviceKey = serviceKey == null ? "" : serviceKey;
	}

	/**
	 * 재시도. 잠깐의 오류일 때만 다시 부른다.
	 *
	 * @param maxAttempts 처음 시도를 포함한 최대 시도 횟수
	 * @param firstWait   첫 재시도 전에 기다리는 시간. 다시 실패할 때마다 두 배로 늘린다
	 */
	public record Retry(int maxAttempts, Duration firstWait) {

		public Retry {
			Objects.requireNonNull(firstWait, "holding-api.retry.first-wait");
			if (maxAttempts < 1) {
				throw new IllegalArgumentException("holding-api.retry.max-attempts는 1 이상이어야 합니다");
			}
		}
	}

	/**
	 * 서킷 브레이커. 실패가 이어지면 한동안 부르지 않는다.
	 *
	 * @param windowSize         실패율을 계산할 때 보는 최근 호출 수
	 * @param minimumCalls       이만큼은 불러본 뒤부터 실패율을 따진다
	 * @param failureRatePercent 최근 호출 가운데 실패가 이 비율 이상이면 연다
	 * @param openFor            연 뒤 다시 불러보기까지 기다리는 시간
	 */
	public record CircuitBreaker(int windowSize, int minimumCalls, int failureRatePercent, Duration openFor) {

		public CircuitBreaker {
			Objects.requireNonNull(openFor, "holding-api.circuit-breaker.open-for");
			if (windowSize < 1 || minimumCalls < 1 || minimumCalls > windowSize) {
				throw new IllegalArgumentException("holding-api.circuit-breaker의 호출 수 설정이 올바르지 않습니다");
			}
			if (failureRatePercent < 1 || failureRatePercent > 100) {
				throw new IllegalArgumentException("holding-api.circuit-breaker.failure-rate-percent는 1에서 100 사이여야 합니다");
			}
		}
	}
}
