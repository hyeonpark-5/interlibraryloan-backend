package com.hyeon.interlibraryloan.domain.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.TestcontainersConfiguration;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.config.CacheConfig;
import com.hyeon.interlibraryloan.global.exception.UnauthenticatedException;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 찾은 행위자를 기억해 두는지 본다. 다른 테스트에서는 기억을 꺼 두므로 여기서만 켠다.
 * <p>
 * 기억해 두는 까닭이 DB 연결을 아끼는 것이라, 값이 같은지만 보지 않고 연결을 얻은 횟수를 센다.
 * 테스트를 트랜잭션으로 감싸면 그 트랜잭션이 연결을 쥐고 있어 횟수가 늘지 않으므로 감싸지 않는다.
 * 그래서 넣은 계정은 끝날 때 직접 지운다.
 */
@SpringBootTest(properties = "spring.cache.type=caffeine")
@Import(TestcontainersConfiguration.class)
class ActorLookupCacheTest {

	static final long USER_ID = -951L;

	@Autowired
	ActorLookupService service;

	@Autowired
	CacheManager cacheManager;

	@Autowired
	MeterRegistry meterRegistry;

	@Autowired
	JdbcTemplate jdbcTemplate;

	Long libraryId;

	@BeforeEach
	void insertLibrarian() {
		libraryId = jdbcTemplate.queryForObject("select id from library where code = 'MA'", Long.class);
		jdbcTemplate.update("insert into app_user (id, login_id, role, enabled, created_at, updated_at)"
				+ " values (?, 'actor-cache-test', 'LIBRARIAN', true, now(), now())", USER_ID);
		jdbcTemplate.update("insert into staff (user_id, role, name, library_id, created_at, updated_at)"
				+ " values (?, 'LIBRARIAN', '기억사서', ?, now(), now())", USER_ID, libraryId);
	}

	@AfterEach
	void cleanUp() {
		jdbcTemplate.update("delete from staff where user_id = ?", USER_ID);
		jdbcTemplate.update("delete from app_user where id = ?", USER_ID);
		cacheManager.getCache(CacheConfig.ACTORS).clear();
	}

	/** 지금까지 DB 연결을 얻은 횟수 */
	private long acquired() {
		return meterRegistry.get("hikaricp.connections.acquire").timer().count();
	}

	@Test
	@DisplayName("같은 계정을 다시 찾으면 기억해 둔 행위자를 돌려주고 DB 연결을 얻지 않는다")
	void secondLookupUsesNoConnection() {
		// given
		long before = acquired();

		// when
		Actor first = service.actorOf(USER_ID);
		long afterFirst = acquired();
		Actor second = service.actorOf(USER_ID);
		long afterSecond = acquired();

		// then
		assertThat(first).isEqualTo(Actor.librarian(USER_ID, libraryId));
		assertThat(second).isEqualTo(first);
		assertThat(afterFirst - before).isEqualTo(1);
		assertThat(afterSecond - afterFirst).isZero();
	}

	@Test
	@DisplayName("기억해 둔 동안에는 계정을 막아도 반영되지 않고, 기억이 지워지면 반영된다")
	void staleUntilEvicted() {
		// given: 한 번 찾아 기억시킨 뒤 계정을 막는다
		service.actorOf(USER_ID);
		jdbcTemplate.update("update app_user set enabled = false where id = ?", USER_ID);

		// when, then: 기억해 둔 값이 그대로 나온다
		assertThat(service.actorOf(USER_ID)).isEqualTo(Actor.librarian(USER_ID, libraryId));

		// when, then: 기억이 지워지면 막힌 계정으로 거절한다
		cacheManager.getCache(CacheConfig.ACTORS).clear();
		assertThatThrownBy(() -> service.actorOf(USER_ID)).isInstanceOf(UnauthenticatedException.class);
	}

	@Test
	@DisplayName("찾지 못한 계정은 기억하지 않는다. 나중에 계정이 생기면 바로 찾는다")
	void failureIsNotCached() {
		// given: 막힌 계정이라 거절된다
		jdbcTemplate.update("update app_user set enabled = false where id = ?", USER_ID);
		assertThatThrownBy(() -> service.actorOf(USER_ID)).isInstanceOf(UnauthenticatedException.class);

		// when: 계정을 다시 연다
		jdbcTemplate.update("update app_user set enabled = true where id = ?", USER_ID);

		// then
		assertThat(service.actorOf(USER_ID)).isEqualTo(Actor.librarian(USER_ID, libraryId));
	}
}
