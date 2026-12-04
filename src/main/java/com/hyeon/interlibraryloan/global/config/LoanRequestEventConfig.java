package com.hyeon.interlibraryloan.global.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * 요청 이벤트 설정을 읽어 들이고, 이벤트를 쌓을 토픽을 정한다.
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
}
