package com.hyeon.interlibraryloan.domain.family.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hyeon.interlibraryloan.domain.family.dto.response.FamilyMemberView;
import com.hyeon.interlibraryloan.domain.family.exception.FamilyLinkException;
import com.hyeon.interlibraryloan.domain.family.exception.FamilyLinkException.Rejection;
import com.hyeon.interlibraryloan.domain.family.service.FamilyQueryService;
import com.hyeon.interlibraryloan.domain.family.service.FamilyService;
import com.hyeon.interlibraryloan.domain.family.service.command.LinkFamilyCommand;
import com.hyeon.interlibraryloan.domain.member.service.ActorLookupService;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.ErrorCode;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 사서용 가족 API의 웹 계층. 서비스는 가짜로 바꾸고 입력 전달, 상태 코드, 응답 JSON 모양을 본다.
 */
@WebMvcTest(StaffFamilyController.class)
class StaffFamilyControllerTest {

	/** 계정 30번은 도서관 2번 사서다 */
	static final Actor LIBRARIAN = Actor.librarian(30L, 2L);
	static final Instant JOINED_AT = Instant.parse("2026-12-02T01:00:00Z");

	@Autowired
	MockMvc mockMvc;

	@MockitoBean
	FamilyService familyService;

	@MockitoBean
	FamilyQueryService familyQueryService;

	@MockitoBean
	ActorLookupService actorLookupService;

	@BeforeEach
	void signIn() {
		given(actorLookupService.actorOf(30L)).willReturn(LIBRARIAN);
	}

	private static List<FamilyMemberView> family() {
		return List.of(
				new FamilyMemberView(11L, "홍길동", false, "MA-0001", 2L, "강남도서관", JOINED_AT),
				new FamilyMemberView(12L, "홍*순", true, null, 9L, "정독도서관", JOINED_AT));
	}

	@Test
	@DisplayName("가족으로 묶으면 묶인 가족 전체를 돌려준다")
	void link() throws Exception {
		// given
		given(familyQueryService.familyOf(11L, LIBRARIAN)).willReturn(family());

		// when, then
		mockMvc.perform(post("/api/staff/families").header("X-User-Id", "30")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"patronIds\": [11, 12]}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.members.length()").value(2))
				.andExpect(jsonPath("$.members[0].patronId").value(11))
				.andExpect(jsonPath("$.members[0].name").value("홍길동"))
				.andExpect(jsonPath("$.members[0].nameMasked").value(false))
				.andExpect(jsonPath("$.members[0].cardNumber").value("MA-0001"))
				.andExpect(jsonPath("$.members[0].libraryName").value("강남도서관"))
				.andExpect(jsonPath("$.members[0].joinedAt").value("2026-12-02T01:00:00Z"))
				.andExpect(jsonPath("$.members[1].name").value("홍*순"))
				.andExpect(jsonPath("$.members[1].nameMasked").value(true))
				.andExpect(jsonPath("$.members[1].cardNumber").isEmpty());
		verify(familyService).link(new LinkFamilyCommand(List.of(11L, 12L)), LIBRARIAN);
	}

	@ParameterizedTest
	@ValueSource(strings = {"{}", "{\"patronIds\": []}", "{\"patronIds\": [11]}", "{\"patronIds\": [11, null]}"})
	@DisplayName("묶을 이용자가 두 명 미만이거나 비어 있으면 400으로 응답하고 서비스를 부르지 않는다")
	void linkInvalidInput(String body) throws Exception {
		mockMvc.perform(post("/api/staff/families").header("X-User-Id", "30")
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
		verifyNoInteractions(familyService, familyQueryService);
	}

	@ParameterizedTest
	@CsvSource({
			"NOT_PERMITTED, 403, FAMILY_NOT_PERMITTED",
			"GROUP_CONFLICT, 409, FAMILY_GROUP_CONFLICT",
			"MEMBER_NOT_ELIGIBLE, 422, FAMILY_MEMBER_NOT_ELIGIBLE",
			"SIZE_EXCEEDED, 422, FAMILY_SIZE_EXCEEDED"})
	@DisplayName("묶기를 거절한 이유마다 정해진 상태 코드와 오류 코드로 응답한다")
	void linkRejected(Rejection rejection, int status, String code) throws Exception {
		// given
		given(familyService.link(any(), any())).willThrow(new FamilyLinkException(rejection, "거절"));

		// when, then
		mockMvc.perform(post("/api/staff/families").header("X-User-Id", "30")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"patronIds\": [11, 12]}"))
				.andExpect(status().is(status))
				.andExpect(jsonPath("$.code").value(code));
	}

	@Test
	@DisplayName("이용자의 가족을 돌려준다. 가족이 없으면 빈 목록이다")
	void family_() throws Exception {
		// given
		given(familyQueryService.familyOf(11L, LIBRARIAN)).willReturn(family());
		given(familyQueryService.familyOf(13L, LIBRARIAN)).willReturn(List.of());

		// when, then
		mockMvc.perform(get("/api/staff/patrons/11/family").header("X-User-Id", "30"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.members.length()").value(2))
				.andExpect(jsonPath("$.members[1].libraryId").value(9));
		mockMvc.perform(get("/api/staff/patrons/13/family").header("X-User-Id", "30"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.members").isEmpty());
	}

	@Test
	@DisplayName("가족에서 빼면 204로 응답한다")
	void remove() throws Exception {
		mockMvc.perform(delete("/api/staff/patrons/12/family").header("X-User-Id", "30"))
				.andExpect(status().isNoContent());
		verify(familyService).remove(12L, LIBRARIAN);
	}

	@Test
	@DisplayName("가족으로 묶여 있지 않은 이용자를 빼려 하면 404로 응답한다")
	void removeWithoutFamily() throws Exception {
		// given
		willThrow(new NotFoundException(ErrorCode.FAMILY_NOT_FOUND, "가족으로 묶여 있지 않은 이용자입니다: 12"))
				.given(familyService).remove(12L, LIBRARIAN);

		// when, then
		mockMvc.perform(delete("/api/staff/patrons/12/family").header("X-User-Id", "30"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("FAMILY_NOT_FOUND"));
	}

	@Test
	@DisplayName("누가 요청했는지 알 수 없으면 401로 응답한다")
	void unauthenticated() throws Exception {
		mockMvc.perform(delete("/api/staff/patrons/12/family"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
		verifyNoInteractions(familyService);
	}
}
