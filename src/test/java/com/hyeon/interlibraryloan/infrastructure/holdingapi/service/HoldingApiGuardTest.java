package com.hyeon.interlibraryloan.infrastructure.holdingapi.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.domain.book.exception.HoldingSourceException;
import com.hyeon.interlibraryloan.domain.book.exception.HoldingSourceException.Reason;
import com.hyeon.interlibraryloan.infrastructure.holdingapi.config.HoldingApiProperties;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * 바깥 API 호출의 보호 장치. Spring 없이, 바깥 대신 정해진 대로 실패하는 가짜 호출을 감싸서 확인한다.
 * 기다리는 시간은 테스트가 빨리 끝나도록 아주 짧게 잡는다.
 */
class HoldingApiGuardTest {

	/**
	 * 최근 4번 가운데 절반이 실패하면 열리는 서킷 브레이커를 쓴다.
	 *
	 * @param maxAttempts    처음 시도를 포함한 최대 시도 횟수
	 * @param callsPerPeriod 단위 시간에 부를 수 있는 횟수
	 */
	private static HoldingApiProperties properties(int maxAttempts, int callsPerPeriod) {
		return new HoldingApiProperties("http://unused.invalid", "", Duration.ofSeconds(1), Duration.ofSeconds(1),
				callsPerPeriod,
				new HoldingApiProperties.Retry(maxAttempts, Duration.ofMillis(1)),
				new HoldingApiProperties.CircuitBreaker(4, 4, 50, Duration.ofSeconds(60)));
	}

	/** 속도 제한에 걸리지 않을 만큼 넉넉한 보호 장치 */
	private static HoldingApiGuard guard(int maxAttempts) {
		return new HoldingApiGuard(properties(maxAttempts, 1000));
	}

	/** 부른 횟수를 세면서, 앞의 몇 번은 주어진 이유로 실패하고 그 뒤에는 성공하는 가짜 호출 */
	private static Supplier<String> failingFirst(int failures, Reason reason, AtomicInteger calls) {
		return () -> {
			if (calls.incrementAndGet() <= failures) {
				throw new HoldingSourceException(reason, "실패 " + calls.get());
			}
			return "성공";
		};
	}

	private static Supplier<String> alwaysFailing(Reason reason, AtomicInteger calls) {
		return failingFirst(Integer.MAX_VALUE, reason, calls);
	}

	private static void assertFailsWith(HoldingApiGuard guard, Supplier<String> call, Reason expected) {
		assertThatThrownBy(() -> guard.call(call)).isInstanceOfSatisfying(HoldingSourceException.class,
				e -> assertThat(e.getReason()).isEqualTo(expected));
	}

	@Nested
	@DisplayName("재시도")
	class Retrying {

		@Test
		@DisplayName("성공하면 한 번만 부르고 결과를 그대로 돌려준다")
		void success() {
			AtomicInteger calls = new AtomicInteger();

			assertThat(guard(3).call(failingFirst(0, Reason.TEMPORARY, calls))).isEqualTo("성공");
			assertThat(calls).hasValue(1);
		}

		@Test
		@DisplayName("잠깐의 오류는 다시 불러서, 그 안에 성공하면 결과를 돌려준다")
		void retriesTemporaryFailure() {
			AtomicInteger calls = new AtomicInteger();

			assertThat(guard(3).call(failingFirst(2, Reason.TEMPORARY, calls))).isEqualTo("성공");
			assertThat(calls).hasValue(3);
		}

		@Test
		@DisplayName("정해진 횟수만큼 불러도 안 되면 마지막 실패를 그대로 던진다")
		void givesUpAfterMaxAttempts() {
			AtomicInteger calls = new AtomicInteger();

			assertFailsWith(guard(3), alwaysFailing(Reason.TEMPORARY, calls), Reason.TEMPORARY);
			assertThat(calls).hasValue(3);
		}

		@ParameterizedTest
		@EnumSource(value = Reason.class, names = {"REJECTED", "QUOTA_EXCEEDED", "INVALID_RESPONSE"})
		@DisplayName("다시 불러도 같은 실패는 한 번만 부르고 바로 던진다")
		void doesNotRetryPermanentFailure(Reason reason) {
			AtomicInteger calls = new AtomicInteger();

			assertFailsWith(guard(3), alwaysFailing(reason, calls), reason);
			assertThat(calls).hasValue(1);
		}
	}

	@Nested
	@DisplayName("서킷 브레이커")
	class Breaking {

		@Test
		@DisplayName("실패가 이어지면 열리고, 열린 뒤에는 바깥을 부르지 않고 바로 실패한다")
		void opensAfterFailures() {
			// given: 재시도 없이 네 번 실패한다
			HoldingApiGuard guard = guard(1);
			AtomicInteger calls = new AtomicInteger();
			for (int i = 0; i < 4; i++) {
				assertFailsWith(guard, alwaysFailing(Reason.TEMPORARY, calls), Reason.TEMPORARY);
			}
			assertThat(guard.isOpen()).isTrue();

			// when, then: 다섯 번째는 부르지 않는다
			assertFailsWith(guard, alwaysFailing(Reason.TEMPORARY, calls), Reason.UNAVAILABLE);
			assertThat(calls).hasValue(4);
		}

		@Test
		@DisplayName("열려 있는 동안에는 성공할 호출도 부르지 않는다")
		void blocksEvenSuccessfulCallWhileOpen() {
			HoldingApiGuard guard = guard(1);
			for (int i = 0; i < 4; i++) {
				assertFailsWith(guard, alwaysFailing(Reason.TEMPORARY, new AtomicInteger()), Reason.TEMPORARY);
			}
			AtomicInteger calls = new AtomicInteger();

			assertFailsWith(guard, failingFirst(0, Reason.TEMPORARY, calls), Reason.UNAVAILABLE);
			assertThat(calls).hasValue(0);
		}

		@Test
		@DisplayName("다시 부른 호출도 실패로 세어서, 재시도하는 도중에 열리면 거기서 멈춘다")
		void retriesCountTowardFailureRate() {
			// given: 세 번까지 부르는 보호 장치. 첫 호출이 세 번 실패한다
			HoldingApiGuard guard = guard(3);
			AtomicInteger calls = new AtomicInteger();
			assertFailsWith(guard, alwaysFailing(Reason.TEMPORARY, calls), Reason.TEMPORARY);
			assertThat(guard.isOpen()).isFalse();

			// when, then: 두 번째 호출의 첫 시도가 네 번째 실패라 열리고, 남은 재시도는 하지 않는다
			assertFailsWith(guard, alwaysFailing(Reason.TEMPORARY, calls), Reason.UNAVAILABLE);
			assertThat(calls).hasValue(4);
			assertThat(guard.isOpen()).isTrue();
		}

		@Test
		@DisplayName("약속한 모양이 아닌 응답도 바깥이 제대로 돌지 않는 것으로 보고 실패로 센다")
		void invalidResponseCountsAsFailure() {
			HoldingApiGuard guard = guard(1);
			for (int i = 0; i < 4; i++) {
				assertFailsWith(guard, alwaysFailing(Reason.INVALID_RESPONSE, new AtomicInteger()),
						Reason.INVALID_RESPONSE);
			}

			assertThat(guard.isOpen()).isTrue();
		}

		@ParameterizedTest
		@EnumSource(value = Reason.class, names = {"REJECTED", "QUOTA_EXCEEDED"})
		@DisplayName("키가 틀렸거나 한도를 다 쓴 것은 바깥이 죽은 것이 아니라서 아무리 이어져도 열리지 않는다")
		void permanentFailuresDoNotOpen(Reason reason) {
			HoldingApiGuard guard = guard(1);
			for (int i = 0; i < 10; i++) {
				assertFailsWith(guard, alwaysFailing(reason, new AtomicInteger()), reason);
			}

			assertThat(guard.isOpen()).isFalse();
		}

		@Test
		@DisplayName("성공이 섞여 실패율이 절반에 못 미치면 열리지 않는다")
		void staysClosedBelowThreshold() {
			HoldingApiGuard guard = guard(1);
			assertFailsWith(guard, alwaysFailing(Reason.TEMPORARY, new AtomicInteger()), Reason.TEMPORARY);
			for (int i = 0; i < 3; i++) {
				guard.call(failingFirst(0, Reason.TEMPORARY, new AtomicInteger()));
			}

			// 최근 네 번 가운데 한 번 실패, 25퍼센트
			assertThat(guard.isOpen()).isFalse();
		}
	}

	@Nested
	@DisplayName("호출 속도 제한")
	class RateLimiting {

		@Test
		@DisplayName("단위 시간에 정해진 횟수만 부르고, 넘는 호출은 다음 차례까지 기다린다")
		void waitsForNextPeriod() {
			// given: 0.2초에 두 번만 부를 수 있다
			long start = System.nanoTime();
			HoldingApiGuard guard = new HoldingApiGuard(properties(1, 2), Duration.ofMillis(200));
			AtomicInteger calls = new AtomicInteger();

			// when: 다섯 번 부른다. 두 번, 두 번, 한 번으로 나뉘어 단위 시간이 두 번 지나야 끝난다
			for (int i = 0; i < 5; i++) {
				guard.call(failingFirst(0, Reason.TEMPORARY, calls));
			}
			Duration elapsed = Duration.ofNanos(System.nanoTime() - start);

			// then
			assertThat(calls).hasValue(5);
			assertThat(elapsed).isGreaterThanOrEqualTo(Duration.ofMillis(380));
		}
	}
}
