package com.hyeon.interlibraryloan.domain.loanrequest.controller;

import com.hyeon.interlibraryloan.domain.loanrequest.dto.request.CheckInLoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.request.CheckOutLoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.request.CompleteLoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.request.MarkUnfulfillableRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.request.ReportLostRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.request.ReturnShipLoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.request.ShipLoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.request.StaffCancelLoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.service.LoanRequestCancelService;
import com.hyeon.interlibraryloan.domain.loanrequest.service.LoanRequestPickupService;
import com.hyeon.interlibraryloan.domain.loanrequest.service.LoanRequestReturnService;
import com.hyeon.interlibraryloan.domain.loanrequest.service.LoanRequestShipmentService;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CancelLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CheckInLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CheckOutLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.CompleteLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.MarkUnfulfillableCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.ReturnShipLoanCommand;
import com.hyeon.interlibraryloan.domain.loanrequest.service.command.ShipLoanCommand;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.CurrentActor;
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
	private final LoanRequestReturnService returnService;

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

	@Operation(summary = "미수령 처리", description = "수령 기한이 지나도록 찾아가지 않은 요청을 요청관 사서가 미수령으로 바꾼다.")
	@PostMapping("/expire-pickup")
	public ResponseEntity<Void> expirePickup(@PathVariable Long loanRequestId, @CurrentActor Actor actor) {
		pickupService.expirePickup(loanRequestId, actor);
		return ResponseEntity.noContent().build();
	}

	@Operation(summary = "반납",
			description = "참여 도서관 어디서나 반납받는다. 제공관에서 받으면 검수 결과가 필요하고 바로 완료된다. 본문은 없어도 된다.")
	@PostMapping("/check-in")
	public ResponseEntity<Void> checkIn(@PathVariable Long loanRequestId,
			@Valid @RequestBody(required = false) CheckInLoanRequest request, @CurrentActor Actor actor) {
		CheckInLoanRequest input = request == null ? CheckInLoanRequest.empty() : request;
		returnService.checkIn(
				new CheckInLoanCommand(loanRequestId, input.isAccessoryConfirmed(), input.inspection()), actor);
		return ResponseEntity.noContent().build();
	}

	@Operation(summary = "분실 처리", description = "요청관 사서가 대출 중인 책을 분실로 처리한다. 본문은 없어도 된다.")
	@PostMapping("/report-lost")
	public ResponseEntity<Void> reportLost(@PathVariable Long loanRequestId,
			@Valid @RequestBody(required = false) ReportLostRequest request, @CurrentActor Actor actor) {
		ReportLostRequest input = request == null ? ReportLostRequest.empty() : request;
		returnService.reportLost(loanRequestId, input.note(), actor);
		return ResponseEntity.noContent().build();
	}

	@Operation(summary = "회송", description = "책을 가진 도서관의 사서가 제공관으로 돌려보낸다. 본문은 없어도 된다.")
	@PostMapping("/return-ship")
	public ResponseEntity<Void> returnShip(@PathVariable Long loanRequestId,
			@Valid @RequestBody(required = false) ReturnShipLoanRequest request, @CurrentActor Actor actor) {
		ReturnShipLoanRequest input = request == null ? ReturnShipLoanRequest.empty() : request;
		returnService.returnShip(
				new ReturnShipLoanCommand(loanRequestId, input.trackingNo(), input.conditionNote()), actor);
		return ResponseEntity.noContent().build();
	}

	@Operation(summary = "완료", description = "제공관 사서가 돌아온 책을 받아 검수한다. 요청이 끝난다.")
	@PostMapping("/complete")
	public ResponseEntity<Void> complete(@PathVariable Long loanRequestId,
			@Valid @RequestBody CompleteLoanRequest request, @CurrentActor Actor actor) {
		returnService.complete(new CompleteLoanCommand(loanRequestId, request.inspection()), actor);
		return ResponseEntity.noContent().build();
	}
}
