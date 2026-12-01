package com.hyeon.interlibraryloan.infrastructure.holdingapi.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.hyeon.interlibraryloan.domain.book.exception.HoldingSourceException;
import com.hyeon.interlibraryloan.domain.book.exception.HoldingSourceException.Reason;
import com.hyeon.interlibraryloan.infrastructure.holdingapi.config.HoldingApiConfig;
import com.hyeon.interlibraryloan.infrastructure.holdingapi.config.HoldingApiProperties;
import com.hyeon.interlibraryloan.infrastructure.holdingapi.dto.HoldingPage;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.RequestMatcher;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * 소장도서정보 API를 부르는 구현. 실제 바깥을 부르지 않고, 정해진 대로 응답하는 가짜 서버에 묶어서 확인한다.
 * 요청이 약속대로 나가는지, 바깥의 실패가 어떤 이유로 바뀌는지, 몇 번 부르는지를 본다.
 */
class HoldingSourceImplTest {

	static final String BASE_URL = "https://holding-api.invalid/lib";
	static final String KEY = "test-service-key-0123456789";
	static final String GATEWAY_KEY_ERROR = """
			{"OpenAPI_ServiceResponse":{"cmmMsgHeader":{"errMsg":"SERVICE_KEY_IS_NOT_REGISTERED_ERROR",
			 "returnAuthMsg":"등록되지 않은 서비스키","returnReasonCode":"30"}}}
			""";

	MockRestServiceServer server;
	HoldingSourceImpl source;

	@BeforeEach
	void setUp() {
		source = sourceWithKey(KEY);
	}

	/** 세 번까지 부르고, 재시도 사이에 거의 기다리지 않는 구현을 가짜 서버에 묶어 만든다 */
	private HoldingSourceImpl sourceWithKey(String key) {
		HoldingApiProperties properties = new HoldingApiProperties(BASE_URL, key, Duration.ofSeconds(1),
				Duration.ofSeconds(1), 1000, new HoldingApiProperties.Retry(3, Duration.ofMillis(1)),
				new HoldingApiProperties.CircuitBreaker(10, 10, 50, Duration.ofSeconds(60)));
		RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
		server = MockRestServiceServer.bindTo(builder).build();
		return new HoldingSourceImpl(HoldingApiConfig.createClient(builder.build()), new HoldingApiGuard(properties),
				properties);
	}

	/** 주소와 쿼리 파라미터가 기대와 같은지 본다. 파라미터는 주소에 쓰인 글자를 원래 글자로 되돌려 비교한다 */
	private static RequestMatcher requestWith(Map<String, String> expectedParams) {
		return request -> {
			var uri = UriComponentsBuilder.fromUri(request.getURI()).build();
			assertThat(uri.getScheme() + "://" + uri.getHost() + uri.getPath()).isEqualTo(BASE_URL + "/getList");
			Map<String, String> actual = uri.getQueryParams().toSingleValueMap().entrySet().stream()
					.collect(java.util.stream.Collectors.toMap(Map.Entry::getKey,
							e -> java.net.URLDecoder.decode(e.getValue(), StandardCharsets.UTF_8)));
			assertThat(actual).isEqualTo(expectedParams);
		};
	}

	private void assertFails(Reason expected) {
		assertThatThrownBy(() -> source.fetch("MA", "가", 1, 100)).isInstanceOfSatisfying(
				HoldingSourceException.class, e -> assertThat(e.getReason()).isEqualTo(expected));
	}

	@Test
	@DisplayName("서비스 키, 쪽 번호, 건수, 검색어, 도서관 코드, 형식을 쿼리 파라미터로 보내고 응답을 자료 한 쪽으로 돌려준다")
	void sendsRequestAndReturnsPage() {
		// given
		server.expect(ExpectedCount.once(), requestWith(Map.of("serviceKey", KEY, "pageNo", "3", "numOfRows", "1000",
						"title", "가을 하늘", "manageCd", "MT", "type", "json")))
				.andExpect(method(HttpMethod.GET))
				.andRespond(withSuccess(HoldingApiResponseParserTest.TWO_ITEMS, MediaType.APPLICATION_JSON));

		// when
		HoldingPage page = source.fetch("MT", "가을 하늘", 3, 1000);

		// then
		assertThat(page.records()).hasSize(2);
		assertThat(page.totalCount()).isEqualTo(23877);
		server.verify();
	}

	@Test
	@DisplayName("키가 틀려 403과 함께 거절되면 다시 부르지 않고 거절로 올린다")
	void rejectedKeyIsNotRetried() {
		server.expect(ExpectedCount.once(), method(HttpMethod.GET))
				.andRespond(withStatus(HttpStatus.FORBIDDEN).contentType(MediaType.APPLICATION_JSON)
						.body(GATEWAY_KEY_ERROR));

		assertFails(Reason.REJECTED);
		server.verify();
	}

	@Test
	@DisplayName("바깥 서버 오류는 세 번까지 부른 뒤 잠깐의 오류로 올린다")
	void serverErrorIsRetried() {
		server.expect(ExpectedCount.times(3), method(HttpMethod.GET))
				.andRespond(withStatus(HttpStatus.BAD_GATEWAY).body("<html>502 Bad Gateway</html>"));

		assertFails(Reason.TEMPORARY);
		server.verify();
	}

	@Test
	@DisplayName("서버 오류 뒤에 다시 불러 성공하면 결과를 돌려준다")
	void recoversAfterRetry() {
		server.expect(ExpectedCount.once(), method(HttpMethod.GET))
				.andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
		server.expect(ExpectedCount.once(), method(HttpMethod.GET))
				.andRespond(withSuccess(HoldingApiResponseParserTest.TWO_ITEMS, MediaType.APPLICATION_JSON));

		assertThat(source.fetch("MA", "가", 1, 100).records()).hasSize(2);
		server.verify();
	}

	@Test
	@DisplayName("응답이 오지 않으면 세 번까지 부른 뒤 잠깐의 오류로 올리고, 메시지에 서비스 키를 남기지 않는다")
	void timeoutIsRetriedAndKeyIsNotLeaked() {
		server.expect(ExpectedCount.times(3), method(HttpMethod.GET))
				.andRespond(withException(new SocketTimeoutException("Read timed out")));

		assertThatThrownBy(() -> source.fetch("MA", "가", 1, 100))
				.isInstanceOfSatisfying(HoldingSourceException.class, e -> {
					assertThat(e.getReason()).isEqualTo(Reason.TEMPORARY);
					assertThat(e.getMessage()).contains("SocketTimeoutException", "Read timed out");
					// 연결 오류의 원래 메시지에는 주소가 통째로 들어 있다. 그 주소에 키가 있다
					for (Throwable t = e; t != null; t = t.getCause()) {
						assertThat(String.valueOf(t.getMessage())).doesNotContain(KEY);
					}
				});
		server.verify();
	}

	@ParameterizedTest(name = "HTTP {0} → {1}, {2}번 호출")
	@CsvSource({"429, QUOTA_EXCEEDED, 1", "400, REJECTED, 1", "404, REJECTED, 1", "500, TEMPORARY, 3"})
	@DisplayName("본문에서 이유를 읽을 수 없는 HTTP 오류는 상태 코드로 가른다")
	void httpStatusFallback(int status, Reason expected, int expectedCalls) {
		server.expect(ExpectedCount.times(expectedCalls), method(HttpMethod.GET))
				.andRespond(withStatus(HttpStatus.valueOf(status)));

		assertFails(expected);
		server.verify();
	}

	@Test
	@DisplayName("200으로 왔지만 약속한 모양이 아니면 다시 부르지 않고 잘못된 응답으로 올린다")
	void invalidBodyIsNotRetried() {
		server.expect(ExpectedCount.once(), method(HttpMethod.GET))
				.andRespond(withSuccess("<html>점검 중</html>", MediaType.TEXT_HTML));

		assertFails(Reason.INVALID_RESPONSE);
		server.verify();
	}

	@Test
	@DisplayName("200으로 왔지만 한도 초과를 알리는 응답이면 한도 초과로 올린다")
	void quotaExceededInBody() {
		server.expect(ExpectedCount.once(), method(HttpMethod.GET))
				.andRespond(withSuccess("""
						{"header":{"resultCode":"22","resultMsg":"LIMITED_NUMBER_OF_SERVICE_REQUESTS_EXCEEDS_ERROR"},
						 "body":null}
						""", MediaType.APPLICATION_JSON));

		assertFails(Reason.QUOTA_EXCEEDED);
		server.verify();
	}

	@Test
	@DisplayName("서비스 키가 없으면 바깥을 부르지 않고 거절로 올린다")
	void missingKey() {
		source = sourceWithKey("");

		assertFails(Reason.REJECTED);
		// 기대한 요청이 하나도 없으니, 요청이 나갔다면 가짜 서버가 실패시켰을 것이다
		server.verify();
	}
}
