package com.hyeon.interlibraryloan.loanrequest.domain.entity;

import com.hyeon.interlibraryloan.common.entity.BaseTimeEntity;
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

	/** 운송장 번호. 1차는 기록만 한다 */
	@Column(name = "tracking_no", length = 50)
	private String trackingNo;

	@Column(name = "shipped_at", nullable = false)
	private Instant shippedAt;

	@Column(name = "received_at")
	private Instant receivedAt;

	private Shipment(LoanRequest loanRequest, ShipmentDirection direction, String trackingNo, Instant shippedAt) {
		this.loanRequest = Objects.requireNonNull(loanRequest, "loanRequest");
		this.direction = Objects.requireNonNull(direction, "direction");
		this.trackingNo = trackingNo;
		this.shippedAt = Objects.requireNonNull(shippedAt, "shippedAt");
	}

	public static Shipment send(LoanRequest loanRequest, ShipmentDirection direction, String trackingNo,
			Instant shippedAt) {
		return new Shipment(loanRequest, direction, trackingNo, shippedAt);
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
