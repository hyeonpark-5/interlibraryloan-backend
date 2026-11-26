package com.hyeon.interlibraryloan.loanrequest.domain.entity;

import com.hyeon.interlibraryloan.common.entity.BaseTimeEntity;
import com.hyeon.interlibraryloan.library.domain.entity.Library;
import com.hyeon.interlibraryloan.loanrequest.domain.type.ShipmentDirection;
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
 * 배송. 요청 하나에 발송 한 건, 회송 한 건까지 생긴다.
 * <p>
 * 발송은 제공관에서 요청관으로 간다. 회송은 책을 가진 도서관에서 제공관으로 간다.
 * 반납은 참여 도서관 어디서나 받으므로 회송의 출발 도서관은 요청관이 아닐 수 있다.
 */
@Getter
@Entity
@Table(name = "shipment")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Shipment extends BaseTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "shipment_seq")
	@SequenceGenerator(name = "shipment_seq", sequenceName = "shipment_seq", allocationSize = 50)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "loan_request_id", nullable = false)
	private LoanRequest loanRequest;

	@Enumerated(EnumType.STRING)
	@Column(name = "direction", nullable = false, length = 10)
	private ShipmentDirection direction;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "from_library_id", nullable = false)
	private Library fromLibrary;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "to_library_id", nullable = false)
	private Library toLibrary;

	/** 운송장 번호. 1차는 기록만 한다 */
	@Column(name = "tracking_no", length = 50)
	private String trackingNo;

	@Column(name = "shipped_at", nullable = false)
	private Instant shippedAt;

	@Column(name = "received_at")
	private Instant receivedAt;

	/** 보낼 때의 자료 상태. 돌아온 책이 이 기록보다 더 훼손됐으면 변상 대상이다 */
	@Column(name = "condition_note", length = 500)
	private String conditionNote;

	private Shipment(LoanRequest loanRequest, ShipmentDirection direction, Library fromLibrary, Library toLibrary,
			String trackingNo, String conditionNote, Instant shippedAt) {
		this.loanRequest = Objects.requireNonNull(loanRequest, "loanRequest");
		this.direction = direction;
		this.fromLibrary = Objects.requireNonNull(fromLibrary, "fromLibrary");
		this.toLibrary = toLibrary;
		if (Objects.equals(fromLibrary.getId(), toLibrary.getId())) {
			throw new IllegalArgumentException("같은 도서관으로는 배송하지 않습니다");
		}
		this.trackingNo = trackingNo;
		this.conditionNote = conditionNote == null || conditionNote.isBlank() ? null : conditionNote.strip();
		this.shippedAt = Objects.requireNonNull(shippedAt, "shippedAt");
	}

	/** 발송. 제공관에서 요청관으로 보낸다. */
	public static Shipment outbound(LoanRequest loanRequest, String trackingNo, String conditionNote,
			Instant shippedAt) {
		return new Shipment(loanRequest, ShipmentDirection.OUTBOUND, loanRequest.getLendingLibrary(),
				loanRequest.getBorrowingLibrary(), trackingNo, conditionNote, shippedAt);
	}

	/**
	 * 회송. 책을 가진 도서관에서 제공관으로 보낸다.
	 *
	 * @param fromLibrary 반납받은 도서관, 미수령이면 요청관
	 */
	public static Shipment returnToLender(LoanRequest loanRequest, Library fromLibrary, String trackingNo,
			String conditionNote, Instant shippedAt) {
		return new Shipment(loanRequest, ShipmentDirection.RETURN, fromLibrary, loanRequest.getLendingLibrary(),
				trackingNo, conditionNote, shippedAt);
	}

	/** 받는 쪽 도서관에 도착했다. */
	public void receive(Instant receivedAt) {
		Objects.requireNonNull(receivedAt, "receivedAt");
		if (this.receivedAt != null) {
			throw new IllegalStateException("이미 도착 처리된 배송입니다");
		}
		if (receivedAt.isBefore(shippedAt)) {
			throw new IllegalArgumentException("도착 시각은 발송 시각보다 빠를 수 없습니다");
		}
		this.receivedAt = receivedAt;
	}
}
