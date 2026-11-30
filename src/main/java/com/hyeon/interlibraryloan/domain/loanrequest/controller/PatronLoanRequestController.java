package com.hyeon.interlibraryloan.domain.loanrequest.controller;

import com.hyeon.interlibraryloan.domain.loanrequest.dto.request.RequestLoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.PatronLoanRequestDetail;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.PatronLoanRequestSummary;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.RequestLoanResponse;
import com.hyeon.interlibraryloan.domain.loanrequest.service.LoanRequestCancelService;
import com.hyeon.interlibraryloan.domain.loanrequest.service.LoanRequestQueryService;
import com.hyeon.interlibraryloan.domain.loanrequest.service.LoanRequestService;
import com.hyeon.interlibraryloan.domain.loanrequest.service.RequestedLoan;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CancelLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.RequestLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.type.CancelReasonCode;
import com.hyeon.interlibraryloan.domain.loanrequest.type.PatronRequestScope;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.CurrentActor;
import com.hyeon.interlibraryloan.global.common.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 이용자용 상호대차 API. 신청, 취소, 내 신청 조회.
 * <p>
 * 컨트롤러는 입력을 명령으로 옮기고 결과를 응답으로 옮기기만 한다.
 * 누가 할 수 있는지와 지금 할 수 있는지는 서비스와 상태머신이 판단한다.
 */
@Tag(name = "이용자 상호대차")
@RestController
@RequestMapping("/api/patron/loan-requests")
@RequiredArgsConstructor
public class PatronLoanRequestController {

	private final LoanRequestService loanRequestService;
	private final LoanRequestCancelService loanRequestCancelService;
	private final LoanRequestQueryService loanRequestQueryService;

	@Operation(summary = "신청", description = "고른 자료 한 권을 상호대차로 신청한다. 사전 차단에 걸리면 422와 걸린 이유를 모두 돌려준다.")
	@PostMapping
	public ResponseEntity<RequestLoanResponse> request(@Valid @RequestBody RequestLoanRequest request,
			@CurrentActor Actor actor) {
		RequestedLoan requested = loanRequestService.request(new RequestLoanCommand(request.itemId()), actor);
		URI location = URI.create("/api/patron/loan-requests/" + requested.loanRequestId());
		return ResponseEntity.created(location).body(RequestLoanResponse.from(requested));
	}

	/**
	 * 이용자가 고를 수 있는 취소 사유는 이용자 취소 하나뿐이라 입력으로 받지 않는다.
	 * 발송 불가 확인 뒤의 취소는 서비스가 그때 기록한 사유로 처리한다.
	 */
	@Operation(summary = "취소", description = "발송 전이거나 발송 불가로 확인된 내 신청을 취소한다.")
	@PostMapping("/{loanRequestId}/cancel")
	public ResponseEntity<Void> cancel(@PathVariable Long loanRequestId, @CurrentActor Actor actor) {
		loanRequestCancelService.cancel(
				new CancelLoanCommand(loanRequestId, CancelReasonCode.PATRON_CANCEL, null), actor);
		return ResponseEntity.noContent().build();
	}

	@Operation(summary = "내 신청 목록", description = "최근에 신청한 것부터 보여준다. scope로 진행 중인 것과 지난 것을 나눠 볼 수 있다.")
	@GetMapping
	public PageResponse<PatronLoanRequestSummary> list(
			@RequestParam(defaultValue = "ALL") PatronRequestScope scope,
			@RequestParam(defaultValue = "0") @Min(value = 0, message = "쪽 번호는 0부터입니다") int page,
			@RequestParam(defaultValue = "20") @Min(value = 1, message = "한 쪽은 1건부터입니다")
			@Max(value = 100, message = "한 쪽은 100건까지입니다") int size,
			@CurrentActor Actor actor) {
		return PageResponse.from(loanRequestQueryService.patronList(scope, page, size, actor));
	}

	@Operation(summary = "내 신청 상세", description = "내부 상태 대신 이용자 표시 단계를 돌려준다. 남의 신청은 없는 것으로 응답한다.")
	@GetMapping("/{loanRequestId}")
	public PatronLoanRequestDetail detail(@PathVariable Long loanRequestId, @CurrentActor Actor actor) {
		return loanRequestQueryService.patronDetail(loanRequestId, actor);
	}
}
