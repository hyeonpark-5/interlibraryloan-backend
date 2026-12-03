package com.hyeon.interlibraryloan.global.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hyeon.interlibraryloan.domain.member.service.ActorLookupService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 다른 출처의 화면이 API를 부를 때 서버가 내는 허용 헤더. 웹 계층만 띄우고 시험용 컨트롤러를 쓴다.
 * 허용하는 출처는 application.yaml의 app.cors.allowed-origins다.
 */
@WebMvcTest(controllers = CorsConfigTest.StubController.class)
@Import(CorsConfigTest.StubController.class)
class CorsConfigTest {

	static final String PATH = "/api/test/cors";

	@Autowired
	MockMvc mockMvc;

	/** 행위자 확인 기능이 웹 계층에 함께 뜨므로 그것이 쓰는 서비스를 가짜로 채운다 */
	@MockitoBean
	ActorLookupService actorLookupService;

	@ParameterizedTest
	@ValueSource(strings = {"http://localhost:5173", "http://localhost:3000"})
	@DisplayName("허용한 출처의 사전 확인에는 그 출처와 쓸 수 있는 메서드, 헤더를 알려준다")
	void preflightFromAllowedOrigin(String origin) throws Exception {
		mockMvc.perform(options(PATH)
						.header(HttpHeaders.ORIGIN, origin)
						.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
						.header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "content-type, x-user-id"))
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin))
				.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, "GET,POST,PUT,DELETE"))
				.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS, "content-type, x-user-id"))
				.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_MAX_AGE, "3600"))
				.andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS));
	}

	@Test
	@DisplayName("허용하지 않은 출처의 사전 확인은 거절한다")
	void preflightFromOtherOrigin() throws Exception {
		mockMvc.perform(options(PATH)
						.header(HttpHeaders.ORIGIN, "http://localhost:9999")
						.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
				.andExpect(status().isForbidden())
				.andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
	}

	@Test
	@DisplayName("허용하지 않은 메서드나 헤더를 쓰겠다는 사전 확인은 거절한다")
	void preflightWithOtherMethodOrHeader() throws Exception {
		mockMvc.perform(options(PATH)
						.header(HttpHeaders.ORIGIN, "http://localhost:5173")
						.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PATCH"))
				.andExpect(status().isForbidden());
		mockMvc.perform(options(PATH)
						.header(HttpHeaders.ORIGIN, "http://localhost:5173")
						.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
						.header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "x-something-else"))
				.andExpect(status().isForbidden());
	}

	@Test
	@DisplayName("허용한 출처의 실제 요청에는 그 출처를 알려주고, Location 헤더를 화면이 읽을 수 있게 한다")
	void actualRequestFromAllowedOrigin() throws Exception {
		mockMvc.perform(get(PATH).header(HttpHeaders.ORIGIN, "http://localhost:5173"))
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"))
				.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, "Location"));
	}

	@Test
	@DisplayName("허용하지 않은 출처의 실제 요청은 거절한다")
	void actualRequestFromOtherOrigin() throws Exception {
		mockMvc.perform(get(PATH).header(HttpHeaders.ORIGIN, "http://localhost:9999"))
				.andExpect(status().isForbidden())
				.andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
	}

	@Test
	@DisplayName("출처 헤더가 없는 요청은 그대로 받는다. 브라우저가 아닌 곳이나 같은 주소에서 온 요청이다")
	void requestWithoutOrigin() throws Exception {
		mockMvc.perform(get(PATH))
				.andExpect(status().isOk())
				.andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
	}

	@RestController
	static class StubController {

		@GetMapping(PATH)
		String ok() {
			return "ok";
		}
	}
}
