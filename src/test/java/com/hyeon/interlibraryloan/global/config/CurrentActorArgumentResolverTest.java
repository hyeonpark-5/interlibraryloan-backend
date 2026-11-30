package com.hyeon.interlibraryloan.global.config;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hyeon.interlibraryloan.domain.member.service.ActorLookupService;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.CurrentActor;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import com.hyeon.interlibraryloan.global.exception.UnauthenticatedException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 요청 헤더의 계정 id가 컨트롤러의 행위자 파라미터로 들어오는지 본다.
 * 계정을 읽는 서비스는 가짜로 바꾸고, 받은 행위자를 그대로 돌려주는 시험용 컨트롤러를 쓴다.
 */
@WebMvcTest(controllers = CurrentActorArgumentResolverTest.StubController.class)
@Import(CurrentActorArgumentResolverTest.StubController.class)
class CurrentActorArgumentResolverTest {

	static final String HEADER = "X-User-Id";

	@Autowired
	MockMvc mockMvc;

	@MockitoBean
	ActorLookupService actorLookupService;

	@Test
	@DisplayName("헤더의 계정 id로 찾은 행위자가 컨트롤러에 들어온다")
	void resolvesActor() throws Exception {
		// given
		given(actorLookupService.actorOf(12L)).willReturn(Actor.librarian(12L, 3L));

		// when, then
		mockMvc.perform(get("/test/actor").header(HEADER, "12"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.type").value("LIBRARIAN"))
				.andExpect(jsonPath("$.userId").value(12))
				.andExpect(jsonPath("$.libraryId").value(3));
	}

	@Test
	@DisplayName("헤더가 없으면 401로 응답하고 계정을 찾지 않는다")
	void missingHeader() throws Exception {
		mockMvc.perform(get("/test/actor"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
		verifyNoInteractions(actorLookupService);
	}

	@ParameterizedTest
	@ValueSource(strings = {" ", "abc", "12.5", "1 2"})
	@DisplayName("헤더 값이 숫자가 아니면 401로 응답하고 계정을 찾지 않는다")
	void malformedHeader(String value) throws Exception {
		mockMvc.perform(get("/test/actor").header(HEADER, value))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
		verifyNoInteractions(actorLookupService);
	}

	@Test
	@DisplayName("쓸 수 없는 계정이면 401로 응답한다")
	void unknownAccount() throws Exception {
		// given
		given(actorLookupService.actorOf(404L)).willThrow(new UnauthenticatedException("쓸 수 있는 계정이 아닙니다: 404"));

		// when, then
		mockMvc.perform(get("/test/actor").header(HEADER, "404"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
	}

	@Test
	@DisplayName("이 기능을 쓸 수 없는 계정이면 403으로 응답한다")
	void forbiddenAccount() throws Exception {
		// given
		given(actorLookupService.actorOf(1L)).willThrow(new ForbiddenException("시스템 관리자는 상호대차 업무를 할 수 없습니다"));

		// when, then
		mockMvc.perform(get("/test/actor").header(HEADER, "1"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
	}

	@RestController
	static class StubController {

		@GetMapping("/test/actor")
		Actor actor(@CurrentActor Actor actor) {
			return actor;
		}
	}
}
