package com.hyeon.interlibraryloan.common.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 현재 시각. 서비스는 LocalDate.now() 대신 이 Clock으로 날짜를 구한다.
 * 테스트에서 고정된 시각으로 바꿔 끼워 기한 계산과 날짜별 번호를 검증하기 위해서다.
 * <p>
 * 도서관 업무일은 서울 날짜로 나뉘므로 서울 시간대를 쓴다. 서버 시간대가 UTC여도 자정 경계가 어긋나지 않는다.
 */
@Configuration
public class ClockConfig {

	public static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

	@Bean
	public Clock clock() {
		return Clock.system(SEOUL);
	}
}
