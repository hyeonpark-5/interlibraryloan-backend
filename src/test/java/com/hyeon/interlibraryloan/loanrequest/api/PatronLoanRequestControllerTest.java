package com.hyeon.interlibraryloan.loanrequest.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hyeon.interlibraryloan.common.exception.ErrorCode;
import com.hyeon.interlibraryloan.common.exception.NotFoundException;
import com.hyeon.interlibraryloan.common.vo.Actor;
import com.hyeon.interlibraryloan.loanrequest.application.CancelLoanCommand;
import com.hyeon.interlibraryloan.loanrequest.application.LoanRequestCancelService;
import com.hyeon.interlibraryloan.loanrequest.application.LoanRequestService;
import com.hyeon.interlibraryloan.loanrequest.application.RequestLoanCommand;
import com.hyeon.interlibraryloan.loanrequest.application.RequestedLoan;
import com.hyeon.interlibraryloan.loanrequest.domain.exception.LoanRequestBlockedException;
import com.hyeon.interlibraryloan.loanrequest.domain.exception.LoanRequestTransitionException;
import com.hyeon.interlibraryloan.loanrequest.domain.exception.LoanRequestTransitionException.Rejection;
import com.hyeon.interlibraryloan.loanrequest.domain.type.CancelReasonCode;
import com.hyeon.interlibraryloan.loanrequest.domain.type.RequestBlockReason;
import com.hyeon.interlibraryloan.loanrequest.domain.vo.RequestNo;
import com.hyeon.interlibraryloan.member.application.ActorLookupService;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 이용자용 상호대차 API의 웹 계층. 서비스는 가짜로 바꾼다.
 * 입력이 명령으로 제대로 옮겨지는지, 상태 코드와 응답 JSON 모양, 서비스 예외가 오류 응답으로 바뀌는지를 본다.
 * 신청과 취소의 규칙 자체는 서비스 테스트가 확인한다.
 */
@WebMvcTest(PatronLoanRequestController.class)
class PatronLoanRequestControllerTest {

	static final String HEADER = "X-User-Id";
	static final String USER_ID = "10";

	/** 계정 10번은 도서관 1번 소속 이용자 20번이다 */
	static final Actor PATRON = Actor.patron(10L, 20L, 1L);

	@Autowired
	MockMvc mockMvc;

	@MockitoBean
	LoanRequestService loanRequestService;

	@MockitoBean
	LoanRequestCancelService loanRequestCancelService;

	@MockitoBean
	ActorLookupService actorLookupService;

	@BeforeEach
	void signIn() {
		given(actorLookupService.actorOf(10L)).willReturn(PATRON);
	}

	@Nested
	@DisplayName("신청 POST /api/patron/loan-requests")
	class Request {

		@Test
		@DisplayName("FR-01 신청하면 201과 요청 id, 요청 번호를 돌려준다")
		void created() throws Exception {
			// given
			given(loanRequestService.request(new RequestLoanCommand(55L), PATRON))
					.willReturn(new RequestedLoan(7L, new RequestNo("LR-20261130-000001")));

			// when, then
			mockMvc.perform(post("/api/patron/loan-requests")
							.header(HEADER, USER_ID)
							.contentType(MediaType.APPLICATION_JSON)
							.content("{\"itemId\": 55}"))
					.andExpect(status().isCreated())
					.andExpect(header().string("Location", "/api/patron/loan-requests/7"))
					.andExpect(jsonPath("$.loanRequestId").value(7))
					.andExpect(jsonPath("$.requestNo").value("LR-20261130-000001"));
		}

		@Test
		@DisplayName("자료를 고르지 않으면 400으로 응답하고 서비스를 부르지 않는다")
		void itemIdMissing() throws Exception {
			mockMvc.perform(post("/api/patron/loan-requests")
							.header(HEADER, USER_ID)
							.contentType(MediaType.APPLICATION_JSON)
							.content("{}"))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
					.andExpect(jsonPath("$.errors[0].field").value("itemId"))
					.andExpect(jsonPath("$.errors[0].message").value("신청할 자료를 골라야 합니다"));
			verifyNoInteractions(loanRequestService);
		}

		@Test
		@DisplayName("누가 요청했는지 알 수 없으면 401로 응답하고 서비스를 부르지 않는다")
		void unauthenticated() throws Exception {
			mockMvc.perform(post("/api/patron/loan-requests")
							.contentType(MediaType.APPLICATION_JSON)
							.content("{\"itemId\": 55}"))
					.andExpect(status().isUnauthorized())
					.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
			verifyNoInteractions(loanRequestService);
		}

		@Test
		@DisplayName("BR-01 BR-02 사전 차단에 걸리면 422와 걸린 이유를 모두 돌려준다")
		void blocked() throws Exception {
			// given
			given(loanRequestService.request(any(), any())).willThrow(new LoanRequestBlockedException(
					Set.of(RequestBlockReason.ITEM_NOT_AVAILABLE, RequestBlockReason.ACTIVE_LIMIT_REACHED)));

			// when, then
			mockMvc.perform(post("/api/patron/loan-requests")
							.header(HEADER, USER_ID)
							.contentType(MediaType.APPLICATION_JSON)
							.content("{\"itemId\": 55}"))
					.andExpect(status().isUnprocessableContent())
					.andExpect(jsonPath("$.code").value("LOAN_REQUEST_BLOCKED"))
					.andExpect(jsonPath("$.reasons.length()").value(2))
					.andExpect(jsonPath("$.reasons[0].code").value("ACTIVE_LIMIT_REACHED"))
					.andExpect(jsonPath("$.reasons[0].message").value("동시에 진행할 수 있는 상호대차 건수를 모두 채웠습니다"))
					.andExpect(jsonPath("$.reasons[1].code").value("ITEM_NOT_AVAILABLE"));
		}

		@Test
		@DisplayName("없는 자료를 신청하면 404로 응답한다")
		void itemNotFound() throws Exception {
			// given
			given(loanRequestService.request(any(), any()))
					.willThrow(new NotFoundException(ErrorCode.ITEM_NOT_FOUND, "자료가 없습니다: 55"));

			// when, then
			mockMvc.perform(post("/api/patron/loan-requests")
							.header(HEADER, USER_ID)
							.contentType(MediaType.APPLICATION_JSON)
							.content("{\"itemId\": 55}"))
					.andExpect(status().isNotFound())
					.andExpect(jsonPath("$.code").value("ITEM_NOT_FOUND"));
		}
	}

	@Nested
	@DisplayName("취소 POST /api/patron/loan-requests/{id}/cancel")
	class Cancel {

		@Test
		@DisplayName("BR-05 취소하면 본문 없이 204로 응답하고, 사유는 이용자 취소로 넘긴다")
		void cancelled() throws Exception {
			mockMvc.perform(post("/api/patron/loan-requests/7/cancel").header(HEADER, USER_ID))
					.andExpect(status().isNoContent())
					.andExpect(content().string(""));
			then(loanRequestCancelService).should()
					.cancel(new CancelLoanCommand(7L, CancelReasonCode.PATRON_CANCEL, null), PATRON);
		}

		@Test
		@DisplayName("남의 신청을 취소하려 하면 403으로 응답한다")
		void notPermitted() throws Exception {
			// given
			willThrow(new LoanRequestTransitionException(Rejection.NOT_PERMITTED, "취소할 수 없는 관계입니다"))
					.given(loanRequestCancelService).cancel(any(), any());

			// when, then
			mockMvc.perform(post("/api/patron/loan-requests/7/cancel").header(HEADER, USER_ID))
					.andExpect(status().isForbidden())
					.andExpect(jsonPath("$.code").value("LOAN_REQUEST_NOT_PERMITTED"));
		}

		@Test
		@DisplayName("이미 발송된 신청을 취소하려 하면 409로 응답한다")
		void invalidState() throws Exception {
			// given
			willThrow(new LoanRequestTransitionException(Rejection.INVALID_STATE, "발송된 뒤에는 취소할 수 없습니다"))
					.given(loanRequestCancelService).cancel(any(), any());

			// when, then
			mockMvc.perform(post("/api/patron/loan-requests/7/cancel").header(HEADER, USER_ID))
					.andExpect(status().isConflict())
					.andExpect(jsonPath("$.code").value("LOAN_REQUEST_INVALID_STATE"))
					.andExpect(jsonPath("$.detail").value("발송된 뒤에는 취소할 수 없습니다"));
		}

		@Test
		@DisplayName("없는 신청을 취소하려 하면 404로 응답한다")
		void notFound() throws Exception {
			// given
			willThrow(new NotFoundException(ErrorCode.LOAN_REQUEST_NOT_FOUND, "요청이 없습니다: 7"))
					.given(loanRequestCancelService).cancel(any(), any());

			// when, then
			mockMvc.perform(post("/api/patron/loan-requests/7/cancel").header(HEADER, USER_ID))
					.andExpect(status().isNotFound())
					.andExpect(jsonPath("$.code").value("LOAN_REQUEST_NOT_FOUND"));
		}

		@Test
		@DisplayName("주소의 요청 id가 숫자가 아니면 400으로 응답하고 서비스를 부르지 않는다")
		void idNotNumber() throws Exception {
			mockMvc.perform(post("/api/patron/loan-requests/abc/cancel").header(HEADER, USER_ID))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
			verifyNoInteractions(loanRequestCancelService);
		}
	}
}
