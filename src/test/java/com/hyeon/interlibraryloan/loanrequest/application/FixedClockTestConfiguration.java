package com.hyeon.interlibraryloan.loanrequest.application;

import com.hyeon.interlibraryloan.common.config.ClockConfig;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * 신청 테스트의 오늘. 2098-06-01 서울 오전 10시로 고정한다.
 * 다른 테스트의 요청 번호 날짜와 겹치지 않게 먼 날짜를 쓴다.
 * 여러 테스트 클래스가 같은 설정을 가져다 써야 Spring 컨텍스트를 한 번만 띄운다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class FixedClockTestConfiguration {

	public static final LocalDate TODAY = LocalDate.of(2098, 6, 1);
	public static final Instant NOW = ZonedDateTime.of(TODAY.atTime(10, 0), ClockConfig.SEOUL).toInstant();

	@Bean
	@Primary
	Clock fixedClock() {
		return Clock.fixed(NOW, ClockConfig.SEOUL);
	}
}
