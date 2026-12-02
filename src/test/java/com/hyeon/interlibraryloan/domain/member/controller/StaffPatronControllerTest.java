package com.hyeon.interlibraryloan.domain.member.controller;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hyeon.interlibraryloan.domain.member.dto.response.StaffPatronSummary;
import com.hyeon.interlibraryloan.domain.member.service.ActorLookupService;
import com.hyeon.interlibraryloan.domain.member.service.StaffPatronQueryService;
import com.hyeon.interlibraryloan.domain.member.type.PatronStatus;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.ErrorCode;
import com.hyeon.interlibraryloan.global.exception.InvalidInputException;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 사서용 이용자 찾기 API의 웹 계층. 서비스는 가짜로 바꾸고 파라미터 전달과 응답 JSON 모양을 본다.
 */
@WebMvcTest(StaffPatronController.class)
class StaffPatronControllerTest {

	/** 계정 30번은 도서관 2번 사서다 */
	static final Actor LIBRARIAN = Actor.librarian(30L, 2L);

	@Autowired
	MockMvc mockMvc;

	@MockitoBean
	StaffPatronQueryService staffPatronQueryService;

	@MockitoBean
	ActorLookupService actorLookupService;

	@BeforeEach
	void signIn() {
		given(actorLookupService.actorOf(30L)).willReturn(LIBRARIAN);
	}

	@Test
	@DisplayName("도서관과 회원증 번호를 서비스에 넘기고 찾은 이용자를 돌려준다")
	void find() throws Exception {
		// given
		given(staffPatronQueryService.findByCardNumber(9L, "MT-0007", LIBRARIAN))
				.willReturn(new StaffPatronSummary(12L, "홍*순", true, "MT-0007", 9L, "정독도서관",
						PatronStatus.ACTIVE));

		// when, then
		mockMvc.perform(get("/api/staff/patrons").param("libraryId", "9").param("cardNumber", "MT-0007")
						.header("X-User-Id", "30"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.patronId").value(12))
				.andExpect(jsonPath("$.name").value("홍*순"))
				.andExpect(jsonPath("$.nameMasked").value(true))
				.andExpect(jsonPath("$.cardNumber").value("MT-0007"))
				.andExpect(jsonPath("$.libraryId").value(9))
				.andExpect(jsonPath("$.libraryName").value("정독도서관"))
				.andExpect(jsonPath("$.status").value("ACTIVE"));
	}

	@Test
	@DisplayName("도서관을 주지 않으면 비운 채로 서비스에 넘긴다. 서비스가 사서의 도서관에서 찾는다")
	void findInOwnLibrary() throws Exception {
		// given
		given(staffPatronQueryService.findByCardNumber(null, "MA-0001", LIBRARIAN))
				.willReturn(new StaffPatronSummary(11L, "홍길동", false, "MA-0001", 2L, "강남도서관",
						PatronStatus.SUSPENDED));

		// when, then
		mockMvc.perform(get("/api/staff/patrons").param("cardNumber", "MA-0001").header("X-User-Id", "30"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("홍길동"))
				.andExpect(jsonPath("$.status").value("SUSPENDED"));
	}

	@Test
	@DisplayName("회원증 번호가 없으면 400, 그런 이용자가 없으면 404로 응답한다")
	void errors() throws Exception {
		// given
		given(staffPatronQueryService.findByCardNumber(null, null, LIBRARIAN))
				.willThrow(new InvalidInputException("회원증 번호(cardNumber)가 있어야 합니다"));
		given(staffPatronQueryService.findByCardNumber(null, "NONE", LIBRARIAN))
				.willThrow(new NotFoundException(ErrorCode.PATRON_NOT_FOUND, "없습니다"));

		// when, then
		mockMvc.perform(get("/api/staff/patrons").header("X-User-Id", "30"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
		mockMvc.perform(get("/api/staff/patrons").param("cardNumber", "NONE").header("X-User-Id", "30"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("PATRON_NOT_FOUND"));
	}
}
