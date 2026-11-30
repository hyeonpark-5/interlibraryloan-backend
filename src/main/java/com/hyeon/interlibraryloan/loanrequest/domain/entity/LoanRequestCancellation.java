package com.hyeon.interlibraryloan.loanrequest.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * 취소 사유. 요청 id를 PK로 공유한다. 한 번 만들면 값을 바꾸지 않는다.
 * 발송 불가 확인을 되돌릴 때(발송 재개)만 행을 지운다.
 * <p>
 * 발송 불가 확인 때(제공관 사유) 또는 바로 취소할 때 생긴다. 발송 불가 확인 뒤의 취소는 이 사유를 그대로 쓴다.
 * 누가 언제 했는지는 상태 이력의 MARK_UNFULFILLABLE, CANCEL 행에 있다.
 */
@Getter
@Entity
@Table(name = "loan_request_cancellation")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LoanRequestCancellation {

	@Id
	@Column(name = "loan_request_id")
	private Long loanRequestId;

	@MapsId
	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "loan_request_id")
	private LoanRequest loanRequest;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "cancel_reason_code", nullable = false)
	private CancelReason cancelReason;

	/** 도서관 간 메모. 이용자에게 보내지 않는다 (BR-06) */
	@Column(name = "memo", length = 500)
	private String memo;

	@CreatedDate
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	private LoanRequestCancellation(LoanRequest loanRequest, CancelReason cancelReason, String memo) {
		this.loanRequest = Objects.requireNonNull(loanRequest, "loanRequest");
		this.cancelReason = Objects.requireNonNull(cancelReason, "cancelReason");
		if (cancelReason.isMemoRequired() && (memo == null || memo.isBlank())) {
			throw new IllegalArgumentException(cancelReason.getCode() + " 사유는 메모가 필요합니다");
		}
		this.memo = memo;
	}

	public static LoanRequestCancellation of(LoanRequest loanRequest, CancelReason cancelReason, String memo) {
		return new LoanRequestCancellation(loanRequest, cancelReason, memo);
	}
}
