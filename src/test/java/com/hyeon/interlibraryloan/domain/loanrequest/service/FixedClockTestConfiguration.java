package com.hyeon.interlibraryloan.domain.loanrequest.service;

import com.hyeon.interlibraryloan.global.config.ClockConfig;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * 신청 테스트의 오늘. 2098-06-01 서울 오전 10시에서 시작한다.
 * 다른 테스트의 요청 번호 날짜와 겹치지 않게 먼 날짜를 쓴다.
 * 여러 테스트 클래스가 같은 설정을 가져다 써야 Spring 컨텍스트를 한 번만 띄운다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class FixedClockTestConfiguration {

	public static final LocalDate TODAY = LocalDate.of(2098, 6, 1);
	public static final Instant NOW = ZonedDateTime.of(TODAY.atTime(10, 0), ClockConfig.SEOUL).toInstant();

	/** 날짜를 옮길 수 있는 시계. 옮긴 테스트는 끝날 때 reset()으로 되돌려야 한다 */
	@Bean
	@Primary
	AdjustableClock fixedClock() {
		return new AdjustableClock(NOW);
	}
}
