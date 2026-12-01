package com.hyeon.interlibraryloan.infrastructure.holdingapi.service;

import com.hyeon.interlibraryloan.domain.book.exception.HoldingSourceException;
import com.hyeon.interlibraryloan.domain.book.exception.HoldingSourceException.Reason;
import com.hyeon.interlibraryloan.domain.book.service.HoldingSource;
import com.hyeon.interlibraryloan.infrastructure.holdingapi.client.HoldingApiClient;
import com.hyeon.interlibraryloan.infrastructure.holdingapi.config.HoldingApiProperties;
import com.hyeon.interlibraryloan.infrastructure.holdingapi.dto.HoldingPage;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;

/**
 * {@link HoldingSource} 구현. 공공데이터포털의 소장도서정보 API를 부른다.
 * <p>
 * 바깥에서 일어난 모든 실패를 {@link HoldingSourceException}으로 바꿔 이유와 함께 올린다.
 * 호출은 {@link HoldingApiGuard}를 거친다. 잠깐의 오류면 다시 부르고, 실패가 이어지면 부르지 않는다.
 * <p>
 * 서비스 키는 호출 주소에 들어간다. 연결 오류의 메시지에는 주소가 통째로 담기므로,
 * 그 예외를 원인으로 달거나 메시지를 옮겨 적지 않는다. 키가 로그에 남지 않게 하기 위해서다.
 */
@Component
@RequiredArgsConstructor
public class HoldingSourceImpl implements HoldingSource {

	private static final String JSON = "json";

	private final HoldingApiClient client;
	private final HoldingApiGuard guard;
	private final HoldingApiProperties properties;

	@Override
	public HoldingPage fetch(String libraryCode, String keyword, int page, int size) {
		if (properties.serviceKey().isBlank()) {
			throw new HoldingSourceException(Reason.REJECTED,
					"서비스 키가 없습니다. 환경 변수 LIBRARY_API_SERVICE_KEY를 넣어야 합니다");
		}
		return guard.call(() -> fetchOnce(libraryCode, keyword, page, size));
	}

	private HoldingPage fetchOnce(String libraryCode, String keyword, int page, int size) {
		String body;
		try {
			body = client.getList(properties.serviceKey(), page, size, keyword, libraryCode, JSON);
		} catch (RestClientResponseException e) {
			throw httpFailure(e);
		} catch (ResourceAccessException e) {
			throw new HoldingSourceException(Reason.TEMPORARY, "소장도서정보 API에 연결하지 못했습니다: " + rootCauseOf(e));
		}
		return HoldingApiResponseParser.parse(body);
	}

	/** HTTP 오류 응답. 본문에 이유가 적혀 있으면 그것을 따르고, 없으면 상태 코드로 가른다 */
	private static HoldingSourceException httpFailure(RestClientResponseException e) {
		int status = e.getStatusCode().value();
		Reason fallback;
		if (status == HttpStatus.TOO_MANY_REQUESTS.value()) {
			fallback = Reason.QUOTA_EXCEEDED;
		} else if (e.getStatusCode().is5xxServerError()) {
			fallback = Reason.TEMPORARY;
		} else {
			fallback = Reason.REJECTED;
		}
		return HoldingApiResponseParser.failureOf(e.getResponseBodyAsString(), fallback,
				"소장도서정보 API가 HTTP " + status + "로 응답했습니다");
	}

	/** 맨 안쪽 원인의 종류와 메시지. 예) SocketTimeoutException: Read timed out. 주소는 담기지 않는다 */
	private static String rootCauseOf(Throwable failure) {
		Throwable root = failure;
		while (root.getCause() != null && root.getCause() != root) {
			root = root.getCause();
		}
		if (root == failure) {
			return failure.getClass().getSimpleName();
		}
		return root.getClass().getSimpleName() + (root.getMessage() == null ? "" : ": " + root.getMessage());
	}
}
