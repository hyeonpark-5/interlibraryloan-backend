package com.hyeon.interlibraryloan.global.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

/**
 * 요청 이벤트 설정을 읽어 들이고, 이벤트를 쌓을 토픽과 받다가 실패했을 때 하는 일을 정한다.
 * 앱이 뜰 때 Kafka에 이 토픽이 없으면 만든다.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(LoanRequestEventProperties.class)
public class LoanRequestEventConfig {

	@Bean
	NewTopic loanRequestEventTopic(LoanRequestEventProperties properties) {
		return TopicBuilder.name(properties.topic())
				.partitions(properties.partitions())
				.replicas(1)
				.build();
	}

	/**
	 * 이벤트를 받아 처리하다 실패하면 같은 이벤트를 다시 받는다. 사이를 두고 정해진 횟수만큼만 한다.
	 * 그래도 실패하면 기록을 남기고 다음 이벤트로 넘어간다. 한 건이 뒤의 이벤트를 모두 막지 않게 하기 위해서다.
	 */
	@Bean
	CommonErrorHandler loanRequestEventErrorHandler(LoanRequestEventProperties properties) {
		return new DefaultErrorHandler(
				new FixedBackOff(properties.retryInterval().toMillis(), properties.maxAttempts() - 1L));
	}
}
