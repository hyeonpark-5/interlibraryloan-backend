package com.hyeon.interlibraryloan.domain.notification.controller;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hyeon.interlibraryloan.domain.member.service.ActorLookupService;
import com.hyeon.interlibraryloan.domain.notification.dto.response.NotificationSummary;
import com.hyeon.interlibraryloan.domain.notification.service.NotificationQueryService;
import com.hyeon.interlibraryloan.domain.notification.service.NotificationService;
import com.hyeon.interlibraryloan.domain.notification.type.NotificationType;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.ErrorCode;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import java.time.Instant;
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
 * 이용자용 알림함 API의 웹 계층. 서비스는 가짜로 바꾼다.
 * 주소와 메서드, 상태 코드와 응답 JSON 모양, 서비스 예외가 오류 응답으로 바뀌는지를 본다.
 * 누구의 알림인지 가리는 규칙은 서비스 테스트가 확인한다.
 */
@WebMvcTest(PatronNotificationController.class)
class PatronNotificationControllerTest {

	static final String HEADER = "X-User-Id";
	static final String USER_ID = "10";

	/** 계정 10번은 도서관 1번 소속 이용자 20번이다 */
	static final Actor PATRON = Actor.patron(10L, 20L, 1L);

	@Autowired
	MockMvc mockMvc;

	@MockitoBean
	NotificationQueryService notificationQueryService;

	@MockitoBean
	NotificationService notificationService;

	@MockitoBean
	ActorLookupService actorLookupService;

	@BeforeEach
	void signIn() {
		given(actorLookupService.actorOf(10L)).willReturn(PATRON);
	}

	@Test
	@DisplayName("알림함은 쪽 나눔 모양으로 나가고, 한 건에는 종류와 문장, 가리키는 신청, 읽었는지가 담긴다")
	void inbox() throws Exception {
		// given
		given(notificationQueryService.inbox(0, 20, PATRON)).willReturn(new PageImpl<>(List.of(
				new NotificationSummary(12L, NotificationType.ARRIVED, "도착했습니다", 7L, false,
						Instant.parse("2026-12-03T01:00:00Z")),
				new NotificationSummary(11L, NotificationType.UNFULFILLABLE, "보내 드릴 수 없습니다", 6L, true,
						Instant.parse("2026-12-02T01:00:00Z"))),
				PageRequest.of(0, 20), 2));

		// when, then
		mockMvc.perform(get("/api/patron/notifications").header(HEADER, USER_ID))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(2))
				.andExpect(jsonPath("$.items[0].notificationId").value(12))
				.andExpect(jsonPath("$.items[0].type").value("ARRIVED"))
				.andExpect(jsonPath("$.items[0].message").value("도착했습니다"))
				.andExpect(jsonPath("$.items[0].loanRequestId").value(7))
				.andExpect(jsonPath("$.items[0].read").value(false))
				.andExpect(jsonPath("$.items[0].createdAt").value("2026-12-03T01:00:00Z"))
				.andExpect(jsonPath("$.items[1].read").value(true))
				.andExpect(jsonPath("$.page").value(0))
				.andExpect(jsonPath("$.size").value(20))
				.andExpect(jsonPath("$.totalElements").value(2))
				.andExpect(jsonPath("$.hasNext").value(false));
	}

	@Test
	@DisplayName("쪽 번호와 쪽 크기를 그대로 서비스에 넘긴다")
	void inboxParams() throws Exception {
		// given
		given(notificationQueryService.inbox(2, 5, PATRON))
				.willReturn(new PageImpl<>(List.of(), PageRequest.of(2, 5), 11));

		// when, then
		mockMvc.perform(get("/api/patron/notifications?page=2&size=5").header(HEADER, USER_ID))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.page").value(2))
				.andExpect(jsonPath("$.totalPages").value(3));
	}

	@ParameterizedTest
	@ValueSource(strings = {"page=-1", "size=0", "size=101", "page=abc"})
	@DisplayName("쪽 번호나 쪽 크기가 올바르지 않으면 400으로 응답하고 서비스를 부르지 않는다")
	void invalidParams(String query) throws Exception {
		mockMvc.perform(get("/api/patron/notifications?" + query).header(HEADER, USER_ID))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
		verifyNoInteractions(notificationQueryService);
	}

	@Test
	@DisplayName("안 읽은 알림 수는 count 하나로 나간다")
	void unreadCount() throws Exception {
		// given
		given(notificationQueryService.unreadCount(PATRON)).willReturn(3L);

		// when, then
		mockMvc.perform(get("/api/patron/notifications/unread-count").header(HEADER, USER_ID))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.count").value(3));
	}

	@Test
	@DisplayName("알림 하나를 읽음으로 바꾸면 204이고 본문이 없다")
	void markRead() throws Exception {
		mockMvc.perform(put("/api/patron/notifications/12/read").header(HEADER, USER_ID))
				.andExpect(status().isNoContent());

		then(notificationService).should().markRead(12L, PATRON);
	}

	@Test
	@DisplayName("없거나 남의 알림을 읽음으로 바꾸려 하면 404다")
	void markReadNotFound() throws Exception {
		// given
		willThrow(new NotFoundException(ErrorCode.NOTIFICATION_NOT_FOUND, "알림이 없습니다: 12"))
				.given(notificationService).markRead(12L, PATRON);

		// when, then
		mockMvc.perform(put("/api/patron/notifications/12/read").header(HEADER, USER_ID))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOTIFICATION_NOT_FOUND"));
	}

	@Test
	@DisplayName("모두 읽음으로 바꾸면 204다")
	void markAllRead() throws Exception {
		mockMvc.perform(put("/api/patron/notifications/read").header(HEADER, USER_ID))
				.andExpect(status().isNoContent());

		then(notificationService).should().markAllRead(PATRON);
	}

	@Test
	@DisplayName("이용자가 아닌 계정이 알림함을 보려 하면 403이다")
	void forbidden() throws Exception {
		// given
		given(notificationQueryService.inbox(0, 20, PATRON))
				.willThrow(new ForbiddenException("이용자만 알림함을 볼 수 있습니다"));

		// when, then
		mockMvc.perform(get("/api/patron/notifications").header(HEADER, USER_ID))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
	}
}
