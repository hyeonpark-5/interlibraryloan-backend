package com.hyeon.interlibraryloan.loanrequest.domain.entity;

import com.hyeon.interlibraryloan.common.entity.BaseTimeEntity;
import com.hyeon.interlibraryloan.library.domain.entity.Library;
import com.hyeon.interlibraryloan.member.domain.entity.Patron;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 대출. 이용자가 책을 받았을 때만 생기고 요청 id를 PK로 공유한다.
 * <p>
 * 연장이 없으므로(BR-10) 반납예정일을 바꾸는 메서드는 일부러 두지 않는다.
 * 대출 책임은 요청의 신청자에게 있고, 여기에는 실제로 받아간 사람을 따로 기록한다(BR-16).
 */
@Getter
@Entity
@Table(name = "loan")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Loan extends BaseTimeEntity {

	@Id
	@Column(name = "loan_request_id")
	private Long loanRequestId;

	@MapsId
	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "loan_request_id")
	private LoanRequest loanRequest;

	/** 실제로 받아간 사람. 신청자 본인이거나 가족 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "received_by_patron_id", nullable = false)
	private Patron receivedBy;

	@Column(name = "checked_out_at", nullable = false)
	private Instant checkedOutAt;

	@Column(name = "due_date", nullable = false)
	private LocalDate dueDate;

	@Column(name = "returned_at")
	private Instant returnedAt;

	/** 반납받은 도서관. 상호대차 참여 도서관이면 어디서나 반납할 수 있다 */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "returned_library_id")
	private Library returnedLibrary;

	private Loan(LoanRequest loanRequest, Patron receivedBy, Instant checkedOutAt, LocalDate dueDate) {
		this.loanRequest = Objects.requireNonNull(loanRequest, "loanRequest");
		this.receivedBy = Objects.requireNonNull(receivedBy, "receivedBy");
		this.checkedOutAt = Objects.requireNonNull(checkedOutAt, "checkedOutAt");
		this.dueDate = Objects.requireNonNull(dueDate, "dueDate");
	}

	public static Loan checkOut(LoanRequest loanRequest, Patron receivedBy, Instant checkedOutAt, LocalDate dueDate) {
		return new Loan(loanRequest, receivedBy, checkedOutAt, dueDate);
	}

	/** 반납했다. 누가 가져왔는지는 따지지 않는다. 대신 반납해도 된다. */
	public void markReturned(Library returnedLibrary, Instant returnedAt) {
		Objects.requireNonNull(returnedLibrary, "returnedLibrary");
		Objects.requireNonNull(returnedAt, "returnedAt");
		if (this.returnedAt != null) {
			throw new IllegalStateException("이미 반납된 대출입니다");
		}
		if (returnedAt.isBefore(checkedOutAt)) {
			throw new IllegalArgumentException("반납 시각은 대출 시각보다 빠를 수 없습니다");
		}
		this.returnedAt = returnedAt;
		this.returnedLibrary = returnedLibrary;
	}

	/** 제공관에서 반납받았는가. 그렇다면 회송 없이 바로 완료한다 */
	public boolean isReturnedAtLendingLibrary() {
		return returnedLibrary != null
				&& Objects.equals(returnedLibrary.getId(), loanRequest.getLendingLibrary().getId());
	}

	public boolean isReturned() {
		return returnedAt != null;
	}
}
