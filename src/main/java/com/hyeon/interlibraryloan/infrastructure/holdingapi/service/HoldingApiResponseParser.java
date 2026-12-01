package com.hyeon.interlibraryloan.infrastructure.holdingapi.service;

import com.hyeon.interlibraryloan.domain.book.exception.HoldingSourceException;
import com.hyeon.interlibraryloan.domain.book.exception.HoldingSourceException.Reason;
import com.hyeon.interlibraryloan.infrastructure.holdingapi.dto.HoldingApiResponse;
import com.hyeon.interlibraryloan.infrastructure.holdingapi.dto.HoldingPage;
import java.util.List;
import java.util.Set;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 소장도서정보 API가 돌려준 글자를 읽어 자료 한 쪽으로 바꾸거나, 실패 이유를 가려낸다.
 * <p>
 * 응답은 두 가지 모양으로 온다.
 * <ul>
 *   <li>API가 답한 것: header의 resultCode로 결과를 알린다. 00은 정상, 03은 자료 없음이다.</li>
 *   <li>공공데이터포털이 API에 닿기 전에 막은 것: OpenAPI_ServiceResponse 안의 returnReasonCode로 이유를 알린다.
 *       키가 틀렸을 때 이 모양으로 온다.</li>
 * </ul>
 * 코드의 뜻은 공공데이터포털의 공통 오류 코드를 따른다. 직접 받아 확인한 것은 00, 03, 30이다.
 */
public final class HoldingApiResponseParser {

	static final String OK = "00";
	static final String NO_DATA = "03";

	/** 하루 호출 한도를 넘었다 */
	private static final String QUOTA_EXCEEDED = "22";

	/** 바깥 쪽 문제라 잠시 뒤 다시 하면 될 수 있다. 응용 오류, DB 오류, HTTP 오류, 시간 초과, 알 수 없는 오류 */
	private static final Set<String> TEMPORARY = Set.of("01", "02", "04", "05", "99");

	/** 요청이 잘못됐거나 키를 쓸 수 없다. 다시 해도 같다 */
	private static final Set<String> REJECTED = Set.of("10", "11", "12", "20", "21", "30", "31", "32", "33");

	private static final JsonMapper MAPPER = JsonMapper.builder()
			// 한 건일 때 배열이 아니라 낱개로 와도 받는다
			.enable(DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
			// 빈 목록이 빈 글자로 와도 받는다
			.enable(DeserializationFeature.ACCEPT_EMPTY_STRING_AS_NULL_OBJECT)
			.build();

	private HoldingApiResponseParser() {
	}

	/**
	 * @throws HoldingSourceException 실패를 알리는 응답이거나, 약속한 모양이 아닌 경우
	 */
	public static HoldingPage parse(String body) {
		JsonNode root = readTree(body);
		JsonNode gateway = root.path("OpenAPI_ServiceResponse").path("cmmMsgHeader");
		if (!gateway.isMissingNode()) {
			throw failure(text(gateway, "returnReasonCode"),
					text(gateway, "errMsg") + " " + text(gateway, "returnAuthMsg"));
		}
		if (root.path("header").path("resultCode").isMissingNode()) {
			throw new HoldingSourceException(Reason.INVALID_RESPONSE, "응답에 결과 코드가 없습니다");
		}

		HoldingApiResponse response = convert(root);
		String code = response.header().resultCode();
		if (NO_DATA.equals(code)) {
			return new HoldingPage(List.of(), 0);
		}
		if (!OK.equals(code)) {
			throw failure(code, response.header().resultMsg());
		}
		HoldingApiResponse.Body responseBody = response.body();
		if (responseBody == null || responseBody.totalCount() == null) {
			throw new HoldingSourceException(Reason.INVALID_RESPONSE, "정상 응답인데 본문이나 전체 건수가 없습니다");
		}
		List<HoldingApiResponse.Item> items = responseBody.items() == null || responseBody.items().item() == null
				? List.of()
				: responseBody.items().item();
		return new HoldingPage(items.stream().map(HoldingApiResponse.Item::toRecord).toList(),
				responseBody.totalCount());
	}

	/**
	 * 응답 글자에서 실패 이유를 읽을 수 있으면 그 이유를, 읽을 수 없으면 주어진 이유를 돌려준다.
	 * HTTP 오류 응답의 본문을 볼 때 쓴다.
	 */
	public static HoldingSourceException failureOf(String body, Reason fallback, String fallbackMessage) {
		try {
			parse(body);
		} catch (HoldingSourceException e) {
			if (e.getReason() != Reason.INVALID_RESPONSE) {
				return e;
			}
		}
		return new HoldingSourceException(fallback, fallbackMessage);
	}

	private static JsonNode readTree(String body) {
		if (body == null || body.isBlank()) {
			throw new HoldingSourceException(Reason.INVALID_RESPONSE, "응답이 비어 있습니다");
		}
		try {
			JsonNode root = MAPPER.readTree(body);
			if (root == null || !root.isObject()) {
				throw new HoldingSourceException(Reason.INVALID_RESPONSE, "응답이 JSON 객체가 아닙니다");
			}
			return root;
		} catch (JacksonException e) {
			throw new HoldingSourceException(Reason.INVALID_RESPONSE, "응답이 JSON이 아닙니다: " + head(body));
		}
	}

	private static HoldingApiResponse convert(JsonNode root) {
		try {
			return MAPPER.treeToValue(root, HoldingApiResponse.class);
		} catch (JacksonException e) {
			throw new HoldingSourceException(Reason.INVALID_RESPONSE,
					"응답의 모양이 약속과 다릅니다: " + e.getOriginalMessage());
		}
	}

	private static HoldingSourceException failure(String code, String message) {
		String detail = "소장도서정보 API가 실패를 알렸습니다 (코드 " + code + ": " + message.strip() + ")";
		if (QUOTA_EXCEEDED.equals(code)) {
			return new HoldingSourceException(Reason.QUOTA_EXCEEDED, detail);
		}
		if (TEMPORARY.contains(code)) {
			return new HoldingSourceException(Reason.TEMPORARY, detail);
		}
		if (REJECTED.contains(code)) {
			return new HoldingSourceException(Reason.REJECTED, detail);
		}
		return new HoldingSourceException(Reason.INVALID_RESPONSE, detail);
	}

	private static String text(JsonNode node, String name) {
		JsonNode value = node.path(name);
		return value.isMissingNode() || value.isNull() ? "" : value.asString();
	}

	/** 로그에 남길 응답의 앞부분. 응답 전체를 남기지 않는다 */
	private static String head(String body) {
		String oneLine = body.strip().replaceAll("\\s+", " ");
		return oneLine.length() <= 80 ? oneLine : oneLine.substring(0, 80) + "...";
	}
}
