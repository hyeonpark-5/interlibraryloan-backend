package com.hyeon.interlibraryloan.domain.loanrequest.controller;

import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.StaffLoanRequestDetail;
import com.hyeon.interlibraryloan.domain.loanrequest.service.LoanRequestQueryService;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.CurrentActor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 사서용 상호대차 조회 API. 상태를 바꾸는 행동은 {@link StaffLoanRequestController}에 있다.
 */
@Tag(name = "사서 상호대차")
@RestController
@RequestMapping("/api/staff/loan-requests")
@RequiredArgsConstructor
public class StaffLoanRequestQueryController {

	private final LoanRequestQueryService loanRequestQueryService;

	@Operation(summary = "상세",
			description = "지금 이 사서가 할 수 있는 행동 목록을 함께 돌려준다. 요청관 사서가 아니면 이용자 이름을 가린다.")
	@GetMapping("/{loanRequestId}")
	public StaffLoanRequestDetail detail(@PathVariable Long loanRequestId, @CurrentActor Actor actor) {
		return loanRequestQueryService.staffDetail(loanRequestId, actor);
	}
}
