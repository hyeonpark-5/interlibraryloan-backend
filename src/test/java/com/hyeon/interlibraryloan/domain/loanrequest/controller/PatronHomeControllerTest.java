package com.hyeon.interlibraryloan.domain.loanrequest.controller;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hyeon.interlibraryloan.domain.library.type.ClosureReason;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.PatronHomeResponse;
import com.hyeon.interlibraryloan.domain.loanrequest.service.PatronHomeService;
import com.hyeon.interlibraryloan.domain.loanrequest.type.UrgencyKind;
import com.hyeon.interlibraryloan.domain.member.service.ActorLookupService;
import com.hyeon.interlibraryloan.domain.restriction.type.RestrictionReason;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 이용자 홈 API의 웹 계층. 서비스는 가짜로 바꾼다.
 * 주소와 응답 JSON 모양, 서비스 예외가 오류 응답으로 바뀌는지를 본다.
 */
@WebMvcTest(PatronHomeController.class)
class PatronHomeControllerTest {

	static final String HEADER = "X-User-Id";
	static final String USER_ID = "10";

	/** 계정 10번은 도서관 1번 소속 이용자 20번이다 */
	static final Actor PATRON = Actor.patron(10L, 20L, 1L);

	@Autowired
	MockMvc mockMvc;

	@MockitoBean
	PatronHomeService patronHomeService;

	@MockitoBean
	ActorLookupService actorLookupService;

	@BeforeEach
	void signIn() {
		given(actorLookupService.actorOf(10L)).willReturn(PATRON);
	}

	@Test
	@DisplayName("홈 화면에 필요한 묶음이 모두 정해진 이름으로 나간다")
	void home() throws Exception {
		// given
		given(patronHomeService.home(PATRON)).willReturn(new PatronHomeResponse(
				LocalDate.of(2026, 12, 7),
				List.of(new PatronHomeResponse.Restriction(RestrictionReason.UNCLAIMED, null,
						LocalDate.of(2026, 12, 20))),
				List.of(new PatronHomeResponse.OverdueLoan(31L, "책 제목", "남산도서관",
						LocalDate.of(2026, 12, 1), 6)),
				new PatronHomeResponse.RequestLimit(2, 5, false),
				List.of(new PatronHomeResponse.StageCount("ON_LOAN", "대출 중", 1)),
				new PatronHomeResponse.MostUrgent(31L, "책 제목", UrgencyKind.OVERDUE, LocalDate.of(2026, 12, 1), -6L),
				new PatronHomeResponse.LibraryToday("강남도서관", "02-000-0000", "서울특별시 강남구", "https://example.com",
						false, ClosureReason.PUBLIC_HOLIDAY, "시험 공휴일", LocalDate.of(2026, 12, 16),
						List.of(new PatronHomeResponse.RegularClosure(1, DayOfWeek.WEDNESDAY)))));

		// when, then
		mockMvc.perform(get("/api/patron/home").header(HEADER, USER_ID))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.today").value("2026-12-07"))
				.andExpect(jsonPath("$.restrictions[0].reason").value("UNCLAIMED"))
				.andExpect(jsonPath("$.restrictions[0].libraryName").doesNotExist())
				.andExpect(jsonPath("$.restrictions[0].endsOn").value("2026-12-20"))
				.andExpect(jsonPath("$.overdueLoans[0].loanRequestId").value(31))
				.andExpect(jsonPath("$.overdueLoans[0].title").value("책 제목"))
				.andExpect(jsonPath("$.overdueLoans[0].lendingLibraryName").value("남산도서관"))
				.andExpect(jsonPath("$.overdueLoans[0].dueDate").value("2026-12-01"))
				.andExpect(jsonPath("$.overdueLoans[0].overdueDays").value(6))
				.andExpect(jsonPath("$.requestLimit.activeCount").value(2))
				.andExpect(jsonPath("$.requestLimit.activeLimit").value(5))
				.andExpect(jsonPath("$.requestLimit.reached").value(false))
				.andExpect(jsonPath("$.stageCounts[0].stage").value("ON_LOAN"))
				.andExpect(jsonPath("$.stageCounts[0].label").value("대출 중"))
				.andExpect(jsonPath("$.stageCounts[0].count").value(1))
				.andExpect(jsonPath("$.mostUrgent.loanRequestId").value(31))
				.andExpect(jsonPath("$.mostUrgent.kind").value("OVERDUE"))
				.andExpect(jsonPath("$.mostUrgent.date").value("2026-12-01"))
				.andExpect(jsonPath("$.mostUrgent.daysLeft").value(-6))
				.andExpect(jsonPath("$.library.name").value("강남도서관"))
				.andExpect(jsonPath("$.library.phone").value("02-000-0000"))
				.andExpect(jsonPath("$.library.roadAddress").value("서울특별시 강남구"))
				.andExpect(jsonPath("$.library.homepageUrl").value("https://example.com"))
				.andExpect(jsonPath("$.library.openToday").value(false))
				.andExpect(jsonPath("$.library.closedReason").value("PUBLIC_HOLIDAY"))
				.andExpect(jsonPath("$.library.holidayName").value("시험 공휴일"))
				.andExpect(jsonPath("$.library.nextClosedDate").value("2026-12-16"))
				.andExpect(jsonPath("$.library.regularClosures[0].weekOfMonth").value(1))
				.andExpect(jsonPath("$.library.regularClosures[0].dayOfWeek").value("WEDNESDAY"));
	}

	@Test
	@DisplayName("사서가 부르면 403으로 거절한다")
	void forbidden() throws Exception {
		given(patronHomeService.home(PATRON)).willThrow(new ForbiddenException("이용자만 홈 화면을 볼 수 있습니다"));

		mockMvc.perform(get("/api/patron/home").header(HEADER, USER_ID))
				.andExpect(status().isForbidden());
	}
}
