package com.hyeon.interlibraryloan.loanrequest.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hyeon.interlibraryloan.common.exception.ErrorCode;
import com.hyeon.interlibraryloan.common.exception.InvalidInputException;
import com.hyeon.interlibraryloan.common.exception.NotFoundException;
import com.hyeon.interlibraryloan.common.vo.Actor;
import com.hyeon.interlibraryloan.loanrequest.application.CancelLoanCommand;
import com.hyeon.interlibraryloan.loanrequest.application.CheckOutLoanCommand;
import com.hyeon.interlibraryloan.loanrequest.application.LoanRequestCancelService;
import com.hyeon.interlibraryloan.loanrequest.application.LoanRequestPickupService;
import com.hyeon.interlibraryloan.loanrequest.application.LoanRequestShipmentService;
import com.hyeon.interlibraryloan.loanrequest.application.MarkUnfulfillableCommand;
import com.hyeon.interlibraryloan.loanrequest.application.ShipLoanCommand;
import com.hyeon.interlibraryloan.loanrequest.domain.exception.LoanRequestTransitionException;
import com.hyeon.interlibraryloan.loanrequest.domain.exception.LoanRequestTransitionException.Rejection;
import com.hyeon.interlibraryloan.loanrequest.domain.type.CancelReasonCode;
import com.hyeon.interlibraryloan.member.application.ActorLookupService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * 사서용 상호대차 API의 웹 계층. 서비스는 가짜로 바꾼다.
 * 입력이 명령으로 제대로 옮겨지는지, 상태 코드, 서비스 예외가 오류 응답으로 바뀌는지를 본다.
 * 누가 어떤 행동을 할 수 있는지는 서비스 테스트와 상태머신 테스트가 확인한다.
 */
@WebMvcTest(StaffLoanRequestController.class)
class StaffLoanRequestControllerTest {

	static final String BASE = "/api/staff/loan-requests/7";

	/** 계정 30번은 도서관 2번 사서다 */
	static final Actor LIBRARIAN = Actor.librarian(30L, 2L);

	@Autowired
	MockMvc mockMvc;

	@MockitoBean
	LoanRequestShipmentService shipmentService;

	@MockitoBean
	LoanRequestCancelService cancelService;

	@MockitoBean
	LoanRequestPickupService pickupService;

	@MockitoBean
	ActorLookupService actorLookupService;

	@BeforeEach
	void signIn() {
		given(actorLookupService.actorOf(30L)).willReturn(LIBRARIAN);
	}

	/** 사서 계정으로 보내는 POST. 본문이 있으면 JSON으로 싣는다 */
	private MockHttpServletRequestBuilder action(String path, String json) {
		MockHttpServletRequestBuilder request = post(BASE + path).header("X-User-Id", "30");
		return json == null ? request : request.contentType(MediaType.APPLICATION_JSON).content(json);
	}

	private void assertNoServiceCalled() {
		verifyNoInteractions(shipmentService, cancelService, pickupService);
	}

	@Nested
	@DisplayName("공통")
	class Common {

		@ParameterizedTest
		@ValueSource(strings = {"/ship", "/mark-unfulfillable", "/resume", "/cancel", "/arrive", "/check-out"})
		@DisplayName("누가 요청했는지 알 수 없으면 401로 응답하고 서비스를 부르지 않는다")
		void unauthenticated(String path) throws Exception {
			mockMvc.perform(post(BASE + path)
							.contentType(MediaType.APPLICATION_JSON)
							.content("{\"reason\": \"NOT_ON_SHELF\", \"receiverPatronId\": 20}"))
					.andExpect(status().isUnauthorized())
					.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
			assertNoServiceCalled();
		}

		@Test
		@DisplayName("주소의 요청 id가 숫자가 아니면 400으로 응답하고 서비스를 부르지 않는다")
		void idNotNumber() throws Exception {
			mockMvc.perform(post("/api/staff/loan-requests/abc/arrive").header("X-User-Id", "30"))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
			assertNoServiceCalled();
		}

		@Test
		@DisplayName("없는 요청이면 404로 응답한다")
		void notFound() throws Exception {
			// given
			willThrow(new NotFoundException(ErrorCode.LOAN_REQUEST_NOT_FOUND, "요청이 없습니다: 7"))
					.given(shipmentService).arrive(any(), any());

			// when, then
			mockMvc.perform(action("/arrive", null))
					.andExpect(status().isNotFound())
					.andExpect(jsonPath("$.code").value("LOAN_REQUEST_NOT_FOUND"));
		}
	}

	@Nested
	@DisplayName("발송 POST /ship")
	class Ship {

		@Test
		@DisplayName("운송장 번호와 책 상태 메모를 명령으로 옮기고 204로 응답한다")
		void shipped() throws Exception {
			mockMvc.perform(action("/ship", "{\"trackingNo\": \"T-100\", \"conditionNote\": \"표지 모서리 닳음\"}"))
					.andExpect(status().isNoContent())
					.andExpect(content().string(""));
			then(shipmentService).should().ship(new ShipLoanCommand(7L, "T-100", "표지 모서리 닳음"), LIBRARIAN);
		}

		@Test
		@DisplayName("본문 없이도 발송할 수 있다")
		void withoutBody() throws Exception {
			mockMvc.perform(action("/ship", null)).andExpect(status().isNoContent());
			then(shipmentService).should().ship(new ShipLoanCommand(7L, null, null), LIBRARIAN);
		}

		@Test
		@DisplayName("운송장 번호가 50자를 넘으면 400으로 응답하고 서비스를 부르지 않는다")
		void trackingNoTooLong() throws Exception {
			mockMvc.perform(action("/ship", "{\"trackingNo\": \"" + "1".repeat(51) + "\"}"))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
					.andExpect(jsonPath("$.errors[0].field").value("trackingNo"));
			assertNoServiceCalled();
		}

		@Test
		@DisplayName("제공관 사서가 아니면 403으로 응답한다")
		void notPermitted() throws Exception {
			// given
			willThrow(new LoanRequestTransitionException(Rejection.NOT_PERMITTED, "제공관 사서만 발송할 수 있습니다"))
					.given(shipmentService).ship(any(), any());

			// when, then
			mockMvc.perform(action("/ship", "{}"))
					.andExpect(status().isForbidden())
					.andExpect(jsonPath("$.code").value("LOAN_REQUEST_NOT_PERMITTED"));
		}
	}

	@Nested
	@DisplayName("발송 불가 확인 POST /mark-unfulfillable")
	class MarkUnfulfillable {

		@Test
		@DisplayName("사유와 메모를 명령으로 옮기고 204로 응답한다")
		void marked() throws Exception {
			mockMvc.perform(action("/mark-unfulfillable", "{\"reason\": \"OTHER\", \"memo\": \"행사 전시 중\"}"))
					.andExpect(status().isNoContent());
			then(cancelService).should().markUnfulfillable(
					new MarkUnfulfillableCommand(7L, CancelReasonCode.OTHER, "행사 전시 중"), LIBRARIAN);
		}

		@Test
		@DisplayName("사유가 없으면 400으로 응답하고 서비스를 부르지 않는다")
		void reasonMissing() throws Exception {
			mockMvc.perform(action("/mark-unfulfillable", "{}"))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
					.andExpect(jsonPath("$.errors[0].field").value("reason"))
					.andExpect(jsonPath("$.errors[0].message").value("발송할 수 없는 사유를 골라야 합니다"));
			assertNoServiceCalled();
		}

		@Test
		@DisplayName("없는 사유 코드를 보내면 400으로 응답하고 서비스를 부르지 않는다")
		void unknownReason() throws Exception {
			mockMvc.perform(action("/mark-unfulfillable", "{\"reason\": \"NO_SUCH_REASON\"}"))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
			assertNoServiceCalled();
		}

		@Test
		@DisplayName("BR-06 메모가 필요한 사유인데 메모가 없으면 400으로 응답한다")
		void memoRequired() throws Exception {
			// given
			willThrow(new InvalidInputException("기타 사유는 메모를 적어야 합니다"))
					.given(cancelService).markUnfulfillable(any(), any());

			// when, then
			mockMvc.perform(action("/mark-unfulfillable", "{\"reason\": \"OTHER\"}"))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
					.andExpect(jsonPath("$.detail").value("기타 사유는 메모를 적어야 합니다"));
		}
	}

	@Nested
	@DisplayName("발송 재개 POST /resume")
	class Resume {

		@Test
		@DisplayName("요청 id만 넘기고 204로 응답한다")
		void resumed() throws Exception {
			mockMvc.perform(action("/resume", null)).andExpect(status().isNoContent());
			then(cancelService).should().resume(7L, LIBRARIAN);
		}

		@Test
		@DisplayName("발송 불가 확인 상태가 아니면 409로 응답한다")
		void invalidState() throws Exception {
			// given
			willThrow(new LoanRequestTransitionException(Rejection.INVALID_STATE, "발송 불가 확인 상태가 아닙니다"))
					.given(cancelService).resume(any(), any());

			// when, then
			mockMvc.perform(action("/resume", null))
					.andExpect(status().isConflict())
					.andExpect(jsonPath("$.code").value("LOAN_REQUEST_INVALID_STATE"));
		}
	}

	@Nested
	@DisplayName("취소 POST /cancel")
	class Cancel {

		@Test
		@DisplayName("BR-05 사유와 메모를 명령으로 옮기고 204로 응답한다")
		void cancelled() throws Exception {
			mockMvc.perform(action("/cancel", "{\"reason\": \"DAMAGED\", \"memo\": \"책등 파손\"}"))
					.andExpect(status().isNoContent());
			then(cancelService).should()
					.cancel(new CancelLoanCommand(7L, CancelReasonCode.DAMAGED, "책등 파손"), LIBRARIAN);
		}

		@Test
		@DisplayName("본문 없이 보내면 사유 없는 취소로 넘긴다. 발송 불가 확인 뒤의 취소다")
		void withoutBody() throws Exception {
			mockMvc.perform(action("/cancel", null)).andExpect(status().isNoContent());
			then(cancelService).should().cancel(new CancelLoanCommand(7L, null, null), LIBRARIAN);
		}

		@Test
		@DisplayName("발송 전 취소인데 사유가 없으면 400으로 응답한다")
		void reasonRequired() throws Exception {
			// given
			willThrow(new InvalidInputException("취소 사유를 골라야 합니다")).given(cancelService).cancel(any(), any());

			// when, then
			mockMvc.perform(action("/cancel", null))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
					.andExpect(jsonPath("$.detail").value("취소 사유를 골라야 합니다"));
		}

		@Test
		@DisplayName("이 관계로는 고를 수 없는 사유면 403으로 응답한다")
		void reasonNotAllowed() throws Exception {
			// given
			willThrow(new LoanRequestTransitionException(Rejection.CANCEL_REASON_NOT_ALLOWED, "고를 수 없는 사유입니다"))
					.given(cancelService).cancel(any(), any());

			// when, then
			mockMvc.perform(action("/cancel", "{\"reason\": \"PATRON_CANCEL\"}"))
					.andExpect(status().isForbidden())
					.andExpect(jsonPath("$.code").value("CANCEL_REASON_NOT_ALLOWED"));
		}

		@Test
		@DisplayName("메모가 500자를 넘으면 400으로 응답하고 서비스를 부르지 않는다")
		void memoTooLong() throws Exception {
			mockMvc.perform(action("/cancel", "{\"reason\": \"OTHER\", \"memo\": \"" + "가".repeat(501) + "\"}"))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors[0].field").value("memo"));
			assertNoServiceCalled();
		}
	}

	@Nested
	@DisplayName("도착 확인 POST /arrive")
	class Arrive {

		@Test
		@DisplayName("요청 id만 넘기고 204로 응답한다")
		void arrived() throws Exception {
			mockMvc.perform(action("/arrive", null)).andExpect(status().isNoContent());
			then(shipmentService).should().arrive(7L, LIBRARIAN);
		}
	}

	@Nested
	@DisplayName("대출 처리 POST /check-out")
	class CheckOut {

		@Test
		@DisplayName("받는 이용자를 명령으로 옮기고 204로 응답한다")
		void checkedOut() throws Exception {
			mockMvc.perform(action("/check-out", "{\"receiverPatronId\": 20}")).andExpect(status().isNoContent());
			then(pickupService).should().checkOut(new CheckOutLoanCommand(7L, 20L), LIBRARIAN);
		}

		@Test
		@DisplayName("받는 이용자가 없으면 400으로 응답하고 서비스를 부르지 않는다")
		void receiverMissing() throws Exception {
			mockMvc.perform(action("/check-out", "{}"))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors[0].field").value("receiverPatronId"));
			assertNoServiceCalled();
		}

		@Test
		@DisplayName("BR-16 신청자 본인이나 가족이 아닌 사람에게는 내줄 수 없어 422로 응답한다")
		void invalidReceiver() throws Exception {
			// given
			willThrow(new LoanRequestTransitionException(Rejection.INVALID_RECEIVER, "본인이나 가족에게만 대출할 수 있습니다"))
					.given(pickupService).checkOut(any(), any());

			// when, then
			mockMvc.perform(action("/check-out", "{\"receiverPatronId\": 99}"))
					.andExpect(status().isUnprocessableContent())
					.andExpect(jsonPath("$.code").value("INVALID_RECEIVER"));
		}

		@Test
		@DisplayName("받는 이용자가 없는 사람이면 404로 응답한다")
		void receiverNotFound() throws Exception {
			// given
			willThrow(new NotFoundException(ErrorCode.PATRON_NOT_FOUND, "받는 이용자가 없습니다: 99"))
					.given(pickupService).checkOut(any(), any());

			// when, then
			mockMvc.perform(action("/check-out", "{\"receiverPatronId\": 99}"))
					.andExpect(status().isNotFound())
					.andExpect(jsonPath("$.code").value("PATRON_NOT_FOUND"));
		}
	}
}
