package com.hyeon.interlibraryloan.loanrequest.domain.entity;

import com.hyeon.interlibraryloan.book.domain.entity.BibRecord;
import com.hyeon.interlibraryloan.book.domain.entity.Item;
import com.hyeon.interlibraryloan.common.entity.BaseTimeEntity;
import com.hyeon.interlibraryloan.library.domain.entity.Library;
import com.hyeon.interlibraryloan.loanrequest.domain.exception.LoanRequestTransitionException;
import com.hyeon.interlibraryloan.loanrequest.domain.exception.LoanRequestTransitionException.Rejection;
import com.hyeon.interlibraryloan.loanrequest.domain.policy.LoanRequestStateMachine;
import com.hyeon.interlibraryloan.loanrequest.domain.type.ActorRelation;
import com.hyeon.interlibraryloan.loanrequest.domain.type.CancelReasonCode;
import com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestAction;
import com.hyeon.interlibraryloan.loanrequest.domain.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.member.domain.entity.Patron;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 상호대차 요청. 신청부터 완료 또는 종료까지 이어지는 한 건이다.
 * <p>
 * 상태는 상태머신을 거치는 행동 메서드로만 바뀐다. 상태머신이 거부하면 예외가 나고 상태는 그대로다.
 */
@Getter
@Entity
@Table(name = "loan_request")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LoanRequest extends BaseTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "loan_request_seq")
	@SequenceGenerator(name = "loan_request_seq", sequenceName = "loan_request_seq", allocationSize = 50)
	private Long id;

	/** 사람이 읽는 요청 번호 */
	@Column(name = "request_no", nullable = false, length = 20)
	private String requestNo;

	/** 신청자이자 대출 책임자 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "patron_id", nullable = false)
	private Patron patron;

	/** 요청관. 신청 시점의 이용자 소속 도서관 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "borrowing_library_id", nullable = false)
	private Library borrowingLibrary;

	/** 제공관. 배정 자료의 도서관 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "lending_library_id", nullable = false)
	private Library lendingLibrary;

	/** 신청한 서지. 배정 자료의 서지 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "bib_record_id", nullable = false)
	private BibRecord bibRecord;

	/** 배정 자료 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "item_id", nullable = false)
	private Item item;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 20)
	private LoanRequestStatus status;

	/** 수령 기한. 도착할 때 정해진다 */
	@Column(name = "pickup_due_date")
	private LocalDate pickupDueDate;

	@Version
	@Column(name = "version", nullable = false)
	private Long version;

	private LoanRequest(String requestNo, Patron patron, Item item) {
		this.requestNo = Objects.requireNonNull(requestNo, "requestNo");
		this.patron = Objects.requireNonNull(patron, "patron");
		this.item = Objects.requireNonNull(item, "item");
		this.borrowingLibrary = patron.getLibrary();
		this.lendingLibrary = item.getLibrary();
		this.bibRecord = item.getBibRecord();
		if (Objects.equals(borrowingLibrary.getId(), lendingLibrary.getId())) {
			throw new IllegalArgumentException("자기 도서관의 자료는 상호대차로 신청할 수 없습니다");
		}
		this.status = LoanRequestStatus.REQUESTED;
	}

	/**
	 * 신청으로 요청을 만든다. 요청관은 이용자 소속 도서관, 제공관과 서지는 배정 자료에서 정해진다.
	 * 사전 차단 검사와 자료 배정은 신청 서비스가 먼저 한다.
	 */
	public static LoanRequest create(String requestNo, Patron patron, Item item) {
		return new LoanRequest(requestNo, patron, item);
	}

	/**
	 * 발송 불가 확인. 제공관 사서가 서가에 없거나 훼손된 것을 확인했다. 요청은 이용자의 취소를 기다린다.
	 *
	 * @throws LoanRequestTransitionException 지금 상태나 이 관계, 이 사유로는 할 수 없는 경우. 이때 상태는 바뀌지 않는다
	 */
	public void markUnfulfillable(CancelReasonCode reason, ActorRelation relation) {
		this.status = LoanRequestStateMachine.markUnfulfillable(status, reason, relation);
	}

	/**
	 * 발송. 제공관 사서가 책을 요청관으로 보냈다.
	 *
	 * @throws LoanRequestTransitionException 발송 대기 상태가 아니거나 제공관 사서가 아닌 경우. 이때 상태는 바뀌지 않는다
	 */
	public void ship(ActorRelation relation) {
		this.status = LoanRequestStateMachine.transit(status, LoanRequestAction.SHIP, relation);
	}

	/**
	 * 도착 확인. 요청관 사서가 책을 받았다. 수령 기한은 이때 정해지고 이후 바뀌지 않는다.
	 *
	 * @param pickupDueDate 이용자가 찾아가야 하는 마지막 날. 도착 시점의 정책과 달력으로 계산한 값
	 * @throws LoanRequestTransitionException 발송된 상태가 아니거나 요청관 사서가 아닌 경우. 이때 상태는 바뀌지 않는다
	 */
	public void arrive(ActorRelation relation, LocalDate pickupDueDate) {
		Objects.requireNonNull(pickupDueDate, "pickupDueDate");
		this.status = LoanRequestStateMachine.transit(status, LoanRequestAction.ARRIVE, relation);
		this.pickupDueDate = pickupDueDate;
	}

	/**
	 * 대출 처리. 요청관 사서가 도착한 책을 이용자에게 내줬다.
	 *
	 * @param receiver 책을 받는 사람이 이 요청에서 어느 쪽인지. 신청자 본인이나 가족이어야 한다 (BR-16)
	 * @throws LoanRequestTransitionException 도착한 상태가 아니거나, 요청관 사서가 아니거나, 받을 수 없는 사람인 경우.
	 *                                        이때 상태는 바뀌지 않는다
	 */
	public void checkOut(ActorRelation relation, ActorRelation receiver) {
		this.status = LoanRequestStateMachine.checkOut(status, relation, receiver);
	}

	/**
	 * 미수령 처리. 수령 기한이 지나도록 찾아가지 않았다. 수령 기한 당일까지는 처리할 수 없다.
	 *
	 * @throws LoanRequestTransitionException 도착한 상태가 아니거나, 시스템이나 요청관 사서가 아니거나,
	 *                                        수령 기한이 아직 지나지 않은 경우. 이때 상태는 바뀌지 않는다
	 */
	public void expirePickup(ActorRelation relation, LocalDate today) {
		Objects.requireNonNull(today, "today");
		LoanRequestStatus next = LoanRequestStateMachine.transit(status, LoanRequestAction.EXPIRE_PICKUP, relation);
		if (!isPickupDeadlinePassed(today)) {
			throw new LoanRequestTransitionException(Rejection.PICKUP_DEADLINE_NOT_PASSED,
					"수령 기한(" + pickupDueDate + ")이 지나야 미수령으로 처리할 수 있습니다");
		}
		this.status = next;
	}

	/** 수령 기한이 지났는가. 수령 기한 당일까지는 지나지 않은 것이다. 아직 도착하지 않았으면 기한이 없다 */
	public boolean isPickupDeadlinePassed(LocalDate today) {
		Objects.requireNonNull(today, "today");
		return pickupDueDate != null && today.isAfter(pickupDueDate);
	}

	/**
	 * 반납. 참여 도서관 어디서나 받는다. 제공관에서 받으면 회송 없이 바로 완료되고, 다른 곳이면 회송을 기다린다.
	 * 부록이 딸린 책은 부록이 함께 돌아온 것을 확인해야 받을 수 있다.
	 *
	 * @param accessoryConfirmed 사서가 부록이 함께 돌아온 것을 확인했는가. 부록이 없는 책이면 보지 않는다
	 * @throws LoanRequestTransitionException 대출 중이 아니거나, 반납받을 수 없는 관계이거나, 부록을 확인하지 않은 경우.
	 *                                        이때 상태는 바뀌지 않는다
	 */
	public void checkIn(ActorRelation relation, boolean accessoryConfirmed) {
		LoanRequestStatus next = LoanRequestStateMachine.checkIn(status, relation);
		if (item.hasAccessory() && !accessoryConfirmed) {
			throw new LoanRequestTransitionException(Rejection.ACCESSORY_NOT_CONFIRMED,
					"부록(" + item.getAccessoryNote() + ")이 함께 돌아왔는지 확인해야 반납받을 수 있습니다");
		}
		this.status = next;
	}

	/**
	 * 분실 처리. 대출 중인 책을 잃어버렸다.
	 *
	 * @throws LoanRequestTransitionException 대출 중이 아니거나 요청관 사서가 아닌 경우. 이때 상태는 바뀌지 않는다
	 */
	public void reportLost(ActorRelation relation) {
		this.status = LoanRequestStateMachine.transit(status, LoanRequestAction.REPORT_LOST, relation);
	}

	/**
	 * 회송. 책을 가진 도서관이 제공관으로 돌려보냈다.
	 * 반납된 책은 반납받은 도서관 사서가, 찾아가지 않은 책은 요청관 사서가 보낸다.
	 *
	 * @throws LoanRequestTransitionException 반납됨이나 미수령 상태가 아니거나, 책을 가진 도서관의 사서가 아닌 경우.
	 *                                        이때 상태는 바뀌지 않는다
	 */
	public void returnShip(ActorRelation relation) {
		this.status = LoanRequestStateMachine.transit(status, LoanRequestAction.RETURN_SHIP, relation);
	}

	/**
	 * 완료. 제공관 사서가 돌아온 책을 받아 검수했다. 요청이 끝난다.
	 *
	 * @throws LoanRequestTransitionException 회송된 상태가 아니거나 제공관 사서가 아닌 경우. 이때 상태는 바뀌지 않는다
	 */
	public void complete(ActorRelation relation) {
		this.status = LoanRequestStateMachine.transit(status, LoanRequestAction.COMPLETE, relation);
	}

	/**
	 * 발송 재개. 발송 불가로 확인했던 책을 다시 찾아 발송 대기로 되돌린다.
	 *
	 * @throws LoanRequestTransitionException 발송 불가 확인 상태가 아니거나 제공관 사서가 아닌 경우. 이때 상태는 바뀌지 않는다
	 */
	public void resume(ActorRelation relation) {
		this.status = LoanRequestStateMachine.transit(status, LoanRequestAction.RESUME, relation);
	}

	/**
	 * 취소. 발송 불가 확인 뒤라면 그때 기록한 사유를 넘긴다.
	 *
	 * @throws LoanRequestTransitionException 지금 상태나 이 관계, 이 사유로는 할 수 없는 경우. 이때 상태는 바뀌지 않는다
	 */
	public void cancel(CancelReasonCode reason, ActorRelation relation) {
		this.status = LoanRequestStateMachine.cancel(status, reason, relation);
	}
}
