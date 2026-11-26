package com.hyeon.interlibraryloan.loanrequest.domain.entity;

import com.hyeon.interlibraryloan.book.domain.entity.BibRecord;
import com.hyeon.interlibraryloan.book.domain.entity.Item;
import com.hyeon.interlibraryloan.common.entity.BaseTimeEntity;
import com.hyeon.interlibraryloan.library.domain.entity.Library;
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
 * 상태를 바꾸는 행동(발송, 취소, 도착 등)은 서비스 단계에서 상태머신을 거치는 메서드로 추가한다.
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

	/** 발송 기한. 신청 시점 제공관 정책으로 계산해 저장하고 바꾸지 않는다 (BR-21) */
	@Column(name = "ship_due_date", nullable = false)
	private LocalDate shipDueDate;

	/** 수령 기한. 도착할 때 정해진다 */
	@Column(name = "pickup_due_date")
	private LocalDate pickupDueDate;

	@Version
	@Column(name = "version", nullable = false)
	private Long version;

	private LoanRequest(String requestNo, Patron patron, Item item, LocalDate shipDueDate) {
		this.requestNo = Objects.requireNonNull(requestNo, "requestNo");
		this.patron = Objects.requireNonNull(patron, "patron");
		this.item = Objects.requireNonNull(item, "item");
		this.shipDueDate = Objects.requireNonNull(shipDueDate, "shipDueDate");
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
	public static LoanRequest create(String requestNo, Patron patron, Item item, LocalDate shipDueDate) {
		return new LoanRequest(requestNo, patron, item, shipDueDate);
	}
}
