package com.hyeon.interlibraryloan.infrastructure.holdingapi.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.domain.book.exception.HoldingSourceException;
import com.hyeon.interlibraryloan.domain.book.exception.HoldingSourceException.Reason;
import com.hyeon.interlibraryloan.infrastructure.holdingapi.dto.HoldingPage;
import com.hyeon.interlibraryloan.infrastructure.holdingapi.dto.HoldingRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 소장도서정보 API의 응답 글자를 읽는 규칙. Spring 없이 확인한다.
 * <p>
 * 응답 예시는 실제 응답의 모양만 따랐고, 책 제목과 번호는 지어낸 값이다.
 */
class HoldingApiResponseParserTest {

	/** 두 권. 첫 권은 값이 다 있고, 둘째 권은 권차와 출판사와 ISBN이 없으며 출판 연도에 글자가 섞여 있다 */
	static final String TWO_ITEMS = """
			{"header":{"resultCode":"00","resultMsg":"NORMAL SERVICE."},
			 "body":{"items":{"item":[
			   {"bookKey":9000000001,"speciesKey":9000000000,"libName":"시험도서관","manageCode":"MA",
			    "regNo":"EMA000000001","controlNo":"KMO000000001","callNo":"813.7-합01","shelfLocName":"[시험]4층 종합자료실",
			    "title":"합성 도서 01. 1 : 첫째 권","vol":"1","volTitle":"첫째 권","author":"합성 저자 지음","publisher":"합성 출판사",
			    "pubYear":"2020","appendixYn":"Y","isbn":"9791199990012","rnum":1},
			   {"bookKey":9000000002,"speciesKey":9000000003,"libName":"시험도서관","manageCode":"MA",
			    "regNo":"EMA000000002","controlNo":"KMO000000002","callNo":"813.7-합02","shelfLocName":"[시험]1층 어린이실",
			    "title":"합성 도서 02","vol":null,"volTitle":null,"author":"합성 저자 글","publisher":null,
			    "pubYear":"2000(2002년 복간)","appendixYn":"N","isbn":null,"rnum":2}
			 ]},"numOfRows":2,"pageNo":1,"totalCount":23877}}
			""";

	private static void assertFails(String body, Reason expected) {
		assertThatThrownBy(() -> HoldingApiResponseParser.parse(body)).isInstanceOfSatisfying(
				HoldingSourceException.class, e -> assertThat(e.getReason()).isEqualTo(expected));
	}

	@Nested
	@DisplayName("정상 응답")
	class Success {

		@Test
		@DisplayName("자료를 우리 쪽 모양으로 옮기고 전체 건수를 담는다")
		void mapsItems() {
			HoldingPage page = HoldingApiResponseParser.parse(TWO_ITEMS);

			assertThat(page.totalCount()).isEqualTo(23877);
			assertThat(page.records()).hasSize(2);
			assertThat(page.records().get(0)).isEqualTo(new HoldingRecord(9000000001L, "MA", "EMA000000001",
					"813.7-합01", "[시험]4층 종합자료실", "합성 도서 01. 1 : 첫째 권", "1", "첫째 권", "합성 저자 지음",
					"합성 출판사", "2020", "9791199990012", true));
		}

		@Test
		@DisplayName("없는 값은 비워 두고, 글자가 섞인 출판 연도도 받은 그대로 옮긴다")
		void keepsRawValues() {
			HoldingRecord second = HoldingApiResponseParser.parse(TWO_ITEMS).records().get(1);

			assertThat(second.volume()).isNull();
			assertThat(second.volumeTitle()).isNull();
			assertThat(second.publisher()).isNull();
			assertThat(second.isbn()).isNull();
			assertThat(second.publishedYear()).isEqualTo("2000(2002년 복간)");
			assertThat(second.hasAppendix()).isFalse();
		}

		@Test
		@DisplayName("자료 없음(03)은 실패가 아니라 빈 쪽이다")
		void noData() {
			HoldingPage page = HoldingApiResponseParser.parse(
					"{\"header\":{\"resultCode\":\"03\",\"resultMsg\":\"NODATA_ERROR\"},\"body\":null}");

			assertThat(page.records()).isEmpty();
			assertThat(page.totalCount()).isZero();
		}

		@Test
		@DisplayName("한 건이 배열이 아니라 낱개로 와도 받는다")
		void singleItemAsObject() {
			HoldingPage page = HoldingApiResponseParser.parse("""
					{"header":{"resultCode":"00","resultMsg":"NORMAL SERVICE."},
					 "body":{"items":{"item":{"bookKey":9000000001,"manageCode":"MA","regNo":"EMA000000001",
					   "title":"합성 도서 01","appendixYn":"N"}},"numOfRows":10,"pageNo":1,"totalCount":1}}
					""");

			assertThat(page.records()).singleElement()
					.satisfies(record -> assertThat(record.title()).isEqualTo("합성 도서 01"));
		}

		@Test
		@DisplayName("자료 목록이 비어서 와도 빈 쪽으로 받고, 모르는 항목이 더 있어도 무시한다")
		void emptyItemsAndUnknownFields() {
			HoldingPage page = HoldingApiResponseParser.parse("""
					{"header":{"resultCode":"00","resultMsg":"NORMAL SERVICE.","added":"x"},
					 "body":{"items":"","numOfRows":10,"pageNo":9,"totalCount":80,"added":1},"added":true}
					""");

			assertThat(page.records()).isEmpty();
			assertThat(page.totalCount()).isEqualTo(80);
		}
	}

	@Nested
	@DisplayName("실패를 알리는 응답")
	class Failure {

		@ParameterizedTest(name = "코드 {0} → {1}")
		@CsvSource({
				"01, TEMPORARY", "02, TEMPORARY", "04, TEMPORARY", "05, TEMPORARY", "99, TEMPORARY",
				"22, QUOTA_EXCEEDED",
				"10, REJECTED", "11, REJECTED", "12, REJECTED", "20, REJECTED", "21, REJECTED", "30, REJECTED",
				"31, REJECTED", "32, REJECTED", "33, REJECTED",
				"77, INVALID_RESPONSE"
		})
		@DisplayName("API가 답한 결과 코드에 따라 실패 이유를 가른다")
		void byResultCode(String code, Reason expected) {
			assertFails("{\"header\":{\"resultCode\":\"" + code + "\",\"resultMsg\":\"SOME_ERROR\"},\"body\":null}",
					expected);
		}

		@ParameterizedTest(name = "코드 {0} → {1}")
		@CsvSource({"30, REJECTED", "22, QUOTA_EXCEEDED", "04, TEMPORARY", "77, INVALID_RESPONSE"})
		@DisplayName("공공데이터포털이 막은 응답도 같은 코드표로 실패 이유를 가른다")
		void byGatewayReasonCode(String code, Reason expected) {
			assertFails("""
					{"OpenAPI_ServiceResponse":{"cmmMsgHeader":{"errMsg":"SOME_ERROR",
					 "returnAuthMsg":"설명","returnReasonCode":"%s"}}}
					""".formatted(code), expected);
		}

		@Test
		@DisplayName("실패 메시지에 바깥이 알려준 코드와 설명을 담는다")
		void messageCarriesCode() {
			assertThatThrownBy(() -> HoldingApiResponseParser.parse("""
					{"OpenAPI_ServiceResponse":{"cmmMsgHeader":{"errMsg":"SERVICE_KEY_IS_NOT_REGISTERED_ERROR",
					 "returnAuthMsg":"등록되지 않은 서비스키","returnReasonCode":"30"}}}
					"""))
					.hasMessageContaining("30")
					.hasMessageContaining("SERVICE_KEY_IS_NOT_REGISTERED_ERROR")
					.hasMessageContaining("등록되지 않은 서비스키");
		}
	}

	@Nested
	@DisplayName("약속한 모양이 아닌 응답")
	class Invalid {

		@ParameterizedTest
		@ValueSource(strings = {
				"",
				"   ",
				"<OpenAPI_ServiceResponse><cmmMsgHeader><errMsg>SERVICE ERROR</errMsg></cmmMsgHeader></OpenAPI_ServiceResponse>",
				"<html><body>502 Bad Gateway</body></html>",
				"[1, 2, 3]",
				"{}",
				"{\"body\":{\"totalCount\":1}}",
				"{\"header\":{\"resultCode\":\"00\"},\"body\":null}",
				"{\"header\":{\"resultCode\":\"00\"},\"body\":{\"items\":{\"item\":[]}}}",
				"{\"header\":{\"resultCode\":\"00\"},\"body\":{\"items\":{\"item\":[{\"bookKey\":\"숫자아님\"}]},\"totalCount\":1}}"
		})
		@DisplayName("비었거나, JSON이 아니거나, 결과 코드나 전체 건수가 없거나, 값의 종류가 다르면 잘못된 응답이다")
		void invalid(String body) {
			assertFails(body, Reason.INVALID_RESPONSE);
		}

		@Test
		@DisplayName("메시지에는 응답의 앞부분만 담는다")
		void messageHasOnlyHead() {
			String longBody = "<html>" + "가".repeat(500) + "</html>";

			assertThatThrownBy(() -> HoldingApiResponseParser.parse(longBody))
					.satisfies(e -> assertThat(e.getMessage().length()).isLessThan(150));
		}
	}

	@Nested
	@DisplayName("HTTP 오류 응답의 본문")
	class FailureOf {

		@Test
		@DisplayName("본문에 실패 이유가 적혀 있으면 그 이유를 따른다")
		void usesBodyReason() {
			HoldingSourceException failure = HoldingApiResponseParser.failureOf("""
					{"OpenAPI_ServiceResponse":{"cmmMsgHeader":{"errMsg":"LIMITED_NUMBER_OF_SERVICE_REQUESTS_EXCEEDS_ERROR",
					 "returnAuthMsg":"한도 초과","returnReasonCode":"22"}}}
					""", Reason.REJECTED, "HTTP 403");

			assertThat(failure.getReason()).isEqualTo(Reason.QUOTA_EXCEEDED);
		}

		@ParameterizedTest
		@ValueSource(strings = {"", "<html>502</html>", "{\"header\":{\"resultCode\":\"00\"},\"body\":null}"})
		@DisplayName("본문에서 이유를 읽을 수 없으면 주어진 이유를 쓴다")
		void usesFallback(String body) {
			HoldingSourceException failure = HoldingApiResponseParser.failureOf(body, Reason.TEMPORARY, "HTTP 502");

			assertThat(failure.getReason()).isEqualTo(Reason.TEMPORARY);
			assertThat(failure).hasMessage("HTTP 502");
		}
	}

	@Nested
	@DisplayName("다음 쪽")
	class NextPage {

		@Test
		@DisplayName("지금까지 받은 건수가 전체 건수에 못 미치면 다음 쪽이 있다")
		void hasNext() {
			HoldingPage page = HoldingApiResponseParser.parse(TWO_ITEMS);

			// 전체 23877건을 1000건씩 받으면 24쪽이 마지막이다
			assertThat(page.hasNext(1, 1000)).isTrue();
			assertThat(page.hasNext(23, 1000)).isTrue();
			assertThat(page.hasNext(24, 1000)).isFalse();
		}
	}
}
