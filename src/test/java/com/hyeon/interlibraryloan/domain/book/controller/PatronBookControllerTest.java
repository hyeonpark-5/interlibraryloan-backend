package com.hyeon.interlibraryloan.domain.book.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hyeon.interlibraryloan.domain.book.dto.response.BookDetail;
import com.hyeon.interlibraryloan.domain.book.dto.response.BookSummary;
import com.hyeon.interlibraryloan.domain.book.service.BookQueryService;
import com.hyeon.interlibraryloan.domain.member.service.ActorLookupService;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.ErrorCode;
import com.hyeon.interlibraryloan.global.exception.InvalidInputException;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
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
 * 이용자용 책 찾기 API의 웹 계층. 서비스는 가짜로 바꾸고 파라미터 전달과 응답 JSON 모양, 오류 응답을 본다.
 */
@WebMvcTest(PatronBookController.class)
class PatronBookControllerTest {

	/** 계정 10번은 도서관 1번 소속 이용자 20번이다 */
	static final Actor PATRON = Actor.patron(10L, 20L, 1L);

	@Autowired
	MockMvc mockMvc;

	@MockitoBean
	BookQueryService bookQueryService;

	@MockitoBean
	ActorLookupService actorLookupService;

	@BeforeEach
	void signIn() {
		given(actorLookupService.actorOf(10L)).willReturn(PATRON);
	}

	@Test
	@DisplayName("검색어와 쪽 번호, 쪽 크기를 서비스에 넘기고, 책 목록과 쪽 정보를 돌려준다")
	void search() throws Exception {
		// given
		given(bookQueryService.search("고양이", 1, 5)).willReturn(new PageImpl<>(List.of(
				new BookSummary(3L, "달빛 정원의 고양이", "1", null, "한여름", "테스트 출판사", (short) 2021, 3, 2)),
				PageRequest.of(1, 5), 6));

		// when, then
		mockMvc.perform(get("/api/patron/books").param("keyword", "고양이").param("page", "1").param("size", "5")
						.header("X-User-Id", "10"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items[0].bibRecordId").value(3))
				.andExpect(jsonPath("$.items[0].title").value("달빛 정원의 고양이"))
				.andExpect(jsonPath("$.items[0].volume").value("1"))
				.andExpect(jsonPath("$.items[0].author").value("한여름"))
				.andExpect(jsonPath("$.items[0].publishedYear").value(2021))
				.andExpect(jsonPath("$.items[0].holdingLibraryCount").value(3))
				.andExpect(jsonPath("$.items[0].requestableItemCount").value(2))
				.andExpect(jsonPath("$.page").value(1))
				.andExpect(jsonPath("$.totalElements").value(6))
				.andExpect(jsonPath("$.totalPages").value(2));
	}

	@Test
	@DisplayName("쪽 조건을 주지 않으면 첫 쪽 20건이다")
	void searchDefaults() throws Exception {
		// given
		given(bookQueryService.search("고양이", 0, 20)).willReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

		// when, then
		mockMvc.perform(get("/api/patron/books").param("keyword", "고양이").header("X-User-Id", "10"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items").isEmpty())
				.andExpect(jsonPath("$.size").value(20));
	}

	@Test
	@DisplayName("검색어가 너무 짧으면 400으로 응답한다")
	void keywordTooShort() throws Exception {
		// given
		given(bookQueryService.search(any(), anyInt(), anyInt()))
				.willThrow(new InvalidInputException("검색어는 2글자 이상이어야 합니다"));

		// when, then
		mockMvc.perform(get("/api/patron/books").param("keyword", "달").header("X-User-Id", "10"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.detail").value("검색어는 2글자 이상이어야 합니다"));
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "keyword=고양이&size=0", "keyword=고양이&size=101", "keyword=고양이&page=-1"})
	@DisplayName("검색어가 없거나 쪽 번호와 쪽 크기가 범위를 벗어나면 400으로 응답하고 서비스를 부르지 않는다")
	void invalidParams(String query) throws Exception {
		mockMvc.perform(get("/api/patron/books?" + query).header("X-User-Id", "10"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
		verifyNoInteractions(bookQueryService);
	}

	@Test
	@DisplayName("상세는 책 정보와 소장 자료를 돌려주고, 자료마다 신청할 수 있는지와 막힌 이유가 나온다")
	void detail() throws Exception {
		// given
		given(bookQueryService.detail(3L, PATRON)).willReturn(new BookDetail(
				3L, "9791190000079", "달빛 정원의 고양이", null, null, "한여름", "테스트 출판사", (short) 2021, "813.7",
				List.of(
						new BookDetail.Holding(11L, 2L, "제공도서관", "813.7-테54ㅌ", "종합자료실", "별책 부록 1권", true,
								List.of()),
						new BookDetail.Holding(12L, 1L, "내 도서관", "813.7-테54ㅌ", "종합자료실", null, false,
								List.of(new BookDetail.BlockReason("SAME_LIBRARY",
										"소속 도서관의 자료는 상호대차로 신청할 수 없습니다"))))));

		// when, then
		mockMvc.perform(get("/api/patron/books/3").header("X-User-Id", "10"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.bibRecordId").value(3))
				.andExpect(jsonPath("$.isbn13").value("9791190000079"))
				.andExpect(jsonPath("$.kdc").value("813.7"))
				.andExpect(jsonPath("$.holdings.length()").value(2))
				.andExpect(jsonPath("$.holdings[0].itemId").value(11))
				.andExpect(jsonPath("$.holdings[0].libraryName").value("제공도서관"))
				.andExpect(jsonPath("$.holdings[0].accessoryNote").value("별책 부록 1권"))
				.andExpect(jsonPath("$.holdings[0].requestable").value(true))
				.andExpect(jsonPath("$.holdings[0].blockReasons").isEmpty())
				.andExpect(jsonPath("$.holdings[1].requestable").value(false))
				.andExpect(jsonPath("$.holdings[1].blockReasons[0].code").value("SAME_LIBRARY"))
				.andExpect(jsonPath("$.holdings[1].blockReasons[0].message")
						.value("소속 도서관의 자료는 상호대차로 신청할 수 없습니다"));
	}

	@Test
	@DisplayName("없는 책이면 404로 응답한다")
	void detailNotFound() throws Exception {
		// given
		given(bookQueryService.detail(any(), any()))
				.willThrow(new NotFoundException(ErrorCode.BOOK_NOT_FOUND, "책이 없습니다: 3"));

		// when, then
		mockMvc.perform(get("/api/patron/books/3").header("X-User-Id", "10"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("BOOK_NOT_FOUND"));
	}

	@Test
	@DisplayName("누가 요청했는지 알 수 없으면 401로 응답한다")
	void unauthenticated() throws Exception {
		mockMvc.perform(get("/api/patron/books").param("keyword", "고양이"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
		verifyNoInteractions(bookQueryService);
	}
}
