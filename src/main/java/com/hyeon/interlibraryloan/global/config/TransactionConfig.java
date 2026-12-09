package com.hyeon.interlibraryloan.global.config;

import jakarta.persistence.EntityManagerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 트랜잭션 매니저가 둘이라 어느 쪽이 기본인지 정한다.
 * <p>
 * 프로듀서를 트랜잭션으로 쓰면 Kafka용 트랜잭션 매니저가 함께 생긴다.
 * {@code @Transactional}은 늘 DB 트랜잭션을 뜻하므로 DB 쪽을 기본으로 둔다.
 * Kafka 트랜잭션은 아웃박스를 발행하는 곳에서 직접 열고 닫는다.
 */
@Configuration(proxyBeanMethods = false)
public class TransactionConfig {

	@Bean
	@Primary
	PlatformTransactionManager transactionManager(EntityManagerFactory entityManagerFactory) {
		return new JpaTransactionManager(entityManagerFactory);
	}
}
