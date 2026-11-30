package com.hyeon.interlibraryloan.loanrequest.api;

import com.hyeon.interlibraryloan.common.vo.Actor;
import com.hyeon.interlibraryloan.common.web.CurrentActor;
import com.hyeon.interlibraryloan.loanrequest.api.dto.RequestLoanRequest;
import com.hyeon.interlibraryloan.loanrequest.api.dto.RequestLoanResponse;
import com.hyeon.interlibraryloan.loanrequest.application.CancelLoanCommand;
import com.hyeon.interlibraryloan.loanrequest.application.LoanRequestCancelService;
import com.hyeon.interlibraryloan.loanrequest.application.LoanRequestService;
import com.hyeon.interlibraryloan.loanrequest.application.RequestLoanCommand;
import com.hyeon.interlibraryloan.loanrequest.application.RequestedLoan;
import com.hyeon.interlibraryloan.loanrequest.domain.type.CancelReasonCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 이용자용 상호대차 API. 신청과 취소.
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
}
