package com.hyeon.interlibraryloan.domain.loanrequest.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hyeon.interlibraryloan.domain.book.type.ItemStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.request.StaffLoanRequestSearch;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.StaffLoanRequestDetail;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.StaffLoanRequestSummary;
import com.hyeon.interlibraryloan.domain.loanrequest.service.LoanRequestQueryService;
import com.hyeon.interlibraryloan.domain.loanrequest.type.ActorRelation;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.type.ShipmentDirection;
import com.hyeon.interlibraryloan.domain.loanrequest.type.StaffRequestSide;
import com.hyeon.interlibraryloan.domain.member.service.ActorLookupService;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.ActorType;
import com.hyeon.interlibraryloan.global.exception.ErrorCode;
import com.hyeon.interlibraryloan.global.exception.InvalidInputException;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import java.time.Instant;
import java.time.LocalDate;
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
 * 사서용 상호대차 조회 API의 웹 계층. 서비스는 가짜로 바꾸고 응답 JSON 모양과 오류 응답을 본다.
 * 누가 무엇을 볼 수 있는지는 서비스 테스트가 확인한다.
 */
@WebMvcTest(StaffLoanRequestQueryController.class)
class StaffLoanRequestQueryControllerTest {

	static final Instant T0 = Instant.parse("2026-11-30T01:00:00Z");

	/** 계정 30번은 도서관 2번 사서다 */
	static final Actor LIBRARIAN = Actor.librarian(30L, 2L);

	@Autowired
	MockMvc mockMvc;

	@MockitoBean
	LoanRequestQueryService loanRequestQueryService;

	@MockitoBean
	ActorLookupService actorLookupService;

	@BeforeEach
	void signIn() {
		given(actorLookupService.actorOf(30L)).willReturn(LIBRARIAN);
	}

	private static StaffLoanRequestDetail arrivedDetail() {
		return new StaffLoanRequestDetail(
				7L, "LR-20261130-000001", LoanRequestStatus.ARRIVED, ActorRelation.LENDING_LIBRARIAN,
				List.of(),
				new StaffLoanRequestDetail.PatronInfo(null, "조*호", null, true),
				null, List.of(),
				new StaffLoanRequestDetail.Book("합성 도서 11 (부록 있음)", null, "합성 저자 11", "합성 출판사",
						(short) 2020, "9791199990111"),
				new StaffLoanRequestDetail.ItemInfo(31L, "SMP-MJ-11", "813.7-합11", "종합자료실", "별책 부록 1권",
						ItemStatus.LENT_OUT),
				new StaffLoanRequestDetail.LibraryInfo(2L, "MJ", "제공도서관"),
				new StaffLoanRequestDetail.LibraryInfo(1L, "MA", "요청도서관"),
				T0, LocalDate.of(2026, 12, 8), null,
				List.of(new StaffLoanRequestDetail.ShipmentInfo(ShipmentDirection.OUTBOUND, "제공도서관", "요청도서관",
						"T-1", "양호", T0, T0)),
				null,
				List.of(
						new StaffLoanRequestDetail.HistoryRow(LoanRequestAction.REQUEST, null,
								LoanRequestStatus.REQUESTED, ActorType.PATRON, null, T0),
						new StaffLoanRequestDetail.HistoryRow(LoanRequestAction.SHIP, LoanRequestStatus.REQUESTED,
								LoanRequestStatus.SHIPPED, ActorType.LIBRARIAN, null, T0)));
	}

	@Test
	@DisplayName("상태, 관계, 할 수 있는 행동, 이용자, 책, 자료, 도서관, 배송, 이력을 돌려준다")
	void detail() throws Exception {
		// given
		given(loanRequestQueryService.staffDetail(7L, LIBRARIAN)).willReturn(arrivedDetail());

		// when, then
		mockMvc.perform(get("/api/staff/loan-requests/7").header("X-User-Id", "30"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.loanRequestId").value(7))
				.andExpect(jsonPath("$.status").value("ARRIVED"))
				.andExpect(jsonPath("$.relation").value("LENDING_LIBRARIAN"))
				.andExpect(jsonPath("$.availableActions").isEmpty())
				.andExpect(jsonPath("$.patron.name").value("조*호"))
				.andExpect(jsonPath("$.patron.patronId").isEmpty())
				.andExpect(jsonPath("$.patron.masked").value(true))
				.andExpect(jsonPath("$.book.isbn13").value("9791199990111"))
				.andExpect(jsonPath("$.item.barcode").value("SMP-MJ-11"))
				.andExpect(jsonPath("$.item.accessoryNote").value("별책 부록 1권"))
				.andExpect(jsonPath("$.item.status").value("LENT_OUT"))
				.andExpect(jsonPath("$.lendingLibrary.code").value("MJ"))
				.andExpect(jsonPath("$.borrowingLibrary.name").value("요청도서관"))
				.andExpect(jsonPath("$.pickupDueDate").value("2026-12-08"))
				.andExpect(jsonPath("$.shipments[0].direction").value("OUTBOUND"))
				.andExpect(jsonPath("$.shipments[0].receivedAt").value("2026-11-30T01:00:00Z"))
				.andExpect(jsonPath("$.history.length()").value(2))
				.andExpect(jsonPath("$.history[1].action").value("SHIP"))
				.andExpect(jsonPath("$.history[1].fromStatus").value("REQUESTED"))
				.andExpect(jsonPath("$.history[1].actorType").value("LIBRARIAN"));
	}

	@Test
	@DisplayName("할 수 있는 행동은 행동 이름의 배열로 나온다")
	void availableActions() throws Exception {
		// given
		StaffLoanRequestDetail base = arrivedDetail();
		given(loanRequestQueryService.staffDetail(7L, LIBRARIAN)).willReturn(new StaffLoanRequestDetail(
				base.loanRequestId(), base.requestNo(), base.status(), ActorRelation.BORROWING_LIBRARIAN,
				List.of(LoanRequestAction.CHECK_OUT, LoanRequestAction.EXPIRE_PICKUP),
				new StaffLoanRequestDetail.PatronInfo(20L, "조수호", "MA000001", false),
				true, List.of(new StaffLoanRequestDetail.FamilyReceiver(21L, "조수진", "정독도서관", true),
						new StaffLoanRequestDetail.FamilyReceiver(22L, "조수민", "요청도서관", false)),
				base.book(), base.item(), base.lendingLibrary(), base.borrowingLibrary(), base.requestedAt(),
				base.pickupDueDate(), base.loan(), base.shipments(), base.cancellation(), base.history()));

		// when, then
		mockMvc.perform(get("/api/staff/loan-requests/7").header("X-User-Id", "30"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.availableActions.length()").value(2))
				.andExpect(jsonPath("$.availableActions[0]").value("CHECK_OUT"))
				.andExpect(jsonPath("$.availableActions[1]").value("EXPIRE_PICKUP"))
				.andExpect(jsonPath("$.patron.patronId").value(20))
				.andExpect(jsonPath("$.requesterEligible").value(true))
				.andExpect(jsonPath("$.familyReceivers.length()").value(2))
				.andExpect(jsonPath("$.familyReceivers[0].patronId").value(21))
				.andExpect(jsonPath("$.familyReceivers[0].name").value("조수진"))
				.andExpect(jsonPath("$.familyReceivers[0].libraryName").value("정독도서관"))
				.andExpect(jsonPath("$.familyReceivers[0].eligible").value(true))
				.andExpect(jsonPath("$.familyReceivers[1].eligible").value(false))
				.andExpect(jsonPath("$.patron.name").value("조수호"))
				.andExpect(jsonPath("$.patron.cardNumber").value("MA000001"))
				.andExpect(jsonPath("$.patron.masked").value(false));
	}

	@Test
	@DisplayName("없거나 볼 수 없는 요청이면 404로 응답한다")
	void notFound() throws Exception {
		// given
		given(loanRequestQueryService.staffDetail(any(), any()))
				.willThrow(new NotFoundException(ErrorCode.LOAN_REQUEST_NOT_FOUND, "요청이 없습니다: 7"));

		// when, then
		mockMvc.perform(get("/api/staff/loan-requests/7").header("X-User-Id", "30"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("LOAN_REQUEST_NOT_FOUND"));
	}

	@Test
	@DisplayName("누가 요청했는지 알 수 없으면 401로 응답한다")
	void unauthenticated() throws Exception {
		mockMvc.perform(get("/api/staff/loan-requests/7"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
		verifyNoInteractions(loanRequestQueryService);
	}

	private static StaffLoanRequestSummary summary(long id, LoanRequestStatus status) {
		return new StaffLoanRequestSummary(id, "LR-20261130-00000" + id, status, "합성 도서 0" + id, "SMP-MB-0" + id,
				"813.7-합0" + id, "조*호", "제공도서관", "요청도서관", T0, null);
	}

	@Test
	@DisplayName("목록은 어느 쪽인지와 상태, 쪽 번호와 쪽 크기를 서비스에 넘기고, 항목과 쪽 정보를 돌려준다")
	void list() throws Exception {
		// given
		given(loanRequestQueryService.staffList(
				new StaffLoanRequestSearch(StaffRequestSide.LENDING, LoanRequestStatus.REQUESTED, null), 1, 2, LIBRARIAN))
				.willReturn(new PageImpl<>(List.of(summary(3, LoanRequestStatus.REQUESTED)), PageRequest.of(1, 2), 3));

		// when, then
		mockMvc.perform(get("/api/staff/loan-requests?side=LENDING&status=REQUESTED&page=1&size=2")
						.header("X-User-Id", "30"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(1))
				.andExpect(jsonPath("$.items[0].loanRequestId").value(3))
				.andExpect(jsonPath("$.items[0].status").value("REQUESTED"))
				.andExpect(jsonPath("$.items[0].barcode").value("SMP-MB-03"))
				.andExpect(jsonPath("$.items[0].callNumber").value("813.7-합03"))
				.andExpect(jsonPath("$.items[0].patronName").value("조*호"))
				.andExpect(jsonPath("$.page").value(1))
				.andExpect(jsonPath("$.size").value(2))
				.andExpect(jsonPath("$.totalElements").value(3))
				.andExpect(jsonPath("$.totalPages").value(2))
				.andExpect(jsonPath("$.hasNext").value(false));
	}

	@Test
	@DisplayName("요청 번호로 찾을 때는 번호만 넘기고, 쪽은 첫 쪽 20건이 기본이다")
	void listByRequestNo() throws Exception {
		// given
		given(loanRequestQueryService.staffList(
				new StaffLoanRequestSearch(null, null, "LR-20261130-000001"), 0, 20, LIBRARIAN))
				.willReturn(new PageImpl<>(List.of(summary(1, LoanRequestStatus.ON_LOAN)), PageRequest.of(0, 20), 1));

		// when, then
		mockMvc.perform(get("/api/staff/loan-requests?requestNo=LR-20261130-000001").header("X-User-Id", "30"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items[0].requestNo").value("LR-20261130-000001"))
				.andExpect(jsonPath("$.totalElements").value(1));
	}

	@Test
	@DisplayName("어느 쪽 목록인지도 요청 번호도 없으면 400으로 응답한다")
	void listWithoutCondition() throws Exception {
		// given
		given(loanRequestQueryService.staffList(any(), any(Integer.class), any(Integer.class), any()))
				.willThrow(new InvalidInputException("어느 쪽 목록인지(side)나 요청 번호(requestNo) 중 하나는 있어야 합니다"));

		// when, then
		mockMvc.perform(get("/api/staff/loan-requests").header("X-User-Id", "30"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
	}

	@ParameterizedTest
	@ValueSource(strings = {"side=SENDING", "side=LENDING&status=DONE", "side=LENDING&size=0", "side=LENDING&size=101",
			"side=LENDING&page=-1"})
	@DisplayName("없는 쪽 이름이나 상태 이름, 범위를 벗어난 쪽 번호와 쪽 크기는 400으로 응답하고 서비스를 부르지 않는다")
	void listInvalidParams(String query) throws Exception {
		mockMvc.perform(get("/api/staff/loan-requests?" + query).header("X-User-Id", "30"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
		verifyNoInteractions(loanRequestQueryService);
	}
}
