package com.hyeon.interlibraryloan.global.config;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/**
 * 앱 안의 기억(캐시)을 켠다. 무엇을 얼마나 기억할지는 application.yaml의 spring.cache에 있다.
 * <p>
 * 기억을 확인하는 일은 트랜잭션보다 바깥에서 한다. 순서를 정하지 않으면 트랜잭션이 먼저 열릴 수 있고,
 * 그러면 기억해 둔 값을 꺼내는데도 DB 연결을 한 번 얻는다. 기억해 두는 까닭이 그 연결을 아끼는 것이라
 * 트랜잭션(가장 낮은 우선순위)보다 한 칸 앞에 둔다.
 */
@Configuration
@EnableCaching(order = Ordered.LOWEST_PRECEDENCE - 1)
public class CacheConfig {

	/** 계정 id로 찾은 행위자 */
	public static final String ACTORS = "actors";
}
