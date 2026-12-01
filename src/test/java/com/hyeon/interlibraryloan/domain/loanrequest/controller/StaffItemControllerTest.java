package com.hyeon.interlibraryloan.domain.loanrequest.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hyeon.interlibraryloan.domain.book.type.ItemStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.request.StaffItemSearch;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.StaffItemSummary;
import com.hyeon.interlibraryloan.domain.loanrequest.service.StaffItemQueryService;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.member.service.ActorLookupService;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.InvalidInputException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 사서용 자료 찾기 API의 웹 계층. 서비스는 가짜로 바꾸고 파라미터 전달과 응답 JSON 모양을 본다.
 */
@WebMvcTest(StaffItemController.class)
class StaffItemControllerTest {

	/** 계정 30번은 도서관 2번 사서다 */
	static final Actor LIBRARIAN = Actor.librarian(30L, 2L);

	@Autowired
	MockMvc mockMvc;

	@MockitoBean
	StaffItemQueryService staffItemQueryService;

	@MockitoBean
	ActorLookupService actorLookupService;

	@BeforeEach
	void signIn() {
		given(actorLookupService.actorOf(30L)).willReturn(LIBRARIAN);
	}

	@Test
	@DisplayName("등록번호로 찾으면 자료와 그 책에 걸린 진행 중인 요청을 돌려준다")
	void byBarcode() throws Exception {
		// given
		given(staffItemQueryService.search(new StaffItemSearch("SMP-MB-01", null), 0, 20, LIBRARIAN))
				.willReturn(new PageImpl<>(List.of(new StaffItemSummary(2L, "SMP-MB-01", 5L, "강동도서관",
						"합성 도서 01", null, "합성 저자 01", "813.7-합01", "종합자료실", null, ItemStatus.LENT_OUT,
						new StaffItemSummary.ActiveRequest(7L, "LR-20261130-000001", LoanRequestStatus.ON_LOAN))),
						PageRequest.of(0, 20), 1));

		// when, then
		mockMvc.perform(get("/api/staff/items").param("barcode", "SMP-MB-01").header("X-User-Id", "30"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items[0].itemId").value(2))
				.andExpect(jsonPath("$.items[0].barcode").value("SMP-MB-01"))
				.andExpect(jsonPath("$.items[0].libraryName").value("강동도서관"))
				.andExpect(jsonPath("$.items[0].title").value("합성 도서 01"))
				.andExpect(jsonPath("$.items[0].status").value("LENT_OUT"))
				.andExpect(jsonPath("$.items[0].activeRequest.loanRequestId").value(7))
				.andExpect(jsonPath("$.items[0].activeRequest.requestNo").value("LR-20261130-000001"))
				.andExpect(jsonPath("$.items[0].activeRequest.status").value("ON_LOAN"))
				.andExpect(jsonPath("$.totalElements").value(1));
	}

	@Test
	@DisplayName("검색어와 쪽 번호, 쪽 크기를 서비스에 넘긴다. 진행 중인 요청이 없으면 그 자리는 비어 있다")
	void byKeyword() throws Exception {
		// given
		given(staffItemQueryService.search(new StaffItemSearch(null, "합성"), 1, 5, LIBRARIAN))
				.willReturn(new PageImpl<>(List.of(new StaffItemSummary(24L, "SMP-MB-08", 5L, "강동도서관",
						"합성 도서 08", null, "합성 저자 08", "813.7-합08", "종합자료실", null, ItemStatus.AVAILABLE,
						null)), PageRequest.of(1, 5), 6));

		// when, then
		mockMvc.perform(get("/api/staff/items").param("keyword", "합성").param("page", "1").param("size", "5")
						.header("X-User-Id", "30"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items[0].status").value("AVAILABLE"))
				.andExpect(jsonPath("$.items[0].activeRequest").isEmpty())
				.andExpect(jsonPath("$.page").value(1))
				.andExpect(jsonPath("$.totalPages").value(2));
	}

	@Test
	@DisplayName("등록번호도 검색어도 없으면 400으로 응답한다")
	void conditionRequired() throws Exception {
		// given
		given(staffItemQueryService.search(any(), anyInt(), anyInt(), any()))
				.willThrow(new InvalidInputException("등록번호(barcode)나 검색어(keyword) 중 하나는 있어야 합니다"));

		// when, then
		mockMvc.perform(get("/api/staff/items").header("X-User-Id", "30"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
	}

	@ParameterizedTest
	@ValueSource(strings = {"barcode=X&size=0", "barcode=X&size=101", "barcode=X&page=-1"})
	@DisplayName("쪽 번호와 쪽 크기가 범위를 벗어나면 400으로 응답하고 서비스를 부르지 않는다")
	void invalidParams(String query) throws Exception {
		mockMvc.perform(get("/api/staff/items?" + query).header("X-User-Id", "30"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
		verifyNoInteractions(staffItemQueryService);
	}

	@Test
	@DisplayName("누가 요청했는지 알 수 없으면 401로 응답한다")
	void unauthenticated() throws Exception {
		mockMvc.perform(get("/api/staff/items").param("barcode", "SMP-MB-01"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
		verifyNoInteractions(staffItemQueryService);
	}
}
