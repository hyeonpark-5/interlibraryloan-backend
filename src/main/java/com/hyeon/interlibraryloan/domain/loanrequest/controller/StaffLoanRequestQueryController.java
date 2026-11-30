package com.hyeon.interlibraryloan.domain.loanrequest.controller;

import com.hyeon.interlibraryloan.domain.loanrequest.dto.request.StaffLoanRequestSearch;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.StaffLoanRequestDetail;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.StaffLoanRequestSummary;
import com.hyeon.interlibraryloan.domain.loanrequest.service.LoanRequestQueryService;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.CurrentActor;
import com.hyeon.interlibraryloan.global.common.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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

	@Operation(summary = "목록", description = """
			우리 도서관의 요청을 먼저 들어온 것부터 보여준다. \
			side로 제공관으로서 볼지 요청관으로서 볼지 고르고 status로 거른다. \
			requestNo를 주면 그 번호의 요청만 찾는다. 요청관도 제공관도 아닌 도서관에서 반납받을 때 쓴다.""")
	@GetMapping
	public PageResponse<StaffLoanRequestSummary> list(
			StaffLoanRequestSearch search,
			@RequestParam(defaultValue = "0") @Min(value = 0, message = "쪽 번호는 0부터입니다") int page,
			@RequestParam(defaultValue = "20") @Min(value = 1, message = "한 쪽은 1건부터입니다")
			@Max(value = 100, message = "한 쪽은 100건까지입니다") int size,
			@CurrentActor Actor actor) {
		return PageResponse.from(loanRequestQueryService.staffList(search, page, size, actor));
	}

	@Operation(summary = "상세",
			description = "지금 이 사서가 할 수 있는 행동 목록을 함께 돌려준다. 요청관 사서가 아니면 이용자 이름을 가린다.")
	@GetMapping("/{loanRequestId}")
	public StaffLoanRequestDetail detail(@PathVariable Long loanRequestId, @CurrentActor Actor actor) {
		return loanRequestQueryService.staffDetail(loanRequestId, actor);
	}
}
