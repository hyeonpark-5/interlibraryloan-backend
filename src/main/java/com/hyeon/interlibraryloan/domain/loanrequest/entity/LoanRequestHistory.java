package com.hyeon.interlibraryloan.domain.loanrequest.entity;

import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.member.entity.AppUser;
import com.hyeon.interlibraryloan.global.common.ActorType;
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
import java.time.Instant;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 상태 이력. 상태가 바뀔 때마다 한 행씩 추가만 하고 고치지 않는다 (BR-18).
 * 그래서 값을 바꾸는 메서드가 없다.
 */
@Getter
@Entity
@Table(name = "loan_request_history")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LoanRequestHistory {

	@Id
	@GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "loan_request_history_seq")
	@SequenceGenerator(name = "loan_request_history_seq", sequenceName = "loan_request_history_seq", allocationSize = 50)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "loan_request_id", nullable = false)
	private LoanRequest loanRequest;

	/** 신청 행에는 없다 */
	@Enumerated(EnumType.STRING)
	@Column(name = "from_status", length = 20)
	private LoanRequestStatus fromStatus;

	@Enumerated(EnumType.STRING)
	@Column(name = "to_status", nullable = false, length = 20)
	private LoanRequestStatus toStatus;

	@Enumerated(EnumType.STRING)
	@Column(name = "action", nullable = false, length = 30)
	private LoanRequestAction action;

	@Enumerated(EnumType.STRING)
	@Column(name = "actor_type", nullable = false, length = 20)
	private ActorType actorType;

	/** 행동한 계정. 시스템이면 없다 */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "actor_user_id")
	private AppUser actorUser;

	@Column(name = "note", length = 500)
	private String note;

	@Column(name = "occurred_at", nullable = false)
	private Instant occurredAt;

	private LoanRequestHistory(LoanRequest loanRequest, LoanRequestStatus fromStatus, LoanRequestStatus toStatus,
			LoanRequestAction action, ActorType actorType, AppUser actorUser, String note, Instant occurredAt) {
		this.loanRequest = Objects.requireNonNull(loanRequest, "loanRequest");
		this.toStatus = Objects.requireNonNull(toStatus, "toStatus");
		this.action = Objects.requireNonNull(action, "action");
		this.actorType = Objects.requireNonNull(actorType, "actorType");
		this.occurredAt = Objects.requireNonNull(occurredAt, "occurredAt");
		if ((action == LoanRequestAction.REQUEST) != (fromStatus == null)) {
			throw new IllegalArgumentException("신청 이력만 이전 상태가 없습니다");
		}
		if ((actorType == ActorType.SYSTEM) != (actorUser == null)) {
			throw new IllegalArgumentException("시스템이 한 행동만 행위자 계정이 없습니다");
		}
		this.fromStatus = fromStatus;
		this.actorUser = actorUser;
		this.note = note;
	}

	/**
	 * @param fromStatus 신청이면 null
	 * @param actorUser  시스템이면 null
	 */
	public static LoanRequestHistory record(LoanRequest loanRequest, LoanRequestStatus fromStatus,
			LoanRequestStatus toStatus, LoanRequestAction action, ActorType actorType, AppUser actorUser,
			String note, Instant occurredAt) {
		return new LoanRequestHistory(loanRequest, fromStatus, toStatus, action, actorType, actorUser, note,
				occurredAt);
	}
}
