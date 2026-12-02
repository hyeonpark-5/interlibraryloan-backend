package com.hyeon.interlibraryloan.domain.member.entity;

import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.member.type.PatronStatus;
import com.hyeon.interlibraryloan.domain.member.type.UserRole;
import com.hyeon.interlibraryloan.global.common.BaseTimeEntity;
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
import jakarta.persistence.OneToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 이용자. 한 도서관에 소속되어 그 도서관을 통해서만 신청하고 수령한다.
 */
@Getter
@Entity
@Table(name = "patron")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Patron extends BaseTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "patron_seq")
	@SequenceGenerator(name = "patron_seq", sequenceName = "patron_seq", allocationSize = 50)
	private Long id;

	/** 소속 도서관. 신청하면 이 도서관이 요청관이 된다 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "library_id", nullable = false)
	private Library library;

	/** 회원번호. 도서관 안에서만 유일하다 */
	@Column(name = "card_number", nullable = false, length = 30)
	private String cardNumber;

	@Column(name = "name", nullable = false, length = 50)
	private String name;

	@Column(name = "email", length = 100)
	private String email;

	@Column(name = "phone", length = 20)
	private String phone;

	@Column(name = "birth_date")
	private LocalDate birthDate;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 20)
	private PatronStatus status;

	@Column(name = "suspended_until")
	private LocalDate suspendedUntil;

	/** 온라인 계정. 데스크에서만 등록하고 가입하지 않은 이용자는 없다 */
	@OneToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "app_user_id")
	private AppUser appUser;

	@Builder
	private Patron(Library library, String cardNumber, String name, String email, String phone,
			LocalDate birthDate, PatronStatus status, LocalDate suspendedUntil, AppUser appUser) {
		this.library = Objects.requireNonNull(library, "library");
		this.cardNumber = Objects.requireNonNull(cardNumber, "cardNumber");
		this.name = Objects.requireNonNull(name, "name");
		this.email = email;
		this.phone = phone;
		this.birthDate = birthDate;
		this.status = Objects.requireNonNull(status, "status");
		this.suspendedUntil = suspendedUntil;
		if (appUser != null && appUser.getRole() != UserRole.PATRON) {
			throw new IllegalArgumentException("이용자 계정이 아닌 계정은 연결할 수 없습니다");
		}
		this.appUser = appUser;
	}

	/**
	 * 그날 대출 정지 중인가. 정지 마지막 날까지 정지다.
	 * 마지막 날이 지났는데 상태가 아직 정지로 남아 있으면 정지가 아닌 것으로 본다. 상태 정리는 배치의 몫이다.
	 * 정지인데 마지막 날이 없으면 기한 없는 정지로 본다.
	 */
	public boolean isSuspendedOn(LocalDate today) {
		if (status != PatronStatus.SUSPENDED) {
			return false;
		}
		return suspendedUntil == null || !today.isAfter(suspendedUntil);
	}
}
