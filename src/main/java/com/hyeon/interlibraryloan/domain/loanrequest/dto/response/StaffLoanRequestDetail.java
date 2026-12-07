package com.hyeon.interlibraryloan.domain.loanrequest.dto.response;

import com.hyeon.interlibraryloan.domain.book.type.ItemStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.type.ActorRelation;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.type.ShipmentDirection;
import com.hyeon.interlibraryloan.global.common.ActorType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * 사서가 보는 요청 한 건.
 *
 * @param relation         보는 사서가 이 요청에서 어느 쪽인지
 * @param availableActions 그 사서가 지금 할 수 있는 행동. 화면의 버튼 목록이다
 * @param requesterEligible 신청자가 지금 책을 받을 수 있는가. 이용 제한 중이면 본인도 가족도 받을 수 없다.
 *                          요청관 사서에게만 보여주고, 그 밖에는 null
 * @param familyReceivers  신청자 대신 책을 받을 수 있는 가족. 요청관 사서에게만 보여주고, 그 밖에는 빈 목록이다
 * @param pickupDueDate    수령 기한. 도착한 뒤에 있다
 * @param loan             대출 기록. 대출하기 전에는 없다
 * @param cancellation     발송 불가 확인이나 취소의 사유. 없으면 null
 * @param history          상태 이력. 일어난 순서대로
 */
public record StaffLoanRequestDetail(Long loanRequestId, String requestNo, LoanRequestStatus status,
		ActorRelation relation, List<LoanRequestAction> availableActions, PatronInfo patron,
		Boolean requesterEligible, List<FamilyReceiver> familyReceivers, Book book, ItemInfo item,
		LibraryInfo lendingLibrary, LibraryInfo borrowingLibrary, Instant requestedAt, LocalDate pickupDueDate,
		LoanInfo loan, List<ShipmentInfo> shipments, CancellationInfo cancellation, List<HistoryRow> history) {

	/**
	 * 신청한 이용자. 요청관 사서에게만 이름과 회원번호를 그대로 보여준다.
	 *
	 * @param patronId   이용자 id. 대출 처리에서 책을 받는 사람으로 넣는 값이다. 요청관 사서가 아니면 null
	 * @param name       요청관 사서가 아니면 가운데를 가린 이름
	 * @param cardNumber 요청관 사서가 아니면 null
	 * @param masked     이름을 가렸는가
	 */
	public record PatronInfo(Long patronId, String name, String cardNumber, boolean masked) {
	}

	/**
	 * 신청자와 가족으로 묶인 이용자. 대출 처리에서 책을 받는 사람으로 고를 수 있다.
	 * 요청관 사서는 책을 건네기 전에 신분을 확인해야 하므로 이름을 가리지 않는다.
	 *
	 * @param patronId 대출 처리에서 책을 받는 사람으로 넣는 값
	 * @param eligible 지금 대신 받을 수 있는가. 신청자가 이용 제한 중이거나, 이 가족이 탈퇴했거나 이용 제한 중이면 받을 수 없다
	 */
	public record FamilyReceiver(Long patronId, String name, String libraryName, boolean eligible) {
	}

	public record Book(String title, String volume, String author, String publisher, Short publishedYear,
			String isbn13) {
	}

	/**
	 * 배정 자료. 제공관 사서가 서가에서 책을 찾는 데 쓴다.
	 *
	 * @param accessoryNote 부록 설명. 부록이 없으면 null
	 */
	public record ItemInfo(Long itemId, String barcode, String callNumber, String shelfLocation,
			String accessoryNote, ItemStatus status) {
	}

	public record LibraryInfo(Long libraryId, String code, String name) {
	}

	/**
	 * @param receivedBy          책을 실제로 받아간 사람
	 * @param returnedLibraryName 반납받은 도서관. 아직 반납하지 않았으면 null
	 */
	public record LoanInfo(ReceiverInfo receivedBy, Instant checkedOutAt, LocalDate dueDate, Instant returnedAt,
			String returnedLibraryName) {
	}

	/**
	 * 책을 실제로 받아간 사람 (BR-16). 신청자 본인이거나 가족이다.
	 *
	 * @param name      요청관 사서가 아니면 가운데를 가린 이름
	 * @param requester 신청자 본인이 받았는가. false면 가족이 대신 받았다
	 * @param masked    이름을 가렸는가
	 */
	public record ReceiverInfo(String name, boolean requester, boolean masked) {
	}

	/** @param receivedAt 받은 시각. 아직 가는 중이면 null */
	public record ShipmentInfo(ShipmentDirection direction, String fromLibraryName, String toLibraryName,
			String trackingNo, String conditionNote, Instant shippedAt, Instant receivedAt) {
	}

	/** @param memo 도서관 간 메모. 사서에게만 보여준다 (BR-06) */
	public record CancellationInfo(String reasonCode, String reasonName, String memo, Instant recordedAt) {
	}

	/** @param fromStatus 신청 행에는 없다 */
	public record HistoryRow(LoanRequestAction action, LoanRequestStatus fromStatus, LoanRequestStatus toStatus,
			ActorType actorType, String note, Instant occurredAt) {
	}
}
