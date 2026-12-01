package com.hyeon.interlibraryloan.domain.member.controller;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hyeon.interlibraryloan.domain.member.dto.response.MyInfoResponse;
import com.hyeon.interlibraryloan.domain.member.service.ActorLookupService;
import com.hyeon.interlibraryloan.domain.member.service.MyInfoService;
import com.hyeon.interlibraryloan.domain.member.type.UserRole;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.ActorType;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 내 정보 API의 웹 계층. 서비스는 가짜로 바꾸고 응답 JSON 모양과 오류 응답을 본다.
 */
@WebMvcTest(MeController.class)
class MeControllerTest {

	@Autowired
	MockMvc mockMvc;

	@MockitoBean
	MyInfoService myInfoService;

	@MockitoBean
	ActorLookupService actorLookupService;

	@Test
	@DisplayName("이용자의 내 정보는 유형, 역할, 이름, 소속 도서관, 이용자 id를 돌려준다")
	void patron() throws Exception {
		// given
		Actor patron = Actor.patron(68L, 1L, 1L);
		given(actorLookupService.actorOf(68L)).willReturn(patron);
		given(myInfoService.myInfo(patron)).willReturn(new MyInfoResponse(68L, "ma000001", ActorType.PATRON,
				UserRole.PATRON, "조수호", new MyInfoResponse.LibraryInfo(1L, "MA", "강남도서관"), 1L));

		// when, then
		mockMvc.perform(get("/api/me").header("X-User-Id", "68"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.userId").value(68))
				.andExpect(jsonPath("$.loginId").value("ma000001"))
				.andExpect(jsonPath("$.type").value("PATRON"))
				.andExpect(jsonPath("$.role").value("PATRON"))
				.andExpect(jsonPath("$.name").value("조수호"))
				.andExpect(jsonPath("$.library.libraryId").value(1))
				.andExpect(jsonPath("$.library.code").value("MA"))
				.andExpect(jsonPath("$.library.name").value("강남도서관"))
				.andExpect(jsonPath("$.patronId").value(1));
	}

	@Test
	@DisplayName("도서관 관리자의 내 정보는 유형이 사서이고 이용자 id가 없다")
	void libraryManager() throws Exception {
		// given
		Actor manager = Actor.librarian(2L, 1L);
		given(actorLookupService.actorOf(2L)).willReturn(manager);
		given(myInfoService.myInfo(manager)).willReturn(new MyInfoResponse(2L, "ma-manager", ActorType.LIBRARIAN,
				UserRole.LIBRARY_MANAGER, "임태서", new MyInfoResponse.LibraryInfo(1L, "MA", "강남도서관"), null));

		// when, then
		mockMvc.perform(get("/api/me").header("X-User-Id", "2"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.type").value("LIBRARIAN"))
				.andExpect(jsonPath("$.role").value("LIBRARY_MANAGER"))
				.andExpect(jsonPath("$.patronId").isEmpty());
	}

	@Test
	@DisplayName("누가 요청했는지 알 수 없으면 401로 응답한다")
	void unauthenticated() throws Exception {
		mockMvc.perform(get("/api/me"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
		verifyNoInteractions(myInfoService);
	}

	@Test
	@DisplayName("시스템 관리자 계정이면 403으로 응답한다")
	void systemAdmin() throws Exception {
		// given
		given(actorLookupService.actorOf(1L)).willThrow(new ForbiddenException("시스템 관리자는 상호대차 업무를 할 수 없습니다"));

		// when, then
		mockMvc.perform(get("/api/me").header("X-User-Id", "1"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
		verifyNoInteractions(myInfoService);
	}
}
