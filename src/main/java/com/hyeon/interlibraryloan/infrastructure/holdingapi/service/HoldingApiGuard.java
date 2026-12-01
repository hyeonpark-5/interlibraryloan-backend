package com.hyeon.interlibraryloan.infrastructure.holdingapi.service;

import com.hyeon.interlibraryloan.domain.book.exception.HoldingSourceException;
import com.hyeon.interlibraryloan.domain.book.exception.HoldingSourceException.Reason;
import com.hyeon.interlibraryloan.infrastructure.holdingapi.config.HoldingApiProperties;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.core.IntervalFunction;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.github.resilience4j.ratelimiter.RequestNotPermitted;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import java.time.Duration;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 바깥 API 호출을 감싸는 보호 장치. 호출 하나는 바깥에서 안쪽으로 세 겹을 지난다.
 * <ol>
 *   <li>재시도: 잠깐의 오류면 간격을 두 배씩 늘려 가며 다시 부른다.</li>
 *   <li>서킷 브레이커: 최근 호출의 실패율이 높으면 열려서, 한동안 부르지 않고 바로 실패한다.
 *       바깥이 죽어 있는데 계속 두드리는 일을 막는다.</li>
 *   <li>호출 속도 제한: 1초에 정해진 횟수만 부른다. 넘으면 자리가 날 때까지 기다린다.</li>
 * </ol>
 * 재시도가 가장 바깥이라, 다시 부를 때마다 서킷 브레이커와 속도 제한을 새로 지난다.
 * 그래서 재시도한 호출도 실패율에 잡히고 호출 한도를 넘지 않는다.
 * <p>
 * 감싸는 호출은 실패를 {@link HoldingSourceException}으로 던져야 한다. 이유를 보고 다시 부를지와 실패로 셀지를 정한다.
 */
@Slf4j
@Component
public class HoldingApiGuard {

	private static final String NAME = "holdingApi";

	/** 속도 제한에 걸렸을 때 자리가 나기를 기다리는 가장 긴 시간 */
	private static final Duration PERMIT_WAIT = Duration.ofSeconds(30);

	private final Retry retry;
	private final CircuitBreaker circuitBreaker;
	private final RateLimiter rateLimiter;

	@Autowired
	public HoldingApiGuard(HoldingApiProperties properties) {
		this(properties, Duration.ofSeconds(1));
	}

	/**
	 * @param ratePeriod 호출 횟수를 세는 단위 시간. 운영에서는 1초이고, 테스트가 짧게 줄여 쓴다
	 */
	HoldingApiGuard(HoldingApiProperties properties, Duration ratePeriod) {
		this.retry = Retry.of(NAME, RetryConfig.custom()
				.maxAttempts(properties.retry().maxAttempts())
				.intervalFunction(IntervalFunction.ofExponentialBackoff(properties.retry().firstWait(), 2.0))
				.retryOnException(HoldingApiGuard::isRetryable)
				.build());
		this.circuitBreaker = CircuitBreaker.of(NAME, CircuitBreakerConfig.custom()
				.slidingWindowSize(properties.circuitBreaker().windowSize())
				.minimumNumberOfCalls(properties.circuitBreaker().minimumCalls())
				.failureRateThreshold(properties.circuitBreaker().failureRatePercent())
				.waitDurationInOpenState(properties.circuitBreaker().openFor())
				.recordException(HoldingApiGuard::countsAsFailure)
				.build());
		this.rateLimiter = RateLimiter.of(NAME, RateLimiterConfig.custom()
				.limitForPeriod(properties.callsPerSecond())
				.limitRefreshPeriod(ratePeriod)
				.timeoutDuration(PERMIT_WAIT)
				.build());
		logEvents();
	}

	/**
	 * 보호 장치가 움직인 것을 로그에 남긴다. 남기지 않으면 다시 부른 것과 서킷 브레이커가 열린 것이 겉으로 보이지 않는다.
	 * 실패 메시지는 서비스 키가 담기지 않도록 다듬어진 것이다.
	 */
	private void logEvents() {
		retry.getEventPublisher().onRetry(event -> log.warn("소장도서정보 API를 다시 부릅니다. {}번째 시도가 실패했습니다: {}",
				event.getNumberOfRetryAttempts(),
				event.getLastThrowable() == null ? "" : event.getLastThrowable().getMessage()));
		circuitBreaker.getEventPublisher().onStateTransition(event -> log.warn(
				"소장도서정보 API 서킷 브레이커 상태가 바뀌었습니다: {} → {}",
				event.getStateTransition().getFromState(), event.getStateTransition().getToState()));
	}

	/**
	 * 보호 장치를 거쳐 바깥을 부른다.
	 *
	 * @throws HoldingSourceException 끝내 받아오지 못한 경우. 서킷 브레이커가 열려 있으면 부르지 않고
	 *                                {@link Reason#UNAVAILABLE}로 던진다
	 */
	public <T> T call(Supplier<T> apiCall) {
		Supplier<T> guarded = Retry.decorateSupplier(retry,
				CircuitBreaker.decorateSupplier(circuitBreaker,
						RateLimiter.decorateSupplier(rateLimiter, apiCall)));
		try {
			return guarded.get();
		} catch (CallNotPermittedException e) {
			throw new HoldingSourceException(Reason.UNAVAILABLE,
					"실패가 이어져 한동안 소장도서정보 API를 부르지 않습니다", e);
		} catch (RequestNotPermitted e) {
			throw new HoldingSourceException(Reason.TEMPORARY, "호출 속도 제한 때문에 차례를 얻지 못했습니다", e);
		}
	}

	/** 서킷 브레이커가 열려 있는가. 열려 있으면 부르지 않고 바로 실패한다 */
	public boolean isOpen() {
		return circuitBreaker.getState() == CircuitBreaker.State.OPEN;
	}

	/** 곧바로 다시 불러볼 만한 실패인가 */
	private static boolean isRetryable(Throwable failure) {
		return failure instanceof HoldingSourceException e && e.getReason().isRetryable();
	}

	/**
	 * 바깥이 제대로 돌지 않는다는 신호인가. 그런 실패만 실패율에 넣는다.
	 * 키가 틀렸거나 한도를 다 쓴 것은 바깥이 죽은 것이 아니라서 넣지 않는다.
	 */
	private static boolean countsAsFailure(Throwable failure) {
		return failure instanceof HoldingSourceException e
				&& (e.getReason() == Reason.TEMPORARY || e.getReason() == Reason.INVALID_RESPONSE);
	}
}
