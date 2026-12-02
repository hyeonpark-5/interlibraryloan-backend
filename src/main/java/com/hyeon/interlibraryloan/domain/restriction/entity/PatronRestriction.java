package com.hyeon.interlibraryloan.domain.restriction.entity;

import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.restriction.type.RestrictionReason;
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
import java.time.LocalDate;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 이용 제한. 이용자가 어느 도서관에서 언제부터 언제까지 신청할 수 없는지다.
 * <p>
 * 도서관이 없으면 모든 도서관에 걸린다. 한번 만들면 고치지 않는다.
 * 근거가 된 요청은 id로만 가진다. 요청 쪽이 제한을 부르므로 제한이 요청 엔티티를 알면 서로 의존하게 된다.
 */
@Getter
@Entity
@Table(name = "patron_restriction")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PatronRestriction {

	@Id
	@GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "patron_restriction_seq")
	@SequenceGenerator(name = "patron_restriction_seq", sequenceName = "patron_restriction_seq",
			allocationSize = 50)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "patron_id", nullable = false, updatable = false)
	private Patron patron;

	/** 제한이 걸리는 도서관. null이면 모든 도서관 */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "library_id", updatable = false)
	private Library library;

	@Enumerated(EnumType.STRING)
	@Column(name = "reason", nullable = false, length = 30, updatable = false)
	private RestrictionReason reason;

	@Column(name = "starts_on", nullable = false, updatable = false)
	private LocalDate startsOn;

	/** 제한 마지막 날. 이날까지 막힌다 */
	@Column(name = "ends_on", nullable = false, updatable = false)
	private LocalDate endsOn;

	/** 근거가 된 요청의 id */
	@Column(name = "loan_request_id", nullable = false, updatable = false)
	private Long loanRequestId;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	private PatronRestriction(Patron patron, Library library, RestrictionReason reason, LocalDate startsOn,
			LocalDate endsOn, Long loanRequestId, Instant createdAt) {
		this.patron = Objects.requireNonNull(patron, "patron");
		this.library = library;
		this.reason = Objects.requireNonNull(reason, "reason");
		this.startsOn = Objects.requireNonNull(startsOn, "startsOn");
		this.endsOn = Objects.requireNonNull(endsOn, "endsOn");
		this.loanRequestId = Objects.requireNonNull(loanRequestId, "loanRequestId");
		this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
		if (endsOn.isBefore(startsOn)) {
			throw new IllegalArgumentException("제한 마지막 날이 첫날보다 앞설 수 없습니다");
		}
	}

	/**
	 * 연체 제한. 연체한 책의 도서관에만 걸린다.
	 *
	 * @param library 연체한 책을 가진 도서관
	 */
	public static PatronRestriction overdue(Patron patron, Library library, Long loanRequestId,
			LocalDate startsOn, LocalDate endsOn, Instant now) {
		Objects.requireNonNull(library, "library");
		return new PatronRestriction(patron, library, RestrictionReason.OVERDUE, startsOn, endsOn, loanRequestId,
				now);
	}

	/** 미수령 제한. 모든 도서관에 걸린다. */
	public static PatronRestriction unclaimed(Patron patron, Long loanRequestId, LocalDate startsOn,
			LocalDate endsOn, Instant now) {
		return new PatronRestriction(patron, null, RestrictionReason.UNCLAIMED, startsOn, endsOn, loanRequestId,
				now);
	}

	/** 그날 이 제한이 걸려 있는가. 첫날과 마지막 날을 포함한다. */
	public boolean isActiveOn(LocalDate today) {
		return !today.isBefore(startsOn) && !today.isAfter(endsOn);
	}
}
