package com.hyeon.interlibraryloan.global.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hyeon.interlibraryloan.TestcontainersConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 앱 전체를 띄워 API 문서(/v3/api-docs)가 만들어지는지, 임시 행위자 방식이 문서에 반영되는지 본다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ApiDocsTest {

	static final String REQUEST_PATH = "$.paths['/api/patron/loan-requests'].post";

	@Autowired
	MockMvc mockMvc;

	@Test
	@DisplayName("API 문서에 계정 id 헤더를 넣는 자리가 있고, 모든 요청에 적용된다")
	void userIdHeaderScheme() throws Exception {
		mockMvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.components.securitySchemes['X-User-Id'].type").value("apiKey"))
				.andExpect(jsonPath("$.components.securitySchemes['X-User-Id'].in").value("header"))
				.andExpect(jsonPath("$.components.securitySchemes['X-User-Id'].name").value("X-User-Id"))
				.andExpect(jsonPath("$.security[0]['X-User-Id']").isArray());
	}

	@Test
	@DisplayName("행위자 파라미터는 문서의 입력에 나오지 않고, 신청 입력은 본문으로만 나온다")
	void actorParameterHidden() throws Exception {
		mockMvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk())
				.andExpect(jsonPath(REQUEST_PATH + ".summary").value("신청"))
				.andExpect(jsonPath(REQUEST_PATH + ".parameters").doesNotExist())
				.andExpect(jsonPath(REQUEST_PATH + ".requestBody.content['application/json'].schema['$ref']")
						.value("#/components/schemas/RequestLoanRequest"));
	}
}
