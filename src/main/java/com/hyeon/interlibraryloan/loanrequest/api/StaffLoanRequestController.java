package com.hyeon.interlibraryloan.loanrequest.api;

import com.hyeon.interlibraryloan.common.vo.Actor;
import com.hyeon.interlibraryloan.common.web.CurrentActor;
import com.hyeon.interlibraryloan.loanrequest.api.dto.CheckOutLoanRequest;
import com.hyeon.interlibraryloan.loanrequest.api.dto.MarkUnfulfillableRequest;
import com.hyeon.interlibraryloan.loanrequest.api.dto.ShipLoanRequest;
import com.hyeon.interlibraryloan.loanrequest.api.dto.StaffCancelLoanRequest;
import com.hyeon.interlibraryloan.loanrequest.application.CancelLoanCommand;
import com.hyeon.interlibraryloan.loanrequest.application.CheckOutLoanCommand;
import com.hyeon.interlibraryloan.loanrequest.application.LoanRequestCancelService;
import com.hyeon.interlibraryloan.loanrequest.application.LoanRequestPickupService;
import com.hyeon.interlibraryloan.loanrequest.application.LoanRequestShipmentService;
import com.hyeon.interlibraryloan.loanrequest.application.MarkUnfulfillableCommand;
import com.hyeon.interlibraryloan.loanrequest.application.ShipLoanCommand;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 사서용 상호대차 API. 행동 하나에 주소 하나를 둔다. 상태 값을 직접 바꾸는 주소는 없다.
 * <p>
 * 주소는 요청관 사서와 제공관 사서가 같이 쓴다. 이 요청에서 어느 쪽 사서인지,
 * 그래서 이 행동을 할 수 있는지는 서비스와 상태머신이 판단한다.
 * 성공하면 모두 본문 없이 204로 응답한다.
 */
@Tag(name = "사서 상호대차")
@RestController
@RequestMapping("/api/staff/loan-requests/{loanRequestId}")
@RequiredArgsConstructor
public class StaffLoanRequestController {

	private final LoanRequestShipmentService shipmentService;
	private final LoanRequestCancelService cancelService;
	private final LoanRequestPickupService pickupService;

	@Operation(summary = "발송", description = "제공관 사서가 책을 요청관으로 보낸다. 본문은 없어도 된다.")
	@PostMapping("/ship")
	public ResponseEntity<Void> ship(@PathVariable Long loanRequestId,
			@Valid @RequestBody(required = false) ShipLoanRequest request, @CurrentActor Actor actor) {
		ShipLoanRequest input = request == null ? ShipLoanRequest.empty() : request;
		shipmentService.ship(new ShipLoanCommand(loanRequestId, input.trackingNo(), input.conditionNote()), actor);
		return ResponseEntity.noContent().build();
	}

	@Operation(summary = "발송 불가 확인", description = "제공관 사서가 책을 보낼 수 없음을 확인한다. 요청은 이용자의 취소를 기다린다.")
	@PostMapping("/mark-unfulfillable")
	public ResponseEntity<Void> markUnfulfillable(@PathVariable Long loanRequestId,
			@Valid @RequestBody MarkUnfulfillableRequest request, @CurrentActor Actor actor) {
		cancelService.markUnfulfillable(
				new MarkUnfulfillableCommand(loanRequestId, request.reason(), request.memo()), actor);
		return ResponseEntity.noContent().build();
	}

	@Operation(summary = "발송 재개", description = "발송 불가로 확인했던 책을 다시 찾았을 때 제공관 사서가 발송 대기로 되돌린다.")
	@PostMapping("/resume")
	public ResponseEntity<Void> resume(@PathVariable Long loanRequestId, @CurrentActor Actor actor) {
		cancelService.resume(loanRequestId, actor);
		return ResponseEntity.noContent().build();
	}

	@Operation(summary = "취소",
			description = "발송 전 요청을 취소한다. 발송 불가 확인 뒤라면 그때 기록한 사유로 취소하므로 본문이 없어도 된다.")
	@PostMapping("/cancel")
	public ResponseEntity<Void> cancel(@PathVariable Long loanRequestId,
			@Valid @RequestBody(required = false) StaffCancelLoanRequest request, @CurrentActor Actor actor) {
		StaffCancelLoanRequest input = request == null ? StaffCancelLoanRequest.empty() : request;
		cancelService.cancel(new CancelLoanCommand(loanRequestId, input.reason(), input.memo()), actor);
		return ResponseEntity.noContent().build();
	}

	@Operation(summary = "도착 확인", description = "요청관 사서가 책을 받았다. 이때 수령 기한이 정해진다.")
	@PostMapping("/arrive")
	public ResponseEntity<Void> arrive(@PathVariable Long loanRequestId, @CurrentActor Actor actor) {
		shipmentService.arrive(loanRequestId, actor);
		return ResponseEntity.noContent().build();
	}

	@Operation(summary = "대출 처리", description = "요청관 사서가 도착한 책을 신청자 본인이나 가족에게 내준다. 이때 반납예정일이 정해진다.")
	@PostMapping("/check-out")
	public ResponseEntity<Void> checkOut(@PathVariable Long loanRequestId,
			@Valid @RequestBody CheckOutLoanRequest request, @CurrentActor Actor actor) {
		pickupService.checkOut(new CheckOutLoanCommand(loanRequestId, request.receiverPatronId()), actor);
		return ResponseEntity.noContent().build();
	}
}
