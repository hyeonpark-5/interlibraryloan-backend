package com.hyeon.interlibraryloan.domain.family.entity;

import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.entity.Staff;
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
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 가족 구성원. 이용자 한 명이 어느 가족 그룹에 속하는지다. 이용자 id를 PK로 공유한다.
 * <p>
 * 한 사람은 그룹 하나에만 속한다. 가족에서 빼면 이 행을 지운다.
 * 가족은 사서가 서류를 확인한 뒤 연결하므로, 확인한 직원을 함께 남긴다.
 */
@Getter
@Entity
@Table(name = "family_member")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FamilyMember {

	@Id
	@Column(name = "patron_id")
	private Long patronId;

	@MapsId
	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "patron_id")
	private Patron patron;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "family_group_id", nullable = false)
	private FamilyGroup familyGroup;

	/** 서류를 확인하고 연결한 직원 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "verified_by_user_id", nullable = false)
	private Staff verifiedBy;

	@Column(name = "joined_at", nullable = false, updatable = false)
	private Instant joinedAt;

	private FamilyMember(FamilyGroup familyGroup, Patron patron, Staff verifiedBy, Instant joinedAt) {
		this.familyGroup = Objects.requireNonNull(familyGroup, "familyGroup");
		this.patron = Objects.requireNonNull(patron, "patron");
		this.verifiedBy = Objects.requireNonNull(verifiedBy, "verifiedBy");
		this.joinedAt = Objects.requireNonNull(joinedAt, "joinedAt");
	}

	/**
	 * 이용자를 가족 그룹에 넣는다.
	 *
	 * @param verifiedBy 서류를 확인한 직원
	 */
	public static FamilyMember join(FamilyGroup familyGroup, Patron patron, Staff verifiedBy, Instant now) {
		return new FamilyMember(familyGroup, patron, verifiedBy, now);
	}
}
