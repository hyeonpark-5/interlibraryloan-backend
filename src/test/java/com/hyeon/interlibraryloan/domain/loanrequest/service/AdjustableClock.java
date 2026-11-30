package com.hyeon.interlibraryloan.domain.loanrequest.service;

import com.hyeon.interlibraryloan.global.config.ClockConfig;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * 테스트가 날짜를 옮길 수 있는 시계. 며칠 뒤에 일어나는 일(수령 기한 만료, 연체)을 확인할 때 쓴다.
 * 스스로는 흐르지 않고, 옮긴 시각에 멈춰 있다.
 */
public class AdjustableClock extends Clock {

	private final Instant initial;
	private volatile Instant current;

	public AdjustableClock(Instant initial) {
		this.initial = initial;
		this.current = initial;
	}

	/** 그날 서울 오전 10시로 옮긴다 */
	public void moveTo(LocalDate date) {
		this.current = ZonedDateTime.of(date.atTime(10, 0), ClockConfig.SEOUL).toInstant();
	}

	/** 처음 시각으로 되돌린다. 다른 테스트에 영향을 주지 않도록 테스트가 끝나면 부른다 */
	public void reset() {
		this.current = initial;
	}

	@Override
	public Instant instant() {
		return current;
	}

	@Override
	public ZoneId getZone() {
		return ClockConfig.SEOUL;
	}

	@Override
	public Clock withZone(ZoneId zone) {
		return Clock.fixed(current, zone);
	}
}
