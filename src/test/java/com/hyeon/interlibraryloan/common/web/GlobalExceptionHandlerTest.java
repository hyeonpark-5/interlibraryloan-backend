package com.hyeon.interlibraryloan.common.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hyeon.interlibraryloan.common.exception.BusinessException;
import com.hyeon.interlibraryloan.common.exception.ErrorCode;
import com.hyeon.interlibraryloan.common.exception.NotFoundException;
import com.hyeon.interlibraryloan.member.application.ActorLookupService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 예외가 약속한 오류 응답 형식으로 바뀌는지 본다. 웹 계층만 띄우고, 예외를 던지기만 하는 시험용 컨트롤러를 쓴다.
 */
@WebMvcTest(controllers = GlobalExceptionHandlerTest.StubController.class)
@Import(GlobalExceptionHandlerTest.StubController.class)
class GlobalExceptionHandlerTest {

	@Autowired
	MockMvc mockMvc;

	/** 행위자 확인 기능이 웹 계층에 함께 뜨므로 그것이 쓰는 서비스를 가짜로 채운다 */
	@MockitoBean
	ActorLookupService actorLookupService;

	@Test
	@DisplayName("규칙 예외는 오류 코드가 정한 상태 코드와 code, title, detail로 응답한다")
	void businessException() throws Exception {
		mockMvc.perform(get("/test/errors/not-found"))
				.andExpect(status().isNotFound())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.code").value("LOAN_REQUEST_NOT_FOUND"))
				.andExpect(jsonPath("$.title").value("상호대차 요청을 찾을 수 없습니다"))
				.andExpect(jsonPath("$.detail").value("요청이 없습니다: 99"))
				.andExpect(jsonPath("$.instance").value("/test/errors/not-found"));
	}

	@Test
	@DisplayName("예외가 더 실으려는 값은 응답 JSON에 그대로 들어간다")
	void businessExceptionDetails() throws Exception {
		mockMvc.perform(get("/test/errors/with-details"))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("LOAN_REQUEST_BLOCKED"))
				.andExpect(jsonPath("$.reasons.length()").value(2))
				.andExpect(jsonPath("$.reasons[0]").value("FIRST"))
				.andExpect(jsonPath("$.reasons[1]").value("SECOND"));
	}

	@Test
	@DisplayName("예상하지 못한 예외는 500으로 응답하고 내부 메시지를 싣지 않는다")
	void unexpectedException() throws Exception {
		mockMvc.perform(get("/test/errors/unexpected"))
				.andExpect(status().isInternalServerError())
				.andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
				.andExpect(content().string(not(containsString("내부 사정"))));
	}

	@Test
	@DisplayName("입력 검증에 실패하면 400으로 응답하고 틀린 항목을 errors에 항목 이름 순서로 담는다")
	void validationFailure() throws Exception {
		mockMvc.perform(post("/test/errors/validation")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"memo\": \"  \"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.title").value("입력 값이 올바르지 않습니다"))
				.andExpect(jsonPath("$.errors.length()").value(2))
				.andExpect(jsonPath("$.errors[0].field").value("itemId"))
				.andExpect(jsonPath("$.errors[0].message").isNotEmpty())
				.andExpect(jsonPath("$.errors[1].field").value("memo"));
	}

	@Test
	@DisplayName("입력 검증을 통과하면 오류 응답이 아니다")
	void validationSuccess() throws Exception {
		mockMvc.perform(post("/test/errors/validation")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"itemId\": 1, \"memo\": \"메모\"}"))
				.andExpect(status().isOk());
	}

	@Test
	@DisplayName("JSON 형식이 깨진 요청도 400과 INVALID_INPUT으로 응답한다")
	void malformedJson() throws Exception {
		mockMvc.perform(post("/test/errors/validation")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"itemId\": "))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
	}

	@RestController
	static class StubController {

		@GetMapping("/test/errors/not-found")
		void notFound() {
			throw new NotFoundException(ErrorCode.LOAN_REQUEST_NOT_FOUND, "요청이 없습니다: 99");
		}

		@GetMapping("/test/errors/with-details")
		void withDetails() {
			throw new StubDetailException();
		}

		@GetMapping("/test/errors/unexpected")
		void unexpected() {
			throw new IllegalStateException("내부 사정");
		}

		@PostMapping("/test/errors/validation")
		void validation(@Valid @RequestBody StubRequest request) {
		}
	}

	record StubRequest(@NotNull Long itemId, @NotBlank String memo) {
	}

	static class StubDetailException extends BusinessException {

		StubDetailException() {
			super(ErrorCode.LOAN_REQUEST_BLOCKED, "신청할 수 없습니다");
		}

		@Override
		public Map<String, Object> getDetails() {
			return Map.of("reasons", List.of("FIRST", "SECOND"));
		}
	}
}
